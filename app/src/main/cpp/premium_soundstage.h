#pragma once

#include <cmath>

namespace sonic::premium_audio {

struct SoundstageFrame {
    float left = 0.0f;
    float right = 0.0f;
};

// Controls the center image, lateral (side) image, and left/right balance.
// Coefficients are smoothed per sample to reduce zipper noise. This is a
// stereo-bus processor; it does not perform room modeling or speaker routing.
class SoundstageController {
public:
    bool configure(float centerGainDb,
                   float sideGainDb,
                   float balance,
                   float sampleRateHz = 48000.0f) noexcept {
        if (!std::isfinite(centerGainDb) || !std::isfinite(sideGainDb) ||
            !std::isfinite(balance) || !std::isfinite(sampleRateHz) ||
            centerGainDb < -12.0f || centerGainDb > 6.0f ||
            sideGainDb < -12.0f || sideGainDb > 6.0f ||
            balance < -1.0f || balance > 1.0f ||
            sampleRateHz < 8000.0f || sampleRateHz > 192000.0f) {
            return false;
        }

        const float center = dbToGain(centerGainDb);
        const float side = dbToGain(sideGainDb);
        const float leftBalance = balance > 0.0f
            ? std::cos(balance * kHalfPi) : 1.0f;
        const float rightBalance = balance < 0.0f
            ? std::cos(-balance * kHalfPi) : 1.0f;

        targetCenterGain_ = center;
        targetSideGain_ = side;
        targetLeftBalance_ = leftBalance;
        targetRightBalance_ = rightBalance;
        smoothingCoefficient_ = std::exp(-1.0f / (kSmoothingSeconds * sampleRateHz));
        configured_ = true;
        return true;
    }

    SoundstageFrame process(SoundstageFrame input) noexcept {
        if (!configured_) return input;

        centerGain_ = smooth(centerGain_, targetCenterGain_);
        sideGain_ = smooth(sideGain_, targetSideGain_);
        leftBalance_ = smooth(leftBalance_, targetLeftBalance_);
        rightBalance_ = smooth(rightBalance_, targetRightBalance_);

        const float mid = 0.5f * (input.left + input.right);
        const float side = 0.5f * (input.left - input.right);
        const float centerComponent = mid * centerGain_;
        const float sideComponent = side * sideGain_;

        return {
            (centerComponent + sideComponent) * leftBalance_,
            (centerComponent - sideComponent) * rightBalance_
        };
    }

    void reset() noexcept {
        centerGain_ = targetCenterGain_;
        sideGain_ = targetSideGain_;
        leftBalance_ = targetLeftBalance_;
        rightBalance_ = targetRightBalance_;
    }

    float centerGain() const noexcept { return targetCenterGain_; }
    float sideGain() const noexcept { return targetSideGain_; }
    float leftBalanceGain() const noexcept { return targetLeftBalance_; }
    float rightBalanceGain() const noexcept { return targetRightBalance_; }

private:
    static constexpr float kHalfPi = 1.57079632679489661923f;
    static constexpr float kSmoothingSeconds = 0.020f;

    static float dbToGain(float db) noexcept {
        return std::pow(10.0f, db / 20.0f);
    }

    float smooth(float current, float target) const noexcept {
        return target + smoothingCoefficient_ * (current - target);
    }

    float targetCenterGain_ = 1.0f;
    float targetSideGain_ = 1.0f;
    float targetLeftBalance_ = 1.0f;
    float targetRightBalance_ = 1.0f;

    float centerGain_ = 1.0f;
    float sideGain_ = 1.0f;
    float leftBalance_ = 1.0f;
    float rightBalance_ = 1.0f;
    float smoothingCoefficient_ = 0.0f;
    bool configured_ = false;
};

}  // namespace sonic::premium_audio
