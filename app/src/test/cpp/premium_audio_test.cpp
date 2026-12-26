#include "premium_audio.h"

#include <cassert>
#include <cmath>
#include <iostream>

using sonic::premium_audio::StereoFrame;
using sonic::premium_audio::StereoMetrics;
using sonic::premium_audio::StereoWidener;

static bool near(float a, float b, float tolerance = 1.0e-5f) {
    return std::abs(a - b) <= tolerance;
}

int main() {
    StereoWidener widener;
    StereoFrame input{0.8f, 0.2f};

    // Width 1 is a transparent pass-through.
    assert(widener.configure(1.0f));
    auto output = widener.process(input);
    assert(near(output.left, input.left));
    assert(near(output.right, input.right));

    // Width 0 produces dual-mono at the original mid level.
    assert(widener.configure(0.0f));
    output = widener.process(input);
    assert(near(output.left, 0.5f));
    assert(near(output.right, 0.5f));

    // Width 2 preserves mid while doubling side information.
    assert(widener.configure(2.0f));
    output = widener.process(input);
    assert(near(output.left, 1.1f));
    assert(near(output.right, -0.1f));

    // Output gain is applied after the mid/side matrix.
    assert(widener.configure(1.0f, 0.5f));
    output = widener.process(input);
    assert(near(output.left, 0.4f));
    assert(near(output.right, 0.1f));

    // Invalid settings are rejected without changing the previous config.
    assert(!widener.configure(2.1f));
    assert(!widener.configure(1.0f, NAN));
    assert(near(widener.width(), 1.0f));
    assert(near(widener.outputGain(), 0.5f));

    StereoMetrics metrics;
    float correlation = 0.0f;
    assert(!metrics.correlation(correlation));
    metrics.process({1.0f, 1.0f});
    metrics.process({-0.5f, -0.5f});
    assert(metrics.correlation(correlation));
    assert(near(correlation, 1.0f));
    assert(near(metrics.peak(), 1.0f));
    assert(metrics.frames() == 2);

    metrics.reset();
    metrics.process({1.0f, -1.0f});
    assert(metrics.correlation(correlation));
    assert(near(correlation, -1.0f));

    std::cout << "Premium Audio core tests passed\n";
    return 0;
}
