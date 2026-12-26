#include "premium_soundstage.h"

#include <cassert>
#include <cmath>
#include <iostream>

using sonic::premium_audio::SoundstageController;
using sonic::premium_audio::SoundstageFrame;

static bool near(float a, float b, float tolerance = 1.0e-4f) {
    return std::abs(a - b) <= tolerance;
}

int main() {
    SoundstageController stage;

    // Before configuration, processing is transparent.
    auto out = stage.process({0.25f, -0.5f});
    assert(near(out.left, 0.25f));
    assert(near(out.right, -0.5f));

    // Neutral center/side gains and balance preserve stereo.
    assert(stage.configure(0.0f, 0.0f, 0.0f, 48000.0f));
    out = stage.process({0.25f, -0.5f});
    assert(near(out.left, 0.25f));
    assert(near(out.right, -0.5f));

    // Center gain changes a mono/center signal equally in both channels.
    assert(stage.configure(6.0f, 0.0f, 0.0f, 48000.0f));
    stage.reset();
    const float centerExpected = std::pow(10.0f, 6.0f / 20.0f) * 0.5f;
    out = stage.process({0.5f, 0.5f});
    assert(near(out.left, centerExpected));
    assert(near(out.right, centerExpected));

    // Side gain changes an anti-phase/lateral signal with opposite polarity.
    assert(stage.configure(0.0f, 6.0f, 0.0f, 48000.0f));
    stage.reset();
    const float sideExpected = std::pow(10.0f, 6.0f / 20.0f) * 0.5f;
    out = stage.process({0.5f, -0.5f});
    assert(near(out.left, sideExpected));
    assert(near(out.right, -sideExpected));

    // Positive balance attenuates the left channel; negative attenuates right.
    assert(stage.configure(0.0f, 0.0f, 1.0f, 48000.0f));
    stage.reset();
    out = stage.process({0.5f, 0.5f});
    assert(near(out.left, 0.0f));
    assert(near(out.right, 0.5f));

    assert(stage.configure(0.0f, 0.0f, -1.0f, 48000.0f));
    stage.reset();
    out = stage.process({0.5f, 0.5f});
    assert(near(out.left, 0.5f));
    assert(near(out.right, 0.0f));

    // Invalid settings are rejected without replacing the last valid targets.
    assert(!stage.configure(6.1f, 0.0f, 0.0f));
    assert(!stage.configure(0.0f, -12.1f, 0.0f));
    assert(!stage.configure(0.0f, 0.0f, 1.1f));
    assert(!stage.configure(0.0f, 0.0f, 0.0f, 7000.0f));
    assert(!stage.configure(NAN, 0.0f, 0.0f));
    assert(near(stage.centerGain(), 1.0f));
    assert(near(stage.sideGain(), 1.0f));
    assert(near(stage.leftBalanceGain(), 1.0f));
    assert(near(stage.rightBalanceGain(), 0.0f));

    // Smoothing moves a changed gain toward its target over successive frames.
    assert(stage.configure(0.0f, 0.0f, 0.0f, 48000.0f));
    stage.reset();  // start from 0 dB
    assert(stage.configure(6.0f, 0.0f, 0.0f, 48000.0f));
    out = stage.process({0.25f, 0.25f});
    assert(out.left > 0.25f);
    assert(out.left < 0.25f * std::pow(10.0f, 6.0f / 20.0f));

    std::cout << "Premium Audio soundstage tests passed\n";
    return 0;
}
