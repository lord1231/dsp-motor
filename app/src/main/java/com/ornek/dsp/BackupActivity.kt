package com.ornek.dsp

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import org.json.JSONObject

/** Ayarları ve kayıtlı presetleri dosyaya yazar, dosyadan geri yükler. */
class BackupActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("eq", MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setPadding(48, 96, 48, 96)
        root.addView(TextView(this).apply {
            text = "Yedeği Download klasörüne kaydedin. Geri yüklemek şu anki ayarların yerine geçer."
            textSize = 16f
        })
        fun button(name: String, action: () -> Unit) {
            root.addView(Button(this).apply {
                text = name
                setOnClickListener { action() }
            })
        }
        button("Yedek kaydet") {
            startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("application/json")
                .putExtra(Intent.EXTRA_TITLE, "dsp-motor-yedek.json"), SAVE)
        }
        button("Yedekten yükle") {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), LOAD)
        }
        button("Geri") { finish() }
        setContentView(root)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != SAVE && requestCode != LOAD) return
        if (resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        val message = try {
            if (requestCode == SAVE) {
                contentResolver.openOutputStream(uri, "wt")!!.use {
                    it.write(export().toByteArray())
                }
                "Yedek kaydedildi"
            } else {
                val text = contentResolver.openInputStream(uri)!!.bufferedReader().use { it.readText() }
                restore(text)
                if (DspService.active) {
                    startForegroundService(Intent(this, DspService::class.java))
                }
                "Ayarlar geri yüklendi"
            }
        } catch (e: Exception) {
            "İşlem yapılamadı: geçersiz veya okunamayan dosya"
        }
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    private fun export(): String {
        val values = JSONObject()
        prefs.all.forEach { (key, value) -> values.put(key, value) }
        return JSONObject().put("app", "dsp-motor").put("values", values).toString()
    }

    // Önce dosyanın tamamı denetlenir; hata varsa mevcut ayarlar değişmez
    private fun restore(text: String) {
        val json = JSONObject(text)
        require(json.getString("app") == "dsp-motor")
        val values = json.getJSONObject("values")
        val editor = prefs.edit().clear()
        values.keys().forEach { key ->
            val value = values.get(key)
            require(BackupRules.isValid(key, value)) { key }
            when (value) {
                is Int -> editor.putInt(key, value)
                is Boolean -> editor.putBoolean(key, value)
                is String -> editor.putString(key, value)
                else -> throw IllegalArgumentException(key)
            }
        }
        editor.apply()
    }

    private companion object {
        const val SAVE = 1
        const val LOAD = 2
    }
}
