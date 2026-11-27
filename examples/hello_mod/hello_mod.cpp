// Minimal example mod. Build with the Android NDK (arm64-v8a) as a shared
// library, e.g.:
//   $NDK/toolchains/llvm/prebuilt/*/bin/aarch64-linux-android28-clang++
//       -shared -fPIC -O2 -std=c++17 -I../../app/src/main/cpp
//       hello_mod.cpp -o libhello_mod.so
// then import libhello_mod.so from the Mods tab.
#include <cstdio>
#include "launcher_mod_api.h"

static int (*orig_eglSwapBuffers)(void*, void*) = nullptr;
static int frames = 0;

static int my_swap(void* display, void* surface) {
    ++frames;  // runs once per presented frame
    return orig_eglSwapBuffers ? orig_eglSwapBuffers(display, surface) : 1;
}

extern "C" void LauncherModInit(const LauncherApi* api) {
    char msg[128];
    snprintf(msg, sizeof msg, "hello_mod loaded for game %s (base %p)",
             api->game_version, (void*) api->mc_base);
    api->log(msg);

    // Example of a GOT hook on an imported function.
    int n = api->hook_got("eglSwapBuffers", (void*) my_swap, (void**) &orig_eglSwapBuffers);
    snprintf(msg, sizeof msg, "hello_mod: hooked eglSwapBuffers in %d slot(s)", n);
    api->log(msg);

    // Example of a signature scan (wildcards allowed). Offsets and patterns
    // change every game update, so scan instead of hardcoding addresses.
    void* hit = api->scan("FD 7B ?? A9 FD 03 00 91");
    snprintf(msg, sizeof msg, "hello_mod: scan -> %p", hit);
    api->log(msg);
}
