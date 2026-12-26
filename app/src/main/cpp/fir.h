// FIR, dogrusal faz tasarimi ve Mid/Side genisligi (C++17).
#pragma once
#include <cmath>
#include <cstddef>
#include <vector>

namespace sonic {

// Dogrudan convolution. process() bellek ayirmaz; kisa/orta filtreler icindir.
class Fir {
public:
    explicit Fir(std::vector<double> taps)
        : h(taps.empty() ? std::vector<double>{1.0} : std::move(taps)), x(h.size(), 0.0) {}
    double process(double in) {
        x[pos] = in;
        double y = 0;
        size_t i = pos;
        for (double c : h) {
            y += c * x[i];
            i = i == 0 ? x.size() - 1 : i - 1;
        }
        pos = (pos + 1) % x.size();
        return y;
    }
private:
    std::vector<double> h, x;
    size_t pos = 0;
};

// Pencerelenmis sinc alcak geciren (Blackman). n tek olmali; gecikme (n-1)/2 ornek.
inline std::vector<double> linearPhaseLowPass(double fs, double f, size_t n) {
    const double pi = 3.14159265358979323846, mid = (n - 1) / 2.0;
    if (n < 3 || n % 2 == 0 || !(fs > 0 && f > 0 && f < fs / 2)) return {1.0};  // gecersiz: etkisiz filtre
    std::vector<double> h(n);
    double sum = 0;
    for (size_t i = 0; i < n; i++) {
        const double t = i - mid, a = 2 * pi * i / (n - 1);
        const double s = t == 0 ? 2 * f / fs : std::sin(2 * pi * f / fs * t) / (pi * t);
        h[i] = s * (0.42 - 0.5 * std::cos(a) + 0.08 * std::cos(2 * a));
        sum += h[i];
    }
    for (double& v : h) v /= sum;
    return h;
}

// width: 0 = mono, 1 = degismez, >1 = genis (kirpilabilir)
inline void stereoWidth(double& l, double& r, double width) {
    const double m = (l + r) / 2, s = (l - r) / 2 * width;
    l = m + s;
    r = m - s;
}

}  // namespace sonic
