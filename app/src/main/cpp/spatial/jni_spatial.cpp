#include <jni.h>
#include <mutex>
#include <string>
#include "hrtf_engine.hpp"
namespace { DspMotor::Spatial::HrtfEngine engine; std::mutex mutex; }
extern "C" JNIEXPORT jboolean JNICALL Java_com_ornek_dsp_SpatialProcessor_nativeInit(JNIEnv* e,jobject,jstring p){
 if(!p)return JNI_FALSE;const char*c=e->GetStringUTFChars(p,nullptr);if(!c)return JNI_FALSE;std::string path(c);e->ReleaseStringUTFChars(p,c);
 std::lock_guard<std::mutex> lock(mutex);return engine.init(path)?JNI_TRUE:JNI_FALSE;
}
extern "C" JNIEXPORT void JNICALL Java_com_ornek_dsp_SpatialProcessor_nativeSetDirection(JNIEnv*,jobject,jfloat az,jfloat el){
 std::lock_guard<std::mutex> lock(mutex);engine.setDirection(az,el);
}
extern "C" JNIEXPORT void JNICALL Java_com_ornek_dsp_SpatialProcessor_nativeProcess(JNIEnv*e,jobject,jfloatArray in,jfloatArray out,jint frames,jfloat az,jfloat el){
 if(!in||!out||frames<=0||e->GetArrayLength(in)<frames*2||e->GetArrayLength(out)<frames*2)return;
 jboolean ci=JNI_FALSE,co=JNI_FALSE;jfloat*x=e->GetFloatArrayElements(in,&ci);if(!x)return;jfloat*y=e->GetFloatArrayElements(out,&co);
 if(!y){e->ReleaseFloatArrayElements(in,x,JNI_ABORT);return;}
 {std::lock_guard<std::mutex> lock(mutex);engine.process(x,y,static_cast<size_t>(frames),az,el);}
 e->ReleaseFloatArrayElements(in,x,JNI_ABORT);e->ReleaseFloatArrayElements(out,y,0);
}
extern "C" JNIEXPORT jboolean JNICALL Java_com_ornek_dsp_SpatialProcessor_nativeReady(JNIEnv*,jobject){
 std::lock_guard<std::mutex> lock(mutex);return engine.ready()?JNI_TRUE:JNI_FALSE;
}
