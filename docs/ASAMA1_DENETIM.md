# SONIC EQ Professional - Aşama 1 Denetim Raporu

Hedef cihaz: Redmi Note 12 Pro (2209116AG), Snapdragon 732G, Android 13. Temel depo: dsp-motor.
Yöntem: kaynak kodu ve commit geçmişi incelendi. Otomatik test yok; telefonda ölçüm yapılmadı.

## Mevcut durum

- Dosyalar: MainActivity.kt, DspService.kt, AndroidManifest.xml, Gradle dosyaları, apk.yml.
- Dil ve arayüz: Kotlin, kodla kurulan klasik Android View.
- DSP: Android DynamicsProcessing, genel oturum (0). 5 bant pre-EQ (üst sınırlar 100, 400, 1500, 6000, 20000 Hz), +-12 dB, sabit sınırlayıcı (-2 dB, 10:1).
- Yok: 33 bant EQ, C++, JNI, CMake, Oboe, Compose, Room, DataStore, Media3, preset, test. Talimattaki "korunacak" bu parçalar depoda bulunmuyor.
- Durum: APK derlendi; kullanıcı telefonda çalıştığını bildirdi (genel gözlem). Özellik bazında doğrulama yapılmadı.

## Korunacak

1. DynamicsProcessing ile harici uygulama sesine etki (cihazda çalıştığı bildirildi).
2. Foreground Service.
3. Sınırlayıcı (ayarlanabilir hale getirilerek).
4. GitHub Actions ile APK derleme.

## Düzeltilecek

1. Ayarlar kaydedilmiyor.
2. Ekran yeniden oluşturulursa sürgüler sıfırlanır, servis eski ayarla çalışmaya devam edebilir; Başlat'a basılınca sıfır değerler gider.
3. Arayüz servisin gerçek durumunu göstermiyor; hata sonrası da çalışıyor varsayıyor.
4. Preamp/headroom yok: yüksek kazançta sınırlayıcı sürekli devreye girebilir. Sınırlayıcı düz EQ'da da yüksek tepeleri etkiler ve kapatılamaz.
5. Bildirimden durdurma ve uygulamaya dönme yok.
6. Her CI derlemesi büyük olasılıkla farklı debug imzası üretir: yeni APK eskisinin üzerine kurulamaz ve kayıtlı presetler silinir. Sabit anahtar GitHub Secrets'ta tutulmalı, depoya konmamalı.

## Geliştirilecek (öneri sırası)

1. Sabit imza.
2. Ayar/preset kaydı, preamp, limiter aç/kapat.
3. 33 bant grafik EQ (DynamicsProcessing; telefonda doğrulanmalı).
4. Parametrik EQ, kompresör, denge.
5. Uygulama içi oynatıcı + C++ DSP (Media3 -> native DSP).
6. Ölçüm ve analiz.

## Android sınırı

Kendi C++ motorumuz Spotify, YouTube vb. seslerinin yerine geçemez. Harici uygulamalarda yalnızca Android efektlerinin sunduğu işlemler (EQ, çok bantlı kompresör, sınırlayıcı, kazanç) hedeflenebilir. FIR, convolution, özel crossover ve zaman hizalama uygulama içi oynatıcıda mümkündür. Oturum 0 yöntemi eskidir (deprecated); sistem güncellemesiyle davranışı değişebilir.

## Poweramp Equalizer karşılaştırması

Poweramp sütunu mağaza açıklamalarının yansılarına dayanır; uygulama test edilmedi.

| Özellik | Poweramp | Mevcut | Hedef |
|---|---|---|---|
| Grafik EQ | 5-32 bant | 5 bant | 33 bant |
| Parametrik EQ | Var | Yok | Var |
| Preamp | Var | Yok | Var |
| Bass/Treble | Var | Yok | Var |
| Limiter | Var | Sabit | Ayarlanabilir |
| Kompresör | Var | Yok | Çok bantlı |
| AutoEQ | Var | Yok | Dosyadan içe aktarma |
| Cihaz profilleri | Var | Yok | Kulaklık bazlı |
| Preset yönetimi | Var | Yok | Var |
| Balans | Var | Yok | Var |
| Stereo işleme | Doğrulanmadı | Yok | Uygulama içi |
| Uygulama bazlı EQ / oturum takibi | Oyuncu takibi var | Yalnızca genel oturum | Araştırılacak |
