#pragma once

#include <algorithm>
#include <cmath>

namespace sonic::premium_audio {

struct VirtualSurroundFrame {
    float left = 0.0f;
    float right = 0.0f;
};

// Lightweight stereo decorrelation effect. This is a psychoacoustic
// widening effect, not HRTF-based binaural rendering or discrete 5.1/7.1
// decoding. Processing is allocation-free after construction/configuration.
class VirtualSurround {
public:
    bool configure(float amount, float outputGain = 1.0f) noexcept {
        if (!std::isfinite(amount) || !std::isfinite(outputGain) ||
            amount < 0.0f || amount > 0.35f ||
            outputGain < 0.0f || outputGain > 1.0f) {
            return false;
        }
        amount_ = amount;
        outputGain_ = outputGain;
        return true;
    }

    VirtualSurroundFrame process(VirtualSurroundFrame input) noexcept {
        if (!std::isfinite(input.left) || !std::isfinite(input.right)) {
            return input;
        }

        const float mid = 0.5f * (input.left + input.right);
        const float decorrelatedLeft = allPassLeft_.process(mid);
        const float decorrelatedRight = allPassRight_.process(mid);

        return {
            (input.left + amount_ * (decorrelatedLeft - mid)) * outputGain_,
            (input.right + amount_ * (decorrelatedRight - mid)) * outputGain_
        };
    }

    void reset() noexcept {
        allPassLeft_.reset();
        allPassRight_.reset();
    }

    float amount() const noexcept { return amount_; }
    float outputGain() const noexcept { return outputGain_; }

private:
    class AllPassCascade {
    public:
        AllPassCascade(float first, float second) noexcept
            : first_(first), second_(second) {}

        float process(float input) noexcept {
            return second_.process(first_.process(input));
        }

        void reset() noexcept {
            first_.reset();
            second_.reset();
        }

    private:
        class FirstOrderAllPass {
        public:
            explicit FirstOrderAllPass(float coefficient) noexcept
                : coefficient_(coefficient) {}

            float process(float input) noexcept {
                const float output = coefficient_ * input + previousInput_ -
                                     coefficient_ * previousOutput_;
                previousInput_ = input;
                previousOutput_ = output;
                return output;
            }

            void reset() noexcept {
                previousInput_ = 0.0f;
                previousOutput_ = 0.0f;
            }

        private:
            float coefficient_;
            float previousInput_ = 0.0f;
            float previousOutput_ = 0.0f;
        };

        FirstOrderAllPass first_;
        FirstOrderAllPass second_;
    };

    float amount_ = 0.0f;
    float outputGain_ = 1.0f;
    AllPassCascade allPassLeft_{0.62f, -0.31f};
    AllPassCascade allPassRight_{-0.62f, 0.31f};
};

}  // namespace sonic::premium_audio
