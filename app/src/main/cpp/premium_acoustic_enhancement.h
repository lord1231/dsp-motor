#pragma once
#include <cmath>
#include <cstdint>
namespace sonic::premium_audio {
// High-band harmonic exciter. A one-pole low-pass split isolates the upper
// band; normalized soft saturation adds harmonics to that band only.
// Not room correction, equalization, or loudspeaker calibration.
class AcousticEnhancer {
public:
 static constexpr std::uint32_t kMinSampleRate=8000, kMaxSampleRate=192000;
 static constexpr float kMinCutoffHz=1500.0f, kMaxCutoffHz=12000.0f;
 static constexpr float kMaxDrive=4.0f, kMaxMix=0.5f;
 explicit AcousticEnhancer(std::uint32_t sampleRate=48000) noexcept {
  if(sampleRate>=kMinSampleRate && sampleRate<=kMaxSampleRate) sampleRate_=sampleRate;
  updateCoefficient();
 }
 bool configure(float cutoffHz,float drive,float mix,float outputGain=1.0f) noexcept {
  if(!std::isfinite(cutoffHz)||!std::isfinite(drive)||!std::isfinite(mix)||!std::isfinite(outputGain)||
     cutoffHz<kMinCutoffHz||cutoffHz>kMaxCutoffHz||drive<0.0f||drive>kMaxDrive||
     mix<0.0f||mix>kMaxMix||outputGain<0.0f||outputGain>2.0f) return false;
  cutoffHz_=cutoffHz; drive_=drive; mix_=mix; outputGain_=outputGain;
  updateCoefficient(); reset(); return true;
 }
 bool setSampleRate(std::uint32_t sampleRate) noexcept {
  if(sampleRate<kMinSampleRate||sampleRate>kMaxSampleRate||
     cutoffHz_>=0.5f*static_cast<float>(sampleRate)) return false;
  sampleRate_=sampleRate; updateCoefficient(); reset(); return true;
 }
 float process(float input) noexcept {
  if(!std::isfinite(input)){reset();return 0.0f;}
  lowState_+=coefficient_*(input-lowState_);
  const float highBand=input-lowState_;
  if(drive_==0.0f||mix_==0.0f) return input*outputGain_;
  const float normalization=std::tanh(drive_);
  const float excited=std::tanh(drive_*highBand)/normalization;
  const float output=(lowState_+highBand+mix_*(excited-highBand))*outputGain_;
  return std::isfinite(output)?output:0.0f;
 }
 void reset() noexcept {lowState_=0.0f;}
 float cutoffHz()const noexcept{return cutoffHz_;}
 float drive()const noexcept{return drive_;}
 float mix()const noexcept{return mix_;}
 float outputGain()const noexcept{return outputGain_;}
 std::uint32_t sampleRate()const noexcept{return sampleRate_;}
private:
 void updateCoefficient() noexcept {
  constexpr float kTwoPi=6.28318530717958647692f;
  coefficient_=1.0f-std::exp(-kTwoPi*cutoffHz_/static_cast<float>(sampleRate_));
 }
 std::uint32_t sampleRate_=48000;
 float cutoffHz_=5000.0f,drive_=0.0f,mix_=0.0f,outputGain_=1.0f;
 float coefficient_=0.0f,lowState_=0.0f;
};
} // namespace sonic::premium_audio
