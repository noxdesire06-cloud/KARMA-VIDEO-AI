/* Small JNI adapter for the already verified CPU/Vulkan engine artifacts.
 * No model loading, separately linked so there is no duplicate ggml runtime.
 */
#include <dlfcn.h>
#include <stddef.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#ifndef KARMA_HOST_TEST
#include <jni.h>
#endif

typedef size_t (*list_devices_fn)(char *, size_t);
#define MAX_DEVICE_LIST 65536u

int karma_query_devices(const char *backend, char **result, size_t *length, char *error, size_t error_cap) {
    *result = NULL;
    *length = 0;
    const char *library = NULL;
    if (strcmp(backend, "cpu") == 0) library = "libkarma_unified_cpu.so";
    else if (strcmp(backend, "vulkan") == 0) library = "libkarma_unified_vulkan.so";
    else {
        snprintf(error, error_cap, "Unknown experimental backend");
        return 0;
    }
    void *handle = dlopen(library, RTLD_NOW | RTLD_LOCAL);
    if (!handle) {
        const char *detail = dlerror();
        snprintf(error, error_cap, "Cannot open experimental engine: %s", detail ? detail : "unknown error");
        return 0;
    }
    dlerror();
    list_devices_fn list = (list_devices_fn)dlsym(handle, "sd_list_devices");
    const char *symbol_error = dlerror();
    if (!list || symbol_error) {
        snprintf(error, error_cap, "Engine does not export sd_list_devices");
        dlclose(handle);
        return 0;
    }
    size_t required = list(NULL, 0);
    if (required == 0 || required > MAX_DEVICE_LIST) {
        snprintf(error, error_cap, "No devices reported or device list exceeds limit");
        dlclose(handle);
        return 0;
    }
    char *data = calloc(required + 1, 1);
    if (!data) {
        snprintf(error, error_cap, "Allocation failed for device list");
        dlclose(handle);
        return 0;
    }
    size_t actual = list(data, required + 1);
    dlclose(handle);
    if (actual == 0 || actual > required || data[actual] != '\0') {
        free(data);
        snprintf(error, error_cap, "Device list changed or was malformed");
        return 0;
    }
    *result = data;
    *length = actual;
    return 1;
}

#ifndef KARMA_HOST_TEST
JNIEXPORT jbyteArray JNICALL
Java_com_tiggy_qwenimage_engine_UnifiedNativeBridge_nativeListDevices(JNIEnv *env, jclass type, jstring backend) {
    (void)type;
    if (!backend) return NULL;
    const char *name = (*env)->GetStringUTFChars(env, backend, NULL);
    if (!name) return NULL;
    char *data = NULL;
    size_t length = 0;
    char error[512] = {0};
    int ok = karma_query_devices(name, &data, &length, error, sizeof(error));
    (*env)->ReleaseStringUTFChars(env, backend, name);
    if (!ok) {
        jclass exception = (*env)->FindClass(env, "java/lang/IllegalStateException");
        if (exception) (*env)->ThrowNew(env, exception, error);
        return NULL;
    }
    jbyteArray result = (*env)->NewByteArray(env, (jsize)length);
    if (result) (*env)->SetByteArrayRegion(env, result, 0, (jsize)length, (const jbyte *)data);
    free(data);
    return result;
}

JNIEXPORT void JNICALL
Java_com_tiggy_qwenimage_engine_UnifiedNativeBridge_nativeFlushOutput(JNIEnv *env, jclass type) {
    (void)env;
    (void)type;
    fflush(NULL);
}
#endif
