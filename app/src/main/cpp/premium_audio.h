#pragma once

#include <algorithm>
#include <cmath>

namespace sonic::premium_audio {

struct StereoFrame {
    float left = 0.0f;
    float right = 0.0f;
};

// Mid/side stereo-width processor.
// width=0 collapses to mono, width=1 preserves the input, width>1 widens.
// Processing is allocation-free and does not introduce delay.
class StereoWidener {
public:
    bool configure(float width, float outputGain = 1.0f) noexcept {
        if (!std::isfinite(width) || !std::isfinite(outputGain) ||
            width < 0.0f || width > 2.0f ||
            outputGain < 0.0f || outputGain > 2.0f) {
            return false;
        }
        width_ = width;
        outputGain_ = outputGain;
        return true;
    }

    StereoFrame process(StereoFrame input) const noexcept {
        const float mid = 0.5f * (input.left + input.right);
        const float side = 0.5f * (input.left - input.right) * width_;
        return {(mid + side) * outputGain_, (mid - side) * outputGain_};
    }

    float width() const noexcept { return width_; }
    float outputGain() const noexcept { return outputGain_; }

private:
    float width_ = 1.0f;
    float outputGain_ = 1.0f;
};

// Lightweight signal measurements for validation and UI metering.
// Correlation is undefined until at least one non-silent frame is observed.
class StereoMetrics {
public:
    void reset() noexcept {
        leftEnergy_ = rightEnergy_ = crossEnergy_ = 0.0;
        peak_ = 0.0f;
        frames_ = 0;
    }

    void process(StereoFrame frame) noexcept {
        if (!std::isfinite(frame.left) || !std::isfinite(frame.right)) return;
        leftEnergy_ += static_cast<double>(frame.left) * frame.left;
        rightEnergy_ += static_cast<double>(frame.right) * frame.right;
        crossEnergy_ += static_cast<double>(frame.left) * frame.right;
        peak_ = std::max(peak_, std::max(std::abs(frame.left), std::abs(frame.right)));
        ++frames_;
    }

    bool correlation(float& result) const noexcept {
        if (frames_ == 0 || leftEnergy_ <= 0.0 || rightEnergy_ <= 0.0) return false;
        const double value = crossEnergy_ / std::sqrt(leftEnergy_ * rightEnergy_);
        result = static_cast<float>(std::max(-1.0, std::min(1.0, value)));
        return true;
    }

    float peak() const noexcept { return peak_; }
    unsigned long long frames() const noexcept { return frames_; }

private:
    double leftEnergy_ = 0.0;
    double rightEnergy_ = 0.0;
    double crossEnergy_ = 0.0;
    float peak_ = 0.0f;
    unsigned long long frames_ = 0;
};

}  // namespace sonic::premium_audio
