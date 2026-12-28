// Internal contract: mono 16 kHz PCM s16le, one request per invocation.
#include "whisper.h"
#include <cstdint>
#include <fstream>
#include <iostream>
#include <iterator>
#include <memory>
#include <string>
#include <vector>

static std::string decode(const char *model, const int16_t *pcm, size_t n, const char *prompt) {
    if (!n || n > 120 * 16000) throw std::runtime_error("duration");
    whisper_log_set([](ggml_log_level, const char *, void *) {}, nullptr);
    auto config = whisper_context_default_params();
    config.use_gpu = false;
    std::unique_ptr<whisper_context, decltype(&whisper_free)> ctx(
        whisper_init_from_file_with_params(model, config), whisper_free);
    if (!ctx) throw std::runtime_error("model");
    std::vector<float> samples(n);
    for (size_t i = 0; i < n; ++i) samples[i] = pcm[i] / 32768.0f;
    auto params = whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
    params.n_threads = 2;
    params.language = "ko";
    params.initial_prompt = prompt;
    params.no_context = true;
    params.print_progress = params.print_realtime = params.print_timestamps = params.print_special = false;
    if (whisper_full(ctx.get(), params, samples.data(), samples.size()) != 0)
        throw std::runtime_error("inference");
    std::string text;
    for (int i = 0; i < whisper_full_n_segments(ctx.get()); ++i)
        text += whisper_full_get_segment_text(ctx.get(), i);
    return text;
}
#ifndef __ANDROID__
int main(int argc, char **argv) {
    if (argc != 3) return 2;
    try {
        std::ifstream file(argv[2], std::ios::binary | std::ios::ate);
        const std::streamoff bytes = file.tellg();
        if (bytes <= 0 || bytes % 2 || bytes > 3840000) return 2;
        std::vector<int16_t> pcm(bytes / 2);
        file.seekg(0);
        if (!file.read(reinterpret_cast<char *>(pcm.data()), bytes)) return 2;
        std::string prompt(std::istreambuf_iterator<char>(std::cin), {});
        std::cout << decode(argv[1], pcm.data(), pcm.size(), prompt.c_str());
    } catch (...) { return 1; }
}
#else
#include <jni.h>
extern "C" JNIEXPORT jbyteArray JNICALL
Java_kr_co_feel2real_codi_OfflineWhisper_decode(JNIEnv *env, jclass, jstring model, jbyteArray audio, jstring hint) {
    const jsize bytes = env->GetArrayLength(audio);
    if (!bytes || bytes % 2 || bytes > 3840000) return nullptr;
    const char *path = env->GetStringUTFChars(model, nullptr);
    const char *prompt = env->GetStringUTFChars(hint, nullptr);
    jbyteArray output = nullptr;
    try {
        std::vector<int16_t> pcm(bytes / 2);
        env->GetByteArrayRegion(audio, 0, bytes, reinterpret_cast<jbyte *>(pcm.data()));
        auto text = decode(path, pcm.data(), pcm.size(), prompt);
        output = env->NewByteArray(text.size());
        env->SetByteArrayRegion(output, 0, text.size(), reinterpret_cast<const jbyte *>(text.data()));
    } catch (...) {}
    env->ReleaseStringUTFChars(hint, prompt);
    env->ReleaseStringUTFChars(model, path);
    return output;
}
#endif
