#include <jni.h>
#include <android/log.h>

#define LOG_TAG "CairnLlm"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

// Stub JNI — llama.cpp sera intégré dans une prochaine itération.
// APIs exposées : loadModel, generate, abort, unloadModel

extern "C"
JNIEXPORT jlong JNICALL
Java_dev_cairn_agent_shared_llm_LlamaCppBridge_nativeLoadModel(
    JNIEnv* env, jobject thiz, jstring path, jint ctxSize, jint threads) {
    const char* pathStr = env->GetStringUTFChars(path, nullptr);
    LOGI("nativeLoadModel: path=%s ctxSize=%d threads=%d", pathStr, ctxSize, threads);
    env->ReleaseStringUTFChars(path, pathStr);
    // Stub : retourne un handle factice
    return 1;
}

extern "C"
JNIEXPORT jstring JNICALL
Java_dev_cairn_agent_shared_llm_LlamaCppBridge_nativeGenerate(
    JNIEnv* env, jobject thiz, jlong handle, jstring systemPrompt, jstring userPrompt,
    jfloat temp, jint maxTokens) {
    const char* sysStr = env->GetStringUTFChars(systemPrompt, nullptr);
    const char* userStr = env->GetStringUTFChars(userPrompt, nullptr);
    LOGI("nativeGenerate: handle=%lld temp=%.2f maxTokens=%d", (long long)handle, temp, maxTokens);
    LOGI("  system: %s", sysStr);
    LOGI("  user: %s", userStr);
    env->ReleaseStringUTFChars(systemPrompt, sysStr);
    env->ReleaseStringUTFChars(userPrompt, userStr);
    // Stub : retourne une réponse factice
    return env->NewStringUTF("{\"tool\":\"save_obsidian_note\",\"status\":\"stub\"}");
}

extern "C"
JNIEXPORT void JNICALL
Java_dev_cairn_agent_shared_llm_LlamaCppBridge_nativeAbort(
    JNIEnv* env, jobject thiz, jlong handle) {
    LOGI("nativeAbort: handle=%lld", (long long)handle);
}

extern "C"
JNIEXPORT void JNICALL
Java_dev_cairn_agent_shared_llm_LlamaCppBridge_nativeUnloadModel(
    JNIEnv* env, jobject thiz, jlong handle) {
    LOGI("nativeUnloadModel: handle=%lld", (long long)handle);
}
