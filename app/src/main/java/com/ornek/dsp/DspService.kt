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
        val open = PendingIntent.getActivity(this, 0,
            Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 1,
            Intent(this, DspService::class.java).setAction(STOP), PendingIntent.FLAG_IMMUTABLE)
        startForeground(1, Notification.Builder(this, "dsp")
            .setContentTitle("DSP Motor çalışıyor")
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(null, "Durdur", stop).build())
            .build())
        if (intent?.action == STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        return try {
            apply()
            // Yalnızca efekt etkin ve kontrol bizdeyse AÇIK say
            active = dsp?.let { it.hasControl() && it.enabled } == true
            if (!active) {
                Toast.makeText(this, "Ses efekti etkin değil. Başka bir ekolayzır açık olabilir.",
                    Toast.LENGTH_LONG).show()
            }
            START_STICKY
        } catch (e: RuntimeException) {
            Toast.makeText(this, "Ses efekti kurulamadı: ${e.message}", Toast.LENGTH_LONG).show()
            stopSelf()
            START_NOT_STICKY
        }
    }

    private fun apply() {
        val p = getSharedPreferences("eq", MODE_PRIVATE)
        val gains = EqMath.decode(p.getString("gains", null))
        val fx = dsp ?: create().also { dsp = it }
        fx.setInputGainAllChannelsTo(EqMath.inputGain(
            p.getInt("preamp", 0), gains, p.getBoolean("auto", true)))
        for (i in gains.indices) {
            fx.setPreEqBandAllChannelsTo(i,
                DynamicsProcessing.EqBand(true, EqMath.cutoff(i), gains[i].toFloat()))
        }
        val c = Dynamics.comp(p.getInt("comp", 0))
        for (i in Dynamics.CUTOFFS.indices) {
            fx.setMbcBandAllChannelsTo(i, DynamicsProcessing.MbcBand(
                c.on, Dynamics.CUTOFFS[i], Dynamics.ATTACK[i], Dynamics.RELEASE[i],
                c.ratio, c.threshold, 6f, -90f, 1f, 0f, c.makeup))
        }
        fx.setLimiterAllChannelsTo(DynamicsProcessing.Limiter(
            true, p.getBoolean("limiter", true), 0, 1f, 60f, 10f,
            Dynamics.ceiling(p.getInt("ceiling", 0)), 0f))
        fx.enabled = true
    }

    // Oturum 0 = genel ses çıkışı (eski yöntem).
    private fun create(): DynamicsProcessing {
        val config = DynamicsProcessing.Config.Builder(
            DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
            2, true, EqMath.CENTERS.size, true, Dynamics.CUTOFFS.size, false, 0, true
        )
            // Uzun çerçeve: daha iyi bas çözünürlüğü, biraz daha fazla gecikme
            .setPreferredFrameDuration(43f)
            .build()
        val fx = DynamicsProcessing(0, 0, config)
        fx.setControlStatusListener { _, granted -> active = granted }
        return fx
    }

    override fun onDestroy() {
        dsp?.release()
        dsp = null
        active = false
        super.onDestroy()
    }

    companion object {
        const val STOP = "com.ornek.dsp.STOP"
        var active = false
            private set
    }
}
