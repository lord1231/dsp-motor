#include "premium_phase.h"

#include <cassert>
#include <cmath>
#include <iostream>

using sonic::premium_audio::PhaseFrame;
using sonic::premium_audio::StereoPhaseAligner;

static bool near(float a, float b, float tolerance = 1.0e-6f) {
    return std::abs(a - b) <= tolerance;
}

int main() {
    StereoPhaseAligner aligner(16);

    // Zero delay is transparent.
    auto out = aligner.process({0.25f, -0.5f});
    assert(near(out.left, 0.25f));
    assert(near(out.right, -0.5f));

    // A two-sample right-channel delay moves its impulse by two frames.
    aligner.reset();
    assert(aligner.configure(0.0, 2.0));
    out = aligner.process({1.0f, 1.0f});
    assert(near(out.left, 1.0f));
    assert(near(out.right, 0.0f));
    out = aligner.process({0.0f, 0.0f});
    assert(near(out.right, 0.0f));
    out = aligner.process({0.0f, 0.0f});
    assert(near(out.right, 1.0f));

    // Half-sample delay uses linear interpolation.
    aligner.reset();
    assert(aligner.configure(0.5, 0.0));
    out = aligner.process({1.0f, 0.0f});
    assert(near(out.left, 0.5f));
    out = aligner.process({0.0f, 0.0f});
    assert(near(out.left, 0.5f));

    // Polarity inversion is independent for each channel.
    aligner.reset();
    assert(aligner.configure(0.0, 0.0, false, true));
    out = aligner.process({0.4f, 0.4f});
    assert(near(out.left, 0.4f));
    assert(near(out.right, -0.4f));

    // Invalid configuration is rejected without changing the active settings.
    assert(!aligner.configure(-1.0, 0.0));
    assert(!aligner.configure(0.0, 17.0));
    assert(!aligner.configure(NAN, 0.0));
    assert(near(static_cast<float>(aligner.leftDelaySamples()), 0.0f));
    assert(aligner.rightInverted());

    aligner.reset();
    out = aligner.process({0.0f, 0.0f});
    assert(near(out.left, 0.0f));
    assert(near(out.right, 0.0f));

    std::cout << "Premium Audio phase optimization tests passed\n";
    return 0;
}
