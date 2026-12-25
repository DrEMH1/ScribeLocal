#include <jni.h>
#include <android/log.h>

#include <algorithm>
#include <atomic>
#include <memory>
#include <mutex>
#include <string>
#include <vector>

#include "llama.h"

#define LOG_TAG "ScribeLlama"
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace {

constexpr int32_t kPromptBatch = 512;

struct LlamaHandle {
    llama_model* model = nullptr;
    llama_context* ctx = nullptr;
    int32_t n_ctx = 0;
    std::atomic<bool> abort_requested{false};
};

std::once_flag g_backend_once;

LlamaHandle* as_handle(jlong raw) {
    return reinterpret_cast<LlamaHandle*>(raw);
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

}  // namespace

extern "C" {

JNIEXPORT jlong JNICALL
Java_com_scribelocal_engine_LlamaNative_nativeInit(JNIEnv* env, jobject, jstring model_path,
                                                   jint n_ctx, jint n_threads) {
    std::call_once(g_backend_once, [] { llama_backend_init(); });

    const std::string path = to_std_string(env, model_path);

    llama_model_params mparams = llama_model_default_params();
    mparams.n_gpu_layers = 0;
    mparams.use_mmap = true;

    llama_model* model = llama_load_model_from_file(path.c_str(), mparams);
    if (model == nullptr) {
        LOGE("llama_load_model_from_file failed for %s", path.c_str());
        throw_java(env, "java/lang/IllegalStateException", "llama: failed to load model");
        return 0;
    }

    llama_context_params cparams = llama_context_default_params();
    cparams.n_ctx = static_cast<uint32_t>(n_ctx);
    cparams.n_batch = kPromptBatch;
    cparams.n_ubatch = kPromptBatch;
    cparams.n_threads = n_threads;
    cparams.n_threads_batch = n_threads;

    llama_context* ctx = llama_new_context_with_model(model, cparams);
    if (ctx == nullptr) {
        llama_free_model(model);
        throw_java(env, "java/lang/IllegalStateException", "llama: failed to create context");
        return 0;
    }

    auto* handle = new LlamaHandle();
    handle->model = model;
    handle->ctx = ctx;
    handle->n_ctx = n_ctx;
    return reinterpret_cast<jlong>(handle);
}

JNIEXPORT jstring JNICALL
Java_com_scribelocal_engine_LlamaNative_nativeGenerate(JNIEnv* env, jobject, jlong raw_handle,
                                                       jstring prompt_j, jint max_new_tokens) {
    LlamaHandle* handle = as_handle(raw_handle);
    if (handle == nullptr || handle->ctx == nullptr) {
        throw_java(env, "java/lang/IllegalStateException", "llama: handle is released");
        return nullptr;
    }

    handle->abort_requested.store(false, std::memory_order_relaxed);

    const std::string prompt = to_std_string(env, prompt_j);
    const llama_model* model = handle->model;

    std::vector<llama_token> tokens(prompt.size() + 16);
    int32_t n = llama_tokenize(model, prompt.c_str(), static_cast<int32_t>(prompt.size()),
                               tokens.data(), static_cast<int32_t>(tokens.size()),
                               true, true);
    if (n < 0) {
        tokens.resize(static_cast<size_t>(-n));
        n = llama_tokenize(model, prompt.c_str(), static_cast<int32_t>(prompt.size()),
                           tokens.data(), static_cast<int32_t>(tokens.size()), true, true);
    }
    if (n <= 0) {
        throw_java(env, "java/lang/RuntimeException", "llama: tokenization failed");
        return nullptr;
    }
    if (n + max_new_tokens > handle->n_ctx) {
        throw_java(env, "java/lang/IllegalArgumentException",
                   "llama: prompt of " + std::to_string(n) + " tokens plus " +
                   std::to_string(max_new_tokens) + " new tokens exceeds context " +
                   std::to_string(handle->n_ctx));
        return nullptr;
    }

    llama_kv_cache_clear(handle->ctx);
    for (int32_t pos = 0; pos < n; pos += kPromptBatch) {
        const int32_t chunk = std::min(kPromptBatch, n - pos);
        if (llama_decode(handle->ctx, llama_batch_get_one(tokens.data() + pos, chunk, pos, 0)) != 0) {
            throw_java(env, "java/lang/RuntimeException", "llama: prompt decode failed");
            return nullptr;
        }
    }

    llama_sampler* sampler_raw = llama_sampler_chain_init(llama_sampler_chain_default_params());
    llama_sampler_chain_add(sampler_raw, llama_sampler_init_greedy());
    std::unique_ptr<llama_sampler, decltype(&llama_sampler_free)> sampler(sampler_raw,
                                                                         &llama_sampler_free);

    std::string output;
    std::vector<char> piece(256);

    for (int32_t i = 0; i < max_new_tokens; ++i) {
        if (handle->abort_requested.load(std::memory_order_relaxed)) {
            throw_java(env, "java/lang/RuntimeException", "llama: generation aborted");
            return nullptr;
        }

        const llama_token id = llama_sampler_sample(sampler.get(), handle->ctx, -1);
        if (llama_token_is_eog(model, id)) break;

        int32_t len = llama_token_to_piece(model, id, piece.data(),
                                           static_cast<int32_t>(piece.size()), 0, true);
        if (len < 0) {
            piece.resize(static_cast<size_t>(-len));
            len = llama_token_to_piece(model, id, piece.data(),
                                       static_cast<int32_t>(piece.size()), 0, true);
        }
        if (len > 0) output.append(piece.data(), static_cast<size_t>(len));

        llama_token next = id;
        if (llama_decode(handle->ctx, llama_batch_get_one(&next, 1, n + i, 0)) != 0) {
            throw_java(env, "java/lang/RuntimeException", "llama: decode step failed");
            return nullptr;
        }
    }

    return utf8_to_jstring(env, output);
}

JNIEXPORT void JNICALL
Java_com_scribelocal_engine_LlamaNative_nativeAbort(JNIEnv*, jobject, jlong raw_handle) {
    LlamaHandle* handle = as_handle(raw_handle);
    if (handle != nullptr) {
        handle->abort_requested.store(true, std::memory_order_relaxed);
    }
}

JNIEXPORT void JNICALL
Java_com_scribelocal_engine_LlamaNative_nativeFree(JNIEnv*, jobject, jlong raw_handle) {
    LlamaHandle* handle = as_handle(raw_handle);
    if (handle == nullptr) return;
    if (handle->ctx != nullptr) llama_free(handle->ctx);
    if (handle->model != nullptr) llama_free_model(handle->model);
    delete handle;
}

}  // extern "C"
