#include <jni.h>
#include <algorithm>
#include <cstdint>
#include <string>
#include <vector>
#include "whisper.h"

namespace {
struct Stop { JNIEnv *env; jobject supplier; jmethodID get; };

// Called on the transcribing (JVM) thread between graph evaluations.
bool stopped(void *data) {
    auto *s = static_cast<Stop *>(data);
    if (s->env->ExceptionCheck()) return true;
    return s->env->CallBooleanMethod(s->supplier, s->get) == JNI_TRUE || s->env->ExceptionCheck();
}
bool begin(whisper_context *, whisper_state *, void *data) { return !stopped(data); }
void quiet(ggml_log_level, const char *, void *) {}  // Never write transcripts or paths to the system log.

void fail(JNIEnv *env, const char *message) {
    if (!env->ExceptionCheck()) env->ThrowNew(env->FindClass("java/io/IOException"), message);
}
}

// Returns UTF-8 bytes rather than a jstring: JNI strings use a different encoding and abort on some text.
extern "C" JNIEXPORT jbyteArray JNICALL
Java_com_ollie_pocket_whisper_WhisperEngine_run(JNIEnv *env, jclass, jstring modelPath, jshortArray pcm, jstring language,
                                                jint threads, jobject stop, jdoubleArray confidence) {
    whisper_log_set(quiet, nullptr);
    Stop s{env, stop, env->GetMethodID(env->FindClass("java/util/function/BooleanSupplier"), "getAsBoolean", "()Z")};
    if (!s.get) return nullptr;

    const jsize count = env->GetArrayLength(pcm);
    // The model needs at least a second of input; pad short notes with silence.
    std::vector<float> samples(std::max<jsize>(count, 17600), 0.0f);
    jshort *raw = env->GetShortArrayElements(pcm, nullptr);
    if (!raw) return nullptr;
    for (jsize i = 0; i < count; i++) samples[i] = raw[i] / 32768.0f;
    env->ReleaseShortArrayElements(pcm, raw, JNI_ABORT);

    const char *path = env->GetStringUTFChars(modelPath, nullptr);
    if (!path) return nullptr;
    whisper_context_params cp = whisper_context_default_params();
    cp.use_gpu = false;
    whisper_context *ctx = whisper_init_from_file_with_params(path, cp);
    env->ReleaseStringUTFChars(modelPath, path);
    if (!ctx) { fail(env, "Speech model could not be loaded"); return nullptr; }

    const char *lang = env->GetStringUTFChars(language, nullptr);
    if (!lang) { whisper_free(ctx); return nullptr; }
    whisper_full_params p = whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
    p.language = lang;
    p.n_threads = threads;
    p.no_context = true;       // a mistake in one window must not steer the next
    p.suppress_nst = true;     // no invented sound effects
    p.print_progress = p.print_realtime = p.print_special = p.print_timestamps = false;
    p.encoder_begin_callback = begin;
    p.encoder_begin_callback_user_data = &s;
    const int code = whisper_full(ctx, p, samples.data(), (int) samples.size());
    env->ReleaseStringUTFChars(language, lang);

    if (env->ExceptionCheck()) { whisper_free(ctx); return nullptr; }
    if (code != 0 || stopped(&s)) { whisper_free(ctx); fail(env, "Transcription stopped"); return nullptr; }

    std::string text;
    double sum = 0; long tokens = 0;
    const whisper_token eot = whisper_token_eot(ctx);
    for (int i = 0; i < whisper_full_n_segments(ctx); i++) {
        text += whisper_full_get_segment_text(ctx, i);
        for (int t = 0; t < whisper_full_n_tokens(ctx, i); t++) {
            if (whisper_full_get_token_id(ctx, i, t) >= eot) continue;
            sum += whisper_full_get_token_p(ctx, i, t);
            tokens++;
        }
    }
    whisper_free(ctx);
    const jdouble mean = tokens ? sum / tokens : 0;
    env->SetDoubleArrayRegion(confidence, 0, 1, &mean);
    jbyteArray out = env->NewByteArray((jsize) text.size());
    if (out) env->SetByteArrayRegion(out, 0, (jsize) text.size(), reinterpret_cast<const jbyte *>(text.data()));
    return out;
}
