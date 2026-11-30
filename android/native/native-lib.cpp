#include <jni.h>
#include <cstdlib>
#include <cstring>
#include <string>
#include <pthread.h>
#include <unistd.h>
#include <android/log.h>
#include "node.h"

// Send Node's stdout/stderr to logcat so problems can be seen with: adb logcat -s PocketNode
static int pfd[2];
static void *logger(void *) {
  char buf[1024]; ssize_t n;
  while ((n = read(pfd[0], buf, sizeof(buf) - 1)) > 0) { buf[n] = 0; __android_log_write(ANDROID_LOG_INFO, "PocketNode", buf); }
  return nullptr;
}

extern "C" JNIEXPORT void JNICALL
Java_com_pocketcode_app_NodeBridge_setEnv(JNIEnv *env, jclass, jstring k, jstring v) {
  const char *ck = env->GetStringUTFChars(k, nullptr), *cv = env->GetStringUTFChars(v, nullptr);
  setenv(ck, cv, 1);
  env->ReleaseStringUTFChars(k, ck); env->ReleaseStringUTFChars(v, cv);
}

extern "C" JNIEXPORT jint JNICALL
Java_com_pocketcode_app_NodeBridge_startNode(JNIEnv *env, jclass, jobjectArray arguments) {
  setvbuf(stdout, nullptr, _IONBF, 0); setvbuf(stderr, nullptr, _IONBF, 0);
  pipe(pfd); dup2(pfd[1], 1); dup2(pfd[1], 2);
  pthread_t t; pthread_create(&t, nullptr, logger, nullptr); pthread_detach(t);
  jsize argc = env->GetArrayLength(arguments);
  size_t total = 0;
  for (jsize i = 0; i < argc; i++) { jstring s = (jstring)env->GetObjectArrayElement(arguments, i); total += env->GetStringUTFLength(s) + 1; }
  char *block = (char *)calloc(total, 1); char **argv = (char **)calloc(argc, sizeof(char *)); char *cur = block;
  for (jsize i = 0; i < argc; i++) {
    jstring s = (jstring)env->GetObjectArrayElement(arguments, i);
    const char *c = env->GetStringUTFChars(s, nullptr); strcpy(cur, c); env->ReleaseStringUTFChars(s, c);
    argv[i] = cur; cur += strlen(cur) + 1;
  }
  return node::Start(argc, argv);
}
