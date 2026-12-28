package com.ornek.dsp

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.BatteryManager
import android.os.Debug
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.provider.Settings
import java.io.File
import kotlin.math.abs

/** Canlı sistem bilgisi; yalnızca pencere açıkken ölçer. */
object Stats {
    fun show(activity: Activity) {
        val handler = Handler(Looper.getMainLooper())
        var cpu = Process.getElapsedCpuTime()
        var time = SystemClock.elapsedRealtime()
        val dialog = AlertDialog.Builder(activity)
            .setTitle("Sistem bilgisi")
            .setMessage("Ölçülüyor...")
            .setPositiveButton("Kapat", null)
            .setNeutralButton("Pil ayrıntısı") { _, _ ->
                activity.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:${activity.packageName}")))
            }
            .show()
        val tick = object : Runnable {
            override fun run() {
                if (!dialog.isShowing) return
                val newCpu = Process.getElapsedCpuTime()
                val newTime = SystemClock.elapsedRealtime()
                val percent = 100f * (newCpu - cpu) / maxOf(1L, newTime - time)
                cpu = newCpu
                time = newTime
                dialog.setMessage(read(activity, percent))
                handler.postDelayed(this, 2000)
            }
        }
        handler.postDelayed(tick, 1000)
    }

    private fun size(file: File): Long =
        if (file.isDirectory) file.listFiles()?.sumOf { size(it) } ?: 0L else file.length()

    private fun read(activity: Activity, cpu: Float): String {
        val memory = Debug.MemoryInfo()
        Debug.getMemoryInfo(memory)
        val info = activity.applicationInfo
        val battery = activity.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val temp = (battery?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f
        val current = activity.getSystemService(BatteryManager::class.java)
            .getLongProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        val flow = if (current == Long.MIN_VALUE || current == 0L) "okunamıyor"
            else "yaklaşık ${abs(current) / 1000} mA"
        val minutes = (SystemClock.elapsedRealtime() - Process.getStartElapsedRealtime()) / 60000
        return """
Ekolayzır: ${if (DspService.active) "AÇIK" else "KAPALI"}
Uygulamanın çalışma süresi: $minutes dk

UYGULAMA
İşlemci: %${"%.1f".format(cpu)} (tek çekirdeğin)
Bellek (RAM): ${memory.totalPss / 1024} MB
APK boyutu: ${"%.1f".format(File(info.sourceDir).length() / 1048576f)} MB
Kayıtlı veri: ${size(File(info.dataDir)) / 1024} KB

TELEFONUN TAMAMI
Pil: %$level
Pil sıcaklığı: $temp °C
Pil akımı: $flow

Not: Ses efektini Android'in ses sistemi çalıştırır; onun işlemci ve pil yükü uygulamanın rakamlarına girmez.
""".trim()
    }
}
