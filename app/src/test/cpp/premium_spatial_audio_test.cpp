#include "premium_spatial_audio.h"

#include <cassert>
#include <cmath>
#include <cstdint>
#include <iostream>

using sonic::premium_audio::SpatialAudioFrame;
using sonic::premium_audio::StereoSpatializer;

static bool near(float a, float b, float tolerance = 1.0e-5f) {
    return std::abs(a - b) <= tolerance;
}

int main() {
    StereoSpatializer spatializer(48000);

    // Center position is symmetric and has no interaural delay.
    auto out = spatializer.process(1.0f);
    assert(near(out.left, out.right));
    assert(near(out.left, 0.70710678f));
    assert(near(spatializer.leftDelaySamples(), 0.0f));
    assert(near(spatializer.rightDelaySamples(), 0.0f));

    // Positive azimuth places the source to the right: left ear is delayed.
    assert(spatializer.configure(45.0f, 48000));
    assert(spatializer.leftDelaySamples() > 0.0f);
    assert(near(spatializer.rightDelaySamples(), 0.0f));
    spatializer.reset();
    out = spatializer.process(1.0f);
    assert(out.right > out.left);
    assert(near(out.left, 0.0f));
    assert(out.right > 0.0f);

    // The delayed left channel receives the impulse after the configured ITD.
    const auto delayFrames =
        static_cast<std::uint32_t>(std::ceil(spatializer.leftDelaySamples()));
    for (std::uint32_t i = 0; i < delayFrames + 2; ++i) {
        out = spatializer.process(0.0f);
    }
    assert(std::abs(out.left) < 1.0e-5f);

    // Negative azimuth mirrors the delay and level relationship.
    assert(spatializer.configure(-45.0f, 48000));
    assert(near(spatializer.leftDelaySamples(), 0.0f));
    assert(spatializer.rightDelaySamples() > 0.0f);
    out = spatializer.process(1.0f);
    assert(out.left > out.right);

    // Extreme positions remain finite and bounded.
    assert(spatializer.configure(90.0f, 192000));
    assert(spatializer.leftDelaySamples() <= 125.0f);
    for (int i = 0; i < 256; ++i) {
        out = spatializer.process((i == 0) ? 1.0f : 0.0f);
        assert(std::isfinite(out.left));
        assert(std::isfinite(out.right));
        assert(std::abs(out.left) <= 1.0f);
        assert(std::abs(out.right) <= 1.0f);
    }

    // Invalid settings are rejected without replacing the active settings.
    assert(!spatializer.configure(91.0f, 48000));
    assert(!spatializer.configure(-91.0f, 48000));
    assert(!spatializer.configure(NAN, 48000));
    assert(!spatializer.configure(0.0f, 7999));
    assert(!spatializer.configure(0.0f, 192001));
    assert(near(spatializer.azimuthDegrees(), 90.0f));
    assert(spatializer.sampleRate() == 192000);

    // Reset clears delay history; non-finite input is safely silenced.
    spatializer.reset();
    out = spatializer.process(NAN);
    assert(near(out.left, 0.0f));
    assert(near(out.right, 0.0f));
    out = spatializer.process(0.0f);
    assert(near(out.left, 0.0f));
    assert(near(out.right, 0.0f));

    std::cout << "Premium Audio spatial audio tests passed\n";
    return 0;
}
