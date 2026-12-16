#include <jni.h>
#include <string>
#include <vector>
#include <mutex>
#include <exception>
extern int karma_unified_cli_main(int argc, const char* argv[]);
static std::mutex run_mutex;
extern "C" JNIEXPORT jint JNICALL
Java_com_tiggy_qwenimage_engine_UnifiedNativeBridge_nativeRun(JNIEnv* env, jclass, jobjectArray args) {
    std::lock_guard<std::mutex> lock(run_mutex);
    if (!args || env->GetArrayLength(args) < 1) return 2;
    try {
        std::vector<std::string> storage;
        const jsize n = env->GetArrayLength(args);
        storage.reserve(n);
        for (jsize i = 0; i < n; ++i) {
            auto s = static_cast<jstring>(env->GetObjectArrayElement(args, i));
            if (!s || env->ExceptionCheck()) return 2;
            const char* p = env->GetStringUTFChars(s, nullptr);
            if (!p) { env->DeleteLocalRef(s); return 2; }
            storage.emplace_back(p);
            env->ReleaseStringUTFChars(s, p);
            env->DeleteLocalRef(s);
        }
        std::vector<const char*> argv;
        for (const auto& s : storage) argv.push_back(s.c_str());
        argv.push_back(nullptr);
        // CLI exit() may terminate this worker. Never call in the UI process.
        return karma_unified_cli_main(n, argv.data());
    } catch (const std::exception&) { return 1; }
      catch (...) { return 1; }
}
