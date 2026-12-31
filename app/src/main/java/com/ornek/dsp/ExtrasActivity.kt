package com.ornek.dsp

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.widget.*

class ExtrasActivity : Activity() {
    private lateinit var prefs: SharedPreferences
    private lateinit var root: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences("eq", MODE_PRIVATE)
        build()
    }

    private fun build() {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 96, 48, 96)
        }
        title("Kendi presetlerim")
        button("Şu anki ayarı kaydet") { askName() }
        val names = names()
        if (names.isNotEmpty()) title("Dokun: yükle. Basılı tut: sil.")
        names.forEach { name ->
            button(name) { load(name) }.setOnLongClickListener {
                AlertDialog.Builder(this).setMessage("$name silinsin mi?")
                    .setPositiveButton("Sil") { _, _ ->
                        prefs.edit().remove("my:$name")
                            .putString("my_names", (names() - name).joinToString("\n")).apply()
                        build()
                    }.setNegativeButton("Vazgeç", null).show()
                true
            }
        }
        button("Müzik çalar (yankı ve kompresör)") {
            startActivity(Intent(this, PlayerActivity::class.java))
        }
        button("3D ses testi (HRTF)") {
            startActivity(Intent(this, SpatialTestActivity::class.java))
        }
        title("Tiz yumuşatma (de-esser)")
        lateinit var deEss: Button
        fun deEssText() = if (prefs.getBoolean("deess", false)) "De-esser: Açık" else "De-esser: Kapalı"
        deEss = button(deEssText()) {
            prefs.edit().putBoolean("deess", !prefs.getBoolean("deess", false)).apply()
            deEss.text = deEssText()
            update()
        }
        title("A/B karşılaştırma")
        AbSlot.NAMES.forEach { slot ->
            button("Şu anki ayarı kaydet: $slot") {
                val now = AbSlot(prefs.getInt("preamp", 0),
                    EqMath.decode(prefs.getString("gains", null)),
                    prefs.getInt("comp", 0), prefs.getBoolean("deess", false))
                prefs.edit().putString("ab_$slot", now.encode()).apply()
                toast("$slot kaydedildi")
            }
            button("Dinle: $slot") {
                val saved = AbSlot.decode(prefs.getString("ab_$slot", null))
                if (saved == null) toast("$slot boş, önce kaydedin")
                else {
                    prefs.edit().putInt("preamp", saved.preamp)
                        .putString("gains", EqMath.encode(saved.gains))
                        .putInt("comp", saved.comp).putBoolean("deess", saved.deEss).apply()
                    deEss.text = deEssText()
                    update()
                    toast("$slot dinleniyor")
                }
            }
        }
        title("Kulaklık profili")
        button("AutoEQ GraphicEQ dosyası seç") {
            startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), 1)
        }
        slider("Denge (sol - sağ)", "balance", -10, 10)
        slider("Bas güçlendirme", "bass", 0, 10)
        slider("Sahne genişletme", "virt", 0, 10)
        if (DspService.note.isNotEmpty()) title(DspService.note)
        title("Uyku zamanlayıcı (önce ekolayzırı başlatın)")
        Extras.SLEEP.forEach { m ->
            button(if (m == 0) "Zamanlayıcıyı iptal et" else "$m dakika sonra kapat") {
                if (DspService.active) {
                    startForegroundService(Intent(this, DspService::class.java).putExtra("sleep", m))
                    toast(if (m == 0) "İptal edildi" else "$m dakikaya ayarlandı")
                } else toast("Ekolayzır kapalı")
            }
        }
        button("Geri") { finish() }
        setContentView(ScrollView(this).apply { addView(root) })
    }

    private fun names() = prefs.getString("my_names", "")!!.split("\n").filter { it.isNotEmpty() }

    private fun askName() {
        val input = EditText(this)
        AlertDialog.Builder(this).setTitle("Preset adı").setView(input)
            .setPositiveButton("Kaydet") { _, _ ->
                val name = input.text.toString().trim().replace("\n", " ")
                if (name.isNotEmpty()) {
                    val gains = EqMath.encode(EqMath.decode(prefs.getString("gains", null)))
                    prefs.edit().putString("my:$name", "${prefs.getInt("preamp", 0)}|$gains")
                        .putString("my_names", (names() - name + name).joinToString("\n")).apply()
                    build()
                }
            }.setNegativeButton("Vazgeç", null).show()
    }

    private fun load(name: String) {
        val data = prefs.getString("my:$name", null) ?: return
        prefs.edit().putInt("preamp", data.substringBefore("|").toIntOrNull() ?: 0)
            .putString("gains", data.substringAfter("|")).apply()
        update()
        toast("$name yüklendi")
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data ?: return
        if (requestCode != 1 || resultCode != RESULT_OK) return
        val gains = try {
            contentResolver.openInputStream(uri)?.use { input ->
                val buffer = ByteArray(65536)
                var n = 0
                while (n < buffer.size) {
                    val read = input.read(buffer, n, buffer.size - n)
                    if (read < 0) break
                    n += read
                }
                Extras.parseAutoEq(String(buffer, 0, n))
            }
        } catch (e: Exception) { null }
        if (gains == null) return toast("GraphicEQ satırı bulunamadı")
        prefs.edit().putString("gains", EqMath.encode(gains)).putInt("preamp", 0).apply()
        update()
        toast("Profil uygulandı")
    }

    private fun update() {
        if (DspService.active) startForegroundService(Intent(this, DspService::class.java))
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    private fun title(s: String) {
        root.addView(TextView(this).apply { text = s; textSize = 16f; setPadding(0, 32, 0, 8) })
    }

    private fun button(name: String, action: () -> Unit): Button {
        val b = Button(this)
        b.text = name
        b.isAllCaps = false
        b.setOnClickListener { action() }
        root.addView(b)
        return b
    }

    private fun slider(name: String, key: String, min: Int, max: Int) {
        val start = prefs.getInt(key, 0)
        val label = TextView(this).apply { text = "$name: $start"; setPadding(0, 32, 0, 0) }
        val bar = SeekBar(this)
        bar.max = max - min
        bar.progress = start - min
        bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar, p: Int, user: Boolean) {
                label.text = "$name: ${p + min}"
                prefs.edit().putInt(key, p + min).apply()
                update()
            }
            override fun onStartTrackingTouch(s: SeekBar) {}
            override fun onStopTrackingTouch(s: SeekBar) {}
        })
        root.addView(label)
        root.addView(bar)
    }
}
