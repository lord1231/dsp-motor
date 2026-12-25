#include "../main/cpp/eq_algorithms.h"
#include <cassert>
#include <cmath>
#include <complex>
#include <iostream>
#include <stdexcept>
#include <vector>

using namespace sonic::eq;

static bool near(double a, double b, double tolerance) {
    return std::abs(a - b) <= tolerance;
}

int main() {
    // RBJ peaking EQ: center gain is the requested +6 dB.
    Biquad peak;
    peak.configure(FilterType::Peak, 48000.0, 1000.0, 1.0, 6.0);
    std::vector<double> impulse(48000, 0.0);
    impulse[0] = 1.0;
    std::complex<double> response(0.0, 0.0);
    for (std::size_t n = 0; n < impulse.size(); ++n) {
        response += peak.process(impulse[n]) *
            std::polar(1.0, -2.0 * sonic::eq::kPi * 1000.0 * n / 48000.0);
    }
    assert(near(20.0 * std::log10(std::abs(response)), 6.0, 0.02));

    // Invalid filter parameters must fail during configuration, not audio processing.
    bool invalidRejected = false;
    try { (void)designRbj(FilterType::Peak, 48000.0, 24000.0); }
    catch (const std::invalid_argument&) { invalidRejected = true; }
    assert(invalidRejected);

    // IIR cascade preserves unity when sections are default/unconfigured.
    IirCascade cascade(2);
    assert(near(cascade.process(0.25), 0.25, 1e-12));

    // FFT round-trip.
    std::vector<std::complex<double>> spectrum(8);
    for (std::size_t i = 0; i < spectrum.size(); ++i) spectrum[i] = {double(i), 0.0};
    const auto original = spectrum;
    Fft::transform(spectrum);
    Fft::transform(spectrum, true);
    for (std::size_t i = 0; i < spectrum.size(); ++i)
        assert(std::abs(spectrum[i] - original[i]) < 1e-10);

    // RMS of a constant full-scale signal settles at 1.0 (0 dBFS).
    RmsMeter meter(4);
    for (int i = 0; i < 8; ++i) meter.process(1.0);
    assert(near(meter.value(), 1.0, 1e-12));
    assert(near(meter.dbfs(), 0.0, 1e-12));

    // Symmetric FIR has known group delay and finite impulse response.
    auto fir = LinearPhaseFir::lowPass(48000.0, 1000.0, 31);
    assert(fir.latencySamples() == 15);
    double first = fir.process(1.0);
    assert(std::isfinite(first));
    fir.reset();
    assert(near(fir.process(0.0), 0.0, 1e-15));

    std::cout << "All EQ DSP algorithm tests passed\n";
    return 0;
}
