# MIT KEMAR HRTF asset

The runtime SOFA binary is intentionally not committed by this change because the upstream binary could not be retrieved and verified in this execution environment. Do not replace it with a placeholder file.

## Intended asset

- Filename: `mit_kemar_normal_pinna.sofa`
- Destination: `app/src/main/assets/hrtf/mit_kemar_normal_pinna.sofa`
- Format: SOFA / SimpleFreeFieldHRIR
- Dataset: MIT KEMAR, normal pinna
- Expected source: https://sofacoustics.org/data/database/mit/mit_kemar_normal_pinna.sofa
- Upstream dataset information: https://sound.media.mit.edu/resources/KEMAR.html

## Attribution and usage

The original MIT KEMAR measurements are by Bill Gardner and Keith Martin, MIT Media Lab (1994). MIT states that the data is provided free of charge with no restrictions on use, provided the authors are cited in research or commercial applications.

Required attribution:

> Bill Gardner and Keith Martin, “HRTF Measurements of a KEMAR Dummy-Head Microphone,” MIT Media Lab, 1994.

This dataset is not represented as being under the OSI MIT software license. Preserve the original attribution and usage terms.

## Install and verify

From the repository root, download the SOFA file into this directory:

```sh
curl -fL --retry 3 \
  "https://sofacoustics.org/data/database/mit/mit_kemar_normal_pinna.sofa" \
  -o "app/src/main/assets/hrtf/mit_kemar_normal_pinna.sofa"
file app/src/main/assets/hrtf/mit_kemar_normal_pinna.sofa
```

Before shipping, validate that the file is a readable SOFA/HDF5 SimpleFreeFieldHRIR dataset and record its SHA-256 checksum. Do not assume that reducing angular resolution to 5-degree steps is a safe operation without checking the actual source-position grid and the DSP loader's interpolation requirements.

The source MIT dataset page reports 710 measurement positions at 44.1 kHz. The SOFA asset is intended as a headphone/binaural HRTF reference; this commit does not integrate it into the audio callback or alter existing DSP processing.
