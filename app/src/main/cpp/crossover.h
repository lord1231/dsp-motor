#pragma once

// Stereo-independent crossover primitives. Construct/configure off the audio thread;
// process() performs no allocation.
#include <array>
#include <cmath>
#include <cstddef>

namespace sonic::crossover {

enum class Shape { Butterworth, LinkwitzRiley };
enum class Slope { Db12 = 12, Db24 = 24, Db36 = 36, Db48 = 48 };

struct Config {
    double sampleRate = 48000.0;
    double cutoffHz = 100.0;
    Slope slope = Slope::Db24;
    Shape shape = Shape::LinkwitzRiley;
};

class Biquad {
public:
    bool configure(bool lowPass, double sampleRate, double cutoffHz, double q) noexcept {
        if (!std::isfinite(sampleRate) || !std::isfinite(cutoffHz) ||
            !std::isfinite(q) || sampleRate <= 0.0 || cutoffHz <= 0.0 ||
            cutoffHz >= sampleRate * 0.5 || q <= 0.0) return false;

        const double w = 2.0 * 3.14159265358979323846 * cutoffHz / sampleRate;
        const double c = std::cos(w);
        const double alpha = std::sin(w) / (2.0 * q);
        const double a0 = 1.0 + alpha;
        const double b0 = lowPass ? (1.0 - c) * 0.5 : (1.0 + c) * 0.5;
        const double b1 = lowPass ? 1.0 - c : -(1.0 + c);
        const double b2 = b0;
        const double a1 = -2.0 * c;
        const double a2 = 1.0 - alpha;
        b0_ = b0 / a0;
        b1_ = b1 / a0;
        b2_ = b2 / a0;
        a1_ = a1 / a0;
        a2_ = a2 / a0;
        return true;
    }

    double process(double x) noexcept {
        const double y = b0_ * x + z1_;
        z1_ = b1_ * x - a1_ * y + z2_;
        z2_ = b2_ * x - a2_ * y;
        return y;
    }
    void reset() noexcept { z1_ = z2_ = 0.0; }

private:
    double b0_ = 1.0, b1_ = 0.0, b2_ = 0.0, a1_ = 0.0, a2_ = 0.0;
    double z1_ = 0.0, z2_ = 0.0;
};

class Branch {
public:
    static constexpr std::size_t kMaxSections = 4;

    bool configure(bool lowPass, const Config& config) noexcept {
        const int slope = static_cast<int>(config.slope);
        if (slope != 12 && slope != 24 && slope != 36 && slope != 48) return false;
        if (config.shape == Shape::LinkwitzRiley && slope != 24) return false;

        const std::size_t count = static_cast<std::size_t>(slope / 12);
        for (std::size_t i = 0; i < count; ++i) {
            // LR4 uses two Q=0.7071 sections. An order-2N Butterworth
            // uses one Q per pole pair: 1 / (2 cos((2i + 1) pi / 4N)).
            double q = 0.7071067811865476;
            if (config.shape == Shape::Butterworth) {
                q = 0.5 / std::cos((2.0 * i + 1.0) * 3.14159265358979323846 / (4.0 * count));
            }
            if (!sections_[i].configure(lowPass, config.sampleRate,
                                        config.cutoffHz, q)) return false;
        }
        count_ = count;
        return true;
    }

    double process(double x) noexcept {
        for (std::size_t i = 0; i < count_; ++i) x = sections_[i].process(x);
        return x;
    }
    void reset() noexcept {
        for (auto& section : sections_) section.reset();
    }
    std::size_t sectionCount() const noexcept { return count_; }

private:
    std::array<Biquad, kMaxSections> sections_{};
    std::size_t count_ = 0;
};

class TwoWay {
public:
    // Configure both branches before publishing the instance to an audio thread.
    bool configure(const Config& config) noexcept {
        Branch nextLow, nextHigh;
        if (!nextLow.configure(true, config) || !nextHigh.configure(false, config)) return false;
        low_ = nextLow;
        high_ = nextHigh;
        config_ = config;
        configured_ = true;
        return true;
    }

    struct Output { double low = 0.0; double high = 0.0; };

    Output process(double input) noexcept {
        if (!configured_) return {input, 0.0};
        return {low_.process(input), high_.process(input)};
    }
    void reset() noexcept { low_.reset(); high_.reset(); }
    bool configured() const noexcept { return configured_; }
    const Config& config() const noexcept { return config_; }

private:
    Branch low_, high_;
    Config config_{};
    bool configured_ = false;
};

} // namespace sonic::crossover
