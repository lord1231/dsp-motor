package com.ornek.dsp

/** C++ zinciri: 3 bant kompresör ve yankı. Tek iş parçacığından kullanılır. */
object NativeChain {
    init { System.loadLibrary("dsp_motor_chain") }

    external fun create(sampleRate: Int): Long
    external fun destroy(handle: Long)
    external fun setCompressor(handle: Long, band: Int, threshold: Float, ratio: Float,
                               attack: Float, release: Float, knee: Float, makeup: Float)
    external fun setReverb(handle: Long, preDelay: Float, rt60: Float, diffusion: Float, mix: Float)
    external fun process(handle: Long, buffer: FloatArray, frames: Int)
}
