// AskLlama.java'nın köprüsü: modeli açar, kuralları bir kez okuyup saklar, cevabı verilen biçimde yazdırır.
#include <jni.h>
#include <algorithm>
#include <atomic>
#include <cmath>
#include <cstdio>
#include <string>
#include <vector>
#include "ggml-backend.h"
#include "llama.h"
#ifdef __ANDROID__
#include <android/log.h>
#include <dlfcn.h>
#endif

struct Engine { llama_model *model = nullptr; llama_context *ctx = nullptr; std::atomic<bool> stop{false}; };

static void note(ggml_log_level level, const char *text, void *) {
    if (level < GGML_LOG_LEVEL_WARN || level > GGML_LOG_LEVEL_ERROR) return;
#ifdef __ANDROID__
    __android_log_write(ANDROID_LOG_WARN, "Asistan", text);
#else
    fputs(text, stderr);
#endif
}
// İşlemcinin desteklediği en hızlı kitaplığı seçer. Kitaplıklar paketin içinden adıyla açılır, telefona ayrıca çıkarılmaz.
static bool backend() {
#ifdef __ANDROID__
    static const char *names[] = {
#if defined(__aarch64__)
        "android_armv8.0_1", "android_armv8.2_1", "android_armv8.2_2", "android_armv8.6_1", "android_armv9.0_1", "android_armv9.2_1", "android_armv9.2_2"
#else
        "x64", "sse42", "sandybridge", "ivybridge", "piledriver", "haswell", "skylakex", "cannonlake", "cascadelake", "icelake", "cooperlake", "zen4", "alderlake", "sapphirerapids"
#endif
    };
    std::string best; int top = 0;
    for (const char *n : names) {
        std::string lib = std::string("libggml-cpu-") + n + ".so";
        void *h = dlopen(lib.c_str(), RTLD_NOW | RTLD_LOCAL);
        if (!h) continue;
        auto score = (int (*)()) dlsym(h, "ggml_backend_score");
        int s = score ? score() : 0;
        if (s > top) { top = s; best = lib; }
        dlclose(h);
    }
    if (best.empty() || !ggml_backend_load(best.c_str())) return false;
    __android_log_print(ANDROID_LOG_INFO, "Asistan", "kitaplik %s", best.c_str());
#endif
    return ggml_backend_dev_count() > 0;
}
static std::string text(JNIEnv *env, jbyteArray a) {
    std::string s(a ? env->GetArrayLength(a) : 0, '\0');
    if (!s.empty()) env->GetByteArrayRegion(a, 0, (jsize) s.size(), (jbyte *) &s[0]);
    return s;
}
static void fail(JNIEnv *env, const char *what) { env->ThrowNew(env->FindClass("java/lang/IllegalStateException"), what); }
static std::vector<llama_token> tokens(const llama_vocab *v, const std::string &s, bool first, bool marks) {
    std::vector<llama_token> t(s.size() + 8);
    int n = llama_tokenize(v, s.data(), (int32_t) s.size(), t.data(), (int32_t) t.size(), first, marks);
    t.resize(n < 0 ? 0 : n);
    return t;
}
extern "C" {
JNIEXPORT jboolean JNICALL Java_app_katman_notes_AskLlama_ready(JNIEnv *, jclass) {
    static const bool ok = [] { llama_log_set(note, nullptr); ggml_log_set(note, nullptr); bool b = backend(); if (b) llama_backend_init(); return b; }();
    return ok;
}
JNIEXPORT jlong JNICALL Java_app_katman_notes_AskLlama_open(JNIEnv *env, jclass, jstring path, jint ctx, jint threads, jboolean roomy) {
    auto *e = new Engine();
    const char *p = env->GetStringUTFChars(path, nullptr);
    // Bellek boldaysa ağırlıklar işlemciye göre yeniden dizilir: daha hızlı, ama 1 GB kadar geri alınamayan bellek ister.
    llama_model_params m = llama_model_default_params(); m.use_extra_bufts = roomy;
    e->model = llama_model_load_from_file(p, m);
    env->ReleaseStringUTFChars(path, p);
    if (e->model) {
        llama_context_params c = llama_context_default_params();
        c.n_ctx = ctx; c.n_batch = c.n_ubatch = 256; c.n_seq_max = 1; c.n_threads = c.n_threads_batch = threads; c.no_perf = true;
        e->ctx = llama_init_from_model(e->model, c);
    }
    if (!e->ctx) { if (e->model) llama_model_free(e->model); delete e; fail(env, "model acilmadi"); return 0; }
    llama_set_abort_callback(e->ctx, [](void *d) { return ((Engine *) d)->stop.load(); }, e);
    return (jlong) e;
}
JNIEXPORT void JNICALL Java_app_katman_notes_AskLlama_stop(JNIEnv *, jclass, jlong h) { if (h) ((Engine *) h)->stop = true; }
JNIEXPORT void JNICALL Java_app_katman_notes_AskLlama_close(JNIEnv *, jclass, jlong h) {
    if (!h) return;
    auto *e = (Engine *) h; llama_free(e->ctx); llama_model_free(e->model); delete e;
}
// head: kurallar (hazır hâli state dosyasında saklanır). input: kullanıcının verisi; içindeki model işaretleri düz yazı sayılır. tail: cevabı başlatan işaretler. Durdurulursa null döner.
JNIEXPORT jbyteArray JNICALL Java_app_katman_notes_AskLlama_complete(JNIEnv *env, jclass, jlong h, jbyteArray jhead, jbyteArray jinput, jbyteArray jtail, jbyteArray jgrammar, jstring jroot, jint max, jstring jstate, jobject step) {
    auto *e = (Engine *) h; const llama_vocab *v = llama_model_get_vocab(e->model); llama_memory_t mem = llama_get_memory(e->ctx);
    e->stop = false;
    jmethodID at = env->GetMethodID(env->GetObjectClass(step), "at", "(I)V");
    auto rules = tokens(v, text(env, jhead), true, true), rest = tokens(v, text(env, jinput), false, false), tail = tokens(v, text(env, jtail), false, true);
    rest.insert(rest.end(), tail.begin(), tail.end());
    if (rules.empty() || rest.empty()) { fail(env, "bos istek"); return nullptr; }
    if ((int) (rules.size() + rest.size()) + 64 > (int) llama_n_ctx(e->ctx)) { fail(env, "uzun"); return nullptr; }
    max = std::min<int>(max, (int) llama_n_ctx(e->ctx) - (int) (rules.size() + rest.size()) - 1);

    const char *state = env->GetStringUTFChars(jstate, nullptr); std::string file = state; env->ReleaseStringUTFChars(jstate, state);
    std::vector<llama_token> old(rules.size() + 1); size_t count = 0; FILE *f = fopen(file.c_str(), "rb");
    llama_memory_clear(mem, true);
    bool kept = f && (fclose(f), llama_state_seq_load_file(e->ctx, file.c_str(), 0, old.data(), old.size(), &count) > 0) && count == rules.size() && std::equal(rules.begin(), rules.end(), old.begin());
    if (!kept) llama_memory_clear(mem, true);
    size_t total = (kept ? 0 : rules.size()) + rest.size(), done = 0; const int64_t t0 = llama_time_us();
    auto feed = [&](std::vector<llama_token> &t) {
        for (size_t i = 0; i < t.size(); i += 256) {
            int n = (int) std::min<size_t>(256, t.size() - i), r = llama_decode(e->ctx, llama_batch_get_one(t.data() + i, n));
            if (r != 0 || e->stop) return r == 0 ? 2 : r;
            done += n; env->CallVoidMethod(step, at, (jint) (100 * done / total));
            if (env->ExceptionCheck()) return 2;
        }
        return 0;
    };
    int r = 0;
    if (!kept) {
        r = feed(rules);
        if (r == 0) { std::string yeni = file + ".yeni"; if (llama_state_seq_save_file(e->ctx, yeni.c_str(), 0, rules.data(), rules.size()) > 0) rename(yeni.c_str(), file.c_str()); else remove(yeni.c_str()); }
    }
    if (r == 0) r = feed(rest);
    if (e->stop) return nullptr;
    if (r != 0) { if (!env->ExceptionCheck()) fail(env, "okunamadi"); return nullptr; }

    const int64_t t1 = llama_time_us(); int wrote = 0;
    std::string grammar = text(env, jgrammar); const char *root = env->GetStringUTFChars(jroot, nullptr);
    llama_sampler *g = llama_sampler_init_grammar(v, grammar.c_str(), root); env->ReleaseStringUTFChars(jroot, root);
    if (!g) { fail(env, "bicim"); return nullptr; }
    const int n = llama_vocab_n_tokens(v); std::vector<llama_token_data> all(n); std::string out; bool ended = false;
    for (int i = 0; i < max && !e->stop; i++) {
        const float *logits = llama_get_logits_ith(e->ctx, -1); llama_token t = 0;
        for (int k = 1; k < n; k++) if (logits[k] > logits[t]) t = k;
        // En olası parça biçime uyuyorsa bütün sözlüğü denetlemeye gerek kalmaz.
        llama_token_data one{t, logits[t], 0}; llama_token_data_array a1{&one, 1, -1, false}; llama_sampler_apply(g, &a1);
        if (std::isinf(one.logit)) {
            for (int k = 0; k < n; k++) all[k] = {k, logits[k], 0};
            llama_token_data_array a{all.data(), (size_t) n, -1, false}; llama_sampler_apply(g, &a);
            int b = 0; for (int k = 1; k < n; k++) if (all[k].logit > all[b].logit) b = k;
            if (std::isinf(all[b].logit)) break;
            t = all[b].id;
        }
        if (llama_vocab_is_eog(v, t)) { ended = true; break; }
        llama_sampler_accept(g, t); wrote++;
        char piece[256]; int len = llama_token_to_piece(v, t, piece, sizeof piece, 0, false);
        if (len > 0) out.append(piece, len);
        if ((r = llama_decode(e->ctx, llama_batch_get_one(&t, 1))) != 0) break;
    }
    llama_sampler_free(g);
    const int64_t t2 = llama_time_us();
#ifdef __ANDROID__
    // Yalnızca süreler; notun içeriği hiçbir zaman günlüğe yazılmaz.
    __android_log_print(ANDROID_LOG_INFO, "Asistan", "okunan %d parca %d ms, yazilan %d parca %d ms", (int) total, (int) ((t1 - t0) / 1000), wrote, (int) ((t2 - t1) / 1000));
#else
    fprintf(stderr, "okunan %d parca %d ms, yazilan %d parca %d ms\n", (int) total, (int) ((t1 - t0) / 1000), wrote, (int) ((t2 - t1) / 1000));
#endif
    if (e->stop) return nullptr;
    if (r != 0) { fail(env, "yazilamadi"); return nullptr; }
    if (!ended) out += ' ';   // yarım kalan cevap JSON olarak okunamaz ve denetimde elenir
    jbyteArray res = env->NewByteArray((jsize) out.size()); env->SetByteArrayRegion(res, 0, (jsize) out.size(), (const jbyte *) out.data());
    return res;
}
}
