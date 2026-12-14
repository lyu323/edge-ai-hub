#include <jni.h>
#include <string.h>
#include <stdlib.h>
#include <stdint.h>
#include "llama.h"

static struct llama_model *g_model = NULL;
static struct llama_context *g_ctx = NULL;
static struct llama_sampler *g_smpl = NULL;
static volatile int g_stop = 0;
static int g_nbatch = 512;

/* 累积不完整的 UTF-8 字节，凑齐完整字符再回调 Java */
static unsigned char g_utf8[8];
static int g_utf8_len = 0;
static int g_pending = 0;

static void emit(JNIEnv *env, jobject cb, jmethodID onToken, const char *buf, int len) {
    for (int i = 0; i < len; i++) {
        unsigned char c = (unsigned char) buf[i];
        if (g_pending == 0) {
            if (c < 0x80) { g_utf8[0] = c; g_utf8_len = 1; }
            else if ((c & 0xE0) == 0xC0) { g_utf8[0] = c; g_utf8_len = 1; g_pending = 2; continue; }
            else if ((c & 0xF0) == 0xE0) { g_utf8[0] = c; g_utf8_len = 1; g_pending = 3; continue; }
            else if ((c & 0xF8) == 0xF0) { g_utf8[0] = c; g_utf8_len = 1; g_pending = 4; continue; }
            else { continue; }
        } else {
            g_utf8[g_utf8_len++] = c;
            if (g_utf8_len < g_pending) continue;
            g_pending = 0;
        }
        g_utf8[g_utf8_len] = 0;
        if (cb && onToken) {
            jstring s = (*env)->NewStringUTF(env, (const char *) g_utf8);
            (*env)->CallVoidMethod(env, cb, onToken, s);
            (*env)->DeleteLocalRef(env, s);
        }
        g_utf8_len = 0;
    }
}
static void flush_utf8(void) { g_utf8_len = 0; g_pending = 0; }

static void release_all(void) {
    if (g_smpl) { llama_sampler_free(g_smpl); g_smpl = NULL; }
    if (g_ctx) { llama_free(g_ctx); g_ctx = NULL; }
    if (g_model) { llama_model_free(g_model); g_model = NULL; }
}

JNIEXPORT jboolean JNICALL
Java_com_lyu323_aihub_LlamaEngine_nativeLoad(JNIEnv *env, jclass cls, jstring jpath,
        jint nctx, jint nthreads, jint ngpulayers, jint nbatch) {
    (void) cls;
    release_all();
    const char *path = (*env)->GetStringUTFChars(env, jpath, NULL);
    struct llama_model_params mp = llama_model_default_params();
    mp.n_gpu_layers = ngpulayers;
    g_model = llama_model_load_from_file(path, mp);
    (*env)->ReleaseStringUTFChars(env, jpath, path);
    if (!g_model) return JNI_FALSE;

    struct llama_context_params cp = llama_context_default_params();
    cp.n_ctx = nctx > 0 ? nctx : 2048;
    cp.n_batch = nbatch > 0 ? nbatch : 512;
    cp.n_ubatch = cp.n_batch;
    cp.n_threads = nthreads > 0 ? nthreads : 4;
    cp.n_threads_batch = cp.n_threads;
    g_nbatch = cp.n_batch;
    g_ctx = llama_init_from_model(g_model, cp);
    if (!g_ctx) { release_all(); return JNI_FALSE; }
    return JNI_TRUE;
}

JNIEXPORT void JNICALL
Java_com_lyu323_aihub_LlamaEngine_nativeUnload(JNIEnv *env, jclass cls) {
    (void) env; (void) cls; release_all();
}

JNIEXPORT void JNICALL
Java_com_lyu323_aihub_LlamaEngine_nativeStop(JNIEnv *env, jclass cls) {
    (void) env; (void) cls; g_stop = 1;
}

JNIEXPORT jstring JNICALL
Java_com_lyu323_aihub_LlamaEngine_nativeInfo(JNIEnv *env, jclass cls) {
    (void) cls;
    char buf[512];
    if (!g_model) snprintf(buf, sizeof buf, "未加载模型");
    else {
        const struct llama_vocab *v = llama_model_get_vocab(g_model);
        snprintf(buf, sizeof buf,
            "llama.cpp %s\n训练上下文 %d\n当前上下文 %u\n词表 %d\n批处理 %d\n后端 CPU(ARM NEON/DotProd)",
            llama_version(), llama_model_n_ctx_train(g_model),
            g_ctx ? llama_n_ctx(g_ctx) : 0,
            llama_vocab_n_tokens(v), g_nbatch);
    }
    return (*env)->NewStringUTF(env, buf);
}

/* 返回统计串：生成token数|prefill毫秒|decode毫秒|结束原因 */
JNIEXPORT jstring JNICALL
Java_com_lyu323_aihub_LlamaEngine_nativeGenerate(JNIEnv *env, jclass cls,
        jstring jprompt, jint maxtok, jfloat temp, jfloat topp, jint topk,
        jfloat minp, jint seed, jobject cb) {
    (void) cls;
    g_stop = 0; flush_utf8();
    if (!g_model || !g_ctx) return (*env)->NewStringUTF(env, "0|0|0|模型未加载");

    const char *prompt = (*env)->GetStringUTFChars(env, jprompt, NULL);
    int plen = (int) strlen(prompt);
    const struct llama_vocab *vocab = llama_model_get_vocab(g_model);
    int cap = plen * 2 + 256;
    llama_token *toks = (llama_token *) malloc(sizeof(llama_token) * cap);
    int n = llama_tokenize(vocab, prompt, plen, toks, cap, true, true);
    (*env)->ReleaseStringUTFChars(env, jprompt, prompt);
    if (n < 0) { free(toks); return (*env)->NewStringUTF(env, "0|0|0|分词失败"); }

    jmethodID onToken = NULL;
    if (cb) {
        jclass c = (*env)->GetObjectClass(env, cb);
        onToken = (*env)->GetMethodID(env, c, "onToken", "(Ljava/lang/String;)V");
    }

    long long t0 = llama_time_us(), t1 = 0;
    for (int i = 0; i < n; i += g_nbatch) {
        int m = n - i < g_nbatch ? n - i : g_nbatch;
        struct llama_batch b = llama_batch_get_one(toks + i, m);
        if (llama_decode(g_ctx, b) != 0) { free(toks); return (*env)->NewStringUTF(env, "0|0|0|预填充失败(上下文不足)"); }
    }
    t1 = llama_time_us();
    long long prefill_ms = (t1 - t0) / 1000;
    free(toks);

    if (g_smpl) llama_sampler_free(g_smpl);
    g_smpl = llama_sampler_chain_init(llama_sampler_chain_default_params());
    llama_sampler_chain_add(g_smpl, llama_sampler_init_temp(temp > 0 ? temp : 0.7f));
    if (topk > 0) llama_sampler_chain_add(g_smpl, llama_sampler_init_top_k(topk));
    if (topp > 0) llama_sampler_chain_add(g_smpl, llama_sampler_init_top_p(topp, 1));
    if (minp > 0) llama_sampler_chain_add(g_smpl, llama_sampler_init_min_p(minp, 1));
    llama_sampler_chain_add(g_smpl, llama_sampler_init_dist((uint32_t) (seed > 0 ? seed : 1234)));

    int generated = 0;
    const char *why = "完成";
    char piece[256];
    long long d0 = llama_time_us();
    for (int i = 0; i < maxtok; i++) {
        if (g_stop) { why = "已停止"; break; }
        llama_token id = llama_sampler_sample(g_smpl, g_ctx, -1);
        if (llama_vocab_is_eog(vocab, id)) { why = "自然结束"; break; }
        int len = llama_token_to_piece(vocab, id, piece, sizeof(piece), 0, true);
        if (len > 0) emit(env, cb, onToken, piece, len);
        generated++;
        struct llama_batch b = llama_batch_get_one(&id, 1);
        if (llama_decode(g_ctx, b) != 0) { why = "上下文已满"; break; }
    }
    long long decode_ms = (llama_time_us() - d0) / 1000;
    char stat[256];
    snprintf(stat, sizeof stat, "%d|%lld|%lld|%s", generated, prefill_ms, decode_ms, why);
    return (*env)->NewStringUTF(env, stat);
}

/* 独立跑分：不依赖已加载会话的采样参数，返回 tok/s 统计 */
JNIEXPORT jstring JNICALL
Java_com_lyu323_aihub_LlamaEngine_nativeBench(JNIEnv *env, jclass cls, jint ntok, jobject cb) {
    return Java_com_lyu323_aihub_LlamaEngine_nativeGenerate(
        env, cls, (*env)->NewStringUTF(env, "请用中文简要介绍端侧大模型推理。"),
        ntok, 0.7f, 0.9f, 40, 0.1f, 1234, cb);
}
