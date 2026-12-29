package com.ornek.dsp

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Process
import java.io.Closeable
import java.util.Random
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.sin

/**
 * Self-contained headphone audition path for spatial test tones.
 *
 * It deliberately does not modify DspService, Android AudioEffect instances,
 * or audio produced by other applications.
 */
class SpatialAudioProcessor(
    private val spatial: SpatialProcessor = SpatialProcessor()
) : Closeable {
    enum class Signal { STOPPED, TONE_440_HZ, PINK_NOISE }

    companion object {
        const val SAMPLE_RATE = 48_000
        private const val BLOCK_FRAMES = 256
        private const val AMPLITUDE = 0.16f
    }

    private val running = AtomicBoolean(false)
    private val closed = AtomicBoolean(false)
    private val positionExecutor = Executors.newSingleThreadExecutor { task ->
        Thread(task, "HRTF-Position").apply { isDaemon = true }
    }

    @Volatile private var signal = Signal.STOPPED
    @Volatile private var bypass = false
    @Volatile private var lastError: String? = null

    private var audioTrack: AudioTrack? = null
    private var playbackThread: Thread? = null

    val isReady: Boolean get() = spatial.isReady
    val currentSignal: Signal get() = signal
    val error: String? get() = lastError

    fun initialize(context: android.content.Context): Boolean {
        check(!closed.get()) { "SpatialAudioProcessor kapatıldı" }
        return spatial.initialize(context)
    }

    fun setPosition(azimuth: Float, elevation: Float, onResult: ((Boolean) -> Unit)? = null) {
        if (!isReady || closed.get()) {
            onResult?.invoke(false)
            return
        }
        positionExecutor.execute {
            val result = try {
                spatial.setPosition(azimuth, elevation)
            } catch (_: RuntimeException) {
                false
            }
            onResult?.invoke(result)
        }
    }

    fun setBypass(enabled: Boolean) {
        bypass = enabled
    }

    @Synchronized
    fun startTone() = start(Signal.TONE_440_HZ)

    @Synchronized
    fun startPinkNoise() = start(Signal.PINK_NOISE)

    @Synchronized
    private fun start(nextSignal: Signal) {
        check(!closed.get()) { "SpatialAudioProcessor kapatıldı" }
        check(isReady) { "HRTF motoru hazır değil" }
        stopLocked()

        val minBytes = AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_FLOAT
        )
        require(minBytes > 0) { "Bu cihaz 48 kHz float stereo çıkışı desteklemiyor" }

        val bufferBytes = maxOf(minBytes, BLOCK_FRAMES * 2 * Float.SIZE_BYTES * 8)
        val format = AudioFormat.Builder()
            .setSampleRate(SAMPLE_RATE)
            .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
            .build()
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()

        val track = AudioTrack.Builder()
            .setAudioAttributes(attributes)
            .setAudioFormat(format)
            .setBufferSizeInBytes(bufferBytes)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        if (track.state != AudioTrack.STATE_INITIALIZED) {
            track.release()
            throw IllegalStateException("AudioTrack başlatılamadı")
        }

        audioTrack = track
        signal = nextSignal
        running.set(true)
        track.play()

        playbackThread = Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
            renderLoop(track, nextSignal)
        }, "HRTF-Audio").apply {
            isDaemon = true
            start()
        }
    }

    @Synchronized
    fun stop() {
        stopLocked()
    }

    private fun stopLocked() {
        running.set(false)
        val thread = playbackThread
        playbackThread = null
        if (thread != null && thread !== Thread.currentThread()) {
            try {
                thread.join(700)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
            }
        }

        val track = audioTrack
        audioTrack = null
        if (track != null) {
            try {
                track.pause()
                track.flush()
            } catch (_: IllegalStateException) {
                // Track may already have stopped after an output-device error.
            } finally {
                track.release()
            }
        }
        signal = Signal.STOPPED
    }

    private fun renderLoop(track: AudioTrack, mode: Signal) {
        val input = FloatArray(BLOCK_FRAMES * 2)
        val output = FloatArray(BLOCK_FRAMES * 2)
        val random = Random()
        var phase = 0.0
        var pink0 = 0.0f
        var pink1 = 0.0f
        var pink2 = 0.0f
        var pink3 = 0.0f
        var pink4 = 0.0f
        var pink5 = 0.0f
        var pink6 = 0.0f

        try {
            while (running.get()) {
                for (frame in 0 until BLOCK_FRAMES) {
                    val mono = when (mode) {
                        Signal.TONE_440_HZ -> {
                            val sample = (sin(phase) * AMPLITUDE).toFloat()
                            phase += 2.0 * PI * 440.0 / SAMPLE_RATE
                            if (phase >= 2.0 * PI) phase -= 2.0 * PI
                            sample
                        }
                        Signal.PINK_NOISE -> {
                            val white = (random.nextFloat() * 2.0f - 1.0f)
                            pink0 = 0.99886f * pink0 + white * 0.0555179f
                            pink1 = 0.99332f * pink1 + white * 0.0750759f
                            pink2 = 0.96900f * pink2 + white * 0.1538520f
                            pink3 = 0.86650f * pink3 + white * 0.3104856f
                            pink4 = 0.55000f * pink4 + white * 0.5329522f
                            pink5 = -0.7616f * pink5 - white * 0.0168980f
                            val pink = pink0 + pink1 + pink2 + pink3 + pink4 + pink5 +
                                pink6 + white * 0.5362f
                            pink6 = white * 0.115926f
                            pink * (AMPLITUDE * 0.11f)
                        }
                        Signal.STOPPED -> 0.0f
                    }
                    input[frame * 2] = mono
                    input[frame * 2 + 1] = mono
                }

                val buffer = if (!bypass && spatial.process(input, output, BLOCK_FRAMES)) {
                    output
                } else {
                    input
                }

                var offset = 0
                while (running.get() && offset < buffer.size) {
                    val written = track.write(
                        buffer, offset, buffer.size - offset, AudioTrack.WRITE_BLOCKING
                    )
                    if (written < 0) {
                        lastError = "Ses çıkışı hatası: $written"
                        running.set(false)
                        break
                    }
                    if (written == 0) break
                    offset += written
                }
            }
        } catch (error: RuntimeException) {
            lastError = error.message ?: "HRTF ses hattı hatası"
        } finally {
            running.set(false)
        }
    }

    @Synchronized
    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        stopLocked()
        positionExecutor.shutdownNow()
        spatial.close()
    }
}
