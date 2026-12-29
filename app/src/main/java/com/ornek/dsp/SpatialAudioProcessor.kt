package com.ornek.dsp

import android.content.Context

/** Isolated facade: it does not replace or modify the existing DspService/EQ chain. */
class SpatialAudioProcessor(context: Context) {
    val processor = SpatialProcessor()
    val initialized: Boolean = processor.initialize(context.applicationContext)
    fun setPosition(azimuthDegrees: Float, elevationDegrees: Float) =
        processor.setDirection(azimuthDegrees, elevationDegrees)
    fun process(inputStereo: FloatArray, outputStereo: FloatArray, frames: Int,
                azimuthDegrees: Float, elevationDegrees: Float) =
        processor.processBlock(inputStereo, outputStereo, frames, azimuthDegrees, elevationDegrees)
}
