#pragma once

#include <array>
#include <cmath>
#include <cstddef>
#include <cstdint>

namespace sonic::premium_audio {

struct SpatialAudioFrame {
    float left = 0.0f;
    float right = 0.0f;
};

// Mono-to-stereo spatial positioning using constant-power panning and a
// bounded interaural time difference (ITD). This is a lightweight stereo
// spatializer, not HRTF/binaural headphone rendering or multichannel decoding.
// Processing uses fixed storage and performs no allocation.
class StereoSpatializer {
public:
    static constexpr std::uint32_t kMinSampleRate = 8000;
    static constexpr std::uint32_t kMaxSampleRate = 192000;
    static constexpr float kMaxAzimuthDegrees = 90.0f;
    static constexpr float kMaxItdSeconds = 0.00065f;

    explicit StereoSpatializer(std::uint32_t sampleRate = 48000) noexcept {
        if (sampleRate >= kMinSampleRate && sampleRate <= kMaxSampleRate) {
            sampleRate_ = sampleRate;
        }
        updateGains();
    }

    bool configure(float azimuthDegrees, std::uint32_t sampleRate) noexcept {
        if (!std::isfinite(azimuthDegrees) ||
            azimuthDegrees < -kMaxAzimuthDegrees ||
            azimuthDegrees > kMaxAzimuthDegrees ||
            sampleRate < kMinSampleRate || sampleRate > kMaxSampleRate) {
            return false;
        }

        azimuthDegrees_ = azimuthDegrees;
        sampleRate_ = sampleRate;
        updateGains();
        reset();
        return true;
    }

    SpatialAudioFrame process(float monoInput) noexcept {
        if (!std::isfinite(monoInput)) {
            return {};
        }

        const float leftDelayed = readDelayed(leftDelayLine_, leftPosition_,
                                               monoInput, leftDelaySamples_);
        const float rightDelayed = readDelayed(rightDelayLine_, rightPosition_,
                                                monoInput, rightDelaySamples_);
        return {leftDelayed * leftGain_, rightDelayed * rightGain_};
    }

    void reset() noexcept {
        leftDelayLine_.fill(0.0f);
        rightDelayLine_.fill(0.0f);
        leftPosition_ = 0;
        rightPosition_ = 0;
    }

    float azimuthDegrees() const noexcept { return azimuthDegrees_; }
    std::uint32_t sampleRate() const noexcept { return sampleRate_; }
    float leftDelaySamples() const noexcept { return leftDelaySamples_; }
    float rightDelaySamples() const noexcept { return rightDelaySamples_; }

private:
    static constexpr std::size_t kDelayLineSize = 128;

    static float readDelayed(std::array<float, kDelayLineSize>& buffer,
                             std::size_t& position,
                             float input,
                             float delaySamples) noexcept {
        buffer[position] = input;
        const auto whole = static_cast<std::size_t>(delaySamples);
        const float fraction = delaySamples - static_cast<float>(whole);
        const std::size_t currentIndex =
            (position + kDelayLineSize - whole) % kDelayLineSize;
        const std::size_t previousIndex =
            (currentIndex + kDelayLineSize - 1) % kDelayLineSize;
        const float current = buffer[currentIndex];
        const float previous = buffer[previousIndex];
        const float output = current + fraction * (previous - current);
        position = (position + 1) % kDelayLineSize;
        return output;
    }

    void updateGains() noexcept {
        constexpr float kPi = 3.14159265358979323846f;
        const float radians = azimuthDegrees_ * (kPi / 180.0f);
        const float pan = std::sin(radians);
        leftGain_ = std::sqrt(0.5f * (1.0f - pan));
        rightGain_ = std::sqrt(0.5f * (1.0f + pan));

        const float itd = kMaxItdSeconds * std::abs(pan) *
                          static_cast<float>(sampleRate_);
        leftDelaySamples_ = azimuthDegrees_ > 0.0f ? itd : 0.0f;
        rightDelaySamples_ = azimuthDegrees_ < 0.0f ? itd : 0.0f;
    }

    std::array<float, kDelayLineSize> leftDelayLine_{};
    std::array<float, kDelayLineSize> rightDelayLine_{};
    std::size_t leftPosition_ = 0;
    std::size_t rightPosition_ = 0;
    std::uint32_t sampleRate_ = 48000;
    float azimuthDegrees_ = 0.0f;
    float leftGain_ = 0.70710678f;
    float rightGain_ = 0.70710678f;
    float leftDelaySamples_ = 0.0f;
    float rightDelaySamples_ = 0.0f;
};

}  // namespace sonic::premium_audio
