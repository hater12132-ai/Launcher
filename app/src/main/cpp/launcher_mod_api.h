#pragma once
/*
 * Mod API for the Launcher.
 *
 * A mod is a plain arm64-v8a shared library (.so). Export one function:
 *
 *     extern "C" void LauncherModInit(const LauncherApi* api);
 *
 * It is called once, right after libminecraftpe.so has been mapped into the
 * process and before the game starts running. Install your hooks there.
 * Mods are native code running inside the game process: only ship / import
 * mods you trust.
 */
#include <stdint.h>
#include <stddef.h>

#ifdef __cplusplus
extern "C" {
#endif

#define LAUNCHER_API_VERSION 1

typedef struct LauncherApi {
    uint32_t    version;       /* LAUNCHER_API_VERSION */
    uint32_t    size;          /* sizeof(LauncherApi), check before touching newer fields */
    void*       mc_handle;     /* dlopen() handle of libminecraftpe.so */
    const char* mc_path;       /* path of the loaded libminecraftpe.so */
    uintptr_t   mc_base;       /* load address of libminecraftpe.so */
    const char* game_version;  /* version name of the installed game, e.g. "1.21.50" */

    /* Writes a line to logcat (tag "LauncherMod"). */
    void  (*log)(const char* msg);

    /* dlsym() on libminecraftpe.so. Returns NULL if not exported. */
    void* (*find_symbol)(const char* name);

    /* Signature scan over the executable segments of libminecraftpe.so.
     * Pattern is hex bytes with ?? wildcards, e.g. "FD 7B ?? A9 FD 03 00 91".
     * Returns the address of the first match or NULL. */
    void* (*scan)(const char* pattern);

    /* Replaces every GOT/PLT slot that libminecraftpe.so uses for `symbol`
     * (an imported function such as "eglSwapBuffers"). *original receives the
     * previous target so you can call through. Returns number of slots patched. */
    int   (*hook_got)(const char* symbol, void* replacement, void** original);
} LauncherApi;

typedef void (*LauncherModInitFn)(const LauncherApi* api);

#ifdef __cplusplus
}
#endif
