#include "AudioEngine.h"

#include <jni.h>
#include <memory>

namespace {
mixdeck::AudioEngine& engine() {
    static mixdeck::AudioEngine instance;
    return instance;
}
} // namespace

extern "C" {

JNIEXPORT jboolean JNICALL
Java_id_mixdeck_app_audio_NativeAudioBridge_startEngine(JNIEnv*, jobject) {
    return engine().start() ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_id_mixdeck_app_audio_NativeAudioBridge_stopEngine(JNIEnv*, jobject) {
    engine().stop();
}

JNIEXPORT jboolean JNICALL
Java_id_mixdeck_app_audio_NativeAudioBridge_isRunning(JNIEnv*, jobject) {
    return engine().isRunning() ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_id_mixdeck_app_audio_NativeAudioBridge_setMicPermissionGranted(
    JNIEnv*, jobject, jboolean granted) {
    engine().setMicPermissionGranted(granted == JNI_TRUE);
}

JNIEXPORT void JNICALL
Java_id_mixdeck_app_audio_NativeAudioBridge_setMicMonitorEnabled(
    JNIEnv*, jobject, jboolean enabled) {
    engine().setMicMonitorEnabled(enabled == JNI_TRUE);
}

JNIEXPORT void JNICALL
Java_id_mixdeck_app_audio_NativeAudioBridge_setInputDevice(
    JNIEnv*, jobject, jint deviceId) {
    engine().setInputDeviceId(deviceId);
}

JNIEXPORT void JNICALL
Java_id_mixdeck_app_audio_NativeAudioBridge_setOutputDevice(
    JNIEnv*, jobject, jint deviceId) {
    engine().setOutputDeviceId(deviceId);
}

JNIEXPORT void JNICALL
Java_id_mixdeck_app_audio_NativeAudioBridge_setDefaultAudioValues(
    JNIEnv*, jobject, jint sampleRate, jint framesPerBurst) {
    engine().setDefaultAudioValues(sampleRate, framesPerBurst);
}

JNIEXPORT void JNICALL
Java_id_mixdeck_app_audio_NativeAudioBridge_setBufferProfile(
    JNIEnv*, jobject, jint profile) {
    engine().setBufferProfile(profile);
}

JNIEXPORT void JNICALL
Java_id_mixdeck_app_audio_NativeAudioBridge_setOutputBluetoothMode(
    JNIEnv*, jobject, jboolean isBluetooth) {
    engine().setOutputBluetoothMode(isBluetooth == JNI_TRUE);
}

JNIEXPORT void JNICALL
Java_id_mixdeck_app_audio_NativeAudioBridge_setOutputRoute(
    JNIEnv*, jobject, jint deviceId, jboolean isBluetooth) {
    engine().setOutputRoute(deviceId, isBluetooth == JNI_TRUE);
}

JNIEXPORT void JNICALL
Java_id_mixdeck_app_audio_NativeAudioBridge_setChannelGain(
    JNIEnv*, jobject, jint ch, jfloat db) {
    engine().setChannelGain(ch, db);
}

JNIEXPORT void JNICALL
Java_id_mixdeck_app_audio_NativeAudioBridge_setChannelFader(
    JNIEnv*, jobject, jint ch, jfloat db) {
    engine().setChannelFader(ch, db);
}

JNIEXPORT void JNICALL
Java_id_mixdeck_app_audio_NativeAudioBridge_setChannelPan(
    JNIEnv*, jobject, jint ch, jfloat pan) {
    engine().setChannelPan(ch, pan);
}

JNIEXPORT void JNICALL
Java_id_mixdeck_app_audio_NativeAudioBridge_setChannelMute(
    JNIEnv*, jobject, jint ch, jboolean mute) {
    engine().setChannelMute(ch, mute == JNI_TRUE);
}

JNIEXPORT void JNICALL
Java_id_mixdeck_app_audio_NativeAudioBridge_setChannelSolo(
    JNIEnv*, jobject, jint ch, jboolean solo) {
    engine().setChannelSolo(ch, solo == JNI_TRUE);
}

JNIEXPORT void JNICALL
Java_id_mixdeck_app_audio_NativeAudioBridge_setChannelPhase(
    JNIEnv*, jobject, jint ch, jboolean invert) {
    engine().setChannelPhase(ch, invert == JNI_TRUE);
}

JNIEXPORT void JNICALL
Java_id_mixdeck_app_audio_NativeAudioBridge_setChannelSend(
    JNIEnv*, jobject, jint ch, jfloat level, jboolean preFader, jboolean sendMute) {
    engine().setChannelSend(ch, level, preFader == JNI_TRUE, sendMute == JNI_TRUE);
}

JNIEXPORT void JNICALL
Java_id_mixdeck_app_audio_NativeAudioBridge_setChannelFilter(
    JNIEnv*, jobject, jint ch, jboolean hpfOn, jfloat hpfHz, jboolean lpfOn, jfloat lpfHz) {
    engine().setChannelFilter(ch, hpfOn == JNI_TRUE, hpfHz, lpfOn == JNI_TRUE, lpfHz);
}

JNIEXPORT void JNICALL
Java_id_mixdeck_app_audio_NativeAudioBridge_setChannelEq(
    JNIEnv*, jobject, jint ch, jboolean eqOn, jfloat lowDb, jfloat midDb, jfloat highDb) {
    engine().setChannelEq(ch, eqOn == JNI_TRUE, lowDb, midDb, highDb);
}

JNIEXPORT void JNICALL
Java_id_mixdeck_app_audio_NativeAudioBridge_setChannelDenoise(
    JNIEnv*, jobject, jint ch, jboolean enabled, jfloat amount, jfloat rangeDb) {
    engine().setChannelDenoise(ch, enabled == JNI_TRUE, amount, rangeDb);
}

JNIEXPORT void JNICALL
Java_id_mixdeck_app_audio_NativeAudioBridge_startChannelDenoiseLearn(
    JNIEnv*, jobject, jint ch) {
    engine().startChannelDenoiseLearn(ch);
}

JNIEXPORT void JNICALL
Java_id_mixdeck_app_audio_NativeAudioBridge_setChannelGate(
    JNIEnv*, jobject, jint ch, jboolean gateOn, jfloat thresholdDb) {
    engine().setChannelGate(ch, gateOn == JNI_TRUE, thresholdDb);
}

JNIEXPORT void JNICALL
Java_id_mixdeck_app_audio_NativeAudioBridge_setChannelCompressor(
    JNIEnv*, jobject, jint ch, jboolean compOn, jfloat thresholdDb, jfloat ratio, jfloat makeupDb) {
    engine().setChannelCompressor(ch, compOn == JNI_TRUE, thresholdDb, ratio, makeupDb);
}

JNIEXPORT void JNICALL
Java_id_mixdeck_app_audio_NativeAudioBridge_setChannelReverb(
    JNIEnv*, jobject, jint ch, jboolean revOn, jint mode, jfloat room, jfloat damp, jfloat wet) {
    engine().setChannelReverb(ch, revOn == JNI_TRUE, mode, room, damp, wet);
}

JNIEXPORT void JNICALL
Java_id_mixdeck_app_audio_NativeAudioBridge_setChannelDelay(
    JNIEnv*, jobject, jint ch, jboolean dlyOn, jfloat timeMs, jfloat feedback, jboolean pingPong, jfloat wet) {
    engine().setChannelDelay(ch, dlyOn == JNI_TRUE, timeMs, feedback, pingPong == JNI_TRUE, wet);
}

JNIEXPORT void JNICALL
Java_id_mixdeck_app_audio_NativeAudioBridge_resetClips(JNIEnv*, jobject) {
    engine().resetAllClips();
}

JNIEXPORT void JNICALL
Java_id_mixdeck_app_audio_NativeAudioBridge_loadPadPcm(
    JNIEnv* env, jobject, jint idx, jfloatArray pcmArray) {
    if (!pcmArray) return;
    jsize len = env->GetArrayLength(pcmArray);
    jfloat* ptr = env->GetFloatArrayElements(pcmArray, nullptr);
    if (ptr) {
        engine().loadPadPcm(idx, ptr, static_cast<size_t>(len));
        env->ReleaseFloatArrayElements(pcmArray, ptr, JNI_ABORT);
    }
}

JNIEXPORT void JNICALL
Java_id_mixdeck_app_audio_NativeAudioBridge_clearPad(JNIEnv*, jobject, jint idx) {
    engine().clearPad(idx);
}

JNIEXPORT void JNICALL
Java_id_mixdeck_app_audio_NativeAudioBridge_setPadParams(
    JNIEnv*, jobject, jint idx, jfloat volume, jint mode, jint chokeGroup) {
    engine().setPadParams(idx, volume, mode, chokeGroup);
}

JNIEXPORT void JNICALL
Java_id_mixdeck_app_audio_NativeAudioBridge_triggerPad(JNIEnv*, jobject, jint idx) {
    engine().triggerPad(idx);
}

JNIEXPORT void JNICALL
Java_id_mixdeck_app_audio_NativeAudioBridge_releasePad(JNIEnv*, jobject, jint idx) {
    engine().releasePad(idx);
}

JNIEXPORT void JNICALL
Java_id_mixdeck_app_audio_NativeAudioBridge_stopAllPads(JNIEnv*, jobject) {
    engine().stopAllPads();
}

JNIEXPORT void JNICALL
Java_id_mixdeck_app_audio_NativeAudioBridge_restoreStarterKit(JNIEnv*, jobject) {
    engine().restoreStarterKit();
}

JNIEXPORT void JNICALL
Java_id_mixdeck_app_audio_NativeAudioBridge_loadBgmPcm(
    JNIEnv* env, jobject, jfloatArray pcmArray) {
    if (!pcmArray) return;
    jsize len = env->GetArrayLength(pcmArray);
    jfloat* ptr = env->GetFloatArrayElements(pcmArray, nullptr);
    if (ptr) {
        engine().loadBgmPcm(ptr, static_cast<size_t>(len));
        env->ReleaseFloatArrayElements(pcmArray, ptr, JNI_ABORT);
    }
}

JNIEXPORT void JNICALL
Java_id_mixdeck_app_audio_NativeAudioBridge_clearBgm(JNIEnv*, jobject) {
    engine().clearBgm();
}

JNIEXPORT void JNICALL
Java_id_mixdeck_app_audio_NativeAudioBridge_setBgmPlaying(
    JNIEnv*, jobject, jboolean playing) {
    engine().setBgmPlaying(playing == JNI_TRUE);
}

JNIEXPORT void JNICALL
Java_id_mixdeck_app_audio_NativeAudioBridge_setBgmLoop(
    JNIEnv*, jobject, jboolean loop) {
    engine().setBgmLoop(loop == JNI_TRUE);
}

JNIEXPORT void JNICALL
Java_id_mixdeck_app_audio_NativeAudioBridge_seekBgm(
    JNIEnv*, jobject, jfloat norm) {
    engine().seekBgm(norm);
}

JNIEXPORT void JNICALL
Java_id_mixdeck_app_audio_NativeAudioBridge_pushAppCapturePcm(
    JNIEnv* env, jobject, jfloatArray pcmArray, jint floatCount) {
    if (!pcmArray || floatCount <= 0) return;
    jsize len = env->GetArrayLength(pcmArray);
    jint count = std::min(len, floatCount);
    jfloat* ptr = env->GetFloatArrayElements(pcmArray, nullptr);
    if (ptr) {
        engine().pushAppCapturePcm(ptr, static_cast<size_t>(count));
        env->ReleaseFloatArrayElements(pcmArray, ptr, JNI_ABORT);
    }
}

JNIEXPORT void JNICALL
Java_id_mixdeck_app_audio_NativeAudioBridge_clearAppCapture(JNIEnv*, jobject) {
    engine().clearAppCapture();
}

JNIEXPORT void JNICALL
Java_id_mixdeck_app_audio_NativeAudioBridge_getTelemetry(
    JNIEnv* env, jobject, jfloatArray outArray) {
    if (!outArray) return;
    jsize len = env->GetArrayLength(outArray);
    jfloat* ptr = env->GetFloatArrayElements(outArray, nullptr);
    if (ptr) {
        engine().fillTelemetry(ptr, static_cast<int>(len));
        env->ReleaseFloatArrayElements(outArray, ptr, 0);
    }
}

JNIEXPORT jlong JNICALL
Java_id_mixdeck_app_audio_NativeAudioBridge_getActivePadsMask(JNIEnv*, jobject) {
    return static_cast<jlong>(engine().getActivePadsMask());
}

} // extern "C"
