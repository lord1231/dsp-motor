// Header-only real-time HRIR convolution engine for headphone binaural rendering.
// C++17. Dataset memory is owned by the caller and must outlive this engine.
// No allocation, locks, file I/O, or trigonometry occurs in process().
//
// Dataset layout: hrir[(measurement * 2 + ear) * tapCount + tap],
// ear 0 = left, ear 1 = right. Positions are degrees; azimuth is wrapped
// to [-180, 180]. Call setDataset()/setDirection() off the audio thread.

#pragma once

#include <algorithm>
#include <array>
#include <cmath>
#include <cstddef>
#include <cstdint>
#include <limits>

namespace sonic::spatial {

struct HrtfStereoFrame {
    float left = 0.0f;
    float right = 0.0f;
};

struct HrirDatasetView {
    const float* azimuthDegrees = nullptr;  // measurementCount entries
    const float* elevationDegrees = nullptr; // measurementCount entries
    const float* hrir = nullptr;             // [measurement][2][tapCount]
    std::size_t measurementCount = 0;
    std::size_t tapCount = 0;
    std::uint32_t sampleRate = 0;
};

class HrtfEngine final {
public:
    static constexpr std::size_t kMaxTaps = 512;
    static constexpr std::uint32_t kMinSampleRate = 8000;
    static constexpr std::uint32_t kMaxSampleRate = 192000;

    HrtfEngine() noexcept = default;

    // Dataset storage is not copied. Keep all three input arrays alive while
    // the engine uses them. This function does not perform SOFA/HDF5 parsing.
    bool setDataset(const HrirDatasetView& dataset) noexcept {
        if (dataset.azimuthDegrees == nullptr ||
            dataset.elevationDegrees == nullptr ||
            dataset.hrir == nullptr ||
            dataset.measurementCount == 0 ||
            dataset.tapCount == 0 ||
            dataset.tapCount > kMaxTaps ||
            dataset.sampleRate < kMinSampleRate ||
            dataset.sampleRate > kMaxSampleRate ||
            dataset.measurementCount >
                (std::numeric_limits<std::size_t>::max() / (2 * dataset.tapCount))) {
            return false;
        }

        for (std::size_t i = 0; i < dataset.measurementCount; ++i) {
            if (!std::isfinite(dataset.azimuthDegrees[i]) ||
                !std::isfinite(dataset.elevationDegrees[i])) {
                return false;
            }
        }

        const std::size_t coefficientCount =
            dataset.measurementCount * 2 * dataset.tapCount;
        for (std::size_t i = 0; i < coefficientCount; ++i) {
            if (!std::isfinite(dataset.hrir[i])) {
                return false;
            }
        }

        dataset_ = dataset;
        datasetReady_ = true;
        reset();
        return setDirection(0.0f, 0.0f);
    }

    // Select the nearest elevation plane and blend the two closest azimuth
    // measurements on that plane. Call on a non-audio/control thread.
    bool setDirection(float azimuthDegrees, float elevationDegrees) noexcept {
        if (!datasetReady_ || !std::isfinite(azimuthDegrees) ||
            !std::isfinite(elevationDegrees)) {
            return false;
        }

        const float targetAzimuth = wrapAzimuth(azimuthDegrees);
        float bestElevationDistance = std::numeric_limits<float>::max();

        for (std::size_t i = 0; i < dataset_.measurementCount; ++i) {
            const float d = std::abs(dataset_.elevationDegrees[i] - elevationDegrees);
            if (d < bestElevationDistance) bestElevationDistance = d;
        }

        std::size_t first = dataset_.measurementCount;
        std::size_t second = dataset_.measurementCount;
        float firstDistance = std::numeric_limits<float>::max();
        float secondDistance = std::numeric_limits<float>::max();

        for (std::size_t i = 0; i < dataset_.measurementCount; ++i) {
            if (std::abs(dataset_.elevationDegrees[i] - elevationDegrees) >
                bestElevationDistance + 1.0e-4f) {
                continue;
            }

            const float d = angularDistance(dataset_.azimuthDegrees[i], targetAzimuth);
            if (d < firstDistance) {
                second = first;
                secondDistance = firstDistance;
                first = i;
                firstDistance = d;
            } else if (d < secondDistance) {
                second = i;
                secondDistance = d;
            }
        }

        if (first == dataset_.measurementCount) return false;
        if (second == dataset_.measurementCount || firstDistance < 1.0e-5f) {
            copyMeasurement(first);
        } else {
            // Inverse-distance interpolation is stable for irregular SOFA grids.
            const float invFirst = 1.0f / std::max(firstDistance, 1.0e-5f);
            const float invSecond = 1.0f / std::max(secondDistance, 1.0e-5f);
            const float firstWeight = invFirst / (invFirst + invSecond);
            const float secondWeight = 1.0f - firstWeight;
            blendMeasurements(first, second, firstWeight, secondWeight);
        }

        azimuthDegrees_ = targetAzimuth;
        elevationDegrees_ = elevationDegrees;
        reset();
        return true;
    }

    // Mono input to binaural stereo. The input sample is convolved with the
    // selected left/right HRIRs. Safe for an audio callback after configuration.
    HrtfStereoFrame process(float monoInput) noexcept {
        if (!datasetReady_ || !std::isfinite(monoInput)) return {};

        history_[writePosition_] = monoInput;
        float left = 0.0f;
        float right = 0.0f;
        std::size_t readPosition = writePosition_;

        for (std::size_t tap = 0; tap < activeTapCount_; ++tap) {
            const float sample = history_[readPosition];
            left += activeLeft_[tap] * sample;
            right += activeRight_[tap] * sample;
            readPosition = (readPosition == 0) ? activeTapCount_ - 1
                                               : readPosition - 1;
        }

        ++writePosition_;
        if (writePosition_ >= activeTapCount_) writePosition_ = 0;
        return {left, right};
    }

    void reset() noexcept {
        history_.fill(0.0f);
        writePosition_ = 0;
    }

    bool isReady() const noexcept { return datasetReady_; }
    std::size_t tapCount() const noexcept { return activeTapCount_; }
    std::uint32_t sampleRate() const noexcept {
        return datasetReady_ ? dataset_.sampleRate : 0;
    }
    float azimuthDegrees() const noexcept { return azimuthDegrees_; }
    float elevationDegrees() const noexcept { return elevationDegrees_; }

private:
    static float wrapAzimuth(float degrees) noexcept {
        float wrapped = std::fmod(degrees + 180.0f, 360.0f);
        if (wrapped < 0.0f) wrapped += 360.0f;
        return wrapped - 180.0f;
    }

    static float angularDistance(float a, float b) noexcept {
        return std::abs(wrapAzimuth(a - b));
    }

    void copyMeasurement(std::size_t measurement) noexcept {
        const std::size_t base = measurement * 2 * dataset_.tapCount;
        for (std::size_t tap = 0; tap < dataset_.tapCount; ++tap) {
            activeLeft_[tap] = dataset_.hrir[base + tap];
            activeRight_[tap] = dataset_.hrir[base + dataset_.tapCount + tap];
        }
        activeTapCount_ = dataset_.tapCount;
    }

    void blendMeasurements(std::size_t first, std::size_t second,
                           float firstWeight, float secondWeight) noexcept {
        const std::size_t firstBase = first * 2 * dataset_.tapCount;
        const std::size_t secondBase = second * 2 * dataset_.tapCount;
        for (std::size_t tap = 0; tap < dataset_.tapCount; ++tap) {
            activeLeft_[tap] =
                dataset_.hrir[firstBase + tap] * firstWeight +
                dataset_.hrir[secondBase + tap] * secondWeight;
            activeRight_[tap] =
                dataset_.hrir[firstBase + dataset_.tapCount + tap] * firstWeight +
                dataset_.hrir[secondBase + dataset_.tapCount + tap] * secondWeight;
        }
        activeTapCount_ = dataset_.tapCount;
    }

    HrirDatasetView dataset_{};
    std::array<float, kMaxTaps> activeLeft_{};
    std::array<float, kMaxTaps> activeRight_{};
    std::array<float, kMaxTaps> history_{};
    std::size_t activeTapCount_ = 0;
    std::size_t writePosition_ = 0;
    float azimuthDegrees_ = 0.0f;
    float elevationDegrees_ = 0.0f;
    bool datasetReady_ = false;
};

} // namespace sonic::spatial
