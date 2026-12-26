#include "premium_virtual_surround.h"

#include <cassert>
#include <cmath>
#include <iostream>

using sonic::premium_audio::VirtualSurround;
using sonic::premium_audio::VirtualSurroundFrame;

static bool near(float a, float b, float tolerance = 1.0e-5f) {
    return std::abs(a - b) <= tolerance;
}

int main() {
    VirtualSurround surround;

    // Default amount is zero: transparent stereo pass-through.
    auto out = surround.process({0.25f, -0.5f});
    assert(near(out.left, 0.25f));
    assert(near(out.right, -0.5f));

    // Explicit zero amount remains transparent.
    assert(surround.configure(0.0f));
    out = surround.process({0.4f, -0.2f});
    assert(near(out.left, 0.4f));
    assert(near(out.right, -0.2f));

    // A nonzero amount produces different left/right ambience from a mono
    // input while keeping output finite.
    assert(surround.configure(0.25f));
    bool channelsDiffer = false;
    for (int i = 0; i < 64; ++i) {
        const float sample = (i == 0) ? 1.0f : 0.0f;
        out = surround.process({sample, sample});
        assert(std::isfinite(out.left));
        assert(std::isfinite(out.right));
        if (std::abs(out.left - out.right) > 1.0e-6f) channelsDiffer = true;
    }
    assert(channelsDiffer);

    // Reset clears the filter history; repeated impulse response is identical.
    surround.reset();
    VirtualSurround reference;
    assert(reference.configure(0.25f));
    for (int i = 0; i < 16; ++i) {
        const float sample = (i == 0) ? 1.0f : 0.0f;
        const auto resetOut = surround.process({sample, sample});
        const auto referenceOut = reference.process({sample, sample});
        assert(near(resetOut.left, referenceOut.left));
        assert(near(resetOut.right, referenceOut.right));
    }

    // Output gain is applied equally after the effect.
    assert(surround.configure(0.0f, 0.5f));
    out = surround.process({0.4f, -0.2f});
    assert(near(out.left, 0.2f));
    assert(near(out.right, -0.1f));

    // Invalid parameters are rejected without changing valid settings.
    assert(!surround.configure(-0.01f));
    assert(!surround.configure(0.36f));
    assert(!surround.configure(0.1f, 1.01f));
    assert(!surround.configure(NAN, 1.0f));
    assert(near(surround.amount(), 0.0f));
    assert(near(surround.outputGain(), 0.5f));

    std::cout << "Premium Audio virtual surround tests passed\n";
    return 0;
}
