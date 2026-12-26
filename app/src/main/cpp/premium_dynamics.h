#pragma once

#include <algorithm>
#include <cmath>

namespace sonic::premium_audio {

// Block-independent adaptive loudness compensation.
// Feed normalized audio samples; gain moves smoothly toward the requested
// target level and is bounded to avoid excessive bass/treble compensation.
// This is a dynamics primitive, not a broadcast loudness standard.
class DynamicLoudness {
public:
    bool configure(double sampleRate,
                   double targetRms,
                   double maxBoostDb = 6.0,
                   double maxCutDb = 6.0,
                   double attackMs = 80.0,
                   double releaseMs = 450.0) noexcept {
        if (!std::isfinite(sampleRate) || !std::isfinite(targetRms) ||
            !std::isfinite(maxBoostDb) || !std::isfinite(maxCutDb) ||
            !std::isfinite(attackMs) || !std::isfinite(releaseMs) ||
            sampleRate < 8000.0 || sampleRate > 192000.0 ||
            targetRms <= 0.0001 || targetRms > 1.0 ||
            maxBoostDb < 0.0 || maxBoostDb > 12.0 ||
            maxCutDb < 0.0 || maxCutDb > 18.0 ||
            attackMs < 1.0 || attackMs > 2000.0 ||
            releaseMs < 1.0 || releaseMs > 5000.0) {
            return false;
        }

        sampleRate_ = sampleRate;
        targetRms_ = targetRms;
        minGain_ = std::pow(10.0, -maxCutDb / 20.0);
        maxGain_ = std::pow(10.0, maxBoostDb / 20.0);
        attackCoeff_ = std::exp(-1.0 / (sampleRate * attackMs * 0.001));
        releaseCoeff_ = std::exp(-1.0 / (sampleRate * releaseMs * 0.001));
        configured_ = true;
        reset();
        return true;
    }

    double process(double input) noexcept {
        if (!configured_ || !std::isfinite(input)) return 0.0;

        const double square = input * input;
        const double coeff = square > envelope_ ? attackCoeff_ : releaseCoeff_;
        envelope_ = coeff * envelope_ + (1.0 - coeff) * square;

        const double measured = std::sqrt(std::max(envelope_, 1.0e-12));
        const double desired = std::clamp(targetRms_ / measured, minGain_, maxGain_);
        const double gainCoeff = desired < gain_ ? attackCoeff_ : releaseCoeff_;
        gain_ = gainCoeff * gain_ + (1.0 - gainCoeff) * desired;
        return input * gain_;
    }

    void reset() noexcept {
        envelope_ = 0.0;
        gain_ = 1.0;
    }

    double currentGain() const noexcept { return gain_; }
    double measuredRms() const noexcept { return std::sqrt(std::max(envelope_, 0.0)); }
    bool configured() const noexcept { return configured_; }

private:
    double sampleRate_ = 48000.0;
    double targetRms_ = 0.2;
    double minGain_ = 0.501187;
    double maxGain_ = 1.995262;
    double attackCoeff_ = 0.0;
    double releaseCoeff_ = 0.0;
    double envelope_ = 0.0;
    double gain_ = 1.0;
    bool configured_ = false;
};

// Peak guard for a single sample. A production true-peak limiter would also
// require oversampling and look-ahead; this class intentionally makes no such claim.
class PeakGuard {
public:
    bool configure(double ceiling = 0.95) noexcept {
        if (!std::isfinite(ceiling) || ceiling <= 0.0 || ceiling > 1.0) return false;
        ceiling_ = ceiling;
        return true;
    }

    double process(double input) const noexcept {
        if (!std::isfinite(input)) return 0.0;
        return std::clamp(input, -ceiling_, ceiling_);
    }

    double ceiling() const noexcept { return ceiling_; }

private:
    double ceiling_ = 0.95;
};

}  // namespace sonic::premium_audio
