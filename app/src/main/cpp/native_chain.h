#pragma once
// Player DSP chain: device PEQ -> 3-band compressor -> FDN reverb.
// prepare()/set*() allocate or compute and must not run concurrently with process().
// process() works on interleaved stereo float and never allocates.
#include "crossover.h"
#include <algorithm>
#include <array>
#include <cmath>
#include <cstddef>
#include <vector>

namespace sonic::chain {

constexpr double kPi = 3.14159265358979323846;

enum class FilterType { Peak, LowShelf, HighShelf };
struct EqBand { FilterType type; double freq, gainDb, q; };

class EqFilter {
public:
    bool set(const EqBand& e, double fs) noexcept {
        if (!(e.freq > 0 && e.freq < fs * 0.5 && e.q > 0 && std::isfinite(e.gainDb))) return false;
        const double a = std::pow(10.0, e.gainDb / 40.0), w = 2 * kPi * e.freq / fs;
        const double c = std::cos(w), al = std::sin(w) / (2 * e.q), s = 2 * std::sqrt(a) * al;
        double b0, b1, b2, a0, a1, a2;
        if (e.type == FilterType::Peak) {
            b0 = 1 + al * a; b1 = -2 * c; b2 = 1 - al * a;
            a0 = 1 + al / a; a1 = -2 * c; a2 = 1 - al / a;
        } else {
            const double d = e.type == FilterType::LowShelf ? 1.0 : -1.0;
            b0 = a * ((a + 1) - d * (a - 1) * c + s);
            b1 = d * 2 * a * ((a - 1) - d * (a + 1) * c);
            b2 = a * ((a + 1) - d * (a - 1) * c - s);
            a0 = (a + 1) + d * (a - 1) * c + s;
            a1 = d * -2 * ((a - 1) + d * (a + 1) * c);
            a2 = (a + 1) + d * (a - 1) * c - s;
        }
        b0_ = b0 / a0; b1_ = b1 / a0; b2_ = b2 / a0; a1_ = a1 / a0; a2_ = a2 / a0;
        z_ = {};
        return true;
    }
    double process(double x, int ch) noexcept {
        auto& z = z_[static_cast<std::size_t>(ch)];
        const double y = b0_ * x + z[0];
        z[0] = b1_ * x - a1_ * y + z[1];
        z[1] = b2_ * x - a2_ * y;
        return y;
    }
private:
    double b0_ = 1, b1_ = 0, b2_ = 0, a1_ = 0, a2_ = 0;
    std::array<std::array<double, 2>, 2> z_{};
};

struct CompBand {
    double thresholdDb = 0, ratio = 1, attackMs = 10, releaseMs = 120, kneeDb = 0, makeupDb = 0;
};

class Compressor {
public:
    void set(const CompBand& p, double fs) noexcept {
        p_ = p;
        p_.ratio = std::max(1.0, p.ratio);
        p_.kneeDb = std::max(0.0, p.kneeDb);
        attack_ = coeff(p.attackMs, fs);
        release_ = coeff(p.releaseMs, fs);
        rms_ = coeff(10.0, fs);
    }
    // Stereo-linked: one gain for both channels keeps the image stable.
    double gain(double l, double r) noexcept {
        power_ = rms_ * power_ + (1 - rms_) * 0.5 * (l * l + r * r);
        const double over = 10 * std::log10(power_ + 1e-12) - p_.thresholdDb;
        const double slope = 1 / p_.ratio - 1, k = p_.kneeDb;
        double target = 0;
        if (2 * over >= k) target = slope * over;
        else if (2 * over > -k) target = slope * (over + k / 2) * (over + k / 2) / (2 * k);
        const double c = target < reduction_ ? attack_ : release_;
        reduction_ = c * reduction_ + (1 - c) * target;
        return std::pow(10.0, (reduction_ + p_.makeupDb) / 20);
    }
private:
    static double coeff(double ms, double fs) noexcept {
        return std::exp(-1.0 / (std::max(0.1, ms) * 0.001 * fs));
    }
    CompBand p_{};
    double attack_ = 0, release_ = 0, rms_ = 0, power_ = 0, reduction_ = 0;
};

struct ReverbParams { double preDelayMs = 20, rt60 = 1.2, diffusion = 0.6, mix = 0; };

class Reverb {
public:
    void prepare(double fs) {
        fs_ = fs;
        const double ms[4] = {29.7, 37.1, 41.1, 43.7};
        for (std::size_t i = 0; i < 4; ++i) line_[i].assign(static_cast<std::size_t>(ms[i] * fs / 1000), 0.0);
        pre_.assign(static_cast<std::size_t>(0.2 * fs) + 1, 0.0);
        for (std::size_t i = 0; i < 2; ++i) ap_[i].assign(static_cast<std::size_t>((i ? 1.7 : 5.0) * fs / 1000), 0.0);
        pos_ = {}; prePos_ = 0; apPos_ = {};
        set(p_);
    }
    void set(const ReverbParams& p) noexcept {
        p_ = p;
        p_.mix = std::clamp(p.mix, 0.0, 1.0);
        p_.diffusion = std::clamp(p.diffusion, 0.0, 1.0);
        p_.rt60 = std::clamp(p.rt60, 0.1, 10.0);
        if (pre_.empty()) return;
        delay_ = std::min(pre_.size() - 1, static_cast<std::size_t>(std::max(0.0, p.preDelayMs) * fs_ / 1000));
        for (std::size_t i = 0; i < 4; ++i)
            fb_[i] = std::pow(10.0, -3.0 * static_cast<double>(line_[i].size()) / (p_.rt60 * fs_));
    }
    void process(double& l, double& r) noexcept {
        if (pre_.empty()) return;
        pre_[prePos_] = 0.5 * (l + r);
        double in = pre_[(prePos_ + pre_.size() - delay_) % pre_.size()];
        prePos_ = (prePos_ + 1) % pre_.size();
        const double g = 0.7 * p_.diffusion;
        for (std::size_t i = 0; i < 2; ++i) {
            const double d = ap_[i][apPos_[i]], v = in + g * d;
            ap_[i][apPos_[i]] = v;
            apPos_[i] = (apPos_[i] + 1) % ap_[i].size();
            in = d - g * v;
        }
        std::array<double, 4> o{};
        for (std::size_t i = 0; i < 4; ++i) o[i] = line_[i][pos_[i]];
        const double sum = 0.5 * (o[0] + o[1] + o[2] + o[3]);  // Householder, lossless
        for (std::size_t i = 0; i < 4; ++i) {
            line_[i][pos_[i]] = in + fb_[i] * (o[i] - sum);
            pos_[i] = (pos_[i] + 1) % line_[i].size();
        }
        l = (1 - p_.mix) * l + p_.mix * 0.5 * (o[0] - o[1] + o[2] - o[3]);
        r = (1 - p_.mix) * r + p_.mix * 0.5 * (o[0] + o[1] - o[2] - o[3]);
    }
private:
    double fs_ = 48000;
    ReverbParams p_{};
    std::array<std::vector<double>, 4> line_{};
    std::array<std::vector<double>, 2> ap_{};
    std::vector<double> pre_;
    std::array<std::size_t, 4> pos_{};
    std::array<std::size_t, 2> apPos_{};
    std::array<double, 4> fb_{};
    std::size_t prePos_ = 0, delay_ = 0;
};

class Chain {
public:
    static constexpr std::size_t kMaxEq = 16;

    bool prepare(double fs) {
        fs_ = fs;
        eqCount_ = 0;
        for (std::size_t ch = 0; ch < 2; ++ch) {
            crossover::Config c;
            c.sampleRate = fs;
            c.cutoffHz = 200;
            if (!low_[ch].configure(c)) return false;
            c.cutoffHz = 2000;
            if (!high_[ch].configure(c) || !align_[ch].configure(c)) return false;
            low_[ch].reset(); high_[ch].reset(); align_[ch].reset();
        }
        for (std::size_t b = 0; b < 3; ++b) { comp_[b] = Compressor{}; comp_[b].set(CompBand{}, fs); }
        reverb_.prepare(fs);
        return true;
    }
    bool setEq(const EqBand* bands, std::size_t count, double preampDb) noexcept {
        if (count > kMaxEq || (count > 0 && bands == nullptr)) return false;
        std::array<EqFilter, kMaxEq> next{};
        for (std::size_t i = 0; i < count; ++i)
            if (!next[i].set(bands[i], fs_)) return false;
        eq_ = next;
        eqCount_ = count;
        preamp_ = std::pow(10.0, preampDb / 20);
        return true;
    }
    void setCompressor(std::size_t band, const CompBand& p) noexcept { if (band < 3) comp_[band].set(p, fs_); }
    void setReverb(const ReverbParams& p) noexcept { reverb_.set(p); }

    void process(const float* in, float* out, std::size_t frames) noexcept {
        for (std::size_t n = 0; n < frames; ++n) {
            std::array<std::array<double, 2>, 3> band{};
            for (int ch = 0; ch < 2; ++ch) {
                const auto c = static_cast<std::size_t>(ch);
                double x = in[2 * n + c];
                if (!std::isfinite(x)) x = 0;
                x *= preamp_;
                for (std::size_t i = 0; i < eqCount_; ++i) x = eq_[i].process(x, ch);
                const auto first = low_[c].process(x);
                const auto second = high_[c].process(first.high);
                const auto aligned = align_[c].process(first.low);  // phase match for a flat sum
                band[0][c] = aligned.low + aligned.high;
                band[1][c] = second.low;
                band[2][c] = second.high;
            }
            double l = 0, r = 0;
            for (std::size_t b = 0; b < 3; ++b) {
                const double g = comp_[b].gain(band[b][0], band[b][1]);
                l += g * band[b][0];
                r += g * band[b][1];
            }
            reverb_.process(l, r);
            out[2 * n] = static_cast<float>(std::clamp(l, -1.0, 1.0));
            out[2 * n + 1] = static_cast<float>(std::clamp(r, -1.0, 1.0));
        }
    }
private:
    double fs_ = 48000, preamp_ = 1;
    std::array<EqFilter, kMaxEq> eq_{};
    std::size_t eqCount_ = 0;
    std::array<crossover::TwoWay, 2> low_{}, high_{}, align_{};
    std::array<Compressor, 3> comp_{};
    Reverb reverb_;
};

} // namespace sonic::chain
