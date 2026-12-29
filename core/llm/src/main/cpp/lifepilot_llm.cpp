// JNI bridge between LifePilot and llama.cpp.
//
// One Engine per loaded model. All calls for one engine come from a single Kotlin thread
// (see LlamaEngine.kt); only cancel() may be called from another thread.

#include <jni.h>
#include <android/log.h>

#include <atomic>
#include <cstring>
#include <string>
#include <vector>
#include <algorithm>
#include <chrono>
#include <cmath>

#include "ggml-backend.h"
#include "llama.h"
#include "common.h"

#define TAG "LifePilotLlm"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, TAG, __VA_ARGS__)
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, TAG, __VA_ARGS__)

namespace {

// Finish reasons, kept in step with FinishReason in Kotlin.
constexpr int FINISH_STOP = 0;
constexpr int FINISH_LENGTH = 1;
constexpr int FINISH_CANCELLED = 2;
constexpr int FINISH_PROMPT_TOO_LONG = 3;
constexpr int FINISH_ERROR = 4;
constexpr int FINISH_BAD_GRAMMAR = 5;

struct Engine {
    llama_model *model = nullptr;
    llama_context *ctx = nullptr;
    int n_ctx = 0;
    int n_batch = 0;
    // Tokens now in the context's memory, so the next request can reuse the shared start.
    std::vector<llama_token> cached;
    std::atomic<bool> cancel{false};
    // Recurrent and hybrid models (e.g. Qwen3.5) cannot drop the end of their memory, so a
    // snapshot is kept of the fixed prompt start (made by a prompt-only request) and restored.
    bool recurrent = false;
    std::vector<uint8_t> snapshot;
    std::vector<llama_token> snapshot_tokens;
};

std::string g_last_error;

// ---- UTF-8 <-> Java strings. JNI's own UTF functions use "modified UTF-8", which breaks on
// emoji and other characters outside the BMP, so convert by hand.

std::string to_utf8(JNIEnv *env, jstring text) {
    if (text == nullptr) return {};
    const jsize len = env->GetStringLength(text);
    const jchar *chars = env->GetStringChars(text, nullptr);
    std::string out;
    out.reserve(len * 3);
    for (jsize i = 0; i < len; i++) {
        uint32_t cp = chars[i];
        if (cp >= 0xD800 && cp <= 0xDBFF && i + 1 < len && chars[i + 1] >= 0xDC00 && chars[i + 1] <= 0xDFFF) {
            cp = 0x10000 + ((cp - 0xD800) << 10) + (chars[i + 1] - 0xDC00);
            i++;
        } else if (cp >= 0xD800 && cp <= 0xDFFF) {
            cp = 0xFFFD;
        }
        if (cp < 0x80) {
            out += (char) cp;
        } else if (cp < 0x800) {
            out += (char) (0xC0 | (cp >> 6));
            out += (char) (0x80 | (cp & 0x3F));
        } else if (cp < 0x10000) {
            out += (char) (0xE0 | (cp >> 12));
            out += (char) (0x80 | ((cp >> 6) & 0x3F));
            out += (char) (0x80 | (cp & 0x3F));
        } else {
            out += (char) (0xF0 | (cp >> 18));
            out += (char) (0x80 | ((cp >> 12) & 0x3F));
            out += (char) (0x80 | ((cp >> 6) & 0x3F));
            out += (char) (0x80 | (cp & 0x3F));
        }
    }
    env->ReleaseStringChars(text, chars);
    return out;
}

// Length of the longest prefix of [s] that is complete UTF-8. A token can end in the middle
// of a character (common for Sinhala), so the rest waits for the next token.
size_t complete_utf8_prefix(const std::string &s) {
    size_t i = 0;
    const size_t n = s.size();
    while (i < n) {
        const auto c = (unsigned char) s[i];
        size_t len = c < 0x80 ? 1 : (c >> 5) == 0x6 ? 2 : (c >> 4) == 0xE ? 3 : (c >> 3) == 0x1E ? 4 : 1;
        if (i + len > n) break;
        i += len;
    }
    return i;
}

jstring from_utf8(JNIEnv *env, const std::string &s) {
    std::vector<jchar> out;
    out.reserve(s.size());
    size_t i = 0;
    while (i < s.size()) {
        const auto c = (unsigned char) s[i];
        uint32_t cp;
        size_t len;
        if (c < 0x80) { cp = c; len = 1; }
        else if ((c >> 5) == 0x6) { cp = c & 0x1F; len = 2; }
        else if ((c >> 4) == 0xE) { cp = c & 0x0F; len = 3; }
        else if ((c >> 3) == 0x1E) { cp = c & 0x07; len = 4; }
        else { out.push_back(0xFFFD); i++; continue; }
        if (i + len > s.size()) { out.push_back(0xFFFD); break; }
        bool ok = true;
        for (size_t k = 1; k < len; k++) {
            const auto cc = (unsigned char) s[i + k];
            if ((cc >> 6) != 0x2) { ok = false; break; }
            cp = (cp << 6) | (cc & 0x3F);
        }
        if (!ok) { out.push_back(0xFFFD); i++; continue; }
        if (cp >= 0x10000) {
            cp -= 0x10000;
            out.push_back((jchar) (0xD800 + (cp >> 10)));
            out.push_back((jchar) (0xDC00 + (cp & 0x3FF)));
        } else {
            out.push_back((jchar) cp);
        }
        i += len;
    }
    return env->NewString(out.data(), (jsize) out.size());
}

void android_log(ggml_log_level level, const char *text, void *) {
    const int prio = level == GGML_LOG_LEVEL_ERROR ? ANDROID_LOG_ERROR
                   : level == GGML_LOG_LEVEL_WARN ? ANDROID_LOG_WARN
                   : ANDROID_LOG_DEBUG;
    __android_log_write(prio, TAG, text);
}

bool abort_requested(void *data) {
    return static_cast<Engine *>(data)->cancel.load();
}

Engine *as_engine(jlong handle) { return reinterpret_cast<Engine *>(handle); }

// Decodes tokens[from..] at positions from..; only the last one produces logits.
bool decode_from(Engine *e, const std::vector<llama_token> &tokens, size_t from) {
    common_batch batch(e->ctx);
    for (size_t i = from; i < tokens.size(); i += e->n_batch) {
        const size_t end = std::min(tokens.size(), i + (size_t) e->n_batch);
        batch.clear();
        for (size_t j = i; j < end; j++) {
            batch.add(tokens[j], (llama_pos) j, 0, j == tokens.size() - 1);
        }
        if (llama_process(e->ctx, LLAMA_PROCESS_TYPE_DECODE, batch.get()) != 0) return false;
        e->cached.insert(e->cached.end(), tokens.begin() + i, tokens.begin() + end);
    }
    return true;
}

} // namespace

extern "C" {

JNIEXPORT void JNICALL
Java_com_lifepilot_core_llm_LlamaNative_init(JNIEnv *env, jobject, jstring nativeLibDir) {
    llama_log_set(android_log, nullptr);
    const std::string dir = to_utf8(env, nativeLibDir);
    // Picks the fastest CPU variant this phone supports.
    ggml_backend_load_all_from_path(dir.c_str());
    llama_backend_init();
    LOGI("llama.cpp ready: %s", llama_print_system_info());
}

JNIEXPORT jstring JNICALL
Java_com_lifepilot_core_llm_LlamaNative_lastError(JNIEnv *env, jobject) {
    return from_utf8(env, g_last_error);
}

JNIEXPORT jstring JNICALL
Java_com_lifepilot_core_llm_LlamaNative_systemInfo(JNIEnv *env, jobject) {
    return from_utf8(env, llama_print_system_info());
}

JNIEXPORT jlong JNICALL
Java_com_lifepilot_core_llm_LlamaNative_load(JNIEnv *env, jobject, jstring path, jint nCtx, jint nThreads, jint nThreadsBatch) {
    g_last_error.clear();
    const std::string model_path = to_utf8(env, path);

    llama_model_params mparams = llama_model_default_params();
    mparams.n_gpu_layers = 0; // CPU only: works on every phone
    llama_model *model = llama_model_load_from_file(model_path.c_str(), mparams);
    if (model == nullptr) {
        g_last_error = "The model file could not be loaded. It may be damaged, not a GGUF file, or too new for this app.";
        return 0;
    }

    llama_context_params cparams = llama_context_default_params();
    const int trained = llama_model_n_ctx_train(model);
    const int n_ctx = std::max(512, std::min((int) nCtx, trained > 0 ? trained : (int) nCtx));
    cparams.n_ctx = n_ctx;
    cparams.n_batch = 256;
    cparams.n_ubatch = 256;
    cparams.n_threads = std::max(1, (int) nThreads);
    cparams.n_threads_batch = std::max(1, (int) nThreadsBatch);

    llama_context *ctx = llama_init_from_model(model, cparams);
    if (ctx == nullptr) {
        llama_model_free(model);
        g_last_error = "Not enough memory to run this model with the chosen context size.";
        return 0;
    }

    auto *e = new Engine();
    e->model = model;
    e->ctx = ctx;
    e->recurrent = llama_model_is_recurrent(model) || llama_model_is_hybrid(model);
    e->n_ctx = (int) llama_n_ctx(ctx);
    e->n_batch = 256;
    llama_set_abort_callback(ctx, abort_requested, e);
    LOGI("Model loaded: ctx %d, threads %d", e->n_ctx, (int) nThreads);
    return reinterpret_cast<jlong>(e);
}

JNIEXPORT void JNICALL
Java_com_lifepilot_core_llm_LlamaNative_free(JNIEnv *, jobject, jlong handle) {
    Engine *e = as_engine(handle);
    if (e == nullptr) return;
    if (e->ctx) llama_free(e->ctx);
    if (e->model) llama_model_free(e->model);
    delete e;
}

JNIEXPORT void JNICALL
Java_com_lifepilot_core_llm_LlamaNative_cancel(JNIEnv *, jobject, jlong handle) {
    Engine *e = as_engine(handle);
    if (e) e->cancel.store(true);
}

// Returns: description, parameter count, size in bytes, trained context, context in use,
// whether the file has a chat template. Separated by '\n'.
JNIEXPORT jstring JNICALL
Java_com_lifepilot_core_llm_LlamaNative_info(JNIEnv *env, jobject, jlong handle) {
    Engine *e = as_engine(handle);
    if (e == nullptr) return nullptr;
    char desc[256] = {0};
    llama_model_desc(e->model, desc, sizeof(desc));
    const char *tmpl = llama_model_chat_template(e->model, nullptr);
    std::string out = std::string(desc) + "\n" +
                      std::to_string(llama_model_n_params(e->model)) + "\n" +
                      std::to_string(llama_model_size(e->model)) + "\n" +
                      std::to_string(llama_model_n_ctx_train(e->model)) + "\n" +
                      std::to_string(e->n_ctx) + "\n" +
                      (tmpl != nullptr ? "1" : "0");
    return from_utf8(env, out);
}

// Formats a conversation with the model's own chat template. Returns null if the model has
// no template llama.cpp knows.
JNIEXPORT jstring JNICALL
Java_com_lifepilot_core_llm_LlamaNative_formatChat(JNIEnv *env, jobject, jlong handle, jobjectArray roles, jobjectArray contents) {
    Engine *e = as_engine(handle);
    if (e == nullptr) return nullptr;
    const char *tmpl = llama_model_chat_template(e->model, nullptr);
    if (tmpl == nullptr) return nullptr;

    const jsize n = env->GetArrayLength(roles);
    std::vector<std::string> role_text(n), content_text(n);
    std::vector<llama_chat_message> msgs(n);
    size_t total = 0;
    for (jsize i = 0; i < n; i++) {
        auto r = (jstring) env->GetObjectArrayElement(roles, i);
        auto c = (jstring) env->GetObjectArrayElement(contents, i);
        role_text[i] = to_utf8(env, r);
        content_text[i] = to_utf8(env, c);
        env->DeleteLocalRef(r);
        env->DeleteLocalRef(c);
        total += content_text[i].size();
    }
    for (jsize i = 0; i < n; i++) msgs[i] = {role_text[i].c_str(), content_text[i].c_str()};

    std::vector<char> buf(total * 2 + 1024);
    int32_t len = llama_chat_apply_template(tmpl, msgs.data(), msgs.size(), true, buf.data(), (int32_t) buf.size());
    if (len > (int32_t) buf.size()) {
        buf.resize(len + 1);
        len = llama_chat_apply_template(tmpl, msgs.data(), msgs.size(), true, buf.data(), (int32_t) buf.size());
    }
    if (len < 0) return nullptr;
    return from_utf8(env, std::string(buf.data(), len));
}

// Generates a reply to [prompt]. Text is passed to sink.onToken(String) as it arrives;
// returning false stops generation. Returns {finish reason, prompt tokens, generated tokens,
// tokens reused from the previous request}.
JNIEXPORT jintArray JNICALL
Java_com_lifepilot_core_llm_LlamaNative_generate(
        JNIEnv *env, jobject, jlong handle, jstring jprompt, jstring jgrammar,
        jint maxTokens, jfloat temperature, jint seed, jobject sink) {
    Engine *e = as_engine(handle);
    jint result[4] = {FINISH_ERROR, 0, 0, 0};
    auto finish = [&](int reason) {
        result[0] = reason;
        jintArray arr = env->NewIntArray(4);
        env->SetIntArrayRegion(arr, 0, 4, result);
        return arr;
    };
    if (e == nullptr) return finish(FINISH_ERROR);
    e->cancel.store(false);

    jclass sink_class = env->GetObjectClass(sink);
    jmethodID on_token = env->GetMethodID(sink_class, "onToken", "(Ljava/lang/String;)Z");
    if (on_token == nullptr) return finish(FINISH_ERROR);

    const llama_vocab *vocab = llama_model_get_vocab(e->model);
    const std::string prompt = to_utf8(env, jprompt);
    // The chat template already holds special tokens such as <|im_start|>; parse them.
    std::vector<llama_token> tokens = common_tokenize(vocab, prompt, true, true);
    result[1] = (jint) tokens.size();
    if (tokens.empty()) return finish(FINISH_ERROR);
    if ((int) tokens.size() + std::max(16, (int) maxTokens) > e->n_ctx) return finish(FINISH_PROMPT_TOO_LONG);

    // maxTokens 0 only reads the prompt, so later requests that start the same way skip it.
    const bool prompt_only = maxTokens == 0;

    // Reuse the start shared with the previous request (system prompt, earlier turns).
    size_t keep = 0;
    while (keep < e->cached.size() && keep < tokens.size() && e->cached[keep] == tokens[keep]) keep++;
    if (prompt_only && keep == tokens.size() && keep == e->cached.size()) {
        result[3] = (jint) keep;
        return finish(FINISH_LENGTH); // already in memory
    }
    if (keep == tokens.size()) keep--; // at least one token must be decoded to get logits
    llama_memory_t mem = llama_get_memory(e->ctx);
    if (keep < e->cached.size() && !llama_memory_seq_rm(mem, 0, (llama_pos) keep, -1)) {
        llama_memory_clear(mem, true);
        keep = 0;
        const auto &snap = e->snapshot_tokens;
        const bool fits = !e->snapshot.empty() && snap.size() < tokens.size()
                && std::equal(snap.begin(), snap.end(), tokens.begin());
        if (fits && llama_state_seq_set_data(e->ctx, e->snapshot.data(), e->snapshot.size(), 0) > 0) {
            e->cached = snap;
            keep = snap.size();
        } else {
            llama_memory_clear(mem, true);
            e->cached.clear();
        }
    }
    e->cached.resize(keep);
    result[3] = (jint) keep;

    const auto t_start = std::chrono::steady_clock::now();
    if (!decode_from(e, tokens, keep)) {
        const bool cancelled = e->cancel.load();
        llama_memory_clear(mem, true);
        e->cached.clear();
        return finish(cancelled ? FINISH_CANCELLED : FINISH_ERROR);
    }

    // Sampling. The grammar (GBNF) forces the output into a shape, e.g. one JSON object.
    // It is kept outside the chain: checking a grammar against the whole vocabulary (about
    // 150k tokens) on every step is very slow on a phone. Instead the chain picks a token,
    // the grammar checks only that one, and the full grammar pass runs only when it fails
    // (the same approach as llama.cpp's own common sampler).
    llama_sampler *chain = llama_sampler_chain_init(llama_sampler_chain_default_params());
    llama_sampler *gram = nullptr;
    const std::string grammar = to_utf8(env, jgrammar);
    if (!grammar.empty()) {
        gram = llama_sampler_init_grammar(vocab, grammar.c_str(), "root");
        if (gram == nullptr) {
            llama_sampler_free(chain);
            return finish(FINISH_BAD_GRAMMAR);
        }
    }
    llama_sampler_chain_add(chain, llama_sampler_init_penalties(llama_vocab_n_tokens(vocab), 64, 1.1f, 0.0f, 0.0f));
    if (temperature <= 0.0f) {
        llama_sampler_chain_add(chain, llama_sampler_init_greedy());
    } else {
        llama_sampler_chain_add(chain, llama_sampler_init_top_k(40));
        llama_sampler_chain_add(chain, llama_sampler_init_top_p(0.95f, 1));
        llama_sampler_chain_add(chain, llama_sampler_init_min_p(0.05f, 1));
        llama_sampler_chain_add(chain, llama_sampler_init_temp(temperature));
        llama_sampler_chain_add(chain, llama_sampler_init_dist((uint32_t) seed));
    }

    const int n_vocab = llama_vocab_n_tokens(vocab);
    std::vector<llama_token_data> cands((size_t) n_vocab);
    auto fill = [&](const float *logits) {
        for (llama_token id = 0; id < n_vocab; id++) cands[(size_t) id] = llama_token_data{id, logits[id], 0.0f};
        return llama_token_data_array{cands.data(), cands.size(), -1, false};
    };
    auto pick = [&]() -> llama_token {
        const float *logits = llama_get_logits_ith(e->ctx, -1);
        llama_token_data_array cur = fill(logits);
        llama_sampler_apply(chain, &cur);
        llama_token tok = cur.data[cur.selected].id;
        if (gram != nullptr) {
            llama_token_data one{tok, 1.0f, 0.0f};
            llama_token_data_array single{&one, 1, -1, false};
            llama_sampler_apply(gram, &single);
            if (std::isinf(single.data[0].logit) && single.data[0].logit < 0) {
                // Not allowed here: let the grammar narrow the whole list, then pick again.
                cur = fill(logits);
                llama_sampler_apply(gram, &cur);
                llama_sampler_apply(chain, &cur);
                tok = cur.data[cur.selected].id;
            }
            llama_sampler_accept(gram, tok);
        }
        llama_sampler_accept(chain, tok);
        return tok;
    };

    const auto t_prompt = std::chrono::steady_clock::now();
    if (prompt_only && e->recurrent) {
        const size_t size = llama_state_seq_get_size(e->ctx, 0);
        e->snapshot.resize(size);
        if (llama_state_seq_get_data(e->ctx, e->snapshot.data(), size, 0) == size) {
            e->snapshot_tokens = e->cached;
            LOGI("snapshot of %d tokens: %zu KB", (int) e->cached.size(), size / 1024);
        } else {
            e->snapshot.clear();
            e->snapshot_tokens.clear();
        }
    }
    std::string pending;
    int generated = 0;
    int reason = FINISH_LENGTH;
    common_batch batch(e->ctx);
    while (generated < maxTokens) {
        if (e->cancel.load()) { reason = FINISH_CANCELLED; break; }
        if ((int) e->cached.size() >= e->n_ctx) { reason = FINISH_LENGTH; break; }

        const llama_token tok = pick();
        if (llama_vocab_is_eog(vocab, tok)) { reason = FINISH_STOP; break; }
        generated++;

        pending += common_token_to_piece(vocab, tok, false);
        const size_t ready = complete_utf8_prefix(pending);
        if (ready > 0) {
            jstring piece = from_utf8(env, pending.substr(0, ready));
            pending.erase(0, ready);
            const jboolean go_on = env->CallBooleanMethod(sink, on_token, piece);
            env->DeleteLocalRef(piece);
            if (env->ExceptionCheck()) env->ExceptionClear(); // never leave a Java exception pending
            if (!go_on) {
                reason = FINISH_CANCELLED;
                // Still decode the token so the memory matches cached.
            }
        }

        batch.clear();
        batch.add(tok, (llama_pos) e->cached.size(), 0, true);
        if (llama_process(e->ctx, LLAMA_PROCESS_TYPE_DECODE, batch.get()) != 0) {
            reason = e->cancel.load() ? FINISH_CANCELLED : FINISH_ERROR;
            llama_memory_clear(mem, true);
            e->cached.clear();
            break;
        }
        e->cached.push_back(tok);
        if (reason == FINISH_CANCELLED) break;
    }
    const auto t_end = std::chrono::steady_clock::now();
    using ms = std::chrono::milliseconds;
    LOGI("prompt %d tokens (%d reused) in %lld ms; %d generated in %lld ms",
         (int) tokens.size(), (int) keep,
         (long long) std::chrono::duration_cast<ms>(t_prompt - t_start).count(), generated,
         (long long) std::chrono::duration_cast<ms>(t_end - t_prompt).count());
    if (gram != nullptr) llama_sampler_free(gram);
    llama_sampler_free(chain);
    result[2] = generated;
    return finish(reason);
}

// ---- Meaning search: a small model turns a text into numbers (a vector); texts that mean
// similar things get similar vectors.

struct Embedder {
    llama_model *model = nullptr;
    llama_context *ctx = nullptr;
    int n_ctx = 0;
};

JNIEXPORT jlong JNICALL
Java_com_lifepilot_core_llm_LlamaNative_embedLoad(JNIEnv *env, jobject, jstring path, jint nThreads) {
    llama_model_params mparams = llama_model_default_params();
    mparams.n_gpu_layers = 0;
    llama_model *model = llama_model_load_from_file(to_utf8(env, path).c_str(), mparams);
    if (model == nullptr) return 0;

    llama_context_params cparams = llama_context_default_params();
    const int trained = llama_model_n_ctx_train(model);
    const int n_ctx = trained > 0 ? std::min(512, trained) : 512;
    cparams.n_ctx = n_ctx;
    // These models read a whole text in one step, so a step must hold the longest text.
    cparams.n_batch = n_ctx;
    cparams.n_ubatch = n_ctx;
    cparams.n_threads = std::max(1, (int) nThreads);
    cparams.n_threads_batch = cparams.n_threads;
    cparams.embeddings = true;
    llama_context *ctx = llama_init_from_model(model, cparams);
    // Without pooling there is no single vector for a text: not a model made for this.
    if (ctx == nullptr || llama_pooling_type(ctx) == LLAMA_POOLING_TYPE_NONE || llama_pooling_type(ctx) == LLAMA_POOLING_TYPE_RANK) {
        if (ctx) llama_free(ctx);
        llama_model_free(model);
        return 0;
    }
    auto *e = new Embedder{model, ctx, n_ctx};
    LOGI("Meaning model loaded: %d numbers per text, threads %d", llama_model_n_embd(model), (int) nThreads);
    return reinterpret_cast<jlong>(e);
}

JNIEXPORT void JNICALL
Java_com_lifepilot_core_llm_LlamaNative_embedFree(JNIEnv *, jobject, jlong handle) {
    auto *e = reinterpret_cast<Embedder *>(handle);
    if (e == nullptr) return;
    llama_free(e->ctx);
    llama_model_free(e->model);
    delete e;
}

// The vector of [text], scaled to length 1, or null on failure. A text longer than the model
// can read is cut at the end.
JNIEXPORT jfloatArray JNICALL
Java_com_lifepilot_core_llm_LlamaNative_embed(JNIEnv *env, jobject, jlong handle, jstring text) {
    auto *e = reinterpret_cast<Embedder *>(handle);
    if (e == nullptr) return nullptr;
    const llama_vocab *vocab = llama_model_get_vocab(e->model);
    std::vector<llama_token> tokens = common_tokenize(vocab, to_utf8(env, text), true, false);
    if (tokens.empty()) return nullptr;
    if ((int) tokens.size() > e->n_ctx) {
        const llama_token last = tokens.back(); // the model's end mark
        tokens.resize(e->n_ctx);
        tokens.back() = last;
    }
    llama_memory_t mem = llama_get_memory(e->ctx);
    if (mem != nullptr) llama_memory_clear(mem, true);
    common_batch batch(e->ctx);
    for (size_t i = 0; i < tokens.size(); i++) batch.add(tokens[i], (llama_pos) i, 0, true);
    if (llama_process(e->ctx, LLAMA_PROCESS_TYPE_DECODE, batch.get()) != 0) return nullptr;
    const float *raw = llama_get_embeddings_seq(e->ctx, 0);
    if (raw == nullptr) return nullptr;
    const int n = llama_model_n_embd(e->model);
    std::vector<float> out((size_t) n);
    common_embd_normalize(raw, out.data(), n, 2);
    jfloatArray arr = env->NewFloatArray(n);
    env->SetFloatArrayRegion(arr, 0, n, out.data());
    return arr;
}

} // extern "C"
