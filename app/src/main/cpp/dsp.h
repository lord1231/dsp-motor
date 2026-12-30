// SONIC EQ DSP cekirdegi (C++17). process() icinde bellek ayirmaz.
// Her ses kanali icin ayri nesne kullanilir.
#pragma once
#include <cmath>
#include <cstddef>
#include <initializer_list>
#include <algorithm>
#include <vector>

namespace sonic {

constexpr double kPi = 3.14159265358979323846;
enum class Type { LowPass, HighPass, AllPass, Peak };

class Biquad {
public:
    bool set(Type t, double fs, double f, double q = 0.70710678118655, double db = 0) {
        if (!(std::isfinite(fs) && std::isfinite(q) && std::isfinite(db) && f > 0 && f < fs / 2 && q > 0))
            return false;  // eski katsayilar kalir
        const double w = 2 * kPi * f / fs, c = std::cos(w), al = std::sin(w) / (2 * q);
        const double A = std::pow(10.0, db / 40);
        double n0, n1, n2, d0 = 1 + al, d1 = -2 * c, d2 = 1 - al;
        switch (t) {
            case Type::LowPass:  n0 = n2 = (1 - c) / 2; n1 = 1 - c; break;
            case Type::HighPass: n0 = n2 = (1 + c) / 2; n1 = -(1 + c); break;
            case Type::AllPass:  n0 = 1 - al; n1 = -2 * c; n2 = 1 + al; break;
            default:             n0 = 1 + al * A; n1 = -2 * c; n2 = 1 - al * A;
                                 d0 = 1 + al / A; d2 = 1 - al / A; break;
        }
        for (double v : {n0, n1, n2, d0, d1, d2})
            if (!std::isfinite(v)) return false;  // asiri db tasmasi
        b0 = n0 / d0; b1 = n1 / d0; b2 = n2 / d0; a1 = d1 / d0; a2 = d2 / d0;
        return true;
    }
    void reset() { z1 = z2 = 0.0; }
    double process(double x) {
        const double y = b0 * x + z1;
        z1 = b1 * x - a1 * y + z2;
        z2 = b2 * x - a2 * y;
        return y;
    }
private:
    double b0 = 1, b1 = 0, b2 = 0, a1 = 0, a2 = 0, z1 = 0, z2 = 0;
};

// Linkwitz-Riley 24 dB/okt: iki Butterworth arka arkaya
class LR4 {
public:
    bool set(Type t, double fs, double f) { return a.set(t, fs, f) && b.set(t, fs, f); }
    double process(double x) { return b.process(a.process(x)); }
    void reset() { a.reset(); b.reset(); }
private:
    Biquad a, b;
};

// Kesirli gecikme (dogrusal ara deger; tizde hafif kayip yapar)
class Delay {
public:
    explicit Delay(size_t max = 4096) : buf(max < 2 ? 2 : max, 0.0) {}
    void set(double samples) {
        d = samples > 0 ? samples : 0;  // NaN de 0 olur
        if (d > buf.size() - 2) d = static_cast<double>(buf.size() - 2);
    }
    void reset() { std::fill(buf.begin(), buf.end(), 0.0); pos = 0; }
    double process(double x) {
        const size_t n = buf.size(), i = static_cast<size_t>(d);
        const double f = d - i;
        buf[pos] = x;
        const double y = (1 - f) * buf[(pos + n - i) % n] + f * buf[(pos + n - i - 1) % n];
        pos = (pos + 1) % n;
        return y;
    }
private:
    std::vector<double> buf;
    size_t pos = 0;
    double d = 0;
};

struct Band {
    double gain = 1;
    bool invert = false;
    Delay delay;
    double process(double x) { return delay.process(x) * (invert ? -gain : gain); }
    void reset() { delay.reset(); }
};

// 3 yollu crossover: sub / midbass / ust
class Crossover3 {
public:
    Band sub, mid, high;
    // false: ayar gecersiz, onceki filtreler degismeden kalir
    bool set(double fs, double f1, double f2) {
        if (!(std::isfinite(fs) && f1 > 0 && f1 < f2 && f2 < fs / 2)) return false;
        return lp1.set(Type::LowPass, fs, f1) && hp1.set(Type::HighPass, fs, f1) &&
               lp2.set(Type::LowPass, fs, f2) && hp2.set(Type::HighPass, fs, f2) &&
               comp.set(Type::AllPass, fs, f2);  // sub yolunun faz telafisi
    }
    void reset() { sub.reset(); mid.reset(); high.reset(); lp1.reset(); hp1.reset(); lp2.reset(); hp2.reset(); comp.reset(); }
    double process(double x) {
        const double low = comp.process(lp1.process(x)), rest = hp1.process(x);
        return sub.process(low) + mid.process(lp2.process(rest)) + high.process(hp2.process(rest));
    }
private:
    LR4 lp1, hp1, lp2, hp2;
    Biquad comp;
};

}  // namespace sonic
