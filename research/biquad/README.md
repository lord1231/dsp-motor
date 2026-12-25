# Biquad Filter — Stage 1

## Scope
Portable, header-only C++17 second-order IIR section using Direct Form II Transposed (DF2T). This remains isolated research/DSP-core code and is not connected to the Android application or live PCM path.

## Files
- \`biquad.hpp\`: coefficient models, single-channel filter, fixed-count multichannel filter.
- \`test_biquad.cpp\`: standalone test executable without an external test framework.

## Coefficient conventions
Normalized coefficients represent:

\`H(z) = (b0 + b1 z^-1 + b2 z^-2) / (1 + a1 z^-1 + a2 z^-2)\`

\`RawCoefficients<T>\` stores \`b0,b1,b2,a0,a1,a2\`; raw coefficients are divided by \`a0\` after checking that it is finite and non-zero. \`Coefficients<T>\` stores normalized \`b0,b1,b2,a1,a2\`.

## Stability
The denominator is accepted only when the strict second-order Jury conditions hold with the requested numerical margin:
- \`abs(a2) < 1 - epsilon\`
- \`1 + a1 + a2 > epsilon\`
- \`1 - a1 + a2 > epsilon\`

The default margin is 16 machine epsilons for the selected floating-point type. The absolute-value condition is important; checking only \`1-a2\` is insufficient.

## Processing
- \`Biquad<T>\` supports \`float\`, \`double\`, and \`long double\`.
- DF2T state is held in the selected type.
- The original `dsp::Biquad` API remains available through a compatibility adapter that retains double-precision coefficients/state and float PCM buffers.
- Finite-value guarding is enabled by default and can be disabled with \`setFiniteGuard(false)\`.
- With guarding enabled, non-finite input/output/state resets the section and returns zero for that sample.
- \`processBlock\` supports exact in-place operation. Partial overlap is unsupported.
- \`MultiChannelBiquad<T, N>\` maintains independent per-channel states and supports interleaved and planar buffers.
- No allocation, locks, or exceptions are used in the processing path.
- Instances are not thread-safe. A filter instance must be owned by one processing thread; coefficient changes must be handed off by an upper layer.

## Frequency response
\`magnitudeAt(omega)\` and \`phaseAt(omega)\` use angular frequency in radians/sample, where \`omega\` is in [0, pi]. \`dcGain()\` and \`nyquistGain()\` provide the endpoint gains.

## Build and run
From this directory:

\`\`\`sh
c++ -std=c++17 -O2 -Wall -Wextra -Wpedantic test_biquad.cpp -o test_biquad
./test_biquad
\`\`\`

For stricter diagnostics:

\`\`\`sh
c++ -std=c++17 -O2 -Wall -Wextra -Wpedantic -Wconversion -Wshadow test_biquad.cpp -o test_biquad
\`\`\`

## Verification status
This branch contains source and tests only. Do not treat the stage as runtime-verified until the test executable has been built and run in the target environment. No Android NDK or ARM64 performance result is claimed here.

## Integration boundary
No Android UI, service, JNI, manifest, Gradle, APK, or live audio routing files are changed. RBJ coefficient design remains a separate subsequent stage.
