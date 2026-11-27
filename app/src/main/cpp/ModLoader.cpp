#include <jni.h>
#include <android/log.h>
#include <dlfcn.h>

#include <atomic>
#include <string>

#include "GotHook.h"
#include "MemScan.h"
#include "launcher_mod_api.h"

#define MC_LIB "libminecraftpe.so"
#define TAG "LauncherMod"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, TAG, __VA_ARGS__)

// Provided by NativeLoader.cpp
extern "C" void* launcher_get_mc_handle();
extern "C" const char* launcher_get_mc_path();

namespace {

// ---- frame counter (real game FPS, fed to the HUD) -------------------------

std::atomic<uint64_t> gFrames{0};
unsigned (*gOrigSwap)(void*, void*) = nullptr;                // eglSwapBuffers
int (*gOrigPresent)(void*, const void*) = nullptr;            // vkQueuePresentKHR

unsigned HookSwap(void* display, void* surface) {
    gFrames.fetch_add(1, std::memory_order_relaxed);
    return gOrigSwap ? gOrigSwap(display, surface) : 1u;
}

int HookPresent(void* queue, const void* info) {
    gFrames.fetch_add(1, std::memory_order_relaxed);
    return gOrigPresent ? gOrigPresent(queue, info) : 0;
}

// ---- API handed to mods ----------------------------------------------------

std::string gGameVersion;
LauncherApi gApi{};

void ApiLog(const char* msg) { LOGI("%s", msg ? msg : "(null)"); }
void* ApiFindSymbol(const char* name) {
    void* h = launcher_get_mc_handle();
    return (h && name) ? dlsym(h, name) : nullptr;
}
void* ApiScan(const char* pattern) { return scan_module(MC_LIB, pattern); }
int ApiHookGot(const char* symbol, void* replacement, void** original) {
    return got_hook(MC_LIB, symbol, replacement, original);
}

void FillApi() {
    gApi.version = LAUNCHER_API_VERSION;
    gApi.size = sizeof(LauncherApi);
    gApi.mc_handle = launcher_get_mc_handle();
    gApi.mc_path = launcher_get_mc_path();
    gApi.mc_base = lib_base(MC_LIB);
    gApi.game_version = gGameVersion.c_str();
    gApi.log = ApiLog;
    gApi.find_symbol = ApiFindSymbol;
    gApi.scan = ApiScan;
    gApi.hook_got = ApiHookGot;
}

}  // namespace

extern "C" {

JNIEXPORT jboolean JNICALL
Java_io_kitsuri_pelauncher_Launcher_MinecraftActivity_nativeInstallFrameCounter(JNIEnv*, jobject) {
    int n = got_hook(MC_LIB, "eglSwapBuffers", (void*) HookSwap, (void**) &gOrigSwap);
    n += got_hook(MC_LIB, "vkQueuePresentKHR", (void*) HookPresent, (void**) &gOrigPresent);
    LOGI("Frame counter hooks installed: %d slot(s)", n);
    return n > 0 ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jlong JNICALL
Java_io_kitsuri_pelauncher_Launcher_MinecraftActivity_nativeGetFrameCount(JNIEnv*, jobject) {
    return (jlong) gFrames.load(std::memory_order_relaxed);
}

JNIEXPORT jint JNICALL
Java_io_kitsuri_pelauncher_Launcher_MinecraftActivity_nativeLoadMods(
        JNIEnv* env, jobject, jobjectArray paths, jstring gameVersion) {
    if (!env || !paths) return 0;

    if (gameVersion) {
        const char* v = env->GetStringUTFChars(gameVersion, nullptr);
        if (v) { gGameVersion = v; env->ReleaseStringUTFChars(gameVersion, v); }
    }
    FillApi();

    int loaded = 0;
    const jsize count = env->GetArrayLength(paths);
    for (jsize i = 0; i < count; ++i) {
        jstring js = (jstring) env->GetObjectArrayElement(paths, i);
        if (!js) continue;
        const char* path = env->GetStringUTFChars(js, nullptr);
        if (path) {
            void* handle = dlopen(path, RTLD_NOW | RTLD_LOCAL);
            if (!handle) {
                LOGE("dlopen(%s) failed: %s", path, dlerror());
            } else {
                auto init = (LauncherModInitFn) dlsym(handle, "LauncherModInit");
                if (!init) {
                    LOGE("%s has no LauncherModInit, unloading", path);
                    dlclose(handle);
                } else {
                    LOGI("Initialising mod %s", path);
                    init(&gApi);
                    ++loaded;
                }
            }
            env->ReleaseStringUTFChars(js, path);
        }
        env->DeleteLocalRef(js);
    }
    LOGI("%d mod(s) loaded", loaded);
    return loaded;
}

}  // extern "C"
