#pragma once
#include <cstddef>
#include <cstdint>
#include <string>
#include <vector>

namespace DspMotor::Spatial {
struct HrirFilter { std::vector<float> left; std::vector<float> right; };
class HrtfEngine final {
public:
    static constexpr std::uint32_t kMaxMeasurements = 4096;
    static constexpr std::uint32_t kMaxTaps = 512;
    bool init(const std::string& assetPath);
    void process(const float* inStereo, float* outStereo, std::size_t frames,
                 float azimuthDeg, float elevationDeg) noexcept;
    void setDirection(float azimuthDeg, float elevationDeg);
    void setCrossfade(bool enable) noexcept { crossfade_ = enable; }
    bool ready() const noexcept { return ready_; }
    std::uint32_t sampleRate() const noexcept { return sampleRate_; }
    std::size_t tapCount() const noexcept { return tapCount_; }
    void reset() noexcept;
private:
    struct Measurement { float azimuth=0, elevation=0; HrirFilter filter; };
    bool selectFilter(float az, float el);
    static float wrapAzimuth(float az) noexcept;
    static float angularDistance(float a, float b) noexcept;
    void convolve(float input, float& left, float& right) noexcept;
    std::vector<Measurement> hrirMap_;
    std::vector<float> history_;
    HrirFilter active_, previous_;
    std::uint32_t sampleRate_=0;
    std::size_t tapCount_=0, writePosition_=0, crossfadePosition_=0;
    std::size_t crossfadeLength_=256;
    bool crossfade_=true, ready_=false, filterSelected_=false;
    float prevAzimuth_=0, prevElevation_=0;
};
} // namespace DspMotor::Spatial
