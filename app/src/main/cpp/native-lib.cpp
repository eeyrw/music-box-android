#include <jni.h>
#include <string>
#include <vector>
#include "MusicBoxEngine.h"
#include "AudioVisualCalc.h"


extern "C" JNIEXPORT jstring JNICALL
Java_com_yuan_musicbox_audio_MusicBoxEngine_stringFromJNI(
        JNIEnv *env,
        jobject /* this */) {

#if defined(__aarch64__) || defined(__x86_64__)
    std::string hello = "Hello from Native Code Music Box with 64bit CPU";
#else
    std::string hello = "Hello from Native Code Music Box with 32bit CPU";
#endif
    return env->NewStringUTF(hello.c_str());
}

std::vector<int> convertJavaArrayToVector(JNIEnv *env, jintArray intArray) {
    std::vector<int> v;
    jsize length = env->GetArrayLength(intArray);
    if (length > 0) {
        jint *elements = env->GetIntArrayElements(intArray, nullptr);
        v.insert(v.end(), &elements[0], &elements[length]);
        // Unpin the memory for the array, or free the copy.
        env->ReleaseIntArrayElements(intArray, elements, 0);
    }
    return v;
}

extern "C" {
/**
 * Start the audio engine
 *
 * @param env
 * @param instance
 * @param jCpuIds - CPU core IDs which the audio process should affine to
 * @return a pointer to the audio engine. This should be passed to other methods
 */
JNIEXPORT jlong JNICALL
Java_com_yuan_musicbox_audio_MusicBoxEngine_createNativeEngine(JNIEnv *env, jclass clazz,
                                                           jintArray jCpuIds) {
    std::vector<int> cpuIds = convertJavaArrayToVector(env, jCpuIds);
    LOGD("cpu ids size: %d", static_cast<int>(cpuIds.size()));
    MusicBoxEngine *engine = new MusicBoxEngine(std::move(cpuIds));
    LOGD("Engine Started");
    return reinterpret_cast<jlong>(engine);
}

JNIEXPORT void JNICALL
Java_com_yuan_musicbox_audio_MusicBoxEngine_deleteNativeEngine(JNIEnv *env, jclass instance,
                                                           jlong jEngineHandle) {
    auto engine = reinterpret_cast<MusicBoxEngine *>(jEngineHandle);
    if (engine) {
        delete engine;
    } else {
        LOGD("Engine invalid, call startEngine() to create");
    }
}

JNIEXPORT void JNICALL
Java_com_yuan_musicbox_audio_MusicBoxEngine_nativeSetDefaultStreamValues(JNIEnv *env,
                                                                     jclass type,
                                                                     jint sampleRate,
                                                                     jint framesPerBurst) {
    oboe::DefaultStreamValues::SampleRate = (int32_t) sampleRate;
    oboe::DefaultStreamValues::FramesPerBurst = (int32_t) framesPerBurst;
}

} // extern "C"

extern "C"
JNIEXPORT void JNICALL
Java_com_yuan_musicbox_audio_MusicBoxEngine_nativeNoteOn(JNIEnv *env, jclass thiz, jlong engine_handle,
                                                     jint note) {
    auto *engine = reinterpret_cast<MusicBoxEngine *>(engine_handle);
    if (engine) {
        engine->noteOn(static_cast<uint8_t>(note));
    } else {
        LOGE("Engine handle is invalid, call createEngine() to create a new one");
    }
}extern "C"
JNIEXPORT void JNICALL
Java_com_yuan_musicbox_audio_MusicBoxEngine_nativePause(JNIEnv *env, jclass thiz, jlong engine_handle,
                                                    jboolean is_pause) {
    auto *engine = reinterpret_cast<MusicBoxEngine *>(engine_handle);
    if (engine) {
        engine->pause(static_cast<bool>(is_pause));
    } else {
        LOGE("Engine handle is invalid, call createEngine() to create a new one");
    }
}

extern "C"
JNIEXPORT void JNICALL
Java_com_yuan_musicbox_audio_MusicBoxEngine_nativeStopAndFlush(JNIEnv *env, jclass thiz,
                                                               jlong engine_handle) {
    auto *engine = reinterpret_cast<MusicBoxEngine *>(engine_handle);
    if (engine) {
        engine->stopAndFlush();
    } else {
        LOGE("Engine handle is invalid, call createEngine() to create a new one");
    }
}

extern "C"
JNIEXPORT void JNICALL
Java_com_yuan_musicbox_audio_MusicBoxEngine_nativeResetForNewTrack(JNIEnv *env, jclass thiz,
                                                                   jlong engine_handle) {
    auto *engine = reinterpret_cast<MusicBoxEngine *>(engine_handle);
    if (engine) {
        engine->resetForNewTrack();
    } else {
        LOGE("Engine handle is invalid, call createEngine() to create a new one");
    }
}

extern "C"
JNIEXPORT void JNICALL
Java_com_yuan_musicbox_audio_MusicBoxEngine_nativeSetSpectrumMode(JNIEnv *env, jclass thiz,
                                                              jlong engine_handle,
                                                              jint mode) {
    auto *engine = reinterpret_cast<MusicBoxEngine *>(engine_handle);
    if (engine) {
        engine->setSpectrumMode(static_cast<int>(mode));
    }
}

extern "C"
JNIEXPORT jfloatArray JNICALL
Java_com_yuan_musicbox_audio_MusicBoxEngine_nativeGetWaveformData(JNIEnv *env, jclass thiz,
                                                              jlong engine_handle) {
    //1.新建长度len数组
    jfloatArray jarr = env->NewFloatArray(VISUAL_POINTS);
    if (jarr == nullptr) {
        return nullptr;
    }
    //2.获取数组指针
    jfloat *arr = env->GetFloatArrayElements(jarr, NULL);
    if (arr == nullptr) {
        env->DeleteLocalRef(jarr);
        return nullptr;
    }
    //3.赋值
    auto *engine = reinterpret_cast<MusicBoxEngine *>(engine_handle);
    if (engine) {
        engine->readWaveformData(arr, VISUAL_POINTS);
    } else {
        LOGE("Engine handle is invalid, call createEngine() to create a new one");
        memset(arr, 0, VISUAL_POINTS * sizeof(float));
    }
    //4.释放资源
    env->ReleaseFloatArrayElements(jarr, arr, 0);
    //5.返回数组
    return jarr;
}


extern "C"
JNIEXPORT jfloatArray JNICALL
Java_com_yuan_musicbox_audio_MusicBoxEngine_nativeGetSpectrumData(JNIEnv *env, jclass thiz,
                                                              jlong engine_handle) {
    //1.新建长度len数组
    jfloatArray jarr = env->NewFloatArray(SPECTRUM_BANDS);
    if (jarr == nullptr) {
        return nullptr;
    }
    //2.获取数组指针
    jfloat *arr = env->GetFloatArrayElements(jarr, NULL);
    if (arr == nullptr) {
        env->DeleteLocalRef(jarr);
        return nullptr;
    }
    //3.赋值
    auto *engine = reinterpret_cast<MusicBoxEngine *>(engine_handle);
    if (engine) {
        engine->readSpectrumData(arr, SPECTRUM_BANDS);
    } else {
        LOGE("Engine handle is invalid, call createEngine() to create a new one");
        for (int i = 0; i < SPECTRUM_BANDS; i++) {
            arr[i] = DB_SILENCE;
        }
    }
    //4.释放资源
    env->ReleaseFloatArrayElements(jarr, arr, 0);
    //5.返回数组
    return jarr;
}


extern "C"
JNIEXPORT jobject JNICALL
Java_com_yuan_musicbox_audio_MusicBoxEngine_nativeGetVuLevel(JNIEnv *env, jclass thiz,
                                                         jlong engine_handle) {
    auto *engine = reinterpret_cast<MusicBoxEngine *>(engine_handle);
    if (engine) {
        const VuLevel *frame = engine->vuMeterProcessor.snapshot.beginRead();
        if (!frame) return nullptr;

        jclass cls = env->FindClass("com/yuan/musicbox/model/VuLevel");
        if (cls == nullptr) {
            engine->vuMeterProcessor.snapshot.endRead(frame);
            return nullptr;
        }
        jmethodID ctor = env->GetMethodID(cls, "<init>", "()V");
        if (ctor == nullptr) {
            engine->vuMeterProcessor.snapshot.endRead(frame);
            return nullptr;
        }
        jobject obj = env->NewObject(cls, ctor);
        if (obj == nullptr) {
            engine->vuMeterProcessor.snapshot.endRead(frame);
            return nullptr;
        }

        jfieldID fidRms = env->GetFieldID(cls, "rmsDb", "F");
        jfieldID fidPeak = env->GetFieldID(cls, "peakDb", "F");
        jfieldID fidHold = env->GetFieldID(cls, "peakHoldDb", "F");
        if (fidRms == nullptr || fidPeak == nullptr || fidHold == nullptr) {
            engine->vuMeterProcessor.snapshot.endRead(frame);
            return nullptr;
        }

        env->SetFloatField(obj, fidRms, frame->rmsDb);
        env->SetFloatField(obj, fidPeak, frame->peakDb);
        env->SetFloatField(obj, fidHold, frame->peakHoldDb);

        engine->vuMeterProcessor.snapshot.endRead(frame);

        return obj;
    } else {
        LOGE("Engine handle is invalid, call createEngine() to create a new one");
        return nullptr;
    }


}

extern "C"
JNIEXPORT void JNICALL
Java_com_yuan_musicbox_audio_MusicBoxEngine_nativeResetSynthesizer(JNIEnv *env, jclass clazz,
                                                               jlong engine_handle) {
    auto *engine = reinterpret_cast<MusicBoxEngine *>(engine_handle);
    if (engine) {
        engine->resetSynthesizer();
    } else {
        LOGE("Engine handle is invalid, call createEngine() to create a new one");
    }
}

extern "C"
JNIEXPORT jboolean JNICALL
Java_com_yuan_musicbox_audio_MusicBoxEngine_nativeIsSilent(JNIEnv *env, jclass clazz,
                                                           jlong engine_handle) {
    auto *engine = reinterpret_cast<MusicBoxEngine *>(engine_handle);
    return engine && engine->isSilent() ? JNI_TRUE : JNI_FALSE;
}