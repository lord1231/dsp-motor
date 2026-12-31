#include "native_chain.h"
#include <cstdio>
#include <cstdlib>
#include <vector>

using namespace sonic::chain;
constexpr double kFs = 48000;

static void require(bool ok, const char* label) {
    if (!ok) { std::fprintf(stderr, "FAIL: %s\n", label); std::exit(1); }
}

// Steady-state output level of a sine, in dB relative to the input.
static double levelDb(Chain& chain, double freq, double amp) {
    std::vector<float> in(96000), out(96000);
    for (std::size_t n = 0; n < 48000; ++n)
        in[2 * n] = in[2 * n + 1] = static_cast<float>(amp * std::sin(2 * kPi * freq * n / kFs));
    chain.process(in.data(), out.data(), 48000);
    double a = 0, b = 0;
    for (std::size_t i = 48000; i < 96000; ++i) { a += in[i] * in[i]; b += out[i] * out[i]; }
    return 10 * std::log10(b / a);
}

int main() {
    Chain c;
    require(c.prepare(kFs), "prepare");
    for (double f : {50.0, 200.0, 700.0, 2000.0, 9000.0})
        require(std::abs(levelDb(c, f, 0.2)) < 0.2, "flat when neutral");

    const EqBand bands[] = {{FilterType::Peak, 1000, 6, 1}, {FilterType::LowShelf, 100, -4, 0.7}};
    require(c.setEq(bands, 2, 0), "eq accepted");
    require(std::abs(levelDb(c, 1000, 0.1) - 6) < 0.3, "peak gain");
    require(std::abs(levelDb(c, 25, 0.1) + 4) < 0.4, "low shelf gain");
    const EqBand bad = {FilterType::Peak, 30000, 3, 1};
    require(!c.setEq(&bad, 1, 0), "invalid band rejected");
    require(c.setEq(nullptr, 0, 0), "eq cleared");

    CompBand hard;
    hard.thresholdDb = -20; hard.ratio = 4;
    c.setCompressor(1, hard);
    // -9 dB RMS is 11 dB over: expected reduction 11 * 0.75 = 8.25 dB.
    require(std::abs(levelDb(c, 630, 0.5) + 8.25) < 1.0, "mid band compressed");
    require(std::abs(levelDb(c, 9000, 0.5)) < 0.3, "high band untouched");

    require(c.prepare(kFs), "reset");
    ReverbParams room;
    room.mix = 1; room.rt60 = 1.0;
    c.setReverb(room);
    std::vector<float> in(2 * 96000, 0.0f), out(in.size());
    in[0] = in[1] = 0.8f;
    c.process(in.data(), out.data(), 96000);
    auto energy = [&](std::size_t from, std::size_t to) {
        double e = 0;
        for (std::size_t i = 2 * from; i < 2 * to; ++i) { require(std::isfinite(out[i]), "finite"); e += out[i] * out[i]; }
        return e;
    };
    const double early = energy(4800, 14400), late = energy(52800, 62400);
    require(early > 0, "reverb tail exists");
    require(late < early * 0.01, "tail decays");

    std::puts("NATIVE CHAIN TESTS PASSED");
}
