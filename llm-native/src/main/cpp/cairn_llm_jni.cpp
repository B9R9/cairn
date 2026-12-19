#include <jni.h>
#include <android/log.h>

#define LOG_TAG "CairnLlm"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

// Stub JNI — llama.cpp sera intégré dans une prochaine itération.
// Package : dev.cairn.agent.llm.jni.LlamaCppBridge

extern "C"
JNIEXPORT jlong JNICALL
Java_dev_cairn_agent_llm_jni_LlamaCppBridge_nativeLoadModel(
    JNIEnv* env, jobject thiz, jstring path, jint ctxSize, jint threads) {
    const char* pathStr = env->GetStringUTFChars(path, nullptr);
    LOGI("nativeLoadModel: path=%s ctxSize=%d threads=%d", pathStr, ctxSize, threads);
    env->ReleaseStringUTFChars(path, pathStr);
    return 1;
}

extern "C"
JNIEXPORT jstring JNICALL
Java_dev_cairn_agent_llm_jni_LlamaCppBridge_nativeGenerate(
    JNIEnv* env, jobject thiz, jlong handle, jstring systemPrompt, jstring userPrompt,
    jfloat temp, jint maxTokens) {
    const char* sysStr = env->GetStringUTFChars(systemPrompt, nullptr);
    const char* userStr = env->GetStringUTFChars(userPrompt, nullptr);
    LOGI("nativeGenerate: handle=%lld temp=%.2f maxTokens=%d", (long long)handle, temp, maxTokens);
    env->ReleaseStringUTFChars(systemPrompt, sysStr);
    env->ReleaseStringUTFChars(userPrompt, userStr);
    return env->NewStringUTF("{\"tool\":\"save_obsidian_note\",\"status\":\"stub\"}");
}

extern "C"
JNIEXPORT void JNICALL
Java_dev_cairn_agent_llm_jni_LlamaCppBridge_nativeAbort(
    JNIEnv* env, jobject thiz, jlong handle) {
    LOGI("nativeAbort: handle=%lld", (long long)handle);
}

extern "C"
JNIEXPORT void JNICALL
Java_dev_cairn_agent_llm_jni_LlamaCppBridge_nativeUnloadModel(
    JNIEnv* env, jobject thiz, jlong handle) {
    LOGI("nativeUnloadModel: handle=%lld", (long long)handle);
}
