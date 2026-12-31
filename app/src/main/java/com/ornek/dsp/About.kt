package com.ornek.dsp

import android.app.Activity
import android.app.AlertDialog

object About {
    private val TEXT = """
DSP Motor, Android için kişisel kullanıma yönelik bir ses ekolayzırıdır.

KİM YAPTI
Proje sahibi: lord1231. Kodlama yapay zekâ desteğiyle (Claude ve ChatGPT) yapıldı.

SON DEĞİŞİKLİKLER (Ocak 2027)
• Bütün ekranlarda ortak koyu stüdyo teması
• Dinamik: bas, orta, tiz için elle kompresör ayarı
• Dinamik: yankı / ortam seçimi (deneysel)
• Müzik çalar: dosyalar için yankı ve kompresör
• De-esser ve A/B karşılaştırma
• Analog Sıcak preseti
• 33 bant EQ yana kaydırma ve 3D ses yönü düzeltmeleri

NE YAPAR
• 33 bant grafik EQ ve hazır profiller
• 8 kanallı stüdyo mikser
• Preamp, otomatik headroom, 3 bant kompresör ve sınırlayıcı
• Ekler: de-esser, A/B ve yerel dosya için müzik çalar
• Kendi presetleriniz, denge, bas ve sahne, AutoEQ, uyku zamanlayıcı
• Bluetooth codec bilgisi

NASIL YAPILDI
Kotlin ile yazıldı. Kod GitHub'da durur ve APK orada derlenir.
github.com/lord1231/dsp-motor

NASIL ÇALIŞIR
Başlat'a basınca arka plan servisi, telefonun genel ses çıkışına Android'in DynamicsProcessing efektini bağlar. Ayarlarınız bu efekte aktarılır ve telefonda saklanır.

SINIRLAR
• Kullandığı genel çıkış yöntemi Android'de eskimiş sayılır; her uygulamada çalışmayabilir.
• Bas ve sahne efekti her telefonda desteklenmez.
• Yankı diğer uygulamaların sesinde her telefonda duyulmaz.
• Müzik çalar yalnızca telefondaki dosyaları çalar ve arka planda çalışmaz.
• HRTF 3D ses yalnızca test ekranında çalışır.
• Ses ölçümü yapılmaz.

Yüksek ses seviyesi işitmenize zarar verebilir.
""".trim()

    fun show(activity: Activity) {
        val info = activity.packageManager.getPackageInfo(activity.packageName, 0)
        AlertDialog.Builder(activity)
            .setTitle("DSP Motor ${info.versionName}")
            .setMessage(TEXT)
            .setPositiveButton("Tamam", null)
            .setNeutralButton("Sistem bilgisi") { _, _ -> Stats.show(activity) }
            .show()
    }
}
