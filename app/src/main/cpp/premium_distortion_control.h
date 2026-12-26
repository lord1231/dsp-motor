#pragma once

#include <cmath>
#include <cstdint>

namespace sonic::premium_audio {

// Bounded soft-knee saturation for controlling sample peaks without the
// abrupt waveform discontinuity of hard clipping. This is intentional
// nonlinear peak shaping, not restoration of an already distorted recording
// and not a true-peak limiter.
class DistortionController {
public:
    static constexpr std::uint32_t kMinSampleRate = 8000;
    static constexpr std::uint32_t kMaxSampleRate = 192000;
    static constexpr float kMinThreshold = 0.1f;
    static constexpr float kMaxThreshold = 1.0f;
    static constexpr float kMaxDrive = 8.0f;

    explicit DistortionController(std::uint32_t sampleRate = 48000) noexcept {
        if (sampleRate >= kMinSampleRate && sampleRate <= kMaxSampleRate) {
            sampleRate_ = sampleRate;
        }
        updateNormalization();
    }

    bool configure(float threshold, float drive,
                   float outputGain = 1.0f) noexcept {
        if (!std::isfinite(threshold) || !std::isfinite(drive) ||
            !std::isfinite(outputGain) || threshold < kMinThreshold ||
            threshold > kMaxThreshold || drive < 0.0f ||
            drive > kMaxDrive || outputGain < 0.0f || outputGain > 2.0f) {
            return false;
        }

        threshold_ = threshold;
        drive_ = drive;
        outputGain_ = outputGain;
        updateNormalization();
        return true;
    }

    bool setSampleRate(std::uint32_t sampleRate) noexcept {
        if (sampleRate < kMinSampleRate || sampleRate > kMaxSampleRate) {
            return false;
        }
        sampleRate_ = sampleRate;
        return true;
    }

    float process(float input) const noexcept {
        if (!std::isfinite(input)) return 0.0f;
        if (drive_ == 0.0f || std::abs(input) <= threshold_) {
            return input * outputGain_;
        }

        const float normalized = input / threshold_;
        const float shaped = threshold_ *
            (std::tanh(drive_ * normalized) / normalization_);
        const float output = shaped * outputGain_;
        return std::isfinite(output) ? output : 0.0f;
    }

    void reset() noexcept {}

    float threshold() const noexcept { return threshold_; }
    float drive() const noexcept { return drive_; }
    float outputGain() const noexcept { return outputGain_; }
    std::uint32_t sampleRate() const noexcept { return sampleRate_; }

private:
    void updateNormalization() noexcept {
        normalization_ = drive_ > 0.0f ? std::tanh(drive_) : 1.0f;
    }

    std::uint32_t sampleRate_ = 48000;
    float threshold_ = 0.95f;
    float drive_ = 0.0f;
    float outputGain_ = 1.0f;
    float normalization_ = 1.0f;
};

}  // namespace sonic::premium_audio
