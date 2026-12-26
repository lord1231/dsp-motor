#pragma once

#include <array>
#include <cmath>
#include <complex>
#include <cstddef>
#include <limits>
#include <type_traits>

namespace dsp_motor {
namespace biquad {

enum class Status {
    Ok,
    InvalidArgument,
    UnstableCoefficients
};

template <typename T>
struct RawCoefficients {
    T b0{1};
    T b1{0};
    T b2{0};
    T a0{1};
    T a1{0};
    T a2{0};
};

template <typename T>
struct Coefficients {
    T b0{1};
    T b1{0};
    T b2{0};
    T a1{0};
    T a2{0};
};

template <typename T>
class Biquad final {
    static_assert(std::is_floating_point<T>::value,
                  "Biquad requires a floating-point sample type");

public:
    using value_type = T;
    using coefficient_type = Coefficients<T>;
    using raw_coefficient_type = RawCoefficients<T>;

    Biquad() noexcept = default;
    explicit Biquad(bool finiteGuard) noexcept : finiteGuard_(finiteGuard) {}

    Status setRawCoefficients(const raw_coefficient_type& raw,
                              T epsilon = defaultEpsilon()) noexcept {
        if (!allFinite(raw.b0, raw.b1, raw.b2, raw.a0, raw.a1, raw.a2) ||
            raw.a0 == T(0)) {
            return lastStatus_ = Status::InvalidArgument;
        }

        const T inverseA0 = T(1) / raw.a0;
        const coefficient_type normalized{
            raw.b0 * inverseA0,
            raw.b1 * inverseA0,
            raw.b2 * inverseA0,
            raw.a1 * inverseA0,
            raw.a2 * inverseA0
        };
        return setNormalizedCoefficients(normalized, epsilon);
    }

    Status setNormalizedCoefficients(const coefficient_type& c,
                                     T epsilon = defaultEpsilon()) noexcept {
        if (!allFinite(c.b0, c.b1, c.b2, c.a1, c.a2) ||
            !std::isfinite(epsilon) || epsilon < T(0) || epsilon >= T(1)) {
            return lastStatus_ = Status::InvalidArgument;
        }
        if (!stable(c.a1, c.a2, epsilon)) {
            return lastStatus_ = Status::UnstableCoefficients;
        }

        coefficients_ = c;
        return lastStatus_ = Status::Ok;
    }

    // Compatibility helper for callers that already pass normalized values.
    bool setCoefficients(T b0, T b1, T b2, T a1, T a2) noexcept {
        return setNormalizedCoefficients({b0, b1, b2, a1, a2}) == Status::Ok;
    }

    T processSample(T input) noexcept {
        if (finiteGuard_ && !std::isfinite(input)) {
            reset();
            return T(0);
        }

        const T output = coefficients_.b0 * input + state1_;
        const T nextState1 =
            coefficients_.b1 * input - coefficients_.a1 * output + state2_;
        const T nextState2 =
            coefficients_.b2 * input - coefficients_.a2 * output;

        if (finiteGuard_ &&
            (!std::isfinite(output) || !std::isfinite(nextState1) ||
             !std::isfinite(nextState2))) {
            reset();
            return T(0);
        }

        state1_ = nextState1;
        state2_ = nextState2;
        return output;
    }

    T process(T input) noexcept { return processSample(input); }

    // Exact in-place processing is supported. Partial overlap is not.
    void processBlock(const T* input, T* output,
                      std::size_t samples) noexcept {
        if (input == nullptr || output == nullptr) {
            return;
        }
        for (std::size_t i = 0; i < samples; ++i) {
            output[i] = processSample(input[i]);
        }
    }

    void reset() noexcept {
        state1_ = T(0);
        state2_ = T(0);
    }

    bool stateValid() const noexcept {
        return std::isfinite(state1_) && std::isfinite(state2_);
    }

    bool isStable(T epsilon = defaultEpsilon()) const noexcept {
        return stable(coefficients_.a1, coefficients_.a2, epsilon);
    }

    void setFiniteGuard(bool enabled) noexcept { finiteGuard_ = enabled; }
    bool finiteGuardEnabled() const noexcept { return finiteGuard_; }
    Status lastStatus() const noexcept { return lastStatus_; }

    const coefficient_type& coefficients() const noexcept {
        return coefficients_;
    }

    T b0() const noexcept { return coefficients_.b0; }
    T b1() const noexcept { return coefficients_.b1; }
    T b2() const noexcept { return coefficients_.b2; }
    T a1() const noexcept { return coefficients_.a1; }
    T a2() const noexcept { return coefficients_.a2; }

    // omega is angular frequency in radians/sample, in [0, pi].
    T magnitudeAt(T omega) const noexcept {
        const auto h = frequencyResponse(omega);
        return std::abs(h);
    }

    T phaseAt(T omega) const noexcept {
        return std::arg(frequencyResponse(omega));
    }

    T dcGain() const noexcept {
        const T denominator = T(1) + coefficients_.a1 + coefficients_.a2;
        const T numerator = coefficients_.b0 + coefficients_.b1 + coefficients_.b2;
        return numerator / denominator;
    }

    T nyquistGain() const noexcept {
        const T denominator = T(1) - coefficients_.a1 + coefficients_.a2;
        const T numerator = coefficients_.b0 - coefficients_.b1 + coefficients_.b2;
        return numerator / denominator;
    }

    static constexpr T defaultEpsilon() noexcept {
        return T(16) * std::numeric_limits<T>::epsilon();
    }

private:
    static bool allFinite(T v0, T v1, T v2, T v3, T v4) noexcept {
        return std::isfinite(v0) && std::isfinite(v1) &&
               std::isfinite(v2) && std::isfinite(v3) &&
               std::isfinite(v4);
    }

    static bool allFinite(T v0, T v1, T v2, T v3, T v4, T v5) noexcept {
        return allFinite(v0, v1, v2, v3, v4) && std::isfinite(v5);
    }

    static bool stable(T a1, T a2, T epsilon) noexcept {
        if (!std::isfinite(a1) || !std::isfinite(a2) ||
            !std::isfinite(epsilon) || epsilon < T(0) ||
            epsilon >= T(1)) {
            return false;
        }
        // Strict second-order Jury conditions, with a configurable margin.
        return std::abs(a2) < (T(1) - epsilon) &&
               (T(1) + a1 + a2) > epsilon &&
               (T(1) - a1 + a2) > epsilon;
    }

    std::complex<T> frequencyResponse(T omega) const noexcept {
        if (!std::isfinite(omega)) {
            const T nan = std::numeric_limits<T>::quiet_NaN();
            return {nan, nan};
        }
        const std::complex<T> z1 = std::polar(T(1), -omega);
        const std::complex<T> z2 = z1 * z1;
        const auto& c = coefficients_;
        const std::complex<T> numerator =
            c.b0 + c.b1 * z1 + c.b2 * z2;
        const std::complex<T> denominator =
            T(1) + c.a1 * z1 + c.a2 * z2;
        return numerator / denominator;
    }

    coefficient_type coefficients_{};
    T state1_{0};
    T state2_{0};
    bool finiteGuard_{true};
    Status lastStatus_{Status::Ok};
};

template <typename T, std::size_t ChannelCount>
class MultiChannelBiquad final {
    static_assert(ChannelCount > 0, "ChannelCount must be greater than zero");

public:
    using filter_type = Biquad<T>;
    using coefficient_type = Coefficients<T>;
    using raw_coefficient_type = RawCoefficients<T>;

    explicit MultiChannelBiquad(bool finiteGuard = true) noexcept {
        for (auto& filter : filters_) {
            filter.setFiniteGuard(finiteGuard);
        }
    }

    Status setRawCoefficients(const raw_coefficient_type& c,
                              T epsilon = filter_type::defaultEpsilon()) noexcept {
        // Validation is performed before touching any channel.
        filter_type validator;
        const Status status = validator.setRawCoefficients(c, epsilon);
        if (status != Status::Ok) {
            return status;
        }
        const auto normalized = validator.coefficients();
        for (auto& filter : filters_) {
            const Status channelStatus =
                filter.setNormalizedCoefficients(normalized, epsilon);
            if (channelStatus != Status::Ok) {
                return channelStatus;
            }
        }
        return Status::Ok;
    }

    Status setNormalizedCoefficients(
        const coefficient_type& c,
        T epsilon = filter_type::defaultEpsilon()) noexcept {
        filter_type validator;
        const Status status = validator.setNormalizedCoefficients(c, epsilon);
        if (status != Status::Ok) {
            return status;
        }
        for (auto& filter : filters_) {
            const Status channelStatus =
                filter.setNormalizedCoefficients(c, epsilon);
            if (channelStatus != Status::Ok) {
                return channelStatus;
            }
        }
        return Status::Ok;
    }

    // Interleaved layout: frame0/ch0, frame0/ch1, ... frame1/ch0, ...
    // Exact in-place operation is supported; partial overlap is not.
    void processInterleaved(const T* input, T* output,
                            std::size_t frames) noexcept {
        if (input == nullptr || output == nullptr) {
            return;
        }
        for (std::size_t frame = 0; frame < frames; ++frame) {
            const std::size_t base = frame * ChannelCount;
            for (std::size_t channel = 0; channel < ChannelCount; ++channel) {
                output[base + channel] =
                    filters_[channel].processSample(input[base + channel]);
            }
        }
    }

    // Each input/output array contains ChannelCount channel pointers.
    // Null channel pointers are skipped. Exact per-channel in-place is valid.
    void processPlanar(const T* const* inputs, T* const* outputs,
                       std::size_t frames) noexcept {
        if (inputs == nullptr || outputs == nullptr) {
            return;
        }
        for (std::size_t channel = 0; channel < ChannelCount; ++channel) {
            if (inputs[channel] != nullptr && outputs[channel] != nullptr) {
                filters_[channel].processBlock(
                    inputs[channel], outputs[channel], frames);
            }
        }
    }

    void reset() noexcept {
        for (auto& filter : filters_) {
            filter.reset();
        }
    }

    filter_type& channel(std::size_t index) noexcept { return filters_[index]; }
    const filter_type& channel(std::size_t index) const noexcept {
        return filters_[index];
    }

    static constexpr std::size_t channelCount() noexcept {
        return ChannelCount;
    }

private:
    std::array<filter_type, ChannelCount> filters_{};
};

} // namespace biquad
} // namespace dsp_motor

// Backward-compatible adapter for the original non-template API.
// It retains double-precision coefficients/states and float PCM buffers.
namespace dsp {
class Biquad final {
public:
    Biquad() noexcept = default;

    bool setCoefficients(double b0, double b1, double b2,
                         double a1, double a2) noexcept {
        return implementation_.setCoefficients(b0, b1, b2, a1, a2);
    }

    float process(float input) noexcept {
        return static_cast<float>(
            implementation_.processSample(static_cast<double>(input)));
    }

    void processBlock(const float* input, float* output,
                      std::size_t samples) noexcept {
        if (input == nullptr || output == nullptr) {
            return;
        }
        for (std::size_t i = 0; i < samples; ++i) {
            output[i] = process(input[i]);
        }
    }

    void reset() noexcept { implementation_.reset(); }
    bool isStable() const noexcept { return implementation_.isStable(); }
    double b0() const noexcept { return implementation_.b0(); }
    double b1() const noexcept { return implementation_.b1(); }
    double b2() const noexcept { return implementation_.b2(); }
    double a1() const noexcept { return implementation_.a1(); }
    double a2() const noexcept { return implementation_.a2(); }

private:
    dsp_motor::biquad::Biquad<double> implementation_{};
};
}
