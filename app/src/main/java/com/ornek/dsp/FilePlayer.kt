package com.ornek.dsp

import android.content.Context
import android.media.*
import android.net.Uri
import java.nio.ByteOrder

/** Zincir ayarları; arayüz değiştirir, ses iş parçacığı okur. */
class ChainSettings(val values: Map<String, Int>)

/** Dosyayı çözer, native zincirden geçirir ve çalar. */
class FilePlayer(
    private val context: Context,
    private val uri: Uri,
    @Volatile var settings: ChainSettings,
    private val onEnd: (String?) -> Unit
) : Thread("file-player") {
    @Volatile private var stopped = false
    private var handle = 0L
    private var track: AudioTrack? = null
    private var rate = 0
    private var applied: ChainSettings? = null

    fun finish() { stopped = true }

    override fun run() {
        var error: String? = null
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(context, uri, null)
            val index = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: error("Ses izi bulunamadı")
            extractor.selectTrack(index)
            val format = extractor.getTrackFormat(index)
            val decoder = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
            codec = decoder
            decoder.configure(format, null, null, 0)
            decoder.start()
            decode(extractor, decoder)
        } catch (e: Exception) {
            error = e.message ?: "Dosya çalınamadı"
        } finally {
            codec?.release()
            extractor.release()
            track?.release()
            if (handle != 0L) NativeChain.destroy(handle)
        }
        onEnd(error)
    }

    private fun decode(extractor: MediaExtractor, codec: MediaCodec) {
        val info = MediaCodec.BufferInfo()
        var inputDone = false
        while (!stopped) {
            if (!inputDone) {
                val i = codec.dequeueInputBuffer(10_000)
                if (i >= 0) {
                    val size = extractor.readSampleData(codec.getInputBuffer(i)!!, 0)
                    if (size < 0) {
                        codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputDone = true
                    } else {
                        codec.queueInputBuffer(i, 0, size, extractor.sampleTime, 0)
                        extractor.advance()
                    }
                }
            }
            val o = codec.dequeueOutputBuffer(info, 10_000)
            if (o < 0) continue
            val format = codec.getOutputFormat(o)
            val channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            val isFloat = format.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                format.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
            open(format.getInteger(MediaFormat.KEY_SAMPLE_RATE))
            val bytes = codec.getOutputBuffer(o)!!
            bytes.position(info.offset)
            bytes.limit(info.offset + info.size)
            bytes.order(ByteOrder.nativeOrder())
            val samples = if (isFloat) {
                val view = bytes.asFloatBuffer()
                FloatArray(view.remaining()).also { view.get(it) }
            } else {
                val view = bytes.asShortBuffer()
                FloatArray(view.remaining()) { view.get() / 32768f }
            }
            codec.releaseOutputBuffer(o, false)
            val frames = samples.size / channels
            val stereo = FloatArray(frames * 2) {
                samples[(it / 2) * channels + minOf(it % 2, channels - 1)]
            }
            play(stereo)
            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                // Yankı kuyruğu kesilmesin
                repeat(30) { if (!stopped) play(FloatArray(rate / 5)) }
                track?.stop()
                return
            }
        }
    }

    private fun open(sampleRate: Int) {
        if (sampleRate == rate) return
        track?.release()
        if (handle != 0L) NativeChain.destroy(handle)
        handle = NativeChain.create(sampleRate)
        check(handle != 0L) { "Ses zinciri kurulamadı" }
        rate = sampleRate
        applied = null
        val format = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
            .setSampleRate(sampleRate)
            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
            .build()
        val size = AudioTrack.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_FLOAT) * 2
        track = AudioTrack.Builder().setAudioFormat(format).setBufferSizeInBytes(size).build()
            .also { it.play() }
    }

    private fun play(stereo: FloatArray) {
        if (stereo.isEmpty()) return
        val s = settings
        if (s !== applied) {
            apply(s)
            applied = s
        }
        NativeChain.process(handle, stereo, stereo.size / 2)
        track?.write(stereo, 0, stereo.size, AudioTrack.WRITE_BLOCKING)
    }

    private fun apply(s: ChainSettings) {
        fun v(key: String) = s.values.getValue(key).toFloat()
        for (b in 0..2) {
            NativeChain.setCompressor(handle, b, v("thr$b"), v("ratio$b"), v("att$b"),
                v("rel$b"), 6f, v("gain$b"))
        }
        NativeChain.setReverb(handle, v("pre"), v("rt") / 10f, v("diff") / 100f, v("mix") / 100f)
    }
}
