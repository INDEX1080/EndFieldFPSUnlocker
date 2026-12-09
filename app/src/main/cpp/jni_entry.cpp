#include <jni.h>

#include "fps_unlocker.hpp"
#include "logger.hpp"

extern "C" {

JNIEXPORT void JNICALL
Java_com_endfield_fpsunlocker_xposed_EndfieldHook_nativeStart(
    JNIEnv* /*env*/,
    jclass /*clazz*/,
    jint delay_sec,
    jint target_fps,
    jboolean unlimited,
    jboolean mod_opcode,
    jboolean disable_vsync,
    jboolean power_save,
    jint poll_interval_ms,
    jfloat scale,
    jboolean verbose_log) {
    endfield::UnlockerConfig cfg;
    cfg.delay_sec = static_cast<int>(delay_sec);
    cfg.target_fps = static_cast<int>(target_fps);
    cfg.unlimited = (unlimited == JNI_TRUE);
    cfg.mod_opcode = (mod_opcode == JNI_TRUE);
    cfg.disable_vsync = (disable_vsync == JNI_TRUE);
    cfg.power_save = (power_save == JNI_TRUE);
    cfg.poll_interval_ms = static_cast<int>(poll_interval_ms);
    cfg.scale = static_cast<float>(scale);
    cfg.verbose_log = (verbose_log == JNI_TRUE);

    endfield::FpsUnlocker::Start(cfg);
}

JNIEXPORT void JNICALL
Java_com_endfield_fpsunlocker_xposed_EndfieldHook_nativeSetFocused(
    JNIEnv* /*env*/,
    jclass /*clazz*/,
    jboolean focused) {
    endfield::FpsUnlocker::SetFocused(focused == JNI_TRUE);
}

JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM* /*vm*/, void* /*reserved*/) {
    EF_LOGI("libendfield_fps.so loaded");
    return JNI_VERSION_1_6;
}

} // extern "C"
