# DSP Motor

Android için Kotlin ile yazılmış ekolayzır ve ses işleme uygulaması (Android 13 ve üzeri).

## Özellikler
- 33 bant grafik EQ, preamp, otomatik headroom ve hazır presetler
- 3 bantlı kompresör ve sınırlayıcı
- 8 kanallı mikser, cihaz kataloğu ve AutoEq profilleri
- Yedekleme ve geri yükleme
- 3D ses (HRTF) test ekranı: Ekler > 3D ses testi

## Derleme
JDK 17, Android SDK 35, NDK 26.3.11579264, CMake 3.22.1 ve Gradle 8.9 gerekir.

    gradle :app:assembleDebug

## Sınırlar
- Genel ses çıkışı (oturum 0) yöntemi eskidir; her uygulamada çalışmayabilir.
- `premium_*.h`, `crossover.h` ve `eq_algorithms.h` uygulamaya henüz bağlı değildir.

## Üçüncü taraf
MIT KEMAR HRTF verisi ve libmysofa: `app/src/main/assets/hrtf/` içindeki atıf ve lisans dosyaları.
