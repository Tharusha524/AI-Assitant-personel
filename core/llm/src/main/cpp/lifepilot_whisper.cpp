// JNI bridge to whisper.cpp (MIT) for offline speech recognition. It uses the same ggml
// libraries as llama.cpp (one copy in the app), including the CPU variant picked at start.
#include <jni.h>
#include <android/log.h>

#include <atomic>
#include <string>

#include "ggml-backend.h"
#include "whisper.h"

#define TAG "LifePilotWhisper"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, TAG, __VA_ARGS__)

namespace {

struct Recognizer {
    whisper_context *ctx = nullptr;
    std::atomic<bool> cancel{false};
};

void android_log(ggml_log_level level, const char *text, void *) {
    if (level >= GGML_LOG_LEVEL_WARN) __android_log_print(ANDROID_LOG_WARN, TAG, "%s", text);
}

bool should_abort(void *data) {
    return static_cast<Recognizer *>(data)->cancel.load();
}

} // namespace

extern "C" {

JNIEXPORT void JNICALL
Java_com_lifepilot_core_llm_whisper_WhisperNative_init(JNIEnv *env, jobject, jstring nativeLibDir) {
    whisper_log_set(android_log, nullptr);
    // Loads the CPU backends if the text engine has not done so yet (the registry is shared).
    if (ggml_backend_dev_count() == 0) {
        const char *dir = env->GetStringUTFChars(nativeLibDir, nullptr);
        ggml_backend_load_all_from_path(dir);
        env->ReleaseStringUTFChars(nativeLibDir, dir);
    }
    LOGI("whisper.cpp ready: %s", whisper_print_system_info());
}

JNIEXPORT jlong JNICALL
Java_com_lifepilot_core_llm_whisper_WhisperNative_load(JNIEnv *env, jobject, jstring path) {
    if (ggml_backend_dev_count() == 0) {
        LOGE("no CPU backend found; cannot run the speech model");
        return 0;
    }
    const char *model = env->GetStringUTFChars(path, nullptr);
    whisper_context_params params = whisper_context_default_params();
    params.use_gpu = false;
    params.flash_attn = false;
    whisper_context *ctx = whisper_init_from_file_with_params(model, params);
    env->ReleaseStringUTFChars(path, model);
    if (ctx == nullptr) {
        LOGE("could not load the speech model");
        return 0;
    }
    auto *r = new Recognizer();
    r->ctx = ctx;
    return reinterpret_cast<jlong>(r);
}

JNIEXPORT void JNICALL
Java_com_lifepilot_core_llm_whisper_WhisperNative_free(JNIEnv *, jobject, jlong handle) {
    auto *r = reinterpret_cast<Recognizer *>(handle);
    if (r == nullptr) return;
    whisper_free(r->ctx);
    delete r;
}

JNIEXPORT void JNICALL
Java_com_lifepilot_core_llm_whisper_WhisperNative_cancel(JNIEnv *, jobject, jlong handle) {
    auto *r = reinterpret_cast<Recognizer *>(handle);
    if (r != nullptr) r->cancel.store(true);
}

/**
 * Turns 16 kHz mono audio into text. Returns the text as UTF-8 bytes (Sinhala-safe),
 * or null if it failed or was cancelled. audioCtx 0 means the model's full window; expect may be null.
 */
JNIEXPORT jbyteArray JNICALL
Java_com_lifepilot_core_llm_whisper_WhisperNative_transcribe(
        JNIEnv *env, jobject, jlong handle, jfloatArray samples, jstring language, jint threads, jint audioCtx, jstring expect) {
    auto *r = reinterpret_cast<Recognizer *>(handle);
    if (r == nullptr) return nullptr;
    r->cancel.store(false);

    const char *lang = env->GetStringUTFChars(language, nullptr);
    const std::string lang_code = lang;
    env->ReleaseStringUTFChars(language, lang);
    std::string expected;
    if (expect != nullptr) {
        const char *words = env->GetStringUTFChars(expect, nullptr);
        expected = words;
        env->ReleaseStringUTFChars(expect, words);
    }

    whisper_full_params p = whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
    p.n_threads = threads;
    p.language = lang_code.c_str();
    p.detect_language = false;
    p.translate = false;
    p.no_context = true;
    p.no_timestamps = true;
    p.single_segment = false;
    p.print_special = false;
    p.print_progress = false;
    p.print_realtime = false;
    p.print_timestamps = false;
    p.suppress_blank = true;
    p.suppress_nst = true;
    p.audio_ctx = audioCtx;
    // Words the user is likely to say, so "flashlight" wins over words that only sound like it.
    p.initial_prompt = expected.empty() ? nullptr : expected.c_str();
    // One try only: trying again when unsure can take several times longer.
    p.temperature_inc = 0.0f;
    // Nobody says more than about 8 word pieces a second; without a limit noise can make it repeat itself.
    p.max_tokens = 24 + 8 * env->GetArrayLength(samples) / 16000;
    p.abort_callback = should_abort;
    p.abort_callback_user_data = r;

    const jsize n = env->GetArrayLength(samples);
    jfloat *audio = env->GetFloatArrayElements(samples, nullptr);
    const int rc = whisper_full(r->ctx, p, audio, n);
    env->ReleaseFloatArrayElements(samples, audio, JNI_ABORT);
    if (rc != 0 || r->cancel.load()) return nullptr;

    std::string text;
    const int segments = whisper_full_n_segments(r->ctx);
    for (int i = 0; i < segments; i++) text += whisper_full_get_segment_text(r->ctx, i);

    jbyteArray out = env->NewByteArray((jsize) text.size());
    env->SetByteArrayRegion(out, 0, (jsize) text.size(), reinterpret_cast<const jbyte *>(text.data()));
    return out;
}

} // extern "C"
