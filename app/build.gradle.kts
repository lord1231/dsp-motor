plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.ornek.dsp"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.ornek.dsp"
        minSdk = 33
        targetSdk = 35
        versionCode = 2
        versionName = "2.0"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    testImplementation("junit:junit:4.13.2")
}
// Testler geçmeden APK üretilmesin
tasks.configureEach {
    if (name == "assembleDebug") dependsOn("testDebugUnitTest")
}
