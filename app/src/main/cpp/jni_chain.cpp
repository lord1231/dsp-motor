#include "native_chain.h"
#include <jni.h>
#include <new>

using sonic::chain::Chain;

static Chain* chainOf(jlong h) { return reinterpret_cast<Chain*>(h); }

extern "C" {

JNIEXPORT jlong JNICALL
Java_com_ornek_dsp_NativeChain_create(JNIEnv*, jobject, jint sampleRate) {
    auto* chain = new (std::nothrow) Chain();
    if (chain != nullptr && !chain->prepare(sampleRate)) {
        delete chain;
        chain = nullptr;
    }
    return reinterpret_cast<jlong>(chain);
}

JNIEXPORT void JNICALL
Java_com_ornek_dsp_NativeChain_destroy(JNIEnv*, jobject, jlong h) { delete chainOf(h); }

JNIEXPORT void JNICALL
Java_com_ornek_dsp_NativeChain_setCompressor(JNIEnv*, jobject, jlong h, jint band,
        jfloat threshold, jfloat ratio, jfloat attack, jfloat release, jfloat knee, jfloat makeup) {
    if (h == 0 || band < 0) return;
    chainOf(h)->setCompressor(static_cast<std::size_t>(band),
                              {threshold, ratio, attack, release, knee, makeup});
}

JNIEXPORT void JNICALL
Java_com_ornek_dsp_NativeChain_setReverb(JNIEnv*, jobject, jlong h,
        jfloat preDelay, jfloat rt60, jfloat diffusion, jfloat mix) {
    if (h != 0) chainOf(h)->setReverb({preDelay, rt60, diffusion, mix});
}

JNIEXPORT void JNICALL
Java_com_ornek_dsp_NativeChain_process(JNIEnv* env, jobject, jlong h, jfloatArray buffer, jint frames) {
    if (h == 0 || frames <= 0 || env->GetArrayLength(buffer) / 2 < frames) return;
    jfloat* data = env->GetFloatArrayElements(buffer, nullptr);
    if (data == nullptr) return;
    chainOf(h)->process(data, data, static_cast<std::size_t>(frames));
    env->ReleaseFloatArrayElements(buffer, data, 0);
}

}
