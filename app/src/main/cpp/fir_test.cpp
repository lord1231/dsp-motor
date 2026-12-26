// Calistirma: g++ -std=c++17 fir_test.cpp -o t && ./t
#include "fir.h"
#include <complex>
#include <cstdio>
#include <cstdlib>
using namespace sonic;
void check(const char* name, double got, double want, double tol) {
    printf("%-22s %10.4f (beklenen %.4f)\n", name, got, want);
    if (std::fabs(got - want) > tol) { puts("BASARISIZ"); std::exit(1); }
}
int main() {
    const double fs = 48000, pi = 3.14159265358979323846;
    auto h = linearPhaseLowPass(fs, 1000, 511);
    auto db = [&](double f) {
        std::complex<double> s = 0;
        for (size_t n = 0; n < h.size(); n++) s += h[n] * std::polar(1.0, -2 * pi * f * n / fs);
        return 20 * std::log10(std::abs(s));
    };
    check("100 Hz dB", db(100), 0, 0.01);
    check("1000 Hz dB", db(1000), -6.02, 0.1);
    check("3000 Hz < -60 dB", db(3000) < -60, 1, 0);
    double asym = 0;
    for (size_t i = 0; i < h.size(); i++) asym += std::fabs(h[i] - h[h.size() - 1 - i]);
    check("simetri (dogrusal faz)", asym, 0, 1e-9);
    Fir f({1, 2, 3});
    for (double want : {1., 2., 3., 0.}) {
        static int n = 0;
        check("convolution", f.process(n++ == 0), want, 1e-12);
    }
    double l = 1, r = 0;
    stereoWidth(l, r, 0);
    check("mono sol", l, 0.5, 1e-12);
    check("mono sag", r, 0.5, 1e-12);
    check("gecersiz FIR boyu", linearPhaseLowPass(fs, 1000, 0).size(), 1, 0);
    check("gecersiz frekans", linearPhaseLowPass(fs, 30000, 11).size(), 1, 0);
    puts("TUM TESTLER GECTI");
}
