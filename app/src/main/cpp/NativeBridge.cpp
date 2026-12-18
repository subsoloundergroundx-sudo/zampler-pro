#include <jni.h>
#include <memory>
#include "AudioEngine.h"

static std::unique_ptr<AudioEngine> sAudioEngine;

extern "C" {

JNIEXPORT jboolean JNICALL
Java_com_example_audio_NativeAudioEngine_initEngine(JNIEnv *env, jobject thiz) {
    if (!sAudioEngine) {
        sAudioEngine = std::make_unique<AudioEngine>();
    }
    return JNI_TRUE;
}

JNIEXPORT jboolean JNICALL
Java_com_example_audio_NativeAudioEngine_startEngine(JNIEnv *env, jobject thiz) {
    if (sAudioEngine) {
        return sAudioEngine->start() ? JNI_TRUE : JNI_FALSE;
    }
    return JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_stopEngine(JNIEnv *env, jobject thiz) {
    if (sAudioEngine) {
        sAudioEngine->stop();
    }
}

JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_triggerPad(JNIEnv *env, jobject thiz, jint padId, jfloat velocity, jfloat pitchRatio) {
    if (sAudioEngine) {
        AudioCommand cmd{};
        cmd.type = AudioCommandType::TRIGGER_PAD;
        cmd.padId = static_cast<uint8_t>(padId);
        cmd.param1 = velocity;
        cmd.param2 = pitchRatio;
        sAudioEngine->postCommand(cmd);
    }
}

JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_stopPad(JNIEnv *env, jobject thiz, jint padId) {
    if (sAudioEngine) {
        AudioCommand cmd{};
        cmd.type = AudioCommandType::STOP_PAD;
        cmd.padId = static_cast<uint8_t>(padId);
        sAudioEngine->postCommand(cmd);
    }
}

JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_loadPadSample(JNIEnv *env, jobject thiz, jint padId, jfloatArray data, jint numFrames, jint sampleRate) {
    if (sAudioEngine && data != nullptr) {
        jfloat *elements = env->GetFloatArrayElements(data, nullptr);
        if (elements != nullptr) {
            sAudioEngine->loadSampleData(static_cast<uint8_t>(padId), elements, static_cast<size_t>(numFrames), sampleRate);
            env->ReleaseFloatArrayElements(data, elements, JNI_ABORT);
        }
    }
}

JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setPadCrop(JNIEnv *env, jobject thiz, jint padId, jfloat startNorm, jfloat endNorm) {
    if (sAudioEngine) {
        AudioCommand cmd{};
        cmd.type = AudioCommandType::SET_PAD_CROP;
        cmd.padId = static_cast<uint8_t>(padId);
        cmd.param1 = startNorm;
        cmd.param2 = endNorm;
        sAudioEngine->postCommand(cmd);
    }
}

JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setPadLoop(JNIEnv *env, jobject thiz, jint padId, jboolean loop) {
    if (sAudioEngine) {
        AudioCommand cmd{};
        cmd.type = AudioCommandType::SET_PAD_LOOP;
        cmd.padId = static_cast<uint8_t>(padId);
        cmd.extra = loop ? 1 : 0;
        sAudioEngine->postCommand(cmd);
    }
}

JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setPadOneShot(JNIEnv *env, jobject thiz, jint padId, jboolean oneShot) {
    if (sAudioEngine) {
        AudioCommand cmd{};
        cmd.type = AudioCommandType::SET_PAD_ONE_SHOT;
        cmd.padId = static_cast<uint8_t>(padId);
        cmd.extra = oneShot ? 1 : 0;
        sAudioEngine->postCommand(cmd);
    }
}

JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setPadReverse(JNIEnv *env, jobject thiz, jint padId, jboolean reverse) {
    if (sAudioEngine) {
        AudioCommand cmd{};
        cmd.type = AudioCommandType::SET_PAD_REVERSE;
        cmd.padId = static_cast<uint8_t>(padId);
        cmd.extra = reverse ? 1 : 0;
        sAudioEngine->postCommand(cmd);
    }
}

JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setPadBus(JNIEnv *env, jobject thiz, jint padId, jint busId) {
    if (sAudioEngine) {
        AudioCommand cmd{};
        cmd.type = AudioCommandType::SET_PAD_BUS;
        cmd.padId = static_cast<uint8_t>(padId);
        cmd.busId = static_cast<uint8_t>(busId);
        sAudioEngine->postCommand(cmd);
    }
}

JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setPadVolume(JNIEnv *env, jobject thiz, jint padId, jfloat volume) {
    if (sAudioEngine) {
        AudioCommand cmd{};
        cmd.type = AudioCommandType::SET_PAD_VOLUME;
        cmd.padId = static_cast<uint8_t>(padId);
        cmd.param1 = volume;
        sAudioEngine->postCommand(cmd);
    }
}

JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setPadPan(JNIEnv *env, jobject thiz, jint padId, jfloat pan) {
    if (sAudioEngine) {
        AudioCommand cmd{};
        cmd.type = AudioCommandType::SET_PAD_PAN;
        cmd.padId = static_cast<uint8_t>(padId);
        cmd.param1 = pan;
        sAudioEngine->postCommand(cmd);
    }
}

JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setPadPitch(JNIEnv *env, jobject thiz, jint padId, jfloat pitchRatio) {
    if (sAudioEngine) {
        AudioCommand cmd{};
        cmd.type = AudioCommandType::SET_PAD_PITCH;
        cmd.padId = static_cast<uint8_t>(padId);
        cmd.param1 = pitchRatio;
        sAudioEngine->postCommand(cmd);
    }
}

JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setTempo(JNIEnv *env, jobject thiz, jfloat bpm) {
    if (sAudioEngine) {
        AudioCommand cmd{};
        cmd.type = AudioCommandType::SET_TEMPO;
        cmd.param1 = bpm;
        sAudioEngine->postCommand(cmd);
    }
}

JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setSwing(JNIEnv *env, jobject thiz, jfloat swing) {
    if (sAudioEngine) {
        AudioCommand cmd{};
        cmd.type = AudioCommandType::SET_SWING;
        cmd.param1 = swing;
        sAudioEngine->postCommand(cmd);
    }
}

JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setSeqStep(JNIEnv *env, jobject thiz, jint step, jint padId, jboolean active, jfloat velocity) {
    if (sAudioEngine) {
        AudioCommand cmd{};
        cmd.type = AudioCommandType::SET_SEQ_STEP;
        cmd.extra = static_cast<uint8_t>(step);
        cmd.padId = static_cast<uint8_t>(padId);
        cmd.param1 = active ? 1.0f : 0.0f;
        cmd.param2 = velocity;
        sAudioEngine->postCommand(cmd);
    }
}

JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setSeqPlaying(JNIEnv *env, jobject thiz, jboolean playing) {
    if (sAudioEngine) {
        AudioCommand cmd{};
        cmd.type = AudioCommandType::SET_SEQ_PLAYING;
        cmd.extra = playing ? 1 : 0;
        sAudioEngine->postCommand(cmd);
    }
}

JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_clearSequence(JNIEnv *env, jobject thiz) {
    if (sAudioEngine) {
        AudioCommand cmd{};
        cmd.type = AudioCommandType::CLEAR_SEQUENCE;
        sAudioEngine->postCommand(cmd);
    }
}

JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setBusVolume(JNIEnv *env, jobject thiz, jint busId, jfloat volume) {
    if (sAudioEngine) {
        AudioCommand cmd{};
        cmd.type = AudioCommandType::SET_BUS_VOLUME;
        cmd.busId = static_cast<uint8_t>(busId);
        cmd.param1 = volume;
        sAudioEngine->postCommand(cmd);
    }
}

JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setBusPan(JNIEnv *env, jobject thiz, jint busId, jfloat pan) {
    if (sAudioEngine) {
        AudioCommand cmd{};
        cmd.type = AudioCommandType::SET_BUS_PAN;
        cmd.busId = static_cast<uint8_t>(busId);
        cmd.param1 = pan;
        sAudioEngine->postCommand(cmd);
    }
}

JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setBusMute(JNIEnv *env, jobject thiz, jint busId, jboolean mute) {
    if (sAudioEngine) {
        AudioCommand cmd{};
        cmd.type = AudioCommandType::SET_BUS_MUTE;
        cmd.busId = static_cast<uint8_t>(busId);
        cmd.extra = mute ? 1 : 0;
        sAudioEngine->postCommand(cmd);
    }
}

JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setBusSolo(JNIEnv *env, jobject thiz, jint busId, jboolean solo) {
    if (sAudioEngine) {
        AudioCommand cmd{};
        cmd.type = AudioCommandType::SET_BUS_SOLO;
        cmd.busId = static_cast<uint8_t>(busId);
        cmd.extra = solo ? 1 : 0;
        sAudioEngine->postCommand(cmd);
    }
}

JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setBusDpc(JNIEnv *env, jobject thiz, jint busId, jfloat inGain, jfloat thresh, jfloat outGain, jboolean enabled) {
    if (sAudioEngine) {
        AudioCommand cmd{};
        cmd.type = AudioCommandType::SET_BUS_DPC;
        cmd.busId = static_cast<uint8_t>(busId);
        cmd.param1 = inGain;
        cmd.param2 = thresh;
        cmd.param3 = outGain;
        cmd.extra = enabled ? 1 : 0;
        sAudioEngine->postCommand(cmd);
    }
}

JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setBusFilter(JNIEnv *env, jobject thiz, jint busId, jint filterType, jfloat cutoffHz, jfloat resonance) {
    if (sAudioEngine) {
        AudioCommand cmd{};
        cmd.type = AudioCommandType::SET_BUS_FILTER;
        cmd.busId = static_cast<uint8_t>(busId);
        cmd.extra = static_cast<uint8_t>(filterType);
        cmd.param1 = cutoffHz;
        cmd.param2 = resonance;
        sAudioEngine->postCommand(cmd);
    }
}

JNIEXPORT void JNICALL
Java_com_example_audio_NativeAudioEngine_setPerformFx(JNIEnv *env, jobject thiz, jint fxIndex, jfloat amount) {
    if (sAudioEngine) {
        AudioCommand cmd{};
        cmd.type = AudioCommandType::SET_PERFORM_FX;
        cmd.extra = static_cast<uint8_t>(fxIndex);
        cmd.param1 = amount;
        sAudioEngine->postCommand(cmd);
    }
}

JNIEXPORT jfloat JNICALL
Java_com_example_audio_NativeAudioEngine_getBusPeak(JNIEnv *env, jobject thiz, jint busId) {
    if (sAudioEngine) {
        return sAudioEngine->getBusPeak(static_cast<uint8_t>(busId));
    }
    return 0.0f;
}

JNIEXPORT jfloat JNICALL
Java_com_example_audio_NativeAudioEngine_getMasterPeakL(JNIEnv *env, jobject thiz) {
    if (sAudioEngine) {
        return sAudioEngine->getMasterPeakL();
    }
    return 0.0f;
}

JNIEXPORT jfloat JNICALL
Java_com_example_audio_NativeAudioEngine_getMasterPeakR(JNIEnv *env, jobject thiz) {
    if (sAudioEngine) {
        return sAudioEngine->getMasterPeakR();
    }
    return 0.0f;
}

JNIEXPORT jint JNICALL
Java_com_example_audio_NativeAudioEngine_getCurrentStep(JNIEnv *env, jobject thiz) {
    if (sAudioEngine) {
        return sAudioEngine->getCurrentStep();
    }
    return 0;
}

JNIEXPORT jboolean JNICALL
Java_com_example_audio_NativeAudioEngine_isSequencerPlaying(JNIEnv *env, jobject thiz) {
    if (sAudioEngine) {
        return sAudioEngine->isSequencerPlaying() ? JNI_TRUE : JNI_FALSE;
    }
    return JNI_FALSE;
}

} // extern "C"
