package com.ornek.dsp

import android.app.Activity
import android.app.AlertDialog
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothCodecConfig
import android.bluetooth.BluetoothCodecStatus
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import android.widget.Toast

/** Bluetooth ses codec bilgisini okur. Codec eklemez ve değiştirmez. */
object Bt {
    private const val PERMISSION = "android.permission.BLUETOOTH_CONNECT"

    fun show(activity: Activity) {
        if (activity.checkSelfPermission(PERMISSION) != PackageManager.PERMISSION_GRANTED) {
            activity.requestPermissions(arrayOf(PERMISSION), 2)
            toast(activity, "İzin verdikten sonra tekrar dokunun")
            return
        }
        val adapter = activity.getSystemService(BluetoothManager::class.java).adapter
        if (adapter == null || !adapter.isEnabled) return dialog(activity, "Bluetooth kapalı.")
        adapter.getProfileProxy(activity, object : BluetoothProfile.ServiceListener {
            override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                val text = read(proxy as BluetoothA2dp)
                adapter.closeProfileProxy(profile, proxy)
                if (!activity.isFinishing && !activity.isDestroyed) dialog(activity, text)
            }
            override fun onServiceDisconnected(profile: Int) {}
        }, BluetoothProfile.A2DP)
    }

    private fun read(a2dp: BluetoothA2dp): String {
        var name = ""
        return try {
            val device = a2dp.connectedDevices.firstOrNull()
                ?: return "Bağlı Bluetooth ses cihazı yok."
            name = "Cihaz: ${device.name}\n\n"
            // getCodecStatus herkese açık SDK'da olmayabilir; telefon reddedebilir
            val status = BluetoothA2dp::class.java
                .getMethod("getCodecStatus", BluetoothDevice::class.java)
                .invoke(a2dp, device) as? BluetoothCodecStatus
            val active = status?.codecConfig?.codecType
            val selectable = status?.codecsSelectableCapabilities
                ?.map { codec(it.codecType) }?.distinct().orEmpty()
            name + "Etkin codec: ${active?.let { codec(it) } ?: "okunamadı"}\n" +
                "Bu bağlantıda seçilebilenler: ${selectable.joinToString().ifEmpty { "okunamadı" }}"
        } catch (e: Exception) {
            name + "Telefon codec bilgisini bu uygulamaya vermiyor. " +
                "Geliştirici seçeneklerinden bakabilirsiniz."
        }
    }

    private fun codec(type: Int) = when (type) {
        BluetoothCodecConfig.SOURCE_CODEC_TYPE_SBC -> "SBC"
        BluetoothCodecConfig.SOURCE_CODEC_TYPE_AAC -> "AAC"
        BluetoothCodecConfig.SOURCE_CODEC_TYPE_APTX -> "aptX"
        BluetoothCodecConfig.SOURCE_CODEC_TYPE_APTX_HD -> "aptX HD"
        BluetoothCodecConfig.SOURCE_CODEC_TYPE_LDAC -> "LDAC"
        else -> "Diğer ($type)"
    }

    private fun dialog(activity: Activity, text: String) {
        AlertDialog.Builder(activity)
            .setTitle("Bluetooth ses")
            .setMessage(text)
            .setPositiveButton("Tamam", null)
            .setNeutralButton("Bluetooth ayarları") { _, _ ->
                open(activity, Settings.ACTION_BLUETOOTH_SETTINGS)
            }
            .setNegativeButton("Geliştirici seçenekleri") { _, _ ->
                open(activity, Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
            }
            .show()
    }

    private fun open(activity: Activity, action: String) {
        try {
            activity.startActivity(Intent(action))
        } catch (e: RuntimeException) {
            toast(activity, "Bu ayar sayfası açılamadı")
        }
    }

    private fun toast(activity: Activity, text: String) =
        Toast.makeText(activity, text, Toast.LENGTH_LONG).show()
}
