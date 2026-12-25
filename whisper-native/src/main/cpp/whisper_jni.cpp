#include <jni.h>
#include <android/log.h>

#include <atomic>
#include <string>

#include "whisper.h"

#define LOG_TAG "ScribeWhisper"
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace {

struct WhisperHandle {
    whisper_context* ctx = nullptr;
    std::atomic<bool> abort_requested{false};
};

WhisperHandle* as_handle(jlong raw) {
    return reinterpret_cast<WhisperHandle*>(raw);
}

bool abort_callback(void* user_data) {
    return static_cast<WhisperHandle*>(user_data)->abort_requested.load(std::memory_order_relaxed);
}

void throw_java(JNIEnv* env, const char* class_name, const std::string& message) {
    jclass cls = env->FindClass(class_name);
    if (cls != nullptr) {
        env->ThrowNew(cls, message.c_str());
        env->DeleteLocalRef(cls);
    }
}

std::string to_std_string(JNIEnv* env, jstring value) {
    if (value == nullptr) return {};
    const char* chars = env->GetStringUTFChars(value, nullptr);
    if (chars == nullptr) return {};
    std::string out(chars);
    env->ReleaseStringUTFChars(value, chars);
    return out;
}

jstring utf8_to_jstring(JNIEnv* env, const std::string& value) {
    jbyteArray bytes = env->NewByteArray(static_cast<jsize>(value.size()));
    env->SetByteArrayRegion(bytes, 0, static_cast<jsize>(value.size()),
                            reinterpret_cast<const jbyte*>(value.data()));
    jclass string_cls = env->FindClass("java/lang/String");
    jmethodID ctor = env->GetMethodID(string_cls, "<init>", "([BLjava/lang/String;)V");
    jstring charset = env->NewStringUTF("UTF-8");
    jstring result = static_cast<jstring>(env->NewObject(string_cls, ctor, bytes, charset));
    env->DeleteLocalRef(charset);
    env->DeleteLocalRef(string_cls);
    env->DeleteLocalRef(bytes);
    return result;
}

std::string trim(const std::string& s) {
    const auto first = s.find_first_not_of(" \t\r\n");
    if (first == std::string::npos) return {};
    const auto last = s.find_last_not_of(" \t\r\n");
    return s.substr(first, last - first + 1);
}

}  // namespace

extern "C" {

JNIEXPORT jlong JNICALL
Java_com_scribelocal_engine_WhisperNative_nativeInit(JNIEnv* env, jobject, jstring model_path) {
    const std::string path = to_std_string(env, model_path);

    whisper_context_params params = whisper_context_default_params();
    params.use_gpu = false;

    whisper_context* ctx = whisper_init_from_file_with_params(path.c_str(), params);
    if (ctx == nullptr) {
        LOGE("whisper_init_from_file_with_params failed for %s", path.c_str());
        throw_java(env, "java/lang/IllegalStateException", "whisper: failed to load model");
        return 0;
    }

    auto* handle = new WhisperHandle();
    handle->ctx = ctx;
    return reinterpret_cast<jlong>(handle);
}

JNIEXPORT jstring JNICALL
Java_com_scribelocal_engine_WhisperNative_nativeTranscribe(JNIEnv* env, jobject, jlong raw_handle,
                                                           jfloatArray samples, jstring language,
                                                           jint n_threads) {
    WhisperHandle* handle = as_handle(raw_handle);
    if (handle == nullptr || handle->ctx == nullptr) {
        throw_java(env, "java/lang/IllegalStateException", "whisper: handle is released");
        return nullptr;
    }
    if (samples == nullptr) {
        throw_java(env, "java/lang/IllegalArgumentException", "whisper: null sample buffer");
        return nullptr;
    }

    const std::string lang = to_std_string(env, language);
    const jsize count = env->GetArrayLength(samples);

    jfloat* pcm = env->GetFloatArrayElements(samples, nullptr);
    if (pcm == nullptr) {
        throw_java(env, "java/lang/OutOfMemoryError", "whisper: cannot pin sample buffer");
        return nullptr;
    }

    handle->abort_requested.store(false, std::memory_order_relaxed);

    whisper_full_params params = whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
    params.n_threads = n_threads;
    params.language = lang.c_str();
    params.translate = false;
    params.no_timestamps = true;
    params.print_special = false;
    params.print_progress = false;
    params.print_realtime = false;
    params.print_timestamps = false;
    params.abort_callback = abort_callback;
    params.abort_callback_user_data = handle;

    const int rc = whisper_full(handle->ctx, params, pcm, count);
    env->ReleaseFloatArrayElements(samples, pcm, JNI_ABORT);

    if (rc != 0) {
        const bool aborted = handle->abort_requested.load(std::memory_order_relaxed);
        LOGE("whisper_full returned %d (aborted=%d)", rc, aborted);
        throw_java(env, "java/lang/RuntimeException",
                   aborted ? "whisper: transcription aborted"
                           : "whisper: transcription failed, code " + std::to_string(rc));
        return nullptr;
    }

    std::string text;
    const int segments = whisper_full_n_segments(handle->ctx);
    for (int i = 0; i < segments; ++i) {
        const char* segment = whisper_full_get_segment_text(handle->ctx, i);
        if (segment != nullptr) text += segment;
    }
    return utf8_to_jstring(env, trim(text));
}

JNIEXPORT jstring JNICALL
Java_com_scribelocal_engine_WhisperNative_nativeDetectedLanguage(JNIEnv* env, jobject, jlong raw_handle) {
    WhisperHandle* handle = as_handle(raw_handle);
    if (handle == nullptr || handle->ctx == nullptr) {
        throw_java(env, "java/lang/IllegalStateException", "whisper: handle is released");
        return nullptr;
    }
    const int id = whisper_full_lang_id(handle->ctx);
    const char* name = id >= 0 ? whisper_lang_str(id) : nullptr;
    return utf8_to_jstring(env, name != nullptr ? name : "unknown");
}

JNIEXPORT void JNICALL
Java_com_scribelocal_engine_WhisperNative_nativeAbort(JNIEnv*, jobject, jlong raw_handle) {
    WhisperHandle* handle = as_handle(raw_handle);
    if (handle != nullptr) {
        handle->abort_requested.store(true, std::memory_order_relaxed);
    }
}

JNIEXPORT void JNICALL
Java_com_scribelocal_engine_WhisperNative_nativeFree(JNIEnv*, jobject, jlong raw_handle) {
    WhisperHandle* handle = as_handle(raw_handle);
    if (handle == nullptr) return;
    if (handle->ctx != nullptr) whisper_free(handle->ctx);
    delete handle;
}

}  // extern "C"
