package com.ornek.dsp

import android.content.Context
import java.io.File

class SpatialProcessor {
    companion object {
        private val libraryLoaded: Boolean = try { System.loadLibrary("dsp_motor"); true } catch (_: UnsatisfiedLinkError) { false }
    }
    private external fun nativeInit(assetPath: String): Boolean
    private external fun nativeSetDirection(azimuth: Float, elevation: Float)
    external fun nativeProcess(input: FloatArray, output: FloatArray, frames: Int, azimuth: Float, elevation: Float)
    private external fun nativeReady(): Boolean

    @Volatile private var isReady = false
    fun initialize(context: Context): Boolean {
        if (!libraryLoaded) return false
        val output = File(context.filesDir, "kemar_optimized.bin")
        return try {
            context.assets.open("hrtf/kemar_optimized.bin").use { input ->
                output.outputStream().use { dest -> input.copyTo(dest) }
            }
            isReady = nativeInit(output.absolutePath) && nativeReady()
            isReady
        } catch (_: Exception) { isReady = false; false }
    }
    fun setDirection(azimuth: Float, elevation: Float) {
        if (isReady && libraryLoaded) nativeSetDirection(azimuth.coerceIn(-180f, 180f), elevation.coerceIn(-90f, 90f))
    }
    fun processBlock(input: FloatArray, output: FloatArray, frames: Int, azimuth: Float, elevation: Float) {
        require(frames >= 0 && input.size >= frames * 2 && output.size >= frames * 2)
        if (isReady) nativeProcess(input, output, frames, azimuth, elevation)
        else input.copyInto(output, endIndex = frames * 2)
    }
    fun isAvailable() = isReady
}
