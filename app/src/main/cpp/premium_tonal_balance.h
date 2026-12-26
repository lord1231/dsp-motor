#pragma once

#include <algorithm>
#include <array>
#include <cmath>

namespace sonic::premium_audio {

// Computes bounded per-band gain recommendations from externally measured
// band levels and a caller-supplied target curve. It does not measure audio,
// modify an EQ, or process PCM samples.
class TonalBalanceOptimizer {
public:
    static constexpr std::size_t kBandCount = 10;
    static constexpr float kMinLevelDb = -120.0f;
    static constexpr float kMaxLevelDb = 24.0f;
    static constexpr float kDefaultMaxCorrectionDb = 6.0f;

    bool configure(float maxCorrectionDb = kDefaultMaxCorrectionDb,
                   float strength = 1.0f,
                   float smoothing = 0.25f) noexcept {
        if (!std::isfinite(maxCorrectionDb) || !std::isfinite(strength) ||
            !std::isfinite(smoothing) || maxCorrectionDb < 0.0f ||
            maxCorrectionDb > 12.0f || strength < 0.0f || strength > 1.0f ||
            smoothing < 0.0f || smoothing > 1.0f) {
            return false;
        }
        maxCorrectionDb_ = maxCorrectionDb;
        strength_ = strength;
        smoothing_ = smoothing;
        return true;
    }

    // Output contains recommended gain in dB for each band. On invalid input,
    // returns false and leaves output unchanged.
    bool calculate(const std::array<float, kBandCount>& measuredDb,
                   const std::array<float, kBandCount>& targetDb,
                   std::array<float, kBandCount>& correctionDb) const noexcept {
        for (std::size_t i = 0; i < kBandCount; ++i) {
            if (!validLevel(measuredDb[i]) || !validLevel(targetDb[i])) {
                return false;
            }
        }

        std::array<float, kBandCount> raw{};
        std::array<float, kBandCount> result{};
        for (std::size_t i = 0; i < kBandCount; ++i) {
            raw[i] = clamp(targetDb[i] - measuredDb[i]);
        }

        for (std::size_t i = 0; i < kBandCount; ++i) {
            const float left = raw[i == 0 ? 0 : i - 1];
            const float right = raw[i + 1 == kBandCount ? i : i + 1];
            const float neighborhood = 0.25f * left + 0.5f * raw[i] +
                                       0.25f * right;
            const float regularized =
                raw[i] + smoothing_ * (neighborhood - raw[i]);
            result[i] = clamp(strength_ * regularized);
        }

        correctionDb = result;
        return true;
    }

    float maxCorrectionDb() const noexcept { return maxCorrectionDb_; }
    float strength() const noexcept { return strength_; }
    float smoothing() const noexcept { return smoothing_; }

private:
    static bool validLevel(float value) noexcept {
        return std::isfinite(value) && value >= kMinLevelDb &&
               value <= kMaxLevelDb;
    }

    float clamp(float value) const noexcept {
        return std::max(-maxCorrectionDb_,
                        std::min(maxCorrectionDb_, value));
    }

    float maxCorrectionDb_ = kDefaultMaxCorrectionDb;
    float strength_ = 1.0f;
    float smoothing_ = 0.25f;
};

}  // namespace sonic::premium_audio
