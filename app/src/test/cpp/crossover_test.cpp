#include "crossover.h"
#include <cmath>
#include <cstdio>
#include <cstdlib>
#include <complex>

using namespace sonic::crossover;
constexpr double kFs = 48000.0;

static void require(bool ok, const char* label) {
    if (!ok) { std::fprintf(stderr, "FAIL: %s\n", label); std::exit(1); }
}

static double responseDb(bool lowPass, const Config& config, double frequency) {
    Branch branch;
    require(branch.configure(lowPass, config), "branch config");
    std::complex<double> sum{0.0, 0.0};
    constexpr int samples = 96000;
    for (int n = 0; n < samples; ++n) {
        const double impulse = n == 0 ? 1.0 : 0.0;
        sum += branch.process(impulse) *
               std::polar(1.0, -2.0 * 3.14159265358979323846 * frequency * n / kFs);
    }
    return 20.0 * std::log10(std::abs(sum));
}

int main() {
    Config cfg;
    cfg.sampleRate = kFs;
    cfg.cutoffHz = 1000.0;
    cfg.slope = Slope::Db24;
    cfg.shape = Shape::LinkwitzRiley;

    TwoWay crossover;
    require(crossover.configure(cfg), "LR4 config accepted");
    auto atCutoff = crossover.process(1.0);
    require(std::isfinite(atCutoff.low) && std::isfinite(atCutoff.high), "finite output");

    const double lp = responseDb(true, cfg, cfg.cutoffHz);
    const double hp = responseDb(false, cfg, cfg.cutoffHz);
    require(std::abs(lp + 6.0206) < 0.15, "LR4 low-pass is -6 dB at cutoff");
    require(std::abs(hp + 6.0206) < 0.15, "LR4 high-pass is -6 dB at cutoff");

    cfg.shape = Shape::Butterworth;
    for (Slope slope : {Slope::Db12, Slope::Db24, Slope::Db36, Slope::Db48}) {
        cfg.slope = slope;
        Branch branch;
        require(branch.configure(true, cfg), "Butterworth slope accepted");
        require(branch.sectionCount() == static_cast<std::size_t>(static_cast<int>(slope) / 12),
                "section count matches slope");
        require(std::abs(responseDb(true, cfg, cfg.cutoffHz) + 3.0103) < 0.15,
                "Butterworth is -3 dB at cutoff");
    }

    cfg.shape = Shape::LinkwitzRiley;
    cfg.slope = Slope::Db48;
    Branch invalid;
    require(!invalid.configure(true, cfg), "unsupported LR48 rejected");
    cfg.slope = Slope::Db24;
    cfg.cutoffHz = kFs;
    require(!invalid.configure(true, cfg), "Nyquist-or-higher cutoff rejected");

    cfg.cutoffHz = 1000.0;
    TwoWay preserved;
    require(preserved.configure(cfg), "valid config accepted");
    const auto before = preserved.config().cutoffHz;
    cfg.cutoffHz = 0.0;
    require(!preserved.configure(cfg), "zero cutoff rejected");
    require(preserved.config().cutoffHz == before, "last valid config preserved");

    std::puts("CROSSOVER TESTS PASSED");
}
