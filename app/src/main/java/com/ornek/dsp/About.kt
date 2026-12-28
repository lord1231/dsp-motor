package com.ornek.dsp

import android.app.Activity
import android.app.AlertDialog

object About {
    private val TEXT = """
DSP Motor, Android için kişisel kullanıma yönelik bir ses ekolayzırıdır.

KİM YAPTI
Proje sahibi: lord1231. Kodlama yapay zekâ desteğiyle (Claude ve ChatGPT) yapıldı.

NE YAPAR
• 33 bant grafik EQ ve hazır profiller
• 8 kanallı stüdyo mikser
• Preamp, otomatik headroom, kompresör ve sınırlayıcı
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
• Depodaki C++ DSP modülleri henüz uygulamaya bağlı değildir.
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
