plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
// GitHub her derlemede büyüyen bir numara verir; yerelde 2 kalır
val buildNumber = System.getenv("VERSION_CODE")?.toIntOrNull() ?: 2

android {
    namespace = "com.ornek.dsp"
    compileSdk = 35
    ndkVersion = "26.3.11579264"
    defaultConfig {
        applicationId = "com.ornek.dsp"
        minSdk = 33
        targetSdk = 35
        versionCode = buildNumber
        versionName = "2.$buildNumber"
        externalNativeBuild {
            cmake { cppFlags += listOf("-std=c++17", "-O3") }
        }
    }
    // Sabit imza: anahtar depoda değil, GitHub Secrets'ta durur
    signingConfigs {
        getByName("debug") {
            System.getenv("KEYSTORE_FILE")?.let {
                storeFile = file(it)
                storeType = "pkcs12"
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = "dsp"
                keyPassword = System.getenv("KEYSTORE_PASSWORD")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }
}
dependencies {
    testImplementation("junit:junit:4.13.2")
}
tasks.configureEach {
    if (name == "assembleDebug") dependsOn("testDebugUnitTest")
}

// Keep the pre-existing lightweight native DSP tests in the APK gate.
// The SOFA-dependent HRTF test is built/run by hrtf-sofa-tests.yml with libmysofa.
val nativeTests = tasks.register<Exec>("nativeTests") {
    onlyIf { !System.getProperty("os.name").startsWith("Windows") }
    workingDir = file("src")
    commandLine("sh", "-c",
        "for f in main/cpp/*_test.cpp test/cpp/*_test.cpp; do " +
        "case \"\$f\" in test/cpp/test_hrtf_engine.cpp) continue;; esac; " +
        "echo \"== \$f\"; g++ -std=c++17 -O2 -Wall -Wextra -Werror -Imain/cpp \$f " +
        "-o /tmp/native_t && /tmp/native_t || exit 1; done")
}
tasks.configureEach {
    if (name == "assembleDebug") dependsOn(nativeTests)
}
