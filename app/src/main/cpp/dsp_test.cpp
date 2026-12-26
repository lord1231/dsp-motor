// Calistirma: g++ -std=c++17 dsp_test.cpp -o t && ./t
#include "dsp.h"
#include <complex>
#include <cstdio>
#include <cstdlib>
using namespace sonic;
const double FS = 48000;

template <class P> double gainDb(P p, double f) {
    std::complex<double> s = 0;
    for (int n = 0; n < 48000; n++)
        s += p.process(n == 0 ? 1.0 : 0.0) * std::polar(1.0, -2 * kPi * f * n / FS);
    return 20 * std::log10(std::abs(s));
}
void check(const char* name, double got, double want, double tol) {
    printf("%-28s %8.3f (beklenen %.3f)\n", name, got, want);
    if (std::fabs(got - want) > tol) { puts("BASARISIZ"); std::exit(1); }
}
int main() {
    Crossover3 x; x.set(FS, 100, 2500);
    for (double f : {20., 100., 500., 2500., 12000.}) check("3 yol toplami dB", gainDb(x, f), 0, 0.05);
    Crossover3 s = x; s.mid.gain = s.high.gain = 0;
    check("sub 100 Hz'de dB", gainDb(s, 100), -6.02, 0.1);
    LR4 hp; hp.set(Type::HighPass, FS, 1000);
    check("LR4 bir oktav altta dB", gainDb(hp, 500), -24.6, 0.5);
    Biquad pk; pk.set(Type::Peak, FS, 1000, 2, 6);
    check("parametrik tepe dB", gainDb(pk, 1000), 6, 0.01);
    Delay d; d.set(2.5);
    double y[5]; for (int n = 0; n < 5; n++) y[n] = d.process(n == 0);
    check("kesirli gecikme y[2]", y[2], 0.5, 1e-9);
    check("kesirli gecikme y[3]", y[3], 0.5, 1e-9);
    Band b; b.invert = true;
    check("polarite", b.process(1), -1, 1e-9);
    const double nan = std::nan(""), inf = INFINITY;
    Biquad g;
    for (double bad : {nan, inf, -inf, 1e9}) check("gecersiz db reddi", g.set(Type::Peak, FS, 1000, 1, bad), 0, 0);
    check("sonsuz fs reddi", g.set(Type::LowPass, inf, 1000), 0, 0);
    check("katsayi korunur", g.process(1), 1, 0);
    LR4 l; check("LR4 hata bildirir", l.set(Type::LowPass, FS, 30000), 0, 0);
    Crossover3 c; check("crossover gecerli", c.set(FS, 100, 2500), 1, 0);
    check("ters frekans reddi", c.set(FS, 2500, 100), 0, 0);
    check("ust sinir reddi", c.set(FS, 100, 30000), 0, 0);
    check("onceki ayar korunur", gainDb(c, 100), 0, 0.05);
    puts("TUM TESTLER GECTI");
}
