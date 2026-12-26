#include "premium_tonal_balance.h"

#include <array>
#include <cassert>
#include <cmath>
#include <iostream>

using sonic::premium_audio::TonalBalanceOptimizer;
using Bands = std::array<float, TonalBalanceOptimizer::kBandCount>;

static bool near(float a, float b, float tolerance = 1.0e-5f) {
    return std::abs(a - b) <= tolerance;
}

int main() {
    TonalBalanceOptimizer optimizer;
    Bands measured{};
    Bands target{};
    Bands correction{};

    // Exact target-minus-measurement result when regularization is disabled.
    for (std::size_t i = 0; i < measured.size(); ++i) {
        measured[i] = -20.0f;
        target[i] = -16.0f;
    }
    assert(optimizer.configure(6.0f, 1.0f, 0.0f));
    assert(optimizer.calculate(measured, target, correction));
    for (float value : correction) assert(near(value, 4.0f));

    // Positive and negative recommendations are bounded.
    target.fill(10.0f);
    measured.fill(-20.0f);
    assert(optimizer.calculate(measured, target, correction));
    for (float value : correction) assert(near(value, 6.0f));
    target.fill(-20.0f);
    measured.fill(10.0f);
    assert(optimizer.calculate(measured, target, correction));
    for (float value : correction) assert(near(value, -6.0f));

    // Strength scales recommendations; smoothing reduces an isolated peak.
    measured.fill(0.0f);
    target.fill(0.0f);
    target[5] = 8.0f;
    assert(optimizer.configure(6.0f, 0.5f, 0.0f));
    assert(optimizer.calculate(measured, target, correction));
    assert(near(correction[5], 3.0f));
    assert(near(correction[4], 0.0f));
    assert(optimizer.configure(6.0f, 1.0f, 1.0f));
    assert(optimizer.calculate(measured, target, correction));
    assert(near(correction[5], 3.0f));
    assert(near(correction[4], 1.5f));
    assert(near(correction[6], 1.5f));

    // Zero correction limit and zero strength are valid transparent settings.
    assert(optimizer.configure(0.0f, 1.0f, 0.5f));
    assert(optimizer.calculate(measured, target, correction));
    for (float value : correction) assert(near(value, 0.0f));
    assert(optimizer.configure(6.0f, 0.0f, 0.5f));
    assert(optimizer.calculate(measured, target, correction));
    for (float value : correction) assert(near(value, 0.0f));

    // Invalid configuration is rejected without replacing previous settings.
    assert(!optimizer.configure(-1.0f, 1.0f, 0.5f));
    assert(!optimizer.configure(13.0f, 1.0f, 0.5f));
    assert(!optimizer.configure(6.0f, -0.1f, 0.5f));
    assert(!optimizer.configure(6.0f, 1.1f, 0.5f));
    assert(!optimizer.configure(6.0f, 1.0f, -0.1f));
    assert(!optimizer.configure(6.0f, 1.0f, 1.1f));
    assert(near(optimizer.maxCorrectionDb(), 6.0f));
    assert(near(optimizer.strength(), 0.0f));

    // Invalid measurement/target data leaves the caller's output unchanged.
    assert(optimizer.configure(6.0f, 1.0f, 0.0f));
    correction.fill(123.0f);
    measured[3] = NAN;
    assert(!optimizer.calculate(measured, target, correction));
    for (float value : correction) assert(near(value, 123.0f));
    measured[3] = 0.0f;
    target[7] = INFINITY;
    assert(!optimizer.calculate(measured, target, correction));
    for (float value : correction) assert(near(value, 123.0f));
    target[7] = 0.0f;
    measured[0] = -121.0f;
    assert(!optimizer.calculate(measured, target, correction));

    std::cout << "Premium Audio tonal balance tests passed\n";
    return 0;
}
