#include <jni.h>
#include <algorithm>
#include <cstdio>
#include <memory>
#include <string>
#include "engine.h"

static std::unique_ptr<AudioEngine> sAudioEngine;

static AudioEngine* getEngine() {
    if (!sAudioEngine) {
        sAudioEngine = std::make_unique<AudioEngine>();
    }
    return sAudioEngine.get();
}

extern "C" {

JNIEXPORT jstring JNICALL
Java_com_example_NativeEngine_ping(JNIEnv *env, jobject thiz) {
    return env->NewStringUTF("padengine v1.3 [Atomic Param Controls & DSP Smoothing] OK");
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_initEngine(JNIEnv *env, jobject thiz) {
    getEngine();
    return JNI_TRUE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeStart(JNIEnv *env, jobject thiz) {
    AudioEngine* engine = getEngine();
    return engine ? (engine->start() ? JNI_TRUE : JNI_FALSE) : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_example_NativeEngine_nativeStop(JNIEnv *env, jobject thiz) {
    if (sAudioEngine) {
        sAudioEngine->stop();
    }
}

JNIEXPORT void JNICALL
Java_com_example_NativeEngine_nativeSetPreferredAudioConfig(JNIEnv *env, jobject thiz, jint sampleRate, jint framesPerBurst) {
    AudioEngine* engine = getEngine();
    if (engine) {
        engine->setPreferredAudioConfig(sampleRate, framesPerBurst);
    }
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeRestartStream(JNIEnv *env, jobject thiz, jint sampleRate, jint framesPerBurst) {
    AudioEngine* engine = getEngine();
    if (!engine) return JNI_FALSE;
    engine->setPreferredAudioConfig(sampleRate, framesPerBurst);
    return engine->restartStreamSync() ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_example_NativeEngine_nativeSetBitPerfectMode(JNIEnv *env, jobject thiz, jboolean enabled, jint dacSampleRateHz) {
    AudioEngine* engine = getEngine();
    if (engine) {
        engine->setBitPerfectMode(enabled == JNI_TRUE, dacSampleRateHz);
    }
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeIsBitPerfectMode(JNIEnv *env, jobject thiz) {
    AudioEngine* engine = getEngine();
    return (engine && engine->isBitPerfectMode()) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jintArray JNICALL
Java_com_example_NativeEngine_nativeGetAudioStreamStatus(JNIEnv *env, jobject thiz) {
    jint vals[5] = {48000, 192, 0, 0, 0};
    AudioEngine* engine = getEngine();
    if (engine) {
        vals[0] = engine->getSampleRate();
        vals[1] = engine->getFramesPerBurst();
        vals[2] = engine->isStreamExclusive() ? 1 : 0;
        vals[3] = engine->getStreamApiCode();
        vals[4] = engine->isBitPerfectMode() ? 1 : 0;
    }
    jintArray out = env->NewIntArray(5);
    if (out) {
        env->SetIntArrayRegion(out, 0, 5, vals);
    }
    return out;
}

JNIEXPORT void JNICALL
Java_com_example_NativeEngine_nativeSetSmartDisableEnabled(JNIEnv *env, jobject thiz, jboolean enabled) {
    AudioEngine* engine = getEngine();
    if (engine) {
        engine->setSmartDisableEnabled(enabled == JNI_TRUE);
    }
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeIsSmartDisableEnabled(JNIEnv *env, jobject thiz) {
    AudioEngine* engine = getEngine();
    return (engine && engine->isSmartDisableEnabled()) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jintArray JNICALL
Java_com_example_NativeEngine_nativeGetSmartDisableStatus(JNIEnv *env, jobject thiz) {
    jint vals[3] = {1, 0, 0};
    AudioEngine* engine = getEngine();
    if (engine) {
        vals[0] = engine->isSmartDisableEnabled() ? 1 : 0;
        vals[1] = engine->getSmartSleepingPluginCount();
        vals[2] = engine->getSmartActivePluginCount();
    }
    jintArray out = env->NewIntArray(3);
    if (out) {
        env->SetIntArrayRegion(out, 0, 3, vals);
    }
    return out;
}

JNIEXPORT void JNICALL
Java_com_example_NativeEngine_nativeSetSmartHyperFocusEnabled(JNIEnv *env, jobject thiz, jboolean enabled) {
    AudioEngine* engine = getEngine();
    if (engine) {
        engine->setSmartHyperFocusEnabled(enabled == JNI_TRUE);
    }
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeIsSmartHyperFocusEnabled(JNIEnv *env, jobject thiz) {
    AudioEngine* engine = getEngine();
    return (engine && engine->isSmartHyperFocusEnabled()) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeTriggerPad(JNIEnv *env, jobject thiz, jint index, jfloat velocity) {
    AudioEngine* engine = getEngine();
    if (engine) {
        return engine->triggerPad(static_cast<uint8_t>(index), velocity) ? JNI_TRUE : JNI_FALSE;
    }
    return JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeTriggerPadPitched(JNIEnv *env, jobject thiz, jint index, jfloat velocity, jfloat pitchOffset) {
    AudioEngine* engine = getEngine();
    if (engine) {
        return engine->triggerPad(static_cast<uint8_t>(index), velocity, pitchOffset) ? JNI_TRUE : JNI_FALSE;
    }
    return JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeReleasePad(JNIEnv *env, jobject thiz, jint index) {
    AudioEngine* engine = getEngine();
    if (engine) {
        return engine->releasePad(static_cast<uint8_t>(index)) ? JNI_TRUE : JNI_FALSE;
    }
    return JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeSetParam(JNIEnv *env, jobject thiz, jint id, jfloat value) {
    AudioEngine* engine = getEngine();
    if (engine) {
        return engine->setParam(static_cast<uint8_t>(id), value) ? JNI_TRUE : JNI_FALSE;
    }
    return JNI_FALSE;
}

JNIEXPORT jfloat JNICALL
Java_com_example_NativeEngine_nativeGetParam(JNIEnv *env, jobject thiz, jint id) {
    AudioEngine* engine = getEngine();
    return engine ? engine->getParam(static_cast<uint8_t>(id)) : 0.0f;
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeSetPadParam(JNIEnv *env, jobject thiz, jint padIndex, jint paramId, jfloat value) {
    AudioEngine* engine = getEngine();
    if (engine) {
        return engine->setPadParam(static_cast<uint8_t>(padIndex), static_cast<uint8_t>(paramId), value) ? JNI_TRUE : JNI_FALSE;
    }
    return JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeLoadSample(JNIEnv *env, jobject thiz, jint padIndex, jobject byteBuffer, jint frames, jint sampleRate) {
    AudioEngine* engine = getEngine();
    if (!engine || !byteBuffer || frames <= 0) {
        return JNI_FALSE;
    }

    const float* interleavedData = static_cast<const float*>(env->GetDirectBufferAddress(byteBuffer));
    if (!interleavedData) {
        return JNI_FALSE;
    }

    // Allocate SampleData and float buffers on this CALLING thread (never on audio thread)
    auto* sample = new SampleData();
    sample->frames = frames;
    sample->sampleRate = sampleRate;
    sample->isBuiltin = false;
    sample->left = new float[frames];
    sample->right = new float[frames];

    // Copy and de-interleave stereo float PCM
    for (int32_t i = 0; i < frames; ++i) {
        sample->left[i] = interleavedData[i * 2];
        sample->right[i] = interleavedData[i * 2 + 1];
    }

    // Pre-touch memory pages on this calling thread
    volatile float dummy = 0.0f;
    for (int32_t f = 0; f < frames; f += 1024) {
        dummy += sample->left[f] + sample->right[f];
    }
    (void)dummy;

    // First reclaim any retired sample buffers
    engine->drainFreeQueue();

    // Publish pointer to the audio thread lock-free via command queue
    return engine->swapSample(static_cast<uint8_t>(padIndex), sample) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeClearPad(JNIEnv *env, jobject thiz, jint padIndex) {
    AudioEngine* engine = getEngine();
    if (engine) {
        engine->drainFreeQueue();
        return engine->swapSample(static_cast<uint8_t>(padIndex), nullptr) ? JNI_TRUE : JNI_FALSE;
    }
    return JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_example_NativeEngine_nativeDrainFreeQueue(JNIEnv *env, jobject thiz) {
    AudioEngine* engine = getEngine();
    if (engine) {
        engine->drainFreeQueue();
    }
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeIsPadLoaded(JNIEnv *env, jobject thiz, jint padIndex) {
    AudioEngine* engine = getEngine();
    return (engine && engine->isPadLoaded(static_cast<uint8_t>(padIndex))) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jint JNICALL
Java_com_example_NativeEngine_nativeGetPadFrames(JNIEnv *env, jobject thiz, jint padIndex) {
    AudioEngine* engine = getEngine();
    return engine ? engine->getPadFrames(static_cast<uint8_t>(padIndex)) : 0;
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeStopAll(JNIEnv *env, jobject thiz) {
    AudioEngine* engine = getEngine();
    if (engine) {
        return engine->stopAll() ? JNI_TRUE : JNI_FALSE;
    }
    return JNI_FALSE;
}

JNIEXPORT jfloat JNICALL
Java_com_example_NativeEngine_nativeGetLatencyMillis(JNIEnv *env, jobject thiz) {
    AudioEngine* engine = getEngine();
    return engine ? engine->getLatencyMillis() : 0.0f;
}

JNIEXPORT jint JNICALL
Java_com_example_NativeEngine_nativeGetXRunCount(JNIEnv *env, jobject thiz) {
    AudioEngine* engine = getEngine();
    return engine ? engine->getXRunCount() : 0;
}

JNIEXPORT jfloat JNICALL
Java_com_example_NativeEngine_nativeGetCpuLoad(JNIEnv *env, jobject thiz) {
    AudioEngine* engine = getEngine();
    return engine ? engine->getCpuLoad() : 0.0f;
}

JNIEXPORT jfloat JNICALL
Java_com_example_NativeEngine_nativeGetPeakLevel(JNIEnv *env, jobject thiz) {
    AudioEngine* engine = getEngine();
    return engine ? engine->getPeakLevel() : 0.0f;
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeIsRunning(JNIEnv *env, jobject thiz) {
    AudioEngine* engine = getEngine();
    return (engine && engine->isRunning()) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jint JNICALL
Java_com_example_NativeEngine_nativeGetBufferSize(JNIEnv *env, jobject thiz) {
    AudioEngine* engine = getEngine();
    return engine ? engine->getBufferSize() : 0;
}

JNIEXPORT jint JNICALL
Java_com_example_NativeEngine_nativeGetSampleRate(JNIEnv *env, jobject thiz) {
    AudioEngine* engine = getEngine();
    return engine ? engine->getSampleRate() : 0;
}

JNIEXPORT jint JNICALL
Java_com_example_NativeEngine_nativeGetActiveVoiceCount(JNIEnv *env, jobject thiz) {
    AudioEngine* engine = getEngine();
    return engine ? engine->getActiveVoiceCount() : 0;
}

JNIEXPORT jint JNICALL
Java_com_example_NativeEngine_nativeGetPadMode(JNIEnv *env, jobject thiz, jint padIndex) {
    AudioEngine* engine = getEngine();
    return engine ? static_cast<jint>(engine->getPadConfig(static_cast<uint8_t>(padIndex)).mode) : 0;
}

JNIEXPORT jfloat JNICALL
Java_com_example_NativeEngine_nativeGetPadPitch(JNIEnv *env, jobject thiz, jint padIndex) {
    AudioEngine* engine = getEngine();
    return engine ? engine->getPadConfig(static_cast<uint8_t>(padIndex)).pitchSemitones : 0.0f;
}

JNIEXPORT jfloat JNICALL
Java_com_example_NativeEngine_nativeGetPadGain(JNIEnv *env, jobject thiz, jint padIndex) {
    AudioEngine* engine = getEngine();
    return engine ? engine->getPadConfig(static_cast<uint8_t>(padIndex)).gain : 0.9f;
}

JNIEXPORT jfloat JNICALL
Java_com_example_NativeEngine_nativeGetPadPan(JNIEnv *env, jobject thiz, jint padIndex) {
    AudioEngine* engine = getEngine();
    return engine ? engine->getPadConfig(static_cast<uint8_t>(padIndex)).pan : 0.0f;
}

JNIEXPORT jint JNICALL
Java_com_example_NativeEngine_nativeGetPadChoke(JNIEnv *env, jobject thiz, jint padIndex) {
    AudioEngine* engine = getEngine();
    return engine ? static_cast<jint>(engine->getPadConfig(static_cast<uint8_t>(padIndex)).chokeGroup) : -1;
}

JNIEXPORT jint JNICALL
Java_com_example_NativeEngine_nativeGetPadStartFrame(JNIEnv *env, jobject thiz, jint padIndex) {
    AudioEngine* engine = getEngine();
    return engine ? engine->getPadStartFrame(static_cast<uint8_t>(padIndex)) : 0;
}

JNIEXPORT jint JNICALL
Java_com_example_NativeEngine_nativeGetPadEndFrame(JNIEnv *env, jobject thiz, jint padIndex) {
    AudioEngine* engine = getEngine();
    return engine ? engine->getPadEndFrame(static_cast<uint8_t>(padIndex)) : 0;
}

JNIEXPORT jint JNICALL
Java_com_example_NativeEngine_nativeGetPadSampleRate(JNIEnv *env, jobject thiz, jint padIndex) {
    AudioEngine* engine = getEngine();
    return engine ? engine->getPadSampleRate(static_cast<uint8_t>(padIndex)) : 48000;
}

JNIEXPORT jfloat JNICALL
Java_com_example_NativeEngine_nativeGetPadPlayhead(JNIEnv *env, jobject thiz, jint padIndex) {
    AudioEngine* engine = getEngine();
    return engine ? engine->getPadPlayhead(static_cast<uint8_t>(padIndex)) : -1.0f;
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeSetPadBounds(JNIEnv *env, jobject thiz, jint padIndex, jint startFrame, jint endFrame) {
    AudioEngine* engine = getEngine();
    if (engine) {
        return engine->setPadBounds(static_cast<uint8_t>(padIndex), startFrame, endFrame) ? JNI_TRUE : JNI_FALSE;
    }
    return JNI_FALSE;
}

JNIEXPORT jint JNICALL
Java_com_example_NativeEngine_nativeFindZeroCrossing(JNIEnv *env, jobject thiz, jint padIndex, jint targetFrame, jint searchRadius) {
    AudioEngine* engine = getEngine();
    return engine ? engine->findZeroCrossing(static_cast<uint8_t>(padIndex), targetFrame, searchRadius) : targetFrame;
}

JNIEXPORT jfloatArray JNICALL
Java_com_example_NativeEngine_nativeGetWaveformPeaks(JNIEnv *env, jobject thiz, jint padIndex, jint numPoints) {
    AudioEngine* engine = getEngine();
    if (!engine || numPoints <= 0) {
        return nullptr;
    }

    int32_t totalValues = numPoints * 2;
    std::unique_ptr<float[]> tempBuf(new (std::nothrow) float[totalValues]);
    if (!tempBuf) {
        return nullptr;
    }

    if (!engine->getWaveformPeaks(static_cast<uint8_t>(padIndex), numPoints, tempBuf.get())) {
        return nullptr;
    }

    jfloatArray result = env->NewFloatArray(totalValues);
    if (!result) {
        return nullptr;
    }

    env->SetFloatArrayRegion(result, 0, totalValues, tempBuf.get());
    return result;
}

JNIEXPORT jfloatArray JNICALL
Java_com_example_NativeEngine_nativeGetWaveformDetail(JNIEnv *env, jobject thiz, jint padIndex, jint numPoints) {
    (void)thiz;
    AudioEngine* engine = getEngine();
    if (!engine || numPoints <= 0 || numPoints > 4096) {
        return nullptr;
    }

    const int32_t totalValues = numPoints * 3;
    std::unique_ptr<float[]> tempBuf(new (std::nothrow) float[totalValues]);
    if (!tempBuf) {
        return nullptr;
    }

    if (!engine->getWaveformDetail(static_cast<uint8_t>(padIndex), numPoints, tempBuf.get())) {
        return nullptr;
    }

    jfloatArray result = env->NewFloatArray(totalValues);
    if (!result) {
        return nullptr;
    }

    env->SetFloatArrayRegion(result, 0, totalValues, tempBuf.get());
    return result;
}

JNIEXPORT jfloatArray JNICALL
Java_com_example_NativeEngine_nativeGetWaveformSamplesRange(JNIEnv *env, jobject thiz, jint padIndex, jint startFrame, jint frameCount, jint outCount) {
    (void)thiz;
    AudioEngine* engine = getEngine();
    if (!engine || frameCount <= 0 || outCount <= 0 || outCount > 2048) {
        return nullptr;
    }
    std::unique_ptr<float[]> tempBuf(new (std::nothrow) float[outCount]);
    if (!tempBuf) {
        return nullptr;
    }
    if (!engine->getWaveformSamplesRange(static_cast<uint8_t>(padIndex), startFrame, frameCount, outCount, tempBuf.get())) {
        return nullptr;
    }
    jfloatArray result = env->NewFloatArray(outCount);
    if (!result) {
        return nullptr;
    }
    env->SetFloatArrayRegion(result, 0, outCount, tempBuf.get());
    return result;
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeNormalizeSample(JNIEnv *env, jobject thiz, jint padIndex) {
    AudioEngine* engine = getEngine();
    return (engine && engine->normalizeSample(static_cast<uint8_t>(padIndex))) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeReverseSample(JNIEnv *env, jobject thiz, jint padIndex) {
    AudioEngine* engine = getEngine();
    return (engine && engine->reverseSample(static_cast<uint8_t>(padIndex))) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeFadeSample(JNIEnv *env, jobject thiz, jint padIndex, jboolean isFadeIn, jint fadeFrames) {
    AudioEngine* engine = getEngine();
    return (engine && engine->fadeSample(static_cast<uint8_t>(padIndex), isFadeIn == JNI_TRUE, fadeFrames)) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeSavePadToWav(JNIEnv *env, jobject thiz, jint padIndex, jstring filePath) {
    AudioEngine* engine = getEngine();
    if (!engine || !filePath) return JNI_FALSE;

    const char* pathStr = env->GetStringUTFChars(filePath, nullptr);
    if (!pathStr) return JNI_FALSE;

    bool result = engine->savePadToWav(static_cast<uint8_t>(padIndex), pathStr);
    env->ReleaseStringUTFChars(filePath, pathStr);
    return result ? JNI_TRUE : JNI_FALSE;
}

// ==========================================
// Sequencer & Live Recording JNI Bindings
// ==========================================

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeSetPlaying(JNIEnv *env, jobject thiz, jboolean play) {
    AudioEngine* engine = getEngine();
    return engine ? (engine->setPlaying(play == JNI_TRUE) ? JNI_TRUE : JNI_FALSE) : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeIsPlaying(JNIEnv *env, jobject thiz) {
    AudioEngine* engine = getEngine();
    return (engine && engine->isPlaying()) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeSetRecording(JNIEnv *env, jobject thiz, jboolean rec) {
    AudioEngine* engine = getEngine();
    return engine ? (engine->setRecording(rec == JNI_TRUE) ? JNI_TRUE : JNI_FALSE) : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeIsRecording(JNIEnv *env, jobject thiz) {
    AudioEngine* engine = getEngine();
    return (engine && engine->isRecording()) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_example_NativeEngine_nativeSetRecQuantizeMode(JNIEnv *env, jobject thiz, jint mode) {
    AudioEngine* engine = getEngine();
    if (engine) engine->setRecQuantizeMode(mode);
}

JNIEXPORT jint JNICALL
Java_com_example_NativeEngine_nativeGetRecQuantizeMode(JNIEnv *env, jobject thiz) {
    AudioEngine* engine = getEngine();
    return engine ? engine->getRecQuantizeMode() : 1;
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeSetBpm(JNIEnv *env, jobject thiz, jfloat bpm) {
    AudioEngine* engine = getEngine();
    return engine ? (engine->setBpm(bpm) ? JNI_TRUE : JNI_FALSE) : JNI_FALSE;
}

JNIEXPORT jfloat JNICALL
Java_com_example_NativeEngine_nativeGetBpm(JNIEnv *env, jobject thiz) {
    AudioEngine* engine = getEngine();
    return engine ? engine->getBpm() : 120.0f;
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeSetSwing(JNIEnv *env, jobject thiz, jfloat swing) {
    AudioEngine* engine = getEngine();
    return engine ? (engine->setSwing(swing) ? JNI_TRUE : JNI_FALSE) : JNI_FALSE;
}

JNIEXPORT jfloat JNICALL
Java_com_example_NativeEngine_nativeGetSwing(JNIEnv *env, jobject thiz) {
    AudioEngine* engine = getEngine();
    return engine ? engine->getSwing() : 0.0f;
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeSetPatternLength(JNIEnv *env, jobject thiz, jint length) {
    AudioEngine* engine = getEngine();
    return engine ? (engine->setPatternLength(length) ? JNI_TRUE : JNI_FALSE) : JNI_FALSE;
}

JNIEXPORT jint JNICALL
Java_com_example_NativeEngine_nativeGetPatternLength(JNIEnv *env, jobject thiz) {
    AudioEngine* engine = getEngine();
    return engine ? engine->getPatternLength() : 16;
}

JNIEXPORT jint JNICALL
Java_com_example_NativeEngine_nativeGetCurrentStep(JNIEnv *env, jobject thiz) {
    AudioEngine* engine = getEngine();
    return engine ? engine->getCurrentStep() : 0;
}

JNIEXPORT void JNICALL
Java_com_example_NativeEngine_nativeSetMetronome(JNIEnv *env, jobject thiz, jboolean enable) {
    AudioEngine* engine = getEngine();
    if (engine) {
        engine->setMetronome(enable == JNI_TRUE);
    }
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeIsMetronomeEnabled(JNIEnv *env, jobject thiz) {
    AudioEngine* engine = getEngine();
    return (engine && engine->isMetronomeEnabled()) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeSetStep(JNIEnv *env, jobject thiz, jint pad, jint step, jboolean active, jfloat velocity) {
    AudioEngine* engine = getEngine();
    return (engine && engine->setStep(static_cast<uint8_t>(pad), static_cast<uint8_t>(step), active == JNI_TRUE, velocity)) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeSetStepExtended(JNIEnv *env, jobject thiz, jint pad, jint tick, jboolean active, jfloat velocity, jfloat shift, jint durationTicks) {
    AudioEngine* engine = getEngine();
    return (engine && engine->setStepExtended(static_cast<uint8_t>(pad), static_cast<uint16_t>(tick), active == JNI_TRUE, velocity, shift, static_cast<uint16_t>(durationTicks))) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeSetStepShift(JNIEnv *env, jobject thiz, jint pad, jint tick, jfloat shift) {
    AudioEngine* engine = getEngine();
    return (engine && engine->setStepShift(static_cast<uint8_t>(pad), static_cast<uint16_t>(tick), shift)) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeGetStepActive(JNIEnv *env, jobject thiz, jint pad, jint step) {
    AudioEngine* engine = getEngine();
    if (!engine) return JNI_FALSE;
    bool active = false;
    float vel = 0.0f;
    engine->getStep(static_cast<uint8_t>(pad), static_cast<uint8_t>(step), active, vel);
    return active ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jfloat JNICALL
Java_com_example_NativeEngine_nativeGetStepVelocity(JNIEnv *env, jobject thiz, jint pad, jint step) {
    AudioEngine* engine = getEngine();
    if (!engine) return 0.0f;
    bool active = false;
    float vel = 0.0f;
    engine->getStep(static_cast<uint8_t>(pad), static_cast<uint8_t>(step), active, vel);
    return vel;
}

JNIEXPORT jfloat JNICALL
Java_com_example_NativeEngine_nativeGetStepShift(JNIEnv *env, jobject thiz, jint pad, jint tick) {
    AudioEngine* engine = getEngine();
    return engine ? engine->getStepShift(static_cast<uint8_t>(pad), static_cast<uint16_t>(tick)) : 0.0f;
}

JNIEXPORT jint JNICALL
Java_com_example_NativeEngine_nativeGetStepDurationTicks(JNIEnv *env, jobject thiz, jint pad, jint tick) {
    AudioEngine* engine = getEngine();
    return engine ? static_cast<jint>(engine->getStepDurationTicks(static_cast<uint8_t>(pad), static_cast<uint16_t>(tick))) : 2;
}

JNIEXPORT jfloat JNICALL
Java_com_example_NativeEngine_nativeGetPlayheadStepFloat(JNIEnv *env, jobject thiz) {
    AudioEngine* engine = getEngine();
    return engine ? engine->getPlayheadStepFloat() : 0.0f;
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeApplyPatternSnapshot(
    JNIEnv *env, jobject thiz,
    jint lengthSteps, jintArray padsArr, jintArray ticksArr,
    jfloatArray velArr, jfloatArray shiftArr, jintArray durArr, jfloatArray pitchArr) {
    AudioEngine* engine = getEngine();
    if (!engine) return JNI_FALSE;

    jint count = padsArr ? env->GetArrayLength(padsArr) : 0;
    if (count <= 0) {
        return engine->applyPatternSnapshot(lengthSteps, 0, nullptr, nullptr, nullptr, nullptr, nullptr, nullptr) ? JNI_TRUE : JNI_FALSE;
    }

    jint* pads = env->GetIntArrayElements(padsArr, nullptr);
    jint* ticks = ticksArr ? env->GetIntArrayElements(ticksArr, nullptr) : nullptr;
    jfloat* vels = velArr ? env->GetFloatArrayElements(velArr, nullptr) : nullptr;
    jfloat* shifts = shiftArr ? env->GetFloatArrayElements(shiftArr, nullptr) : nullptr;
    jint* durs = durArr ? env->GetIntArrayElements(durArr, nullptr) : nullptr;
    jfloat* pitches = pitchArr ? env->GetFloatArrayElements(pitchArr, nullptr) : nullptr;

    bool ok = engine->applyPatternSnapshot(
        lengthSteps,
        count,
        reinterpret_cast<const int32_t*>(pads),
        reinterpret_cast<const int32_t*>(ticks),
        vels,
        shifts,
        reinterpret_cast<const int32_t*>(durs),
        pitches
    );

    if (pads) env->ReleaseIntArrayElements(padsArr, pads, JNI_ABORT);
    if (ticks) env->ReleaseIntArrayElements(ticksArr, ticks, JNI_ABORT);
    if (vels) env->ReleaseFloatArrayElements(velArr, vels, JNI_ABORT);
    if (shifts) env->ReleaseFloatArrayElements(shiftArr, shifts, JNI_ABORT);
    if (durs) env->ReleaseIntArrayElements(durArr, durs, JNI_ABORT);
    if (pitches) env->ReleaseFloatArrayElements(pitchArr, pitches, JNI_ABORT);

    return ok ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jfloatArray JNICALL
Java_com_example_NativeEngine_nativeExportActiveNotesFlat(JNIEnv *env, jobject thiz) {
    AudioEngine* engine = getEngine();
    if (!engine) return nullptr;

    // 6 floats per active note: pad, tick, velocity, shift, durationTicks, pitchOffset
    constexpr int32_t MAX_EXPORT_NOTES = 1024;
    std::unique_ptr<float[]> flat(new (std::nothrow) float[MAX_EXPORT_NOTES * 6]);
    if (!flat) return nullptr;
    int32_t count = 0;

    int32_t patLenSteps = engine->getPatternLength();
    int32_t maxTicks = std::min<int32_t>(MAX_TICKS, std::max<int32_t>(1, patLenSteps) * 2);

    for (int32_t p = 0; p < static_cast<int32_t>(NUM_PADS) && count < MAX_EXPORT_NOTES; ++p) {
        for (int32_t t = 0; t < maxTicks && count < MAX_EXPORT_NOTES; ++t) {
            bool act = false;
            float vel = 1.0f;
            float sh = 0.0f;
            uint16_t dur = 2;
            engine->getTick(static_cast<uint8_t>(p), static_cast<uint16_t>(t), act, vel, sh, dur);
            if (act) {
                int32_t base = count * 6;
                flat[base]     = static_cast<float>(p);
                flat[base + 1] = static_cast<float>(t);
                flat[base + 2] = vel;
                flat[base + 3] = sh;
                flat[base + 4] = static_cast<float>(dur);
                flat[base + 5] = 0.0f;
                count++;
            }
        }
    }

    for (size_t m = 0; m < MAX_MELODIC_NOTES && count < MAX_EXPORT_NOTES; ++m) {
        uint8_t mp = 0;
        uint16_t mt = 0, mdur = 2;
        float mvel = 1.0f, msh = 0.0f, mpitch = 0.0f;
        if (engine->getMelodicNote(m, mp, mt, mvel, msh, mdur, mpitch) && mt < maxTicks) {
            int32_t base = count * 6;
            flat[base]     = static_cast<float>(mp);
            flat[base + 1] = static_cast<float>(mt);
            flat[base + 2] = mvel;
            flat[base + 3] = msh;
            flat[base + 4] = static_cast<float>(mdur);
            flat[base + 5] = mpitch;
            count++;
        }
    }

    jfloatArray out = env->NewFloatArray(count * 6);
    if (!out) return nullptr;
    if (count > 0) {
        env->SetFloatArrayRegion(out, 0, count * 6, flat.get());
    }
    return out;
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeClearPattern(JNIEnv *env, jobject thiz) {
    AudioEngine* engine = getEngine();
    return (engine && engine->clearPattern()) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeClearPadPattern(JNIEnv *env, jobject thiz, jint pad) {
    AudioEngine* engine = getEngine();
    return (engine && engine->clearPadPattern(static_cast<uint8_t>(pad))) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeLoadPresetPattern(JNIEnv *env, jobject thiz, jint presetId) {
    AudioEngine* engine = getEngine();
    return (engine && engine->loadPresetPattern(presetId)) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jint JNICALL
Java_com_example_NativeEngine_nativeGetPatternVersion(JNIEnv *env, jobject thiz) {
    AudioEngine* engine = getEngine();
    return engine ? static_cast<jint>(engine->getPatternVersion()) : 0;
}

// ==========================================
// Per-Pad EQ, BPM Stretch & Mixer Routing
// ==========================================

JNIEXPORT jint JNICALL
Java_com_example_NativeEngine_nativeGetPadMixerChannel(JNIEnv *env, jobject thiz, jint padIndex) {
    AudioEngine* engine = getEngine();
    return engine ? static_cast<jint>(engine->getPadMixerChannel(static_cast<uint8_t>(padIndex))) : -1;
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeIsPadStretchEnabled(JNIEnv *env, jobject thiz, jint padIndex) {
    AudioEngine* engine = getEngine();
    return (engine && engine->isPadStretchEnabled(static_cast<uint8_t>(padIndex))) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jfloat JNICALL
Java_com_example_NativeEngine_nativeGetPadStretchBeats(JNIEnv *env, jobject thiz, jint padIndex) {
    AudioEngine* engine = getEngine();
    return engine ? engine->getPadStretchBeats(static_cast<uint8_t>(padIndex)) : 16.0f;
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeIsPadEqEnabled(JNIEnv *env, jobject thiz, jint padIndex) {
    AudioEngine* engine = getEngine();
    return (engine && engine->isPadEqEnabled(static_cast<uint8_t>(padIndex))) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jfloat JNICALL
Java_com_example_NativeEngine_nativeGetPadEqParam(JNIEnv *env, jobject thiz, jint padIndex, jint eqParamId) {
    AudioEngine* engine = getEngine();
    return engine ? engine->getPadEqParam(static_cast<uint8_t>(padIndex), static_cast<uint8_t>(eqParamId)) : 0.0f;
}

JNIEXPORT void JNICALL
Java_com_example_NativeEngine_nativeSetEqMonitorPad(JNIEnv *env, jobject thiz, jint padIndex) {
    AudioEngine* engine = getEngine();
    if (engine) {
        engine->setEqMonitorPad(padIndex);
    }
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeReadLiveEqTelemetry(JNIEnv *env, jobject thiz, jfloatArray out134Arr) {
    AudioEngine* engine = getEngine();
    if (!engine || !out134Arr) return JNI_FALSE;
    if (env->GetArrayLength(out134Arr) < 134) return JNI_FALSE;
    float local[134];
    if (!engine->readLiveEqTelemetry(local)) return JNI_FALSE;
    env->SetFloatArrayRegion(out134Arr, 0, 134, local);
    return JNI_TRUE;
}

// ==========================================
// 10-Channel x 10-Slot Mixer JNI Bindings
// ==========================================

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeSetMixerChannelVolume(JNIEnv *env, jobject thiz, jint ch, jfloat vol) {
    AudioEngine* engine = getEngine();
    return (engine && engine->setMixerChannelVolume(static_cast<uint8_t>(ch), vol)) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jfloat JNICALL
Java_com_example_NativeEngine_nativeGetMixerChannelVolume(JNIEnv *env, jobject thiz, jint ch) {
    AudioEngine* engine = getEngine();
    return engine ? engine->getMixerChannelVolume(static_cast<uint8_t>(ch)) : 0.85f;
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeSetMixerChannelPan(JNIEnv *env, jobject thiz, jint ch, jfloat pan) {
    AudioEngine* engine = getEngine();
    return (engine && engine->setMixerChannelPan(static_cast<uint8_t>(ch), pan)) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jfloat JNICALL
Java_com_example_NativeEngine_nativeGetMixerChannelPan(JNIEnv *env, jobject thiz, jint ch) {
    AudioEngine* engine = getEngine();
    return engine ? engine->getMixerChannelPan(static_cast<uint8_t>(ch)) : 0.0f;
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeSetMixerChannelSpatialPan(JNIEnv *env, jobject thiz, jint ch, jfloat x, jfloat y, jfloat z) {
    AudioEngine* engine = getEngine();
    return (engine && engine->setMixerChannelSpatialPan(static_cast<uint8_t>(ch), x, y, z)) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jfloat JNICALL
Java_com_example_NativeEngine_nativeGetMixerChannelPanY(JNIEnv *env, jobject thiz, jint ch) {
    AudioEngine* engine = getEngine();
    return engine ? engine->getMixerChannelPanY(static_cast<uint8_t>(ch)) : 0.0f;
}

JNIEXPORT jfloat JNICALL
Java_com_example_NativeEngine_nativeGetMixerChannelPanZ(JNIEnv *env, jobject thiz, jint ch) {
    AudioEngine* engine = getEngine();
    return engine ? engine->getMixerChannelPanZ(static_cast<uint8_t>(ch)) : 0.0f;
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeSetMixerChannelMute(JNIEnv *env, jobject thiz, jint ch, jboolean mute) {
    AudioEngine* engine = getEngine();
    return (engine && engine->setMixerChannelMute(static_cast<uint8_t>(ch), mute == JNI_TRUE)) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeGetMixerChannelMute(JNIEnv *env, jobject thiz, jint ch) {
    AudioEngine* engine = getEngine();
    return (engine && engine->getMixerChannelMute(static_cast<uint8_t>(ch))) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeSetMixerChannelSolo(JNIEnv *env, jobject thiz, jint ch, jboolean solo) {
    AudioEngine* engine = getEngine();
    return (engine && engine->setMixerChannelSolo(static_cast<uint8_t>(ch), solo == JNI_TRUE)) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeGetMixerChannelSolo(JNIEnv *env, jobject thiz, jint ch) {
    AudioEngine* engine = getEngine();
    return (engine && engine->getMixerChannelSolo(static_cast<uint8_t>(ch))) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jfloat JNICALL
Java_com_example_NativeEngine_nativeGetMixerChannelPeak(JNIEnv *env, jobject thiz, jint ch) {
    AudioEngine* engine = getEngine();
    return engine ? engine->getMixerChannelPeak(static_cast<uint8_t>(ch)) : 0.0f;
}

JNIEXPORT jfloat JNICALL
Java_com_example_NativeEngine_nativeGetMixerChannelPeakL(JNIEnv *env, jobject thiz, jint ch) {
    AudioEngine* engine = getEngine();
    return engine ? engine->getMixerChannelPeakL(static_cast<uint8_t>(ch)) : 0.0f;
}

JNIEXPORT jfloat JNICALL
Java_com_example_NativeEngine_nativeGetMixerChannelPeakR(JNIEnv *env, jobject thiz, jint ch) {
    AudioEngine* engine = getEngine();
    return engine ? engine->getMixerChannelPeakR(static_cast<uint8_t>(ch)) : 0.0f;
}

JNIEXPORT jfloat JNICALL
Java_com_example_NativeEngine_nativeGetMasterPeakL(JNIEnv *env, jobject thiz) {
    AudioEngine* engine = getEngine();
    return engine ? engine->getMasterPeakL() : 0.0f;
}

JNIEXPORT jfloat JNICALL
Java_com_example_NativeEngine_nativeGetMasterPeakR(JNIEnv *env, jobject thiz) {
    AudioEngine* engine = getEngine();
    return engine ? engine->getMasterPeakR() : 0.0f;
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeSetMixerSlotPlugin(JNIEnv *env, jobject thiz, jint ch, jint slot, jint pluginType) {
    AudioEngine* engine = getEngine();
    return (engine && engine->setMixerSlotPlugin(static_cast<uint8_t>(ch), static_cast<uint8_t>(slot), static_cast<uint8_t>(pluginType))) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jint JNICALL
Java_com_example_NativeEngine_nativeGetMixerSlotPlugin(JNIEnv *env, jobject thiz, jint ch, jint slot) {
    AudioEngine* engine = getEngine();
    return engine ? static_cast<jint>(engine->getMixerSlotPlugin(static_cast<uint8_t>(ch), static_cast<uint8_t>(slot))) : 0;
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeSetMixerSlotBypass(JNIEnv *env, jobject thiz, jint ch, jint slot, jboolean bypassed) {
    AudioEngine* engine = getEngine();
    return (engine && engine->setMixerSlotBypass(static_cast<uint8_t>(ch), static_cast<uint8_t>(slot), bypassed == JNI_TRUE)) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeGetMixerSlotBypass(JNIEnv *env, jobject thiz, jint ch, jint slot) {
    AudioEngine* engine = getEngine();
    return (engine && engine->getMixerSlotBypass(static_cast<uint8_t>(ch), static_cast<uint8_t>(slot))) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeSetMixerSlotParam(JNIEnv *env, jobject thiz, jint ch, jint slot, jint paramIdx, jfloat normValue) {
    AudioEngine* engine = getEngine();
    return (engine && engine->setMixerSlotParam(static_cast<uint8_t>(ch), static_cast<uint8_t>(slot), static_cast<uint8_t>(paramIdx), normValue)) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jfloat JNICALL
Java_com_example_NativeEngine_nativeGetMixerSlotParam(JNIEnv *env, jobject thiz, jint ch, jint slot, jint paramIdx) {
    AudioEngine* engine = getEngine();
    return engine ? engine->getMixerSlotParam(static_cast<uint8_t>(ch), static_cast<uint8_t>(slot), static_cast<uint8_t>(paramIdx)) : 0.5f;
}

JNIEXPORT jfloatArray JNICALL
Java_com_example_NativeEngine_nativeGetMixerSlotMeters(JNIEnv *env, jobject thiz, jint ch, jint slot) {
    AudioEngine* engine = getEngine();
    float buf[5]{0.0f, 0.0f, 0.0f, 0.0f, 0.0f};
    if (engine) {
        engine->getMixerSlotMeters(static_cast<uint8_t>(ch), static_cast<uint8_t>(slot), buf);
    }
    jfloatArray res = env->NewFloatArray(5);
    if (res) {
        env->SetFloatArrayRegion(res, 0, 5, buf);
    }
    return res;
}

JNIEXPORT void JNICALL
Java_com_example_NativeEngine_nativeSetMixerEqMonitorSlot(JNIEnv *env, jobject thiz, jint ch, jint slot) {
    AudioEngine* engine = getEngine();
    if (engine) {
        engine->setMixerEqMonitorSlot(ch, slot);
    }
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeReadMixerEqTelemetry(JNIEnv *env, jobject thiz, jfloatArray out138Arr) {
    AudioEngine* engine = getEngine();
    if (!engine || !out138Arr) return JNI_FALSE;
    if (env->GetArrayLength(out138Arr) < 138) return JNI_FALSE;
    float local[138];
    if (!engine->readMixerEqTelemetry(local)) return JNI_FALSE;
    env->SetFloatArrayRegion(out138Arr, 0, 138, local);
    return JNI_TRUE;
}

JNIEXPORT jfloatArray JNICALL
Java_com_example_NativeEngine_nativeGetOttMeters(JNIEnv *env, jobject thiz, jint ch, jint slot) {
    AudioEngine* engine = getEngine();
    float buf[9]{0.0f};
    if (engine) {
        engine->getOttMeters(static_cast<uint8_t>(ch), static_cast<uint8_t>(slot), buf);
    }
    jfloatArray res = env->NewFloatArray(9);
    if (res) {
        env->SetFloatArrayRegion(res, 0, 9, buf);
    }
    return res;
}

JNIEXPORT jfloatArray JNICALL
Java_com_example_NativeEngine_nativeGetSidechainMeters(JNIEnv *env, jobject thiz, jint ch, jint slot) {
    AudioEngine* engine = getEngine();
    float buf[12]{0.0f};
    if (engine) {
        engine->getSidechainMeters(static_cast<uint8_t>(ch), static_cast<uint8_t>(slot), buf);
    }
    jfloatArray res = env->NewFloatArray(12);
    if (res) {
        env->SetFloatArrayRegion(res, 0, 12, buf);
    }
    return res;
}

// ==========================================
// Master Metering (LUFS / Phase) & Timeline
// ==========================================

JNIEXPORT jfloat JNICALL
Java_com_example_NativeEngine_nativeGetMasterLufs(JNIEnv *env, jobject thiz) {
    AudioEngine* engine = getEngine();
    return engine ? engine->getMasterLufs() : -70.0f;
}

JNIEXPORT jfloat JNICALL
Java_com_example_NativeEngine_nativeGetMasterCorrelation(JNIEnv *env, jobject thiz) {
    AudioEngine* engine = getEngine();
    return engine ? engine->getMasterCorrelation() : 1.0f;
}

JNIEXPORT jfloat JNICALL
Java_com_example_NativeEngine_nativeGetTimelinePlayheadBeat(JNIEnv *env, jobject thiz) {
    AudioEngine* engine = getEngine();
    return engine ? engine->getTimelinePlayheadBeat() : 0.0f;
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeLoadTimelineClip(JNIEnv *env, jobject thiz, jint trackIdx, jobject byteBuffer, jint frames, jint sampleRate) {
    AudioEngine* engine = getEngine();
    if (!engine || !byteBuffer || frames <= 0) {
        return JNI_FALSE;
    }
    const float* interleavedData = static_cast<const float*>(env->GetDirectBufferAddress(byteBuffer));
    if (!interleavedData) {
        return JNI_FALSE;
    }

    auto* sample = new SampleData();
    sample->frames = frames;
    sample->sampleRate = sampleRate;
    sample->isBuiltin = false;
    sample->left = new float[frames];
    sample->right = new float[frames];

    for (int32_t i = 0; i < frames; ++i) {
        sample->left[i] = interleavedData[i * 2];
        sample->right[i] = interleavedData[i * 2 + 1];
    }

    volatile float dummy = 0.0f;
    for (int32_t f = 0; f < frames; f += 1024) {
        dummy += sample->left[f] + sample->right[f];
    }
    (void)dummy;

    engine->drainFreeQueue();
    return engine->swapTimelineClip(static_cast<uint8_t>(trackIdx), sample) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeClearTimelineClip(JNIEnv *env, jobject thiz, jint trackIdx) {
    AudioEngine* engine = getEngine();
    if (!engine) return JNI_FALSE;
    engine->drainFreeQueue();
    return engine->swapTimelineClip(static_cast<uint8_t>(trackIdx), nullptr) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeSetTimelineTrackParam(JNIEnv *env, jobject thiz, jint trackIdx, jint paramId, jfloat value) {
    AudioEngine* engine = getEngine();
    return (engine && engine->setTimelineTrackParam(static_cast<uint8_t>(trackIdx), static_cast<uint8_t>(paramId), value)) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jfloat JNICALL
Java_com_example_NativeEngine_nativeGetTimelineTrackParam(JNIEnv *env, jobject thiz, jint trackIdx, jint paramId) {
    AudioEngine* engine = getEngine();
    return engine ? engine->getTimelineTrackParam(static_cast<uint8_t>(trackIdx), static_cast<uint8_t>(paramId)) : 0.0f;
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeIsTimelineTrackLoaded(JNIEnv *env, jobject thiz, jint trackIdx) {
    AudioEngine* engine = getEngine();
    return (engine && engine->isTimelineTrackLoaded(static_cast<uint8_t>(trackIdx))) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jint JNICALL
Java_com_example_NativeEngine_nativeGetTimelineTrackFrames(JNIEnv *env, jobject thiz, jint trackIdx) {
    AudioEngine* engine = getEngine();
    return engine ? engine->getTimelineTrackFrames(static_cast<uint8_t>(trackIdx)) : 0;
}

JNIEXPORT jint JNICALL
Java_com_example_NativeEngine_nativeGetTimelineTrackSampleRate(JNIEnv *env, jobject thiz, jint trackIdx) {
    AudioEngine* engine = getEngine();
    return engine ? engine->getTimelineTrackSampleRate(static_cast<uint8_t>(trackIdx)) : 48000;
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeSaveTimelineClipToWav(JNIEnv *env, jobject thiz, jint trackIdx, jstring filePath) {
    AudioEngine* engine = getEngine();
    if (!engine || !filePath) return JNI_FALSE;
    const char* pathStr = env->GetStringUTFChars(filePath, nullptr);
    if (!pathStr) return JNI_FALSE;
    bool result = engine->saveTimelineClipToWav(static_cast<uint8_t>(trackIdx), pathStr);
    env->ReleaseStringUTFChars(filePath, pathStr);
    return result ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_example_NativeEngine_nativeSetTimelineSongMode(JNIEnv *env, jobject thiz, jboolean songMode) {
    AudioEngine* engine = getEngine();
    if (engine) engine->setTimelineSongMode(songMode == JNI_TRUE);
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeIsTimelineSongMode(JNIEnv *env, jobject thiz) {
    AudioEngine* engine = getEngine();
    return (engine && engine->isTimelineSongMode()) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_example_NativeEngine_nativeSetTimelineLoop(JNIEnv *env, jobject thiz, jboolean loopEnabled, jfloat loopEndBeat) {
    AudioEngine* engine = getEngine();
    if (engine) engine->setTimelineLoop(loopEnabled == JNI_TRUE, loopEndBeat);
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeSeekTimelineBeat(JNIEnv *env, jobject thiz, jfloat beat) {
    AudioEngine* engine = getEngine();
    return (engine && engine->seekTimelineBeat(beat)) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_example_NativeEngine_nativeSetTimelinePatternSlot(
    JNIEnv *env, jobject thiz,
    jint slotIdx, jint lengthSteps,
    jintArray padsArr, jintArray ticksArr,
    jfloatArray velArr, jfloatArray shiftArr, jintArray durArr, jfloatArray pitchArr) {
    AudioEngine* engine = getEngine();
    if (!engine) return;
    jint count = padsArr ? env->GetArrayLength(padsArr) : 0;
    if (count <= 0) {
        engine->setTimelinePatternSlot(slotIdx, lengthSteps, 0, nullptr, nullptr, nullptr, nullptr, nullptr, nullptr);
        return;
    }
    jint* pads = env->GetIntArrayElements(padsArr, nullptr);
    jint* ticks = ticksArr ? env->GetIntArrayElements(ticksArr, nullptr) : nullptr;
    jfloat* vels = velArr ? env->GetFloatArrayElements(velArr, nullptr) : nullptr;
    jfloat* shifts = shiftArr ? env->GetFloatArrayElements(shiftArr, nullptr) : nullptr;
    jint* durs = durArr ? env->GetIntArrayElements(durArr, nullptr) : nullptr;
    jfloat* pitches = pitchArr ? env->GetFloatArrayElements(pitchArr, nullptr) : nullptr;

    engine->setTimelinePatternSlot(
        slotIdx, lengthSteps, count,
        reinterpret_cast<const int32_t*>(pads),
        reinterpret_cast<const int32_t*>(ticks),
        vels, shifts,
        reinterpret_cast<const int32_t*>(durs),
        pitches
    );

    if (pads) env->ReleaseIntArrayElements(padsArr, pads, JNI_ABORT);
    if (ticks) env->ReleaseIntArrayElements(ticksArr, ticks, JNI_ABORT);
    if (vels) env->ReleaseFloatArrayElements(velArr, vels, JNI_ABORT);
    if (shifts) env->ReleaseFloatArrayElements(shiftArr, shifts, JNI_ABORT);
    if (durs) env->ReleaseIntArrayElements(durArr, durs, JNI_ABORT);
    if (pitches) env->ReleaseFloatArrayElements(pitchArr, pitches, JNI_ABORT);
}

JNIEXPORT void JNICALL
Java_com_example_NativeEngine_nativeSetTimelinePatternClips(
    JNIEnv *env, jobject thiz,
    jintArray patIdxArr, jfloatArray startBeatArr, jfloatArray lenBeatArr, jintArray muteArr) {
    AudioEngine* engine = getEngine();
    if (!engine) return;
    jint count = patIdxArr ? env->GetArrayLength(patIdxArr) : 0;
    if (count <= 0) {
        engine->setTimelinePatternClips(0, nullptr, nullptr, nullptr, nullptr);
        return;
    }
    jint* patIdxs = env->GetIntArrayElements(patIdxArr, nullptr);
    jfloat* starts = startBeatArr ? env->GetFloatArrayElements(startBeatArr, nullptr) : nullptr;
    jfloat* lens = lenBeatArr ? env->GetFloatArrayElements(lenBeatArr, nullptr) : nullptr;
    jint* mutes = muteArr ? env->GetIntArrayElements(muteArr, nullptr) : nullptr;

    engine->setTimelinePatternClips(
        count,
        reinterpret_cast<const int32_t*>(patIdxs),
        starts, lens,
        reinterpret_cast<const int32_t*>(mutes)
    );

    if (patIdxs) env->ReleaseIntArrayElements(patIdxArr, patIdxs, JNI_ABORT);
    if (starts) env->ReleaseFloatArrayElements(startBeatArr, starts, JNI_ABORT);
    if (lens) env->ReleaseFloatArrayElements(lenBeatArr, lens, JNI_ABORT);
    if (mutes) env->ReleaseIntArrayElements(muteArr, mutes, JNI_ABORT);
}

// ==========================================
// Media Browser Preview & Offline Render JNI
// ==========================================

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeLoadAndPlayPreview(JNIEnv *env, jobject thiz, jobject byteBuffer, jint frames, jint sampleRate, jboolean loop) {
    AudioEngine* engine = getEngine();
    if (!engine || !byteBuffer || frames <= 0) return JNI_FALSE;
    const float* interleavedData = static_cast<const float*>(env->GetDirectBufferAddress(byteBuffer));
    if (!interleavedData) return JNI_FALSE;

    auto* sample = new SampleData();
    sample->frames = frames;
    sample->sampleRate = sampleRate;
    sample->isBuiltin = false;
    sample->left = new float[frames];
    sample->right = new float[frames];
    for (int32_t i = 0; i < frames; ++i) {
        sample->left[i] = interleavedData[i * 2];
        sample->right[i] = interleavedData[i * 2 + 1];
    }

    engine->drainFreeQueue();
    return engine->loadAndPlayPreview(sample, loop == JNI_TRUE) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeStopPreview(JNIEnv *env, jobject thiz) {
    AudioEngine* engine = getEngine();
    return (engine && engine->stopPreview()) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeSeekPreview(JNIEnv *env, jobject thiz, jfloat normPos) {
    AudioEngine* engine = getEngine();
    return (engine && engine->seekPreview(normPos)) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_example_NativeEngine_nativeSetPreviewLoop(JNIEnv *env, jobject thiz, jboolean loop) {
    AudioEngine* engine = getEngine();
    if (engine) engine->setPreviewLoop(loop == JNI_TRUE);
}

JNIEXPORT void JNICALL
Java_com_example_NativeEngine_nativeSetPreviewVolume(JNIEnv *env, jobject thiz, jfloat vol) {
    AudioEngine* engine = getEngine();
    if (engine) engine->setPreviewVolume(vol);
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeIsPreviewPlaying(JNIEnv *env, jobject thiz) {
    AudioEngine* engine = getEngine();
    return (engine && engine->isPreviewPlaying()) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jfloat JNICALL
Java_com_example_NativeEngine_nativeGetPreviewPositionNorm(JNIEnv *env, jobject thiz) {
    AudioEngine* engine = getEngine();
    return engine ? engine->getPreviewPositionNorm() : 0.0f;
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeRenderOfflineToFile(
    JNIEnv *env, jobject thiz,
    jstring filePath, jint mode, jint format, jint repeatCount,
    jfloat tailSeconds, jboolean normalize, jboolean includeMasterFx) {
    AudioEngine* engine = getEngine();
    if (!engine || !filePath) return JNI_FALSE;
    const char* pathStr = env->GetStringUTFChars(filePath, nullptr);
    if (!pathStr) return JNI_FALSE;
    bool ok = engine->renderOfflineToFile(
        pathStr, mode, format, repeatCount, tailSeconds,
        normalize == JNI_TRUE, includeMasterFx == JNI_TRUE
    );
    env->ReleaseStringUTFChars(filePath, pathStr);
    return ok ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeRenderOfflineToFileEx(
    JNIEnv *env, jobject thiz,
    jstring filePath, jint mode, jint format,
    jint targetSampleRate, jint interpolationMode,
    jint oversampleFactor, jint tailMode,
    jfloat tailSeconds, jboolean ditherEnabled,
    jboolean normalize, jboolean includeMasterFx,
    jint repeatCount) {
    AudioEngine* engine = getEngine();
    if (!engine || !filePath) return JNI_FALSE;
    const char* pathStr = env->GetStringUTFChars(filePath, nullptr);
    if (!pathStr) return JNI_FALSE;
    bool ok = engine->renderOfflineToFileEx(
        pathStr, mode, format,
        targetSampleRate, interpolationMode,
        oversampleFactor, tailMode,
        tailSeconds, ditherEnabled == JNI_TRUE,
        normalize == JNI_TRUE, includeMasterFx == JNI_TRUE,
        repeatCount
    );
    env->ReleaseStringUTFChars(filePath, pathStr);
    return ok ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_example_NativeEngine_nativeSetLiveOversampling(JNIEnv *env, jobject thiz, jint factor) {
    AudioEngine* engine = getEngine();
    if (engine) engine->setLiveOversampling(factor);
}

JNIEXPORT jint JNICALL
Java_com_example_NativeEngine_nativeGetLiveOversampling(JNIEnv *env, jobject thiz) {
    AudioEngine* engine = getEngine();
    return engine ? engine->getLiveOversampling() : 1;
}

JNIEXPORT jfloat JNICALL
Java_com_example_NativeEngine_nativeGetRenderProgress(JNIEnv *env, jobject thiz) {
    AudioEngine* engine = getEngine();
    return engine ? engine->getRenderProgress() : 0.0f;
}

JNIEXPORT void JNICALL
Java_com_example_NativeEngine_nativeCancelOfflineRender(JNIEnv *env, jobject thiz) {
    AudioEngine* engine = getEngine();
    if (engine) engine->cancelOfflineRender();
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeSwapPads(JNIEnv *env, jobject thiz, jint padA, jint padB) {
    AudioEngine* engine = getEngine();
    return (engine && engine->swapPads(static_cast<uint8_t>(padA), static_cast<uint8_t>(padB))) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeCopyPad(JNIEnv *env, jobject thiz, jint srcIdx, jint dstIdx) {
    AudioEngine* engine = getEngine();
    return (engine && engine->copyPad(static_cast<uint8_t>(srcIdx), static_cast<uint8_t>(dstIdx))) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeMergePads(JNIEnv *env, jobject thiz, jint srcIdx, jint dstIdx) {
    AudioEngine* engine = getEngine();
    return (engine && engine->mergePads(static_cast<uint8_t>(srcIdx), static_cast<uint8_t>(dstIdx))) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeAppendPadToEnd(JNIEnv *env, jobject thiz, jint srcIdx, jint dstIdx) {
    AudioEngine* engine = getEngine();
    return (engine && engine->appendPadToEnd(static_cast<uint8_t>(srcIdx), static_cast<uint8_t>(dstIdx))) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeCloneTimelineClip(JNIEnv *env, jobject thiz, jint srcTrackIdx, jint dstTrackIdx) {
    AudioEngine* engine = getEngine();
    return (engine && engine->cloneTimelineClip(static_cast<uint8_t>(srcTrackIdx), static_cast<uint8_t>(dstTrackIdx))) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_example_NativeEngine_nativeSetActivePatternIndex(JNIEnv *env, jobject thiz, jint idx) {
    AudioEngine* engine = getEngine();
    if (engine) engine->setActivePatternIndex(static_cast<int32_t>(idx));
}

JNIEXPORT void JNICALL
Java_com_example_NativeEngine_nativeSetTimelineAutomationClips(
    JNIEnv *env, jobject thiz,
    jintArray targetTypesArr,
    jintArray targetIdsArr,
    jintArray targetSubIdsArr,
    jintArray targetParamIdsArr,
    jfloatArray startBeatsArr,
    jfloatArray lengthBeatsArr,
    jfloatArray minValsArr,
    jfloatArray maxValsArr,
    jintArray mutesArr,
    jintArray pointCountsArr,
    jfloatArray flatPointBeatsArr,
    jfloatArray flatPointValuesArr,
    jintArray patternIndicesArr) {
    AudioEngine* engine = getEngine();
    if (!engine) return;
    jint count = targetTypesArr ? env->GetArrayLength(targetTypesArr) : 0;
    if (count <= 0) {
        engine->setTimelineAutomationClips(0, nullptr, nullptr, nullptr, nullptr, nullptr, nullptr, nullptr, nullptr, nullptr, nullptr, nullptr, nullptr, nullptr);
        return;
    }

    jint* targetTypes = env->GetIntArrayElements(targetTypesArr, nullptr);
    jint* targetIds = targetIdsArr ? env->GetIntArrayElements(targetIdsArr, nullptr) : nullptr;
    jint* targetSubIds = targetSubIdsArr ? env->GetIntArrayElements(targetSubIdsArr, nullptr) : nullptr;
    jint* targetParamIds = targetParamIdsArr ? env->GetIntArrayElements(targetParamIdsArr, nullptr) : nullptr;
    jfloat* startBeats = startBeatsArr ? env->GetFloatArrayElements(startBeatsArr, nullptr) : nullptr;
    jfloat* lengthBeats = lengthBeatsArr ? env->GetFloatArrayElements(lengthBeatsArr, nullptr) : nullptr;
    jfloat* minVals = minValsArr ? env->GetFloatArrayElements(minValsArr, nullptr) : nullptr;
    jfloat* maxVals = maxValsArr ? env->GetFloatArrayElements(maxValsArr, nullptr) : nullptr;
    jint* mutes = mutesArr ? env->GetIntArrayElements(mutesArr, nullptr) : nullptr;
    jint* pointCounts = pointCountsArr ? env->GetIntArrayElements(pointCountsArr, nullptr) : nullptr;
    jfloat* flatBeats = flatPointBeatsArr ? env->GetFloatArrayElements(flatPointBeatsArr, nullptr) : nullptr;
    jfloat* flatValues = flatPointValuesArr ? env->GetFloatArrayElements(flatPointValuesArr, nullptr) : nullptr;
    jint* patternIndices = patternIndicesArr ? env->GetIntArrayElements(patternIndicesArr, nullptr) : nullptr;

    engine->setTimelineAutomationClips(
        count,
        reinterpret_cast<const int32_t*>(targetTypes),
        reinterpret_cast<const int32_t*>(targetIds),
        reinterpret_cast<const int32_t*>(targetSubIds),
        reinterpret_cast<const int32_t*>(targetParamIds),
        startBeats, lengthBeats, minVals, maxVals,
        reinterpret_cast<const int32_t*>(mutes),
        reinterpret_cast<const int32_t*>(pointCounts),
        flatBeats, flatValues,
        reinterpret_cast<const int32_t*>(patternIndices)
    );

    if (targetTypes) env->ReleaseIntArrayElements(targetTypesArr, targetTypes, JNI_ABORT);
    if (targetIds) env->ReleaseIntArrayElements(targetIdsArr, targetIds, JNI_ABORT);
    if (targetSubIds) env->ReleaseIntArrayElements(targetSubIdsArr, targetSubIds, JNI_ABORT);
    if (targetParamIds) env->ReleaseIntArrayElements(targetParamIdsArr, targetParamIds, JNI_ABORT);
    if (startBeats) env->ReleaseFloatArrayElements(startBeatsArr, startBeats, JNI_ABORT);
    if (lengthBeats) env->ReleaseFloatArrayElements(lengthBeatsArr, lengthBeats, JNI_ABORT);
    if (minVals) env->ReleaseFloatArrayElements(minValsArr, minVals, JNI_ABORT);
    if (maxVals) env->ReleaseFloatArrayElements(maxValsArr, maxVals, JNI_ABORT);
    if (mutes) env->ReleaseIntArrayElements(mutesArr, mutes, JNI_ABORT);
    if (pointCounts) env->ReleaseIntArrayElements(pointCountsArr, pointCounts, JNI_ABORT);
    if (flatBeats) env->ReleaseFloatArrayElements(flatPointBeatsArr, flatBeats, JNI_ABORT);
    if (flatValues) env->ReleaseFloatArrayElements(flatPointValuesArr, flatValues, JNI_ABORT);
    if (patternIndices) env->ReleaseIntArrayElements(patternIndicesArr, patternIndices, JNI_ABORT);
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeRenderPatternToFile(
    JNIEnv *env, jobject thiz,
    jint slotIdx, jstring filePath, jint format,
    jboolean includeInsertsAndSends, jboolean includeMasterFx,
    jint targetSampleRate, jint interpolationMode,
    jint oversampleFactor, jfloat tailSeconds,
    jboolean ditherEnabled, jboolean normalize,
    jint repeatCount) {
    AudioEngine* engine = getEngine();
    if (!engine || !filePath) return JNI_FALSE;
    const char* pathStr = env->GetStringUTFChars(filePath, nullptr);
    if (!pathStr) return JNI_FALSE;
    bool ok = engine->renderPatternToFile(
        slotIdx, pathStr, format,
        includeInsertsAndSends == JNI_TRUE,
        includeMasterFx == JNI_TRUE,
        targetSampleRate, interpolationMode, oversampleFactor,
        tailSeconds, ditherEnabled == JNI_TRUE,
        normalize == JNI_TRUE, repeatCount
    );
    env->ReleaseStringUTFChars(filePath, pathStr);
    return ok ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeConsolidatePatternToPad(
    JNIEnv *env, jobject thiz,
    jint slotIdx, jint targetPadIdx,
    jboolean includeInsertsAndSends, jboolean includeMasterFx,
    jint targetSampleRate) {
    AudioEngine* engine = getEngine();
    if (!engine || targetPadIdx < 0 || targetPadIdx >= static_cast<jint>(NUM_PADS)) return JNI_FALSE;
    bool ok = engine->consolidatePatternToPad(
        slotIdx,
        static_cast<uint8_t>(targetPadIdx),
        includeInsertsAndSends == JNI_TRUE,
        includeMasterFx == JNI_TRUE,
        targetSampleRate
    );
    return ok ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jfloatArray JNICALL
Java_com_example_NativeEngine_nativeConsolidatePatternToPadWithMipmap(
    JNIEnv *env, jobject thiz,
    jint slotIdx, jint targetPadIdx,
    jboolean includeInsertsAndSends, jboolean includeMasterFx,
    jint targetSampleRate, jfloat tailMs, jfloat maxTailFlushMs, jboolean preserveLoopMode) {
    AudioEngine* engine = getEngine();
    if (!engine || targetPadIdx < 0 || targetPadIdx >= static_cast<jint>(NUM_PADS)) return nullptr;
    constexpr int32_t kTotalPeaks = 64 + 256 + 1024;
    float peaks[kTotalPeaks]{};
    int32_t frames = 0;
    bool ok = engine->consolidatePatternToPad(
        slotIdx,
        static_cast<uint8_t>(targetPadIdx),
        includeInsertsAndSends == JNI_TRUE,
        includeMasterFx == JNI_TRUE,
        targetSampleRate,
        tailMs,
        maxTailFlushMs,
        preserveLoopMode == JNI_TRUE,
        peaks,
        &frames
    );
    if (!ok || frames <= 0) return nullptr;
    jfloatArray out = env->NewFloatArray(1 + kTotalPeaks);
    if (!out) return nullptr;
    float framesF = static_cast<float>(frames);
    env->SetFloatArrayRegion(out, 0, 1, &framesF);
    env->SetFloatArrayRegion(out, 1, kTotalPeaks, peaks);
    return out;
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeStartMasterRecording(
    JNIEnv *env, jobject thiz,
    jstring tempRawPath, jboolean recordMasterBus) {
    AudioEngine* engine = getEngine();
    if (!engine) return JNI_FALSE;
    const char* pathStr = tempRawPath ? env->GetStringUTFChars(tempRawPath, nullptr) : nullptr;
    bool ok = engine->startMasterRecording(pathStr, recordMasterBus == JNI_TRUE);
    if (tempRawPath && pathStr) env->ReleaseStringUTFChars(tempRawPath, pathStr);
    return ok ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeStopMasterRecordingAndExport(
    JNIEnv *env, jobject thiz,
    jstring outFilePath, jint format,
    jint targetSampleRate, jboolean normalize) {
    AudioEngine* engine = getEngine();
    if (!engine || !outFilePath) return JNI_FALSE;
    const char* pathStr = env->GetStringUTFChars(outFilePath, nullptr);
    if (!pathStr) return JNI_FALSE;
    bool ok = engine->stopMasterRecordingAndExport(pathStr, format, targetSampleRate, normalize == JNI_TRUE);
    env->ReleaseStringUTFChars(outFilePath, pathStr);
    return ok ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_example_NativeEngine_nativeCancelMasterRecording(JNIEnv *env, jobject thiz) {
    AudioEngine* engine = getEngine();
    if (engine) engine->cancelMasterRecording();
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeIsMasterRecording(JNIEnv *env, jobject thiz) {
    AudioEngine* engine = getEngine();
    return (engine && engine->isMasterRecording()) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jlong JNICALL
Java_com_example_NativeEngine_nativeGetMasterRecordedFrames(JNIEnv *env, jobject thiz) {
    AudioEngine* engine = getEngine();
    return engine ? static_cast<jlong>(engine->getMasterRecordedFrames()) : 0L;
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativePinBackgroundThreadToEfficiencyCores(JNIEnv *env, jobject thiz) {
    (void)env;
    (void)thiz;
    AudioEngine* engine = getEngine();
    return (engine && engine->pinBackgroundThreadToEfficiencyCores()) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeIsAudioThreadPinnedToBigCores(JNIEnv *env, jobject thiz) {
    (void)env;
    (void)thiz;
    AudioEngine* engine = getEngine();
    return (engine && engine->isAudioThreadPinnedToBigCores()) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jstring JNICALL
Java_com_example_NativeEngine_nativeGetCpuTopologySummary(JNIEnv *env, jobject thiz) {
    (void)thiz;
    AudioEngine* engine = getEngine();
    char buf[160]{};
    if (engine) {
        engine->getCpuTopologySummary(buf, sizeof(buf));
    } else {
        auto topo = zampler::detectCpuTopology();
        zampler::formatTopologySummary(topo, buf, sizeof(buf));
    }
    return env->NewStringUTF(buf);
}

// ============================================================================
// SYNFONEX 3-Oscillator Wavetable Synth JNI Bridge
// ============================================================================

JNIEXPORT void JNICALL
Java_com_example_NativeEngine_nativeSetSynfonexEnabled(JNIEnv *env, jobject thiz, jint padIndex, jboolean enabled) {
    (void)env; (void)thiz;
    if (AudioEngine* engine = getEngine()) {
        engine->setSynfonexEnabled(static_cast<uint8_t>(padIndex), enabled == JNI_TRUE);
    }
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeIsSynfonexEnabled(JNIEnv *env, jobject thiz, jint padIndex) {
    (void)env; (void)thiz;
    AudioEngine* engine = getEngine();
    return (engine && engine->isSynfonexEnabled(static_cast<uint8_t>(padIndex))) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_example_NativeEngine_nativeSetSynfonexParam(JNIEnv *env, jobject thiz, jint padIndex, jint paramId, jfloat value) {
    (void)env; (void)thiz;
    if (AudioEngine* engine = getEngine()) {
        engine->setSynfonexParam(static_cast<uint8_t>(padIndex), static_cast<uint8_t>(paramId), value);
    }
}

JNIEXPORT jfloat JNICALL
Java_com_example_NativeEngine_nativeGetSynfonexParam(JNIEnv *env, jobject thiz, jint padIndex, jint paramId) {
    (void)env; (void)thiz;
    AudioEngine* engine = getEngine();
    return engine ? engine->getSynfonexParam(static_cast<uint8_t>(padIndex), static_cast<uint8_t>(paramId)) : 0.0f;
}

JNIEXPORT void JNICALL
Java_com_example_NativeEngine_nativeLoadSynfonexPreset(JNIEnv *env, jobject thiz, jint padIndex, jint presetId) {
    (void)env; (void)thiz;
    if (AudioEngine* engine = getEngine()) {
        engine->loadSynfonexPreset(static_cast<uint8_t>(padIndex), presetId);
    }
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativePushSynfonexAutoEvent(JNIEnv *env, jobject thiz, jint padIndex, jint paramId, jdouble tickPos, jfloat value, jint scope) {
    (void)env; (void)thiz;
    AudioEngine* engine = getEngine();
    return (engine && engine->pushSynfonexAutoEvent(
        static_cast<uint8_t>(padIndex),
        static_cast<uint8_t>(paramId),
        tickPos,
        value,
        static_cast<uint8_t>(scope)
    )) ? JNI_TRUE : JNI_FALSE;
}

// ============================================================================
// Per-Pad Mini Sidechain (Duck + Mask + Adaptive Gullfoss EQ) JNI Bridge
// ============================================================================

JNIEXPORT void JNICALL
Java_com_example_NativeEngine_nativeSetPadSidechainSource(JNIEnv *env, jobject thiz, jint targetPad, jint sourcePad, jboolean enabled) {
    (void)env; (void)thiz;
    if (AudioEngine* engine = getEngine()) {
        engine->setPadSidechainSource(static_cast<uint8_t>(targetPad), static_cast<uint8_t>(sourcePad), enabled == JNI_TRUE);
    }
}

JNIEXPORT jlong JNICALL
Java_com_example_NativeEngine_nativeGetPadSidechainMask(JNIEnv *env, jobject thiz, jint targetPad) {
    (void)env; (void)thiz;
    AudioEngine* engine = getEngine();
    return engine ? static_cast<jlong>(engine->getPadSidechainMask(static_cast<uint8_t>(targetPad))) : 0L;
}

JNIEXPORT void JNICALL
Java_com_example_NativeEngine_nativeSetPadSidechainParams(JNIEnv *env, jobject thiz, jint targetPad, jfloat duckAmt, jfloat releaseMs, jfloat maskAmt, jfloat adaptAmt) {
    (void)env; (void)thiz;
    if (AudioEngine* engine = getEngine()) {
        engine->setPadSidechainParams(static_cast<uint8_t>(targetPad), duckAmt, releaseMs, maskAmt, adaptAmt);
    }
}

JNIEXPORT jfloatArray JNICALL
Java_com_example_NativeEngine_nativeGetPadSidechainParams(JNIEnv *env, jobject thiz, jint targetPad) {
    (void)thiz;
    AudioEngine* engine = getEngine();
    float out[5]{0.0f, 120.0f, 0.0f, 0.0f, 0.0f};
    if (engine) engine->getPadSidechainParams(static_cast<uint8_t>(targetPad), out);
    jfloatArray res = env->NewFloatArray(5);
    if (!res) return nullptr;
    env->SetFloatArrayRegion(res, 0, 5, out);
    return res;
}

JNIEXPORT jfloat JNICALL
Java_com_example_NativeEngine_nativeGetPadSidechainGr(JNIEnv *env, jobject thiz, jint targetPad) {
    (void)env; (void)thiz;
    AudioEngine* engine = getEngine();
    return engine ? engine->getPadSidechainGr(static_cast<uint8_t>(targetPad)) : 0.0f;
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeGetPadSidechainTelemetry(JNIEnv *env, jobject thiz, jint targetPad, jfloatArray out3) {
    (void)thiz;
    if (!out3 || env->GetArrayLength(out3) < 3) return JNI_FALSE;
    AudioEngine* engine = getEngine();
    float buf[3]{0.0f, 0.0f, 0.0f};
    if (engine) {
        engine->getPadSidechainTelemetry(static_cast<uint8_t>(targetPad), buf);
    }
    env->SetFloatArrayRegion(out3, 0, 3, buf);
    return engine ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeReadLiveScopeStereo(JNIEnv *env, jobject thiz, jfloatArray outL, jfloatArray outR) {
    (void)thiz;
    if (!outL || !outR) return JNI_FALSE;
    AudioEngine* engine = getEngine();
    if (!engine) return JNI_FALSE;
    const jsize lenL = env->GetArrayLength(outL);
    const jsize lenR = env->GetArrayLength(outR);
    jsize n = (lenL < lenR) ? lenL : lenR;
    if (n <= 0) return JNI_FALSE;
    if (n > 512) n = 512;
    float tmpL[512];
    float tmpR[512];
    if (!engine->readLiveScopeStereo(tmpL, tmpR, static_cast<int32_t>(n))) return JNI_FALSE;
    env->SetFloatArrayRegion(outL, 0, n, tmpL);
    env->SetFloatArrayRegion(outR, 0, n, tmpR);
    return JNI_TRUE;
}

JNIEXPORT jlong JNICALL
Java_com_example_NativeEngine_nativeGetActivePadPlaybackMask(JNIEnv *env, jobject thiz) {
    (void)env; (void)thiz;
    AudioEngine* engine = getEngine();
    return engine ? static_cast<jlong>(engine->getActivePadPlaybackMask()) : 0LL;
}

// ============================================================================
// In-App Recorder Master PCM Tap & Unified Rust Bridge (ABI v3)
// ============================================================================

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeStartInAppRecAudioTap(JNIEnv *env, jobject thiz) {
    (void)env; (void)thiz;
    AudioEngine* engine = getEngine();
    return (engine && engine->startInAppRecAudioTap()) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_example_NativeEngine_nativeStopInAppRecAudioTap(JNIEnv *env, jobject thiz) {
    (void)env; (void)thiz;
    if (AudioEngine* engine = getEngine()) engine->stopInAppRecAudioTap();
}

JNIEXPORT jint JNICALL
Java_com_example_NativeEngine_nativeDrainInAppRecAudio(JNIEnv *env, jobject thiz, jfloatArray outInterleaved, jint maxFloats) {
    (void)thiz;
    if (!outInterleaved || maxFloats <= 0) return 0;
    AudioEngine* engine = getEngine();
    if (!engine) return 0;
    const jsize arrLen = env->GetArrayLength(outInterleaved);
    const int32_t cap = std::min<int32_t>(static_cast<int32_t>(arrLen), static_cast<int32_t>(maxFloats));
    if (cap <= 0) return 0;
    float tmp[4096];
    int32_t totalRead = 0;
    while (totalRead < cap) {
        const int32_t chunkCap = std::min<int32_t>(4096, cap - totalRead);
        const int32_t got = engine->drainInAppRecAudio(tmp, chunkCap);
        if (got <= 0) break;
        env->SetFloatArrayRegion(outInterleaved, totalRead, got, tmp);
        totalRead += got;
        if (got < chunkCap) break;
    }
    return static_cast<jint>(totalRead);
}

JNIEXPORT jlong JNICALL
Java_com_example_NativeEngine_nativeGetInAppRecAudioDropped(JNIEnv *env, jobject thiz) {
    (void)env; (void)thiz;
    AudioEngine* engine = getEngine();
    return engine ? static_cast<jlong>(engine->getInAppRecAudioDropped()) : 0LL;
}

JNIEXPORT jint JNICALL
Java_com_example_NativeEngine_nativeGetInAppRecAudioSampleRate(JNIEnv *env, jobject thiz) {
    (void)env; (void)thiz;
    AudioEngine* engine = getEngine();
    return engine ? static_cast<jint>(engine->getInAppRecAudioSampleRate()) : 48000;
}

JNIEXPORT jstring JNICALL
Java_com_example_NativeEngine_nativeGetRustBridgeInfo(JNIEnv *env, jobject thiz) {
    (void)thiz;
    char buf[192]{};
    if (AudioEngine* engine = getEngine()) {
        engine->getRustBridgeInfo(buf, sizeof(buf));
    } else {
        std::snprintf(buf, sizeof(buf), "ENGINE_OFFLINE|ABI=%u|COMPAT=1|CRATES=zampler-ffi", ZAMPLER_RUST_ABI_VERSION);
    }
    return env->NewStringUTF(buf);
}

JNIEXPORT jint JNICALL
Java_com_example_NativeEngine_nativeGetRustAbiVersion(JNIEnv *env, jobject thiz) {
    (void)env; (void)thiz;
    AudioEngine* engine = getEngine();
    return engine ? static_cast<jint>(engine->getRustAbiVersion()) : static_cast<jint>(ZAMPLER_RUST_ABI_VERSION);
}

JNIEXPORT jboolean JNICALL
Java_com_example_NativeEngine_nativeIsRustCoreLinked(JNIEnv *env, jobject thiz) {
    (void)env; (void)thiz;
    return zampler::RustEngineAdapter::isRustLinked() ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_example_NativeEngine_nativeSetRustRecorderConfig(
    JNIEnv *env, jobject thiz,
    jint fps, jint codec, jint width, jint height,
    jint bitrateMbps, jint ringMb, jint sampleRateHz, jboolean appOnly) {
    (void)env; (void)thiz;
    if (AudioEngine* engine = getEngine()) {
        engine->setRustRecorderConfig(fps, codec, width, height, bitrateMbps, ringMb, sampleRateHz, appOnly == JNI_TRUE);
    }
}

JNIEXPORT void JNICALL
Java_com_example_NativeEngine_nativeUpdateRustRecorderTelemetry(JNIEnv *env, jobject thiz, jlongArray stats9) {
    (void)thiz;
    if (!stats9 || env->GetArrayLength(stats9) < 9) return;
    AudioEngine* engine = getEngine();
    if (!engine) return;
    jlong buf[9]{};
    env->GetLongArrayRegion(stats9, 0, 9, buf);
    int64_t converted[9]{};
    for (int i = 0; i < 9; ++i) converted[i] = static_cast<int64_t>(buf[i]);
    engine->updateRustRecorderTelemetry(converted);
}

JNIEXPORT jlongArray JNICALL
Java_com_example_NativeEngine_nativeGetRustRecorderStats(JNIEnv *env, jobject thiz) {
    (void)thiz;
    AudioEngine* engine = getEngine();
    int64_t raw[9]{};
    if (engine) engine->getRustRecorderStats(raw);
    jlongArray out = env->NewLongArray(9);
    if (!out) return nullptr;
    jlong buf[9]{};
    for (int i = 0; i < 9; ++i) buf[i] = static_cast<jlong>(raw[i]);
    env->SetLongArrayRegion(out, 0, 9, buf);
    return out;
}

} // extern "C"
