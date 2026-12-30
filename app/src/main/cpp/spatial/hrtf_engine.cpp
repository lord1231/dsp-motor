#include "hrtf_engine.hpp"

#include <algorithm>
#include <atomic>
#include <chrono>
#include <cmath>
#include <cstring>
#include <mutex>

#include <mysofa.h>

#if defined(__aarch64__) || defined(__ARM_NEON)
#include <arm_neon.h>
#endif

namespace DspMotor::Spatial {
namespace {

constexpr float kPi = 3.14159265358979323846f;
constexpr float kDatasetRadiusMeters = 1.4f;
constexpr float kVirtualSpeakerHalfAngle = 30.0f;
constexpr std::uint32_t kCrossfadeFrames = 480;  // 10 ms at 48 kHz

struct FilterBank {
    HrirFilter leftSpeaker;
    HrirFilter rightSpeaker;
};

class FirHistory {
public:
    void push(float value) noexcept {
        data_[position_] = value;
        data_[position_ + kMaxHrirTaps] = value;
        position_ = (position_ + 1) % kMaxHrirTaps;
    }

    float convolve(const HrirFilter& filter, bool leftEar) const noexcept {
        if (filter.taps == 0 || filter.taps > kMaxHrirTaps) return 0.0f;
        const float* samples = data_.data() + position_ + kMaxHrirTaps - filter.taps;
        const float* coefficients = leftEar ? filter.left.data() : filter.right.data();
        return dotProduct(samples, coefficients, filter.taps);
    }

    void reset() noexcept {
        data_.fill(0.0f);
        position_ = 0;
    }

private:
    static float dotProduct(const float* samples, const float* coefficients,
                            std::size_t count) noexcept {
        std::size_t i = 0;
        float sum = 0.0f;

#if defined(__aarch64__) || defined(__ARM_NEON)
        float32x4_t accum = vdupq_n_f32(0.0f);
        for (; i + 4 <= count; i += 4) {
            const float32x4_t x = vld1q_f32(samples + i);
            const float32x4_t h = vld1q_f32(coefficients + i);
            accum = vmlaq_f32(accum, x, h);
        }
#if defined(__aarch64__)
        sum = vaddvq_f32(accum);
#else
        float32x2_t pair = vadd_f32(vget_low_f32(accum), vget_high_f32(accum));
        pair = vpadd_f32(pair, pair);
        sum = vget_lane_f32(pair, 0);
#endif
#endif

        for (; i < count; ++i) {
            sum += samples[i] * coefficients[i];
        }
        return sum;
    }

    // Mirrored ring buffer makes the most recent N samples contiguous.
    std::array<float, kMaxHrirTaps * 2> data_{};
    std::size_t position_ = 0;
};

float wrapAzimuth(float degrees) noexcept {
    if (!std::isfinite(degrees)) return 0.0f;
    degrees = std::fmod(degrees + 180.0f, 360.0f);
    if (degrees < 0.0f) degrees += 360.0f;
    return degrees - 180.0f;
}

bool finiteFilter(const float* values, std::size_t count) noexcept {
    for (std::size_t i = 0; i < count; ++i) {
        if (!std::isfinite(values[i])) return false;
    }
    return true;
}

bool addDelay(const float* source, std::size_t sourceTaps, float delaySeconds,
              HrirFilter& destination, bool leftEar) noexcept {
    if (!std::isfinite(delaySeconds) || delaySeconds < 0.0f) {
        delaySeconds = 0.0f;
    }

    const float delaySamples = delaySeconds * static_cast<float>(HrtfEngine::kSampleRate);
    const auto wholeDelay = static_cast<std::size_t>(delaySamples);
    const float fraction = delaySamples - static_cast<float>(wholeDelay);
    const std::size_t outputTaps = sourceTaps + wholeDelay + (fraction > 1.0e-5f ? 1u : 0u);

    if (sourceTaps == 0 || outputTaps > kMaxHrirTaps) return false;

    auto& output = leftEar ? destination.left : destination.right;
    std::array<float, kMaxHrirTaps> delayed{};
    for (std::size_t i = 0; i < sourceTaps; ++i) {
        const float sample = std::isfinite(source[i]) ? source[i] : 0.0f;
        delayed[i + wholeDelay] += sample * (1.0f - fraction);
        if (fraction > 1.0e-5f) {
            delayed[i + wholeDelay + 1] += sample * fraction;
        }
    }

    // FIR history is chronological (oldest to newest), so store taps reversed.
    for (std::size_t i = 0; i < outputTaps; ++i) {
        output[i] = delayed[outputTaps - 1 - i];
    }
    destination.taps = outputTaps;
    return true;
}

}  // namespace

struct HrtfEngine::Impl {
    enum BankState : int { Free = 0, Writing = 1, Ready = 2, Active = 3, Fading = 4 };
    MYSOFA_EASY* sofa = nullptr;
    std::size_t taps = 0; // Control-thread only; never read by process().
    std::array<FilterBank, 3> banks{};
    std::array<std::atomic<int>, 3> bankStates{};
    std::atomic<int> readyBank{-1};
    std::atomic<bool> isReady{false};
    std::atomic<bool> crossfade{true};
    std::atomic<std::size_t> publishedTaps{0};
    std::mutex controlMutex;
    std::chrono::steady_clock::time_point lastPositionUpdate{};
    int audioActive = -1;       // Audio-thread owned.
    int audioPrevious = -1;     // Audio-thread owned.
    std::uint32_t fadeRemaining = 0; // Audio-thread owned.
    FirHistory leftInput;
    FirHistory rightInput;

    Impl() {
        for (auto& state : bankStates) state.store(Free, std::memory_order_relaxed);
    }

    ~Impl() {
        if (sofa != nullptr) {
            mysofa_close(sofa);
            sofa = nullptr;
        }
    }

    bool loadDirection(float azimuthDeg, float elevationDeg,
                       HrirFilter& filter) noexcept {
        if (sofa == nullptr || taps == 0 || taps >= kMaxHrirTaps) return false;

        float position[3] = {
            // Uygulamada +azimut sağdır; SOFA'da +azimut soldur.
            wrapAzimuth(-azimuthDeg),
            std::clamp(elevationDeg, -40.0f, 45.0f),
            kDatasetRadiusMeters
        };
        mysofa_s2c(position);

        std::array<float, kMaxHrirTaps> rawLeft{};
        std::array<float, kMaxHrirTaps> rawRight{};
        float delayLeft = 0.0f;
        float delayRight = 0.0f;

        mysofa_getfilter_float(sofa, position[0], position[1], position[2],
                               rawLeft.data(), rawRight.data(),
                               &delayLeft, &delayRight);

        if (!finiteFilter(rawLeft.data(), taps) ||
            !finiteFilter(rawRight.data(), taps)) {
            return false;
        }

        HrirFilter next{};
        if (!addDelay(rawLeft.data(), taps, delayLeft, next, true) ||
            !addDelay(rawRight.data(), taps, delayRight, next, false)) {
            return false;
        }
        filter = next;
        return true;
    }

    bool buildBank(float azimuthDeg, float elevationDeg,
                   FilterBank& bank) noexcept {
        return loadDirection(azimuthDeg - kVirtualSpeakerHalfAngle,
                             elevationDeg, bank.leftSpeaker) &&
               loadDirection(azimuthDeg + kVirtualSpeakerHalfAngle,
                             elevationDeg, bank.rightSpeaker);
    }

    static void renderFrame(const FirHistory& leftHistory,
                            const FirHistory& rightHistory,
                            const FilterBank& bank,
                            float& outLeft, float& outRight) noexcept {
        outLeft = leftHistory.convolve(bank.leftSpeaker, true) +
                  rightHistory.convolve(bank.rightSpeaker, true);
        outRight = leftHistory.convolve(bank.leftSpeaker, false) +
                   rightHistory.convolve(bank.rightSpeaker, false);
        // Two virtual loudspeakers are summed at a constant nominal level.
        outLeft *= 0.5f;
        outRight *= 0.5f;
    }
};

HrtfEngine::HrtfEngine() : impl_(std::make_unique<Impl>()) {}
HrtfEngine::~HrtfEngine() = default;

bool HrtfEngine::init(const std::string& sofaPath) {
    if (sofaPath.empty() || !impl_) return false;
    std::lock_guard<std::mutex> controlLock(impl_->controlMutex);
    impl_->isReady.store(false, std::memory_order_release);
    impl_->publishedTaps.store(0, std::memory_order_release);

    if (impl_->sofa != nullptr) {
        mysofa_close(impl_->sofa);
        impl_->sofa = nullptr;
    }

    int error = MYSOFA_OK;
    int filterLength = 0;
    impl_->sofa = mysofa_open(sofaPath.c_str(),
                              static_cast<float>(kSampleRate),
                              &filterLength, &error);
    if (impl_->sofa == nullptr || error != MYSOFA_OK ||
        filterLength <= 0 ||
        static_cast<std::size_t>(filterLength) >= kMaxHrirTaps) {
        if (impl_->sofa != nullptr) {
            mysofa_close(impl_->sofa);
            impl_->sofa = nullptr;
        }
        impl_->taps = 0;
        return false;
    }

    impl_->taps = static_cast<std::size_t>(filterLength);
    impl_->leftInput.reset();
    impl_->rightInput.reset();

    FilterBank center{};
    if (!impl_->buildBank(0.0f, 0.0f, center)) {
        mysofa_close(impl_->sofa);
        impl_->sofa = nullptr;
        impl_->taps = 0;
        return false;
    }

    impl_->banks[0] = center;
    impl_->bankStates[0].store(Impl::Active, std::memory_order_release);
    impl_->bankStates[1].store(Impl::Free, std::memory_order_release);
    impl_->bankStates[2].store(Impl::Free, std::memory_order_release);
    impl_->readyBank.store(-1, std::memory_order_release);
    impl_->audioActive = 0;
    impl_->audioPrevious = -1;
    impl_->fadeRemaining = 0;
    impl_->publishedTaps.store(impl_->taps, std::memory_order_release);
    impl_->lastPositionUpdate = std::chrono::steady_clock::time_point{};
    impl_->isReady.store(true, std::memory_order_release);
    return true;
}

bool HrtfEngine::setPosition(float azimuthDeg, float elevationDeg) noexcept {
    if (!ready() || !std::isfinite(azimuthDeg) ||
        !std::isfinite(elevationDeg) ||
        azimuthDeg < kMinAzimuthDegrees || azimuthDeg > kMaxAzimuthDegrees ||
        elevationDeg < kMinElevationDegrees || elevationDeg > kMaxElevationDegrees) {
        return false;
    }

    std::lock_guard<std::mutex> lock(impl_->controlMutex);
    const auto now = std::chrono::steady_clock::now();
    if (impl_->lastPositionUpdate.time_since_epoch().count() != 0 &&
        now - impl_->lastPositionUpdate < std::chrono::milliseconds(10)) {
        return false; // Bound expensive SOFA interpolation/update frequency.
    }

    int slot = -1;
    for (int i = 0; i < 3; ++i) {
        int expected = Impl::Free;
        if (impl_->bankStates[static_cast<std::size_t>(i)].compare_exchange_strong(
                expected, Impl::Writing, std::memory_order_acq_rel)) {
            slot = i;
            break;
        }
    }
    if (slot < 0) return false; // Audio thread still owns the available banks.

    FilterBank next{};
    if (!impl_->buildBank(azimuthDeg, elevationDeg, next)) {
        impl_->bankStates[static_cast<std::size_t>(slot)].store(Impl::Free, std::memory_order_release);
        return false;
    }

    impl_->banks[static_cast<std::size_t>(slot)] = next;
    impl_->bankStates[static_cast<std::size_t>(slot)].store(Impl::Ready, std::memory_order_release);
    const int superseded = impl_->readyBank.exchange(slot, std::memory_order_acq_rel);
    if (superseded >= 0) {
        impl_->bankStates[static_cast<std::size_t>(superseded)].store(Impl::Free, std::memory_order_release);
    }
    impl_->lastPositionUpdate = now;
    return true;
}

void HrtfEngine::process(const float* inStereo, float* outStereo,
                         std::size_t frames) noexcept {
    if (inStereo == nullptr || outStereo == nullptr || frames == 0) return;
    if (!ready() || impl_->audioActive < 0) {
        if (inStereo != outStereo) {
            std::memcpy(outStereo, inStereo, frames * 2 * sizeof(float));
        }
        return;
    }

    // No mutex, allocation, or shared-pointer destruction occurs on the audio thread.
    if (impl_->fadeRemaining == 0) {
        const int next = impl_->readyBank.exchange(-1, std::memory_order_acq_rel);
        if (next >= 0) {
            impl_->audioPrevious = impl_->audioActive;
            impl_->bankStates[static_cast<std::size_t>(impl_->audioPrevious)].store(
                Impl::Fading, std::memory_order_release);
            impl_->audioActive = next;
            impl_->bankStates[static_cast<std::size_t>(next)].store(
                Impl::Active, std::memory_order_release);
            impl_->fadeRemaining = impl_->crossfade.load(std::memory_order_acquire)
                ? kCrossfadeFrames : 0;
            if (impl_->fadeRemaining == 0) {
                impl_->bankStates[static_cast<std::size_t>(impl_->audioPrevious)].store(
                    Impl::Free, std::memory_order_release);
                impl_->audioPrevious = -1;
            }
        }
    }

    const FilterBank& active = impl_->banks[static_cast<std::size_t>(impl_->audioActive)];
    const FilterBank* previous = impl_->audioPrevious >= 0
        ? &impl_->banks[static_cast<std::size_t>(impl_->audioPrevious)] : nullptr;

    for (std::size_t frame = 0; frame < frames; ++frame) {
        const float inputLeft = std::isfinite(inStereo[frame * 2])
                                    ? inStereo[frame * 2] : 0.0f;
        const float inputRight = std::isfinite(inStereo[frame * 2 + 1])
                                     ? inStereo[frame * 2 + 1] : 0.0f;
        impl_->leftInput.push(inputLeft);
        impl_->rightInput.push(inputRight);

        float wetLeft = 0.0f;
        float wetRight = 0.0f;
        Impl::renderFrame(impl_->leftInput, impl_->rightInput, active, wetLeft, wetRight);

        if (previous != nullptr && impl_->fadeRemaining > 0) {
            float oldLeft = 0.0f;
            float oldRight = 0.0f;
            Impl::renderFrame(impl_->leftInput, impl_->rightInput, *previous, oldLeft, oldRight);
            const float alpha = 1.0f -
                static_cast<float>(impl_->fadeRemaining) / static_cast<float>(kCrossfadeFrames);
            outStereo[frame * 2] = oldLeft + (wetLeft - oldLeft) * alpha;
            outStereo[frame * 2 + 1] = oldRight + (wetRight - oldRight) * alpha;
            --impl_->fadeRemaining;
            if (impl_->fadeRemaining == 0) {
                impl_->bankStates[static_cast<std::size_t>(impl_->audioPrevious)].store(
                    Impl::Free, std::memory_order_release);
                impl_->audioPrevious = -1;
                previous = nullptr;
            }
        } else {
            outStereo[frame * 2] = wetLeft;
            outStereo[frame * 2 + 1] = wetRight;
        }
    }
}

void HrtfEngine::setCrossfade(bool enable) noexcept {
    if (!impl_) return;
    impl_->crossfade.store(enable, std::memory_order_release);
}

void HrtfEngine::reset() noexcept {
    if (!impl_) return;
    impl_->leftInput.reset();
    impl_->rightInput.reset();
}

bool HrtfEngine::ready() const noexcept {
    return impl_ != nullptr && impl_->isReady.load(std::memory_order_acquire);
}

std::size_t HrtfEngine::filterLength() const noexcept {
    return impl_ == nullptr ? 0 : impl_->publishedTaps.load(std::memory_order_acquire);
}

}  // namespace DspMotor::Spatial
