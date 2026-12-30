# DSP Motor - Güncel durum

Hedef: Redmi Note 12 Pro, Android 13.

## Uygulamada olanlar
- 33 bant grafik EQ (8 bölge), preamp, otomatik headroom
- 15 hazır preset
- 3 bantlı kompresör, sınırlayıcı
- Ayarların kaydedilmesi, sabit imza, birim testleri
- HRTF (MIT KEMAR) test ekranı: yalnızca uygulamanın ürettiği test sinyali
- Kullanıcı telefonda çalıştığını bildirdi; madde madde cihaz testi ve ölçüm yapılmadı

## Uygulamaya bağlı olmayanlar
- C++ kodları (crossover, FIR, biquad, FFT/RMS, premium modülleri): uygulamaya bağlı değil. JNI yalnızca HRTF test ekranında kullanılıyor
- Tekrarlanan filtre kodları tek sürüme indirilmeli

## Bilinen sınırlar
- Oturum 0 yöntemi eskidir (deprecated); harici uygulama sesi için bu projede kullandığımız yol budur
- "Durum: AÇIK" efektin etkin ve kontrolün uygulamada olduğunu gösterir; sesin işlendiğini ölçmez
