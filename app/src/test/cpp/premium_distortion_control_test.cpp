#include "premium_distortion_control.h"

#include <cassert>
#include <cmath>
#include <iostream>

using sonic::premium_audio::DistortionController;

static bool near(float a, float b, float tolerance = 1.0e-5f) {
    return std::abs(a - b) <= tolerance;
}

int main() {
    DistortionController controller(48000);

    // Zero drive is transparent at all finite levels.
    for (int i = -100; i <= 100; ++i) {
        const float input = static_cast<float>(i) * 0.02f;
        assert(near(controller.process(input), input));
    }

    // Below threshold, processing remains linear; above it, peaks are shaped.
    assert(controller.configure(0.8f, 3.0f));
    assert(near(controller.process(0.4f), 0.4f));
    const float shapedPositive = controller.process(1.2f);
    const float shapedNegative = controller.process(-1.2f);
    assert(std::isfinite(shapedPositive));
    assert(near(shapedPositive, -shapedNegative));
    assert(shapedPositive < 1.2f);
    assert(shapedPositive > 0.0f);

    // Stronger drive increases peak attenuation while remaining bounded.
    assert(controller.configure(0.8f, 6.0f));
    const float stronger = controller.process(1.2f);
    assert(stronger < shapedPositive);
    assert(stronger <= 0.8f + 1.0e-5f);

    // Output gain is applied after the shaping stage.
    assert(controller.configure(0.8f, 3.0f, 0.5f));
    const float halfLevel = controller.process(1.2f);
    assert(near(halfLevel, shapedPositive * 0.5f));

    // Non-finite samples are silenced.
    assert(near(controller.process(NAN), 0.0f));
    assert(near(controller.process(INFINITY), 0.0f));

    // Invalid configuration is rejected without mutating active parameters.
    assert(!controller.configure(0.05f, 1.0f));
    assert(!controller.configure(1.1f, 1.0f));
    assert(!controller.configure(0.8f, -0.1f));
    assert(!controller.configure(0.8f, 8.1f));
    assert(!controller.configure(0.8f, 1.0f, 2.1f));
    assert(!controller.configure(NAN, 1.0f));
    assert(near(controller.threshold(), 0.8f));
    assert(near(controller.drive(), 3.0f));
    assert(near(controller.outputGain(), 0.5f));

    assert(controller.setSampleRate(96000));
    assert(controller.sampleRate() == 96000);
    assert(!controller.setSampleRate(7999));
    assert(!controller.setSampleRate(192001));

    std::cout << "Premium Audio distortion control tests passed\n";
    return 0;
}
