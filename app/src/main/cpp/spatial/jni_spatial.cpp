#include "hrtf_engine.hpp"

#include <jni.h>

#include <memory>
#include <string>

using DspMotor::Spatial::HrtfEngine;

extern "C" JNIEXPORT jlong JNICALL
Java_com_ornek_dsp_SpatialProcessor_nativeCreate(
    JNIEnv* env, jobject /* thiz */, jstring path) {
    if (path == nullptr) return 0;

    const char* utfPath = env->GetStringUTFChars(path, nullptr);
    if (utfPath == nullptr) return 0;
    const std::string sofaPath(utfPath);
    env->ReleaseStringUTFChars(path, utfPath);

    auto engine = std::make_unique<HrtfEngine>();
    if (!engine->init(sofaPath)) return 0;
    return reinterpret_cast<jlong>(engine.release());
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_ornek_dsp_SpatialProcessor_nativeSetPosition(
    JNIEnv* /* env */, jobject /* thiz */, jlong handle,
    jfloat azimuth, jfloat elevation) {
    auto* engine = reinterpret_cast<HrtfEngine*>(handle);
    if (engine == nullptr) return JNI_FALSE;
    return engine->setPosition(azimuth, elevation) ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_ornek_dsp_SpatialProcessor_nativeProcess(
    JNIEnv* env, jobject /* thiz */, jlong handle,
    jfloatArray input, jfloatArray output, jint frames) {
    auto* engine = reinterpret_cast<HrtfEngine*>(handle);
    if (engine == nullptr || input == nullptr || output == nullptr || frames <= 0) {
        return JNI_FALSE;
    }

    const jsize required = static_cast<jsize>(frames) * 2;
    if (env->GetArrayLength(input) < required ||
        env->GetArrayLength(output) < required) {
        return JNI_FALSE;
    }

    jfloat* in = env->GetFloatArrayElements(input, nullptr);
    if (in == nullptr) return JNI_FALSE;
    jfloat* out = env->GetFloatArrayElements(output, nullptr);
    if (out == nullptr) {
        env->ReleaseFloatArrayElements(input, in, JNI_ABORT);
        return JNI_FALSE;
    }

    engine->process(in, out, static_cast<std::size_t>(frames));

    env->ReleaseFloatArrayElements(input, in, JNI_ABORT);
    env->ReleaseFloatArrayElements(output, out, 0);
    return JNI_TRUE;
}

extern "C" JNIEXPORT void JNICALL
Java_com_ornek_dsp_SpatialProcessor_nativeDestroy(
    JNIEnv* /* env */, jobject /* thiz */, jlong handle) {
    delete reinterpret_cast<HrtfEngine*>(handle);
}
