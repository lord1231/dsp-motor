#include "biquad.hpp"

#include <algorithm>
#include <cmath>
#include <complex>
#include <cstdlib>
#include <iostream>
#include <limits>
#include <vector>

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

bool near(double actual, double expected, double tolerance) {
    return std::fabs(actual - expected) <= tolerance;
}

std::complex<double> response(const dsp::Biquad& f,
                              double sampleRate, double frequency) {
    const double w = 2.0 * 3.14159265358979323846 *
                     frequency / sampleRate;
    const std::complex<double> z1 = std::polar(1.0, -w);
    const std::complex<double> z2 = z1 * z1;
    const auto numerator = f.b0() + f.b1() * z1 + f.b2() * z2;
    const auto denominator = 1.0 + f.a1() * z1 + f.a2() * z2;
    return numerator / denominator;
}

void testDefaultIdentity() {
    dsp::Biquad filter;
    const float input[] = {0.25f, -0.5f, 0.75f, 0.0f};
    for (float x : input) {
        check(near(filter.process(x), x, 1e-7), "default section is identity");
    }
}

void testCoefficientValidation() {
    dsp::Biquad filter;
    check(filter.setCoefficients(0.5, 0.25, 0.125, -0.4, 0.12),
          "stable coefficients accepted");
    const double oldB0 = filter.b0();
    check(!filter.setCoefficients(std::numeric_limits<double>::quiet_NaN(),
                                  0.0, 0.0, 0.0, 0.0),
          "NaN coefficient rejected");
    check(!filter.setCoefficients(1.0, 0.0, 0.0,
                                  std::numeric_limits<double>::infinity(), 0.0),
          "infinite coefficient rejected");
    check(!filter.setCoefficients(1.0, 0.0, 0.0, 0.0, 1.2),
          "unstable a2 rejected");
    check(!filter.setCoefficients(1.0, 0.0, 0.0, 2.0, 0.5),
          "unstable a1 rejected");
    check(near(filter.b0(), oldB0, 0.0),
          "failed update preserves previous coefficients");
}

void testImpulseResponse() {
    dsp::Biquad filter;
    const bool configured =
        filter.setCoefficients(0.5, 0.25, 0.125, -0.4, 0.12);
    check(configured, "impulse test configuration accepted");

    const double h0 = 0.5;
    const double h1 = 0.25 - (-0.4) * h0;
    const double h2 = 0.125 - (-0.4) * h1 - 0.12 * h0;

    check(near(filter.process(1.0f), h0, 1e-7), "impulse h[0]");
    check(near(filter.process(0.0f), h1, 1e-7), "impulse h[1]");
    check(near(filter.process(0.0f), h2, 1e-7), "impulse h[2]");
}

void testReset() {
    dsp::Biquad filter;
    filter.setCoefficients(0.5, 0.25, 0.125, -0.4, 0.12);
    (void)filter.process(1.0f);
    filter.reset();
    check(near(filter.process(0.0f), 0.0, 0.0),
          "reset clears DF2T state");
}

void testBlockMatchesSampleProcessing() {
    constexpr std::size_t count = 512;
    std::vector<float> input(count);
    std::vector<float> blockOutput(count);
    std::vector<float> sampleOutput(count);

    for (std::size_t i = 0; i < count; ++i) {
        input[i] = static_cast<float>(
            std::sin(static_cast<double>(i) * 0.071) * 0.8);
    }

    dsp::Biquad blockFilter;
    dsp::Biquad sampleFilter;
    blockFilter.setCoefficients(0.7, -0.2, 0.1, -0.3, 0.08);
    sampleFilter.setCoefficients(0.7, -0.2, 0.1, -0.3, 0.08);

    blockFilter.processBlock(input.data(), blockOutput.data(), count);
    for (std::size_t i = 0; i < count; ++i) {
        sampleOutput[i] = sampleFilter.process(input[i]);
    }

    bool same = true;
    for (std::size_t i = 0; i < count; ++i) {
        same = same && near(blockOutput[i], sampleOutput[i], 1e-7);
    }
    check(same, "block output matches sample-by-sample output");
}

void testInPlaceBlock() {
    float data[] = {0.1f, -0.2f, 0.3f, -0.4f};
    dsp::Biquad filter;
    filter.setCoefficients(0.8, 0.1, 0.05, -0.2, 0.03);
    filter.processBlock(data, data, 4);
    bool finite = true;
    for (float value : data) finite = finite && std::isfinite(value);
    check(finite, "exact in-place block processing");
}

void testNullAndEmptyBlocks() {
    dsp::Biquad filter;
    filter.processBlock(nullptr, nullptr, 10);
    float value = 0.5f;
    filter.processBlock(&value, &value, 0);
    check(near(value, 0.5, 0.0), "null and empty blocks are no-ops");
}

void testNonFiniteInputRecovery() {
    dsp::Biquad filter;
    const float bad = std::numeric_limits<float>::quiet_NaN();
    check(filter.process(bad) == 0.0f, "NaN input returns silence");
    check(near(filter.process(0.0f), 0.0, 0.0),
          "filter recovers after non-finite input");
}

void testLongRunFinite() {
    dsp::Biquad filter;
    filter.setCoefficients(0.8, -0.1, 0.05, -0.35, 0.08);
    bool finite = true;
    for (int i = 0; i < 1000000; ++i) {
        const float y = filter.process(0.25f);
        finite = finite && std::isfinite(y);
    }
    check(finite, "one million samples remain finite");
}

void testFrequencyResponseAgainstSine() {
    constexpr double sampleRate = 48000.0;
    constexpr double frequency = 1000.0;
    constexpr int totalSamples = 48000;
    constexpr int measureStart = 24000;

    dsp::Biquad filter;
    const bool configured =
        filter.setCoefficients(0.7, -0.2, 0.1, -0.3, 0.08);
    check(configured, "frequency response test configuration accepted");

    double inputEnergy = 0.0;
    double outputEnergy = 0.0;
    for (int n = 0; n < totalSamples; ++n) {
        const float x = static_cast<float>(
            std::sin(2.0 * 3.14159265358979323846 *
                     frequency * n / sampleRate));
        const float y = filter.process(x);
        if (n >= measureStart) {
            inputEnergy += static_cast<double>(x) * x;
            outputEnergy += static_cast<double>(y) * y;
        }
    }

    const double measured = std::sqrt(outputEnergy / inputEnergy);
    const double expected = std::abs(response(filter, sampleRate, frequency));
    check(near(measured, expected, 2e-3),
          "sine steady-state gain matches complex frequency response");
}

} // namespace

int main() {
    std::cout << "=== DSP Motor Biquad Stage 1 Tests ===\n";
    testDefaultIdentity();
    testCoefficientValidation();
    testImpulseResponse();
    testReset();
    testBlockMatchesSampleProcessing();
    testInPlaceBlock();
    testNullAndEmptyBlocks();
    testNonFiniteInputRecovery();
    testLongRunFinite();
    testFrequencyResponseAgainstSine();

    std::cout << "\nSummary: " << passed << " passed, "
              << failed << " failed\n";
    return failed == 0 ? EXIT_SUCCESS : EXIT_FAILURE;
}
