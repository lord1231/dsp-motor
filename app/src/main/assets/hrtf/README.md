# HRTF asset

Expected runtime asset: `kemar_optimized.bin`.

The native loader consumes the compact **HRTF1** container, not raw SOFA/HDF5.
Little-endian header: 8-byte magic `HRTF1\0\0\0`, uint32 sample rate,
uint32 measurement count, uint32 tap count. Each record contains float32
azimuth degrees, float32 elevation degrees, then left and right float32 HRIR
arrays of `tap_count` samples.

Limits: 8–192 kHz, 1–4096 measurements, 1–512 taps. All coefficients must be
finite. The file is loaded and validated during initialization, outside the
audio processing loop.

**Dataset status:** the MIT KEMAR source binary has not yet been obtained and
verified in this repository. A SOFA/HDF5 file cannot simply be renamed to this
extension; it must first be converted to HRTF1. No synthetic placeholder is
shipped as a real KEMAR measurement. Attribute Gardner and Martin / MIT Media
Lab when distributing source measurements and review the source dataset terms.
