#pragma once

#include <array>
#include <cstddef>
#include <cstdint>
#include <memory>
#include <string>

namespace DspMotor::Spatial {

constexpr std::size_t kMaxHrirTaps = 768;

// One direction's two ear responses. Coefficients are stored in the order
// expected by the mirrored FIR history buffer.
struct HrirFilter {
    std::array<float, kMaxHrirTaps> left{};
    std::array<float, kMaxHrirTaps> right{};
    std::size_t taps = 0;
};

// Stereo input is rendered as two virtual loudspeakers at +/-30 degrees
// around the requested azimuth. Each speaker is convolved to both ears.
// The audio-thread process method uses fixed storage and performs no allocation.
class HrtfEngine {
public:
    static constexpr std::uint32_t kSampleRate = 48000;
    static constexpr float kMinAzimuthDegrees = -180.0f;
    static constexpr float kMaxAzimuthDegrees = 180.0f;
    static constexpr float kMinElevationDegrees = -45.0f;
    static constexpr float kMaxElevationDegrees = 45.0f;

    HrtfEngine();
    ~HrtfEngine();

    HrtfEngine(const HrtfEngine&) = delete;
    HrtfEngine& operator=(const HrtfEngine&) = delete;

    bool init(const std::string& sofaPath);
    bool setPosition(float azimuthDeg, float elevationDeg) noexcept;
    void process(const float* inStereo, float* outStereo,
                 std::size_t frames) noexcept;
    void setCrossfade(bool enable) noexcept;
    void reset() noexcept;

    bool ready() const noexcept;
    std::size_t filterLength() const noexcept;

private:
    struct Impl;
    std::unique_ptr<Impl> impl_;
};

}  // namespace DspMotor::Spatial
