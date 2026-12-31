package com.ornek.dsp

import android.app.*
import android.content.Intent
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.audiofx.BassBoost
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.PresetReverb
import android.media.audiofx.Virtualizer
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.widget.Toast

class DspService : Service() {
    private var dsp: DynamicsProcessing? = null
    private var bass: BassBoost? = null
    private var virt: Virtualizer? = null
    private var reverb: PresetReverb? = null
    private val handler = Handler(Looper.getMainLooper())
    private val sleep = Runnable { stopSelf() }
    private var watching = false

    // Bluetooth bağlanıp ayrılınca mikser ayarı yeniden uygulanır
    private val devices = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>) = reapply()
        override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>) = reapply()
    }

    private fun reapply() {
        if (dsp == null) return
        try { apply() } catch (e: RuntimeException) { active = false }
    }

    private fun bluetooth() = getSystemService(AudioManager::class.java)
        .getDevices(AudioManager.GET_DEVICES_OUTPUTS).any {
            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                it.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                it.type == AudioDeviceInfo.TYPE_BLE_SPEAKER
        }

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
        if (intent?.hasExtra("sleep") == true) {
            handler.removeCallbacks(sleep)
            val minutes = intent.getIntExtra("sleep", 0)
            if (minutes > 0) handler.postDelayed(sleep, minutes * 60_000L)
        }
        if (!watching) {
            getSystemService(AudioManager::class.java).registerAudioDeviceCallback(devices, handler)
            watching = true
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
        val mixing = p.getBoolean("mix_on", false) && (!p.getBoolean("mix_bt", false) || bluetooth())
        val total = Mix.combine(gains, Mix.decode(p.getString("mix", null)),
            if (mixing) p.getInt("mix_amount", 100) else 0)
        check(total.size == EqMath.CENTERS.size) {
            "DSP EQ band count mismatch: expected ${EqMath.CENTERS.size}, got ${total.size}"
        }
        val fx = dsp ?: create().also { dsp = it }
        val input = Mix.inputGain(p.getInt("preamp", 0), total, p.getBoolean("auto", true))
        val (left, right) = Extras.balance(p.getInt("balance", 0))
        fx.setInputGainbyChannel(0, input + left)
        fx.setInputGainbyChannel(1, input + right)
        for (i in total.indices) {
            fx.setPreEqBandAllChannelsTo(i,
                DynamicsProcessing.EqBand(true, EqMath.cutoff(i), total[i]))
        }
        val c = Dynamics.comp(p.getInt("comp", 0))
        val deEss = p.getBoolean("deess", false)
        val custom = p.getBoolean("comp_custom", false)
        for (i in Dynamics.CUTOFFS.indices) {
            val g = Dynamics.group(i)
            val band = if (!custom) c else Dynamics.Comp(true,
                p.getInt("cratio$g", 1).toFloat(), p.getInt("cthr$g", 0).toFloat(),
                p.getInt("cgain$g", 0).toFloat())
            val attack = if (custom) p.getInt("catt$g", 10).toFloat() else Dynamics.ATTACK[i]
            val release = if (custom) p.getInt("crel$g", 120).toFloat() else Dynamics.RELEASE[i]
            val ess = deEss && i == Dynamics.DEESS_BAND
            val b = if (ess) Dynamics.DEESS else band
            // Kompresör açıksa de-esser bandı da aynı makyaj kazancını korur
            fx.setMbcBandAllChannelsTo(i, DynamicsProcessing.MbcBand(
                b.on, Dynamics.CUTOFFS[i],
                if (ess) 1f else attack, if (ess) 60f else release,
                b.ratio, b.threshold, 6f, -90f, 1f, 0f, band.makeup))
        }
        fx.setLimiterAllChannelsTo(DynamicsProcessing.Limiter(
            true, p.getBoolean("limiter", true), 0, 1f, 60f, 10f,
            Dynamics.ceiling(p.getInt("ceiling", 0)), 0f))
        fx.enabled = true
        extras(p.getInt("bass", 0), p.getInt("virt", 0), p.getInt("reverb", 0))
    }

    // Bas ve sahne efektleri her telefonda desteklenmez; hata ana EQ'yu durdurmaz
    private fun extras(b: Int, v: Int, r: Int) {
        val failed = mutableListOf<String>()
        try {
            if (b > 0 || bass != null) {
                val fx = bass ?: BassBoost(0, 0).also { bass = it }
                fx.setStrength((b * 100).toShort())
                fx.enabled = b > 0
            }
        } catch (e: RuntimeException) { failed += "bas güçlendirme" }
        try {
            if (v > 0 || virt != null) {
                val fx = virt ?: Virtualizer(0, 0).also { virt = it }
                fx.setStrength((v * 100).toShort())
                fx.enabled = v > 0
            }
        } catch (e: RuntimeException) { failed += "sahne genişletme" }
        try {
            if (r > 0 || reverb != null) {
                val fx = reverb ?: PresetReverb(0, 0).also { reverb = it }
                if (r > 0) fx.preset = r.toShort()
                fx.enabled = r > 0
            }
        } catch (e: RuntimeException) { failed += "yankı" }
        note = if (failed.isEmpty()) "" else "Bu telefonda kurulamadı: ${failed.joinToString()}"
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
        handler.removeCallbacks(sleep)
        if (watching) getSystemService(AudioManager::class.java).unregisterAudioDeviceCallback(devices)
        dsp?.release()
        bass?.release()
        virt?.release()
        reverb?.release()
        dsp = null
        active = false
        super.onDestroy()
    }

    companion object {
        const val STOP = "com.ornek.dsp.STOP"
        @Volatile
        var active = false
            private set
        @Volatile
        var note = ""
            private set
    }
}
