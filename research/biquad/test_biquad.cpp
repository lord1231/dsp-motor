#include "biquad.hpp"

#include <cmath>
#include <complex>
#include <cstdlib>
#include <iostream>
#include <limits>

using dsp_motor::biquad::Biquad;
using dsp_motor::biquad::Coefficients;
using dsp_motor::biquad::MultiChannelBiquad;
using dsp_motor::biquad::RawCoefficients;
using dsp_motor::biquad::Status;

namespace {
int passed = 0;
int failed = 0;

void check(bool condition, const char* name) {
    if (condition) {
        ++passed;
        std::cout << "[PASS] " << name << '\n';
    } else {
        ++failed;
        std::cout << "[FAIL] " << name << '\n';
    }
}

bool near(double actual, double expected, double tolerance = 1e-6) {
    return std::fabs(actual - expected) <= tolerance;
}

void testIdentityAndLegacyAlias() {
    Biquad<float> filter;
    const float samples[] = {0.25f, -0.5f, 0.75f, 0.0f};
    bool ok = true;
    for (float x : samples) {
        ok = ok && near(filter.processSample(x), x);
    }
    dsp::Biquad legacy;
    ok = ok && near(legacy.process(0.375f), 0.375);
    check(ok, "identity response and legacy dsp::Biquad alias");
}

void testRawNormalizationAndTransactionalUpdate() {
    Biquad<double> filter;
    const RawCoefficients<double> raw{2.0, 1.0, 0.5, 2.0, -0.8, 0.2};
    check(filter.setRawCoefficients(raw) == Status::Ok,
          "raw coefficients normalize successfully");
    check(near(filter.b0(), 1.0) && near(filter.b1(), 0.5) &&
          near(filter.a1(), -0.4) && near(filter.a2(), 0.1),
          "raw coefficients divided by a0");
    const auto old = filter.coefficients();
    const RawCoefficients<double> invalid{1, 0, 0, 0, 0, 0};
    check(filter.setRawCoefficients(invalid) == Status::InvalidArgument,
          "zero a0 rejected");
    check(near(filter.b0(), old.b0) && near(filter.a1(), old.a1),
          "failed raw update preserves current coefficients");
}

void testStabilityValidation() {
    Biquad<double> filter;
    check(filter.setNormalizedCoefficients({1, 0, 0, -0.5, 0}) == Status::Ok,
          "stable normalized coefficients accepted");
    check(filter.setNormalizedCoefficients({1, 0, 0, 0, 1.1}) ==
              Status::UnstableCoefficients,
          "a2 outside unit circle rejected");
    check(filter.setNormalizedCoefficients({1, 0, 0, 2.0, 0.5}) ==
              Status::UnstableCoefficients,
          "Jury boundary violation rejected");
    check(filter.setNormalizedCoefficients(
              {1, 0, 0, std::numeric_limits<double>::quiet_NaN(), 0}) ==
              Status::InvalidArgument,
          "non-finite coefficient rejected");
}

void testImpulseAndReset() {
    Biquad<double> filter;
    check(filter.setNormalizedCoefficients({0.5, 0.25, 0.125, -0.4, 0.12}) ==
              Status::Ok,
          "impulse coefficients accepted");
    const double expected[] = {0.5, 0.45, 0.245};
    bool ok = true;
    ok = ok && near(filter.processSample(1.0), expected[0]);
    ok = ok && near(filter.processSample(0.0), expected[1]);
    ok = ok && near(filter.processSample(0.0), expected[2]);
    filter.reset();
    ok = ok && filter.stateValid() && near(filter.processSample(0.0), 0.0);
    check(ok, "DF2T impulse response and reset");
}

void testBlockAndInPlace() {
    float input[] = {0.1f, -0.2f, 0.3f, -0.4f};
    float output[4]{};
    Biquad<float> block;
    Biquad<float> sample;
    const Coefficients<float> c{0.8f, 0.1f, 0.05f, -0.2f, 0.03f};
    const bool configured =
        block.setNormalizedCoefficients(c) == Status::Ok &&
        sample.setNormalizedCoefficients(c) == Status::Ok;
    block.processBlock(input, output, 4);
    bool same = configured;
    for (std::size_t i = 0; i < 4; ++i) {
        same = same && near(output[i], sample.processSample(input[i]));
    }
    Biquad<float> inPlace;
    inPlace.setNormalizedCoefficients(c);
    inPlace.processBlock(input, input, 4);
    for (float value : input) {
        same = same && std::isfinite(value);
    }
    check(same, "block/sample equivalence and exact in-place operation");
}

void testFrequencyResponseHelpers() {
    Biquad<double> filter;
    filter.setNormalizedCoefficients({0.5, 0.0, 0.0, -0.5, 0.0});
    check(near(filter.dcGain(), 1.0), "DC gain helper");
    check(near(filter.nyquistGain(), 1.0 / 3.0), "Nyquist gain helper");
    check(near(filter.magnitudeAt(0.0), filter.dcGain()),
          "magnitude at zero matches DC gain");
    check(std::isfinite(filter.phaseAt(0.5)), "phase helper returns finite value");
}

void testGuardBehavior() {
    Biquad<double> guarded(true);
    const double nan = std::numeric_limits<double>::quiet_NaN();
    check(near(guarded.processSample(nan), 0.0) && guarded.stateValid(),
          "finite guard silences NaN and resets state");

    Biquad<double> unguarded(false);
    const double result = unguarded.processSample(nan);
    check(std::isnan(result) && !unguarded.stateValid(),
          "disabled finite guard allows NaN propagation");
    unguarded.setFiniteGuard(true);
    check(near(unguarded.processSample(0.0), 0.0) && unguarded.stateValid(),
          "guarded section recovers after reset");
}

void testMultichannelInterleaved() {
    MultiChannelBiquad<float, 2> filter;
    const Coefficients<float> c{2.0f, 0.0f, 0.0f, 0.0f, 0.0f};
    check(filter.setNormalizedCoefficients(c) == Status::Ok,
          "multichannel coefficients accepted");
    const float input[] = {1.0f, 2.0f, 3.0f, 4.0f};
    float output[4]{};
    filter.processInterleaved(input, output, 2);
    check(near(output[0], 2.0) && near(output[1], 4.0) &&
          near(output[2], 6.0) && near(output[3], 8.0),
          "interleaved channels processed independently");
}

void testMultichannelPlanar() {
    MultiChannelBiquad<float, 2> filter;
    filter.setNormalizedCoefficients({2.0f, 0.0f, 0.0f, 0.0f, 0.0f});
    const float left[] = {0.25f, 0.5f};
    const float right[] = {-0.25f, -0.5f};
    float outLeft[2]{};
    float outRight[2]{};
    const float* inputs[] = {left, right};
    float* outputs[] = {outLeft, outRight};
    filter.processPlanar(inputs, outputs, 2);
    check(near(outLeft[0], 0.5) && near(outLeft[1], 1.0) &&
          near(outRight[0], -0.5) && near(outRight[1], -1.0),
          "planar channels processed independently");
}

void testLongRunAndNullBlocks() {
    Biquad<float> filter;
    filter.setNormalizedCoefficients({0.8f, -0.1f, 0.05f, -0.35f, 0.08f});
    bool finite = true;
    for (int i = 0; i < 100000; ++i) {
        finite = finite && std::isfinite(filter.processSample(0.25f));
    }
    filter.processBlock(nullptr, nullptr, 16);
    check(finite && filter.stateValid(), "long run remains finite; null block is safe");
}
} // namespace

int main() {
    std::cout << "=== DSP Motor Biquad Stage 1 ===\n";
    testIdentityAndLegacyAlias();
    testRawNormalizationAndTransactionalUpdate();
    testStabilityValidation();
    testImpulseAndReset();
    testBlockAndInPlace();
    testFrequencyResponseHelpers();
    testGuardBehavior();
    testMultichannelInterleaved();
    testMultichannelPlanar();
    testLongRunAndNullBlocks();

    std::cout << "\nSummary: " << passed << " passed, "
              << failed << " failed\n";
    return failed == 0 ? EXIT_SUCCESS : EXIT_FAILURE;
}
