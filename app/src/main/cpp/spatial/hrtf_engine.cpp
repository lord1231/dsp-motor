#include "hrtf_engine.hpp"

#include <algorithm>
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
constexpr std::uint32_t kCrossfadeFrames = 2400;  // 50 ms at 48 kHz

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
    while (degrees > 180.0f) degrees -= 360.0f;
    while (degrees < -180.0f) degrees += 360.0f;
    return degrees;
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
    MYSOFA_EASY* sofa = nullptr;
    std::size_t taps = 0;
    FilterBank active;
    FilterBank previous;
    mutable std::mutex filterMutex;
    std::uint32_t fadeRemaining = 0;
    std::uint64_t filterRevision = 0;
    bool crossfade = true;
    float azimuth = 0.0f;
    float elevation = 0.0f;
    FirHistory leftInput;
    FirHistory rightInput;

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

    {
        std::lock_guard<std::mutex> lock(impl_->filterMutex);
        impl_->active = center;
        impl_->previous = center;
        impl_->fadeRemaining = 0;
        impl_->azimuth = 0.0f;
        impl_->elevation = 0.0f;
        ++impl_->filterRevision;
    }
    return true;
}

bool HrtfEngine::setPosition(float azimuthDeg, float elevationDeg) noexcept {
    if (!ready() || !std::isfinite(azimuthDeg) ||
        !std::isfinite(elevationDeg) ||
        azimuthDeg < kMinAzimuthDegrees || azimuthDeg > kMaxAzimuthDegrees ||
        elevationDeg < kMinElevationDegrees || elevationDeg > kMaxElevationDegrees) {
        return false;
    }

    FilterBank next{};
    if (!impl_->buildBank(azimuthDeg, elevationDeg, next)) return false;

    std::lock_guard<std::mutex> lock(impl_->filterMutex);
    impl_->previous = impl_->active;
    impl_->active = next;
    impl_->azimuth = azimuthDeg;
    impl_->elevation = elevationDeg;
    impl_->fadeRemaining = impl_->crossfade ? kCrossfadeFrames : 0;
    ++impl_->filterRevision;
    return true;
}

void HrtfEngine::process(const float* inStereo, float* outStereo,
                         std::size_t frames) noexcept {
    if (inStereo == nullptr || outStereo == nullptr || frames == 0) return;
    if (!ready()) {
        if (inStereo != outStereo) {
            std::memcpy(outStereo, inStereo, frames * 2 * sizeof(float));
        }
        return;
    }

    FilterBank active{};
    FilterBank previous{};
    std::uint32_t localFade = 0;
    std::uint64_t revision = 0;
    {
        std::lock_guard<std::mutex> lock(impl_->filterMutex);
        active = impl_->active;
        previous = impl_->previous;
        localFade = impl_->fadeRemaining;
        revision = impl_->filterRevision;
    }

    for (std::size_t frame = 0; frame < frames; ++frame) {
        const float inputLeft = std::isfinite(inStereo[frame * 2])
                                    ? inStereo[frame * 2] : 0.0f;
        const float inputRight = std::isfinite(inStereo[frame * 2 + 1])
                                     ? inStereo[frame * 2 + 1] : 0.0f;
        impl_->leftInput.push(inputLeft);
        impl_->rightInput.push(inputRight);

        float wetLeft = 0.0f;
        float wetRight = 0.0f;
        Impl::renderFrame(impl_->leftInput, impl_->rightInput,
                          active, wetLeft, wetRight);

        if (localFade > 0) {
            float dryOldLeft = 0.0f;
            float dryOldRight = 0.0f;
            Impl::renderFrame(impl_->leftInput, impl_->rightInput,
                              previous, dryOldLeft, dryOldRight);
            const float alpha = 1.0f -
                static_cast<float>(localFade) / static_cast<float>(kCrossfadeFrames);
            outStereo[frame * 2] = dryOldLeft + (wetLeft - dryOldLeft) * alpha;
            outStereo[frame * 2 + 1] =
                dryOldRight + (wetRight - dryOldRight) * alpha;
            --localFade;
        } else {
            outStereo[frame * 2] = wetLeft;
            outStereo[frame * 2 + 1] = wetRight;
        }
    }

    {
        std::lock_guard<std::mutex> lock(impl_->filterMutex);
        if (revision == impl_->filterRevision) {
            impl_->fadeRemaining = localFade;
        }
    }
}

void HrtfEngine::setCrossfade(bool enable) noexcept {
    if (!impl_) return;
    std::lock_guard<std::mutex> lock(impl_->filterMutex);
    impl_->crossfade = enable;
    if (!enable) impl_->fadeRemaining = 0;
}

void HrtfEngine::reset() noexcept {
    if (!impl_) return;
    impl_->leftInput.reset();
    impl_->rightInput.reset();
}

bool HrtfEngine::ready() const noexcept {
    return impl_ != nullptr && impl_->sofa != nullptr && impl_->taps > 0;
}

std::size_t HrtfEngine::filterLength() const noexcept {
    return impl_ == nullptr ? 0 : impl_->taps;
}

}  // namespace DspMotor::Spatial
