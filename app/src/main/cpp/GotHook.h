#pragma once
#include <stdint.h>

/* Patches the GOT/PLT slots for imported function `symbol` inside the loaded
 * library whose path contains `lib` (e.g. "libminecraftpe.so").
 * Works for aarch64 (and x86_64 for host tests). Returns slots patched.
 * `*original` is set to the previous target the first time a slot is patched. */
int got_hook(const char* lib, const char* symbol, void* replacement, void** original);

/* Lowest mapped address of the library, or 0 if it isn't loaded. */
uintptr_t lib_base(const char* lib);
