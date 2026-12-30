#pragma once

#include <algorithm>
#include <cmath>
#include <cstddef>
#include <vector>

namespace sonic::premium_audio {

struct PhaseFrame {
    float left = 0.0f;
    float right = 0.0f;
};

// Applies user/calibration-derived per-channel delay and polarity correction.
// It does not estimate acoustic phase automatically. Buffer allocation occurs
// in the constructor; process() is allocation-free.
class StereoPhaseAligner {
public:
    explicit StereoPhaseAligner(std::size_t maxDelaySamples = 4096)
        : leftBuffer_(std::max<std::size_t>(1, maxDelaySamples) + 2, 0.0f),
          rightBuffer_(std::max<std::size_t>(1, maxDelaySamples) + 2, 0.0f),
          maxDelaySamples_(static_cast<double>(std::max<std::size_t>(1, maxDelaySamples))) {}

    bool configure(double leftDelaySamples,
                   double rightDelaySamples,
                   bool invertLeft = false,
                   bool invertRight = false) noexcept {
        if (!std::isfinite(leftDelaySamples) || !std::isfinite(rightDelaySamples) ||
            leftDelaySamples < 0.0 || rightDelaySamples < 0.0 ||
            leftDelaySamples > maxDelaySamples_ || rightDelaySamples > maxDelaySamples_) {
            return false;
        }
        leftDelay_ = leftDelaySamples;
        rightDelay_ = rightDelaySamples;
        invertLeft_ = invertLeft;
        invertRight_ = invertRight;
        return true;
    }

    PhaseFrame process(PhaseFrame input) noexcept {
        const float left = readDelayed(leftBuffer_, leftPosition_, input.left, leftDelay_);
        const float right = readDelayed(rightBuffer_, rightPosition_, input.right, rightDelay_);
        return {invertLeft_ ? -left : left, invertRight_ ? -right : right};
    }

    void reset() noexcept {
        for (float& sample : leftBuffer_) sample = 0.0f;
        for (float& sample : rightBuffer_) sample = 0.0f;
        leftPosition_ = 0;
        rightPosition_ = 0;
    }

    double leftDelaySamples() const noexcept { return leftDelay_; }
    double rightDelaySamples() const noexcept { return rightDelay_; }
    bool leftInverted() const noexcept { return invertLeft_; }
    bool rightInverted() const noexcept { return invertRight_; }

private:
    static float readDelayed(std::vector<float>& buffer,
                             std::size_t& position,
                             float input,
                             double delay) noexcept {
        const std::size_t size = buffer.size();
        const std::size_t whole = static_cast<std::size_t>(delay);
        const double fraction = delay - static_cast<double>(whole);
        buffer[position] = input;
        const float current = buffer[(position + size - whole) % size];
        const float previous = buffer[(position + size - whole - 1) % size];
        const float output = static_cast<float>((1.0 - fraction) * current + fraction * previous);
        position = (position + 1) % size;
        return output;
    }

    std::vector<float> leftBuffer_;
    std::vector<float> rightBuffer_;
    std::size_t leftPosition_ = 0;
    std::size_t rightPosition_ = 0;
    double maxDelaySamples_ = 4096.0;
    double leftDelay_ = 0.0;
    double rightDelay_ = 0.0;
    bool invertLeft_ = false;
    bool invertRight_ = false;
};

}  // namespace sonic::premium_audio
