package com.ornek.dsp

import android.app.*
import android.content.Intent
import android.media.audiofx.DynamicsProcessing
import android.os.IBinder
import android.widget.Toast

class DspService : Service() {
    private var dsp: DynamicsProcessing? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val channel = NotificationChannel("dsp", "DSP", NotificationManager.IMPORTANCE_LOW)
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        startForeground(1, Notification.Builder(this, "dsp")
            .setContentTitle("DSP Motor çalışıyor")
            .setSmallIcon(android.R.drawable.ic_media_play)
            .build())
        try {
            val fx = dsp ?: create().also { dsp = it }
            val gains = intent?.getFloatArrayExtra("gains") ?: FloatArray(FREQS.size)
            FREQS.forEachIndexed { i, f ->
                fx.setPreEqBandAllChannelsTo(i, DynamicsProcessing.EqBand(true, f, gains[i]))
            }
            fx.enabled = true
        } catch (e: RuntimeException) {
            Toast.makeText(this, "Bu cihaz genel ses efektini desteklemiyor", Toast.LENGTH_LONG).show()
            stopSelf()
        }
        return START_NOT_STICKY
    }

    // Oturum 0 = genel ses çıkışı. Eski (deprecated) bir yöntemdir, her cihazda çalışmaz.
    private fun create(): DynamicsProcessing {
        val config = DynamicsProcessing.Config.Builder(
            DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
            2, true, FREQS.size, false, 0, false, 0, true
        ).build()
        val fx = DynamicsProcessing(0, 0, config)
        // Sınırlayıcı: yükseltmelerde patlamayı azaltır
        fx.setLimiterAllChannelsTo(
            DynamicsProcessing.Limiter(true, true, 0, 1f, 60f, 10f, -2f, 0f))
        return fx
    }

    override fun onDestroy() {
        dsp?.release()
        dsp = null
        super.onDestroy()
    }

    companion object {
        // Her değer, bandın üst kesim frekansıdır (Hz)
        val FREQS = floatArrayOf(100f, 400f, 1500f, 6000f, 20000f)
    }
}
