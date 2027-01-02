package com.ornek.dsp

import android.app.Activity
import android.app.AlertDialog
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.widget.Toast
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

/** GitHub'daki son yayını kontrol eder ve onayla kurar. */
object Updater {
    private const val REPO = "lord1231/dsp-motor"

    /** "v123" etiketi kurulu yapıdan büyükse true. */
    fun isNewer(tag: String, current: Long) =
        (tag.removePrefix("v").toLongOrNull() ?: 0L) > current

    fun check(activity: Activity) {
        val current = activity.packageManager.getPackageInfo(activity.packageName, 0).longVersionCode
        thread {
            try {
                val release = JSONObject(
                    open("https://api.github.com/repos/$REPO/releases/latest")
                        .inputStream.bufferedReader().use { it.readText() })
                if (!isNewer(release.getString("tag_name"), current)) return@thread
                val url = release.getJSONArray("assets").getJSONObject(0)
                    .getString("browser_download_url")
                if (!url.startsWith("https://github.com/$REPO/releases/download/")) return@thread
                val title = release.getString("name")
                val notes = release.optString("body")
                activity.runOnUiThread {
                    if (activity.isFinishing || activity.isDestroyed) return@runOnUiThread
                    AlertDialog.Builder(activity).setTitle("Yeni sürüm: $title")
                        .setMessage(notes)
                        .setPositiveButton("Güncelle") { _, _ -> install(activity.applicationContext, url) }
                        .setNeutralButton("Tarayıcıdan indir") { _, _ ->
                            // Uygulama içi kurulumu engelleyen telefonlar için
                            activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                        }
                        .setNegativeButton("Sonra", null).show()
                }
            } catch (e: Exception) {
                // İnternet yoksa uygulama sessizce açılır
            }
        }
    }

    private fun open(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 10_000
        readTimeout = 30_000
    }

    private fun install(context: Context, url: String) {
        toast(context, "İndiriliyor…")
        thread {
            try {
                val installer = context.packageManager.packageInstaller
                val params = PackageInstaller.SessionParams(
                    PackageInstaller.SessionParams.MODE_FULL_INSTALL)
                params.setAppPackageName(context.packageName)
                // Sessiz kurulum bazı telefonlarda yarıda kalıyor; her zaman onay istenir
                params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED)
                val id = installer.createSession(params)
                installer.openSession(id).use { session ->
                    session.openWrite("apk", 0, -1).use { out ->
                        open(url).inputStream.use { it.copyTo(out) }
                        session.fsync(out)
                    }
                    val result = PendingIntent.getBroadcast(context, id,
                        Intent(context, UpdateReceiver::class.java),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
                    session.commit(result.intentSender)
                }
            } catch (e: Exception) {
                context.mainExecutor.execute { toast(context, "Güncellenemedi: ${e.message}") }
            }
        }
    }

    fun toast(context: Context, text: String) =
        Toast.makeText(context, text, Toast.LENGTH_LONG).show()
}

/** Kurucunun sonucunu alır; gerekiyorsa sistem onay penceresini açar. */
class UpdateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION ->
                intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                    ?.let { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            PackageInstaller.STATUS_SUCCESS -> Unit
            else -> Updater.toast(context, "Güncelleme kurulamadı: " +
                intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE))
        }
    }
}
