#include "local-image.hpp"
#include <jni.h>

namespace {
void report(JNIEnv* env, const char* error) {
    if (!env->ExceptionCheck()) env->ThrowNew(env->FindClass("java/io/IOException"), error);
}

std::string from_java(JNIEnv* env, jstring value) {
    const char* text = env->GetStringUTFChars(value, nullptr);
    if (!text) throw std::runtime_error("Texte indisponible.");
    std::string result(text);
    env->ReleaseStringUTFChars(value, text);
    return result;
}

std::vector<uint8_t> bytes(JNIEnv* env, jbyteArray array) {
    std::vector<uint8_t> result(env->GetArrayLength(array));
    env->GetByteArrayRegion(array, 0, result.size(), reinterpret_cast<jbyte*>(result.data()));
    return result;
}
jbyteArray to_java(JNIEnv* env, const std::vector<uint8_t>& bytes) {
    auto result = env->NewByteArray(static_cast<jsize>(bytes.size()));
    if (result) env->SetByteArrayRegion(result, 0, static_cast<jsize>(bytes.size()),
                                       reinterpret_cast<const jbyte*>(bytes.data()));
    return result;
}

}

extern "C" JNIEXPORT jlong JNICALL
Java_studio_karma_animation_LocalImageEngine_nativeOpen(JNIEnv* env, jclass, jstring file, jint threads) {
    try {
        auto context = karma::open(from_java(env, file), threads);
        return reinterpret_cast<jlong>(context.release());
    } catch (const std::exception& error) { report(env, error.what()); return 0; }
}

extern "C" JNIEXPORT jbyteArray JNICALL
Java_studio_karma_animation_LocalImageEngine_nativeEdit(JNIEnv* env, jclass, jlong context, jbyteArray rgb,
        jbyteArray mask, jint width, jint height, jstring prompt, jint seed, jint steps, jdouble strength) {
    try {
        auto output = karma::edit(reinterpret_cast<sd_ctx_t*>(context), bytes(env, rgb), bytes(env, mask),
                                  width, height, from_java(env, prompt), seed, steps, strength);
        return to_java(env, output);
    } catch (const std::exception& error) { report(env, error.what()); return nullptr; }
}

extern "C" JNIEXPORT jbyteArray JNICALL
Java_studio_karma_animation_LocalImageEngine_nativeGenerate(JNIEnv* env, jclass, jlong context,
        jint edge, jstring prompt, jint seed, jint steps) {
    try {
        return to_java(env, karma::generate(reinterpret_cast<sd_ctx_t*>(context),
                                           edge, from_java(env, prompt), seed, steps));
    } catch (const std::exception& error) { report(env, error.what()); return nullptr; }
}

extern "C" JNIEXPORT void JNICALL
Java_studio_karma_animation_LocalImageEngine_nativeClose(JNIEnv*, jclass, jlong context) {
    if (context) sd_ctx_free(reinterpret_cast<sd_ctx_t*>(context));
}
