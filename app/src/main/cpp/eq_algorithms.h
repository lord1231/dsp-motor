#pragma once

// Isolated, header-only DSP algorithms. Configuration/allocation belongs off the audio thread.
// No existing Android service or active EQ code is modified by this module.
#include <algorithm>
#include <cmath>
#include <complex>
#include <cstddef>
#include <stdexcept>
#include <utility>
#include <vector>

namespace sonic::eq {

constexpr double kPi = 3.1415926535897932384626433832795;

enum class FilterType { LowPass, HighPass, BandPass, Notch, Peak, LowShelf, HighShelf };

struct Coefficients {
    double b0 = 1.0, b1 = 0.0, b2 = 0.0;
    double a1 = 0.0, a2 = 0.0;
};

// RBJ Audio EQ Cookbook coefficient design.
// Frequencies are Hz, gainDb is used by Peak/Shelf filters, slope is shelf slope S.
inline Coefficients designRbj(FilterType type, double sampleRate, double frequency,
                              double q = 0.7071067811865476, double gainDb = 0.0,
                              double slope = 1.0) {
    if (!std::isfinite(sampleRate) || !std::isfinite(frequency) ||
        !std::isfinite(q) || !std::isfinite(gainDb) || !std::isfinite(slope) ||
        sampleRate <= 0.0 || frequency <= 0.0 || frequency >= sampleRate * 0.5 ||
        q <= 0.0 || slope <= 0.0) {
        throw std::invalid_argument("Invalid RBJ filter parameters");
    }

    const double w0 = 2.0 * kPi * frequency / sampleRate;
    const double c = std::cos(w0);
    const double s = std::sin(w0);
    const double alpha = s / (2.0 * q);
    const double A = std::pow(10.0, gainDb / 40.0);
    double b0, b1, b2, a0, a1, a2;

    switch (type) {
        case FilterType::LowPass:
            b0 = (1.0 - c) * 0.5; b1 = 1.0 - c; b2 = b0;
            a0 = 1.0 + alpha; a1 = -2.0 * c; a2 = 1.0 - alpha;
            break;
        case FilterType::HighPass:
            b0 = (1.0 + c) * 0.5; b1 = -(1.0 + c); b2 = b0;
            a0 = 1.0 + alpha; a1 = -2.0 * c; a2 = 1.0 - alpha;
            break;
        case FilterType::BandPass:
            b0 = alpha; b1 = 0.0; b2 = -alpha;
            a0 = 1.0 + alpha; a1 = -2.0 * c; a2 = 1.0 - alpha;
            break;
        case FilterType::Notch:
            b0 = 1.0; b1 = -2.0 * c; b2 = 1.0;
            a0 = 1.0 + alpha; a1 = -2.0 * c; a2 = 1.0 - alpha;
            break;
        case FilterType::Peak:
            b0 = 1.0 + alpha * A; b1 = -2.0 * c; b2 = 1.0 - alpha * A;
            a0 = 1.0 + alpha / A; a1 = -2.0 * c; a2 = 1.0 - alpha / A;
            break;
        case FilterType::LowShelf:
        case FilterType::HighShelf: {
            const double shelfAlpha = (s * 0.5) *
                std::sqrt((A + 1.0 / A) * (1.0 / slope - 1.0) + 2.0);
            const double beta = 2.0 * std::sqrt(A) * shelfAlpha;
            if (type == FilterType::LowShelf) {
                b0 = A * ((A + 1.0) - (A - 1.0) * c + beta);
                b1 = 2.0 * A * ((A - 1.0) - (A + 1.0) * c);
                b2 = A * ((A + 1.0) - (A - 1.0) * c - beta);
                a0 = (A + 1.0) + (A - 1.0) * c + beta;
                a1 = -2.0 * ((A - 1.0) + (A + 1.0) * c);
                a2 = (A + 1.0) + (A - 1.0) * c - beta;
            } else {
                b0 = A * ((A + 1.0) + (A - 1.0) * c + beta);
                b1 = -2.0 * A * ((A - 1.0) + (A + 1.0) * c);
                b2 = A * ((A + 1.0) + (A - 1.0) * c - beta);
                a0 = (A + 1.0) - (A - 1.0) * c + beta;
                a1 = 2.0 * ((A - 1.0) - (A + 1.0) * c);
                a2 = (A + 1.0) - (A - 1.0) * c - beta;
            }
            break;
        }
        default:
            throw std::invalid_argument("Unsupported filter type");
    }

    return {b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0};
}

// Biquad IIR, transposed direct-form II. set() is intended for control/setup thread.
class Biquad {
public:
    void set(const Coefficients& c) { c_ = c; }
    void configure(FilterType type, double sampleRate, double frequency,
                   double q = 0.7071067811865476, double gainDb = 0.0,
                   double slope = 1.0) {
        set(designRbj(type, sampleRate, frequency, q, gainDb, slope));
    }
    double process(double x) noexcept {
        const double y = c_.b0 * x + z1_;
        z1_ = c_.b1 * x - c_.a1 * y + z2_;
        z2_ = c_.b2 * x - c_.a2 * y;
        return y;
    }
    void reset() noexcept { z1_ = z2_ = 0.0; }
private:
    Coefficients c_{};
    double z1_ = 0.0, z2_ = 0.0;
};

// IIR cascade. Allocate/configure sections before attaching it to an audio callback.
class IirCascade {
public:
    explicit IirCascade(std::size_t sections = 1) : sections_(sections) {
        if (sections == 0) throw std::invalid_argument("IIR needs at least one section");
    }
    std::size_t size() const noexcept { return sections_.size(); }
    Biquad& section(std::size_t index) { return sections_.at(index); }
    double process(double x) noexcept {
        for (auto& section : sections_) x = section.process(x);
        return x;
    }
    void reset() noexcept { for (auto& section : sections_) section.reset(); }
private:
    std::vector<Biquad> sections_;
};

// In-place radix-2 FFT. The caller supplies a pre-sized power-of-two buffer.
class Fft {
public:
    static void transform(std::vector<std::complex<double>>& data, bool inverse = false) {
        const std::size_t n = data.size();
        if (n < 2 || (n & (n - 1)) != 0)
            throw std::invalid_argument("FFT size must be a power of two >= 2");

        for (std::size_t i = 1, j = 0; i < n; ++i) {
            std::size_t bit = n >> 1;
            for (; j & bit; bit >>= 1) j ^= bit;
            j ^= bit;
            if (i < j) std::swap(data[i], data[j]);
        }

        for (std::size_t len = 2; len <= n; len <<= 1) {
            const double angle = (inverse ? 2.0 : -2.0) * kPi / static_cast<double>(len);
            const std::complex<double> step(std::cos(angle), std::sin(angle));
            for (std::size_t base = 0; base < n; base += len) {
                std::complex<double> w(1.0, 0.0);
                for (std::size_t j = 0; j < len / 2; ++j) {
                    const auto u = data[base + j];
                    const auto v = data[base + j + len / 2] * w;
                    data[base + j] = u + v;
                    data[base + j + len / 2] = u - v;
                    w *= step;
                }
            }
            if (len == n) break; // avoid size_t overflow on the final shift
        }
        if (inverse) for (auto& value : data) value /= static_cast<double>(n);
    }
};

// Windowed RMS meter. The ring buffer is allocated in the constructor, not process().
class RmsMeter {
public:
    explicit RmsMeter(std::size_t windowSamples) : ring_(windowSamples, 0.0) {
        if (windowSamples == 0) throw std::invalid_argument("RMS window cannot be empty");
    }
    double process(double sample) noexcept {
        const double square = sample * sample;
        sumSquares_ += square - ring_[position_];
        ring_[position_] = square;
        position_ = (position_ + 1) % ring_.size();
        return std::sqrt(std::max(0.0, sumSquares_ / static_cast<double>(ring_.size())));
    }
    double value() const noexcept {
        return std::sqrt(std::max(0.0, sumSquares_ / static_cast<double>(ring_.size())));
    }
    double dbfs() const noexcept {
        const double rms = value();
        return rms > 0.0 ? 20.0 * std::log10(rms) : -120.0;
    }
    void reset() noexcept {
        std::fill(ring_.begin(), ring_.end(), 0.0);
        sumSquares_ = 0.0;
        position_ = 0;
    }
private:
    std::vector<double> ring_;
    std::size_t position_ = 0;
    double sumSquares_ = 0.0;
};

// Odd-length symmetric FIR. Design and allocation happen off the audio thread.
class LinearPhaseFir {
public:
    explicit LinearPhaseFir(std::vector<double> taps)
        : taps_(std::move(taps)), history_(taps_.size(), 0.0) {
        if (taps_.empty() || (taps_.size() % 2) == 0)
            throw std::invalid_argument("Linear-phase FIR requires an odd, non-empty tap count");
        for (std::size_t i = 0; i < taps_.size(); ++i) {
            if (std::abs(taps_[i] - taps_[taps_.size() - 1 - i]) > 1e-10)
                throw std::invalid_argument("Linear-phase FIR taps must be symmetric");
        }
    }
    static LinearPhaseFir lowPass(double sampleRate, double cutoff, std::size_t tapCount) {
        if (!std::isfinite(sampleRate) || !std::isfinite(cutoff) ||
            sampleRate <= 0.0 || cutoff <= 0.0 || cutoff >= sampleRate * 0.5 ||
            tapCount < 3 || tapCount % 2 == 0)
            throw std::invalid_argument("Invalid linear-phase FIR design parameters");
        const double mid = static_cast<double>(tapCount - 1) * 0.5;
        std::vector<double> taps(tapCount);
        double sum = 0.0;
        for (std::size_t i = 0; i < tapCount; ++i) {
            const double t = static_cast<double>(i) - mid;
            const double phase = 2.0 * kPi * static_cast<double>(i) /
                                 static_cast<double>(tapCount - 1);
            const double sinc = (t == 0.0) ? 2.0 * cutoff / sampleRate :
                std::sin(2.0 * kPi * cutoff / sampleRate * t) / (kPi * t);
            const double window = 0.42 - 0.5 * std::cos(phase) + 0.08 * std::cos(2.0 * phase);
            taps[i] = sinc * window;
            sum += taps[i];
        }
        for (auto& tap : taps) tap /= sum;
        return LinearPhaseFir(std::move(taps));
    }
    double process(double input) noexcept {
        history_[position_] = input;
        double output = 0.0;
        std::size_t index = position_;
        for (double tap : taps_) {
            output += tap * history_[index];
            index = index == 0 ? history_.size() - 1 : index - 1;
        }
        position_ = (position_ + 1) % history_.size();
        return output;
    }
    std::size_t latencySamples() const noexcept { return (taps_.size() - 1) / 2; }
    void reset() noexcept {
        std::fill(history_.begin(), history_.end(), 0.0);
        position_ = 0;
    }
private:
    std::vector<double> taps_, history_;
    std::size_t position_ = 0;
};

} // namespace sonic::eq
