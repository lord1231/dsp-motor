# Biquad Filter — Stage 1 Implementation Notes

## Scope
This directory contains an isolated C++17 second-order IIR section using Direct Form II Transposed (DF2T). It is research code and is not connected to the Android audio path.

## Files
- `biquad.hpp`: fixed-size, header-only processing section.
- `test_biquad.cpp`: standalone test executable; no external test framework.

## Coefficient convention
Coefficients are expected to be normalized:
`H(z) = (b0 + b1 z^-1 + b2 z^-2) / (1 + a1 z^-1 + a2 z^-2)`.
Coefficient design (RBJ cookbook) is intentionally separate from this processing class.

## Stability
The implementation accepts coefficients only when all strict second-order Jury inequalities hold:
- `abs(a2) < 1`
- `1 + a1 + a2 > 0`
- `1 - a1 + a2 > 0`

## Real-time properties and constraints
- No dynamic allocation or locking in `process()` or `processBlock()`.
- Exact in-place block processing is supported.
- Partially overlapping input/output ranges are unsupported.
- A filter instance is stateful and must not be processed concurrently.
- Coefficient updates must be transferred to the audio thread using a separately designed safe handoff mechanism; this class does not provide cross-thread synchronization.
- Non-finite input or non-finite internal/output values reset the section and return silence for that sample.

## Build and run
From this directory:
```sh
c++ -std=c++17 -O2 -Wall -Wextra -Wpedantic test_biquad.cpp -o test_biquad
./test_biquad
```

## Verification status
The source files have been added to a feature branch. No compiler/test result is claimed by this document. The tests must be built and executed in a C++17 environment, and Android/ARM64 performance must be measured on target hardware before production approval.

## Integration boundary
This code is not wired into `MainActivity`, `DspService`, JNI, the Android manifest, Gradle, or the APK. No existing repository file is modified by this change.
