#include "premium_dynamics.h"

#include <cassert>
#include <cmath>
#include <iostream>

using sonic::premium_audio::DynamicLoudness;
using sonic::premium_audio::PeakGuard;

int main() {
    DynamicLoudness loudness;
    assert(!loudness.configured());
    assert(loudness.configure(48000.0, 0.2, 6.0, 6.0, 80.0, 450.0));
    assert(loudness.configured());

    // Quiet steady signal should request bounded gain above unity.
    double out = 0.0;
    for (int i = 0; i < 48000; ++i) out = loudness.process(0.01);
    assert(std::isfinite(out));
    assert(loudness.currentGain() > 1.0);
    assert(loudness.currentGain() <= std::pow(10.0, 6.0 / 20.0) + 1.0e-6);

    // Loud input should reduce gain over time.
    const double previousGain = loudness.currentGain();
    for (int i = 0; i < 48000; ++i) out = loudness.process(0.8);
    assert(std::isfinite(out));
    assert(loudness.currentGain() < previousGain);

    const double stableGain = loudness.currentGain();
    assert(!loudness.configure(48000.0, 0.0));
    assert(std::abs(loudness.currentGain() - stableGain) < 1.0e-12);

    loudness.reset();
    assert(std::abs(loudness.currentGain() - 1.0) < 1.0e-12);

    PeakGuard guard;
    assert(guard.configure(0.9));
    assert(std::abs(guard.process(1.2) - 0.9) < 1.0e-12);
    assert(std::abs(guard.process(-1.2) + 0.9) < 1.0e-12);
    assert(std::abs(guard.process(0.4) - 0.4) < 1.0e-12);
    assert(guard.process(NAN) == 0.0);
    assert(!guard.configure(0.0));

    std::cout << "Premium Audio dynamics tests passed\n";
    return 0;
}
