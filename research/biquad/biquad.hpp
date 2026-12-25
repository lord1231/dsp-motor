#pragma once

#include <cmath>
#include <cstddef>

namespace dsp {

// Second-order IIR section in normalized form:
// H(z) = (b0 + b1*z^-1 + b2*z^-2) / (1 + a1*z^-1 + a2*z^-2)
//
// Processing uses Direct Form II Transposed (DF2T).
// One instance must be owned by one audio-processing thread/channel.
class Biquad final {
public:
    Biquad() noexcept = default;

    // Coefficients must already be normalized so a0 == 1.
    // On failure, the current coefficients and filter state are unchanged.
    bool setCoefficients(double b0, double b1, double b2,
                         double a1, double a2) noexcept {
        if (!std::isfinite(b0) || !std::isfinite(b1) ||
            !std::isfinite(b2) || !std::isfinite(a1) ||
            !std::isfinite(a2) || !stable(a1, a2)) {
            return false;
        }

        b0_ = b0;
        b1_ = b1;
        b2_ = b2;
        a1_ = a1;
        a2_ = a2;
        return true;
    }

    // Non-finite input or internal state is treated as a stream fault:
    // reset the section and return silence for that sample.
    float process(float input) noexcept {
        if (!std::isfinite(input)) {
            reset();
            return 0.0f;
        }

        const double x = static_cast<double>(input);
        const double y = b0_ * x + s1_;
        const double nextS1 = b1_ * x - a1_ * y + s2_;
        const double nextS2 = b2_ * x - a2_ * y;

        if (!std::isfinite(y) || !std::isfinite(nextS1) ||
            !std::isfinite(nextS2)) {
            reset();
            return 0.0f;
        }

        const float output = static_cast<float>(y);
        if (!std::isfinite(output)) {
            reset();
            return 0.0f;
        }

        s1_ = nextS1;
        s2_ = nextS2;
        return output;
    }

    // Exact in-place processing (input == output) is supported.
    // Partially overlapping input/output ranges are not supported.
    void processBlock(const float* input, float* output,
                      std::size_t numSamples) noexcept {
        if (input == nullptr || output == nullptr || numSamples == 0) {
            return;
        }

        for (std::size_t i = 0; i < numSamples; ++i) {
            output[i] = process(input[i]);
        }
    }

    void reset() noexcept {
        s1_ = 0.0;
        s2_ = 0.0;
    }

    bool isStable() const noexcept {
        return stable(a1_, a2_);
    }

    double b0() const noexcept { return b0_; }
    double b1() const noexcept { return b1_; }
    double b2() const noexcept { return b2_; }
    double a1() const noexcept { return a1_; }
    double a2() const noexcept { return a2_; }

private:
    // Strict second-order Jury conditions for z^2 + a1*z + a2:
    // |a2| < 1, 1 + a1 + a2 > 0, 1 - a1 + a2 > 0.
    static bool stable(double a1, double a2) noexcept {
        return std::isfinite(a1) && std::isfinite(a2) &&
               std::fabs(a2) < 1.0 &&
               (1.0 + a1 + a2) > 0.0 &&
               (1.0 - a1 + a2) > 0.0;
    }

    double b0_ = 1.0;
    double b1_ = 0.0;
    double b2_ = 0.0;
    double a1_ = 0.0;
    double a2_ = 0.0;

    // DF2T delay states.
    double s1_ = 0.0;
    double s2_ = 0.0;
};

} // namespace dsp
