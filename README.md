# Launcher

Android launcher for Minecraft Bedrock with QoL features only: an in-game HUD
and a loader for optional native mods. It runs the copy of Minecraft already
installed on the device (arm64-v8a). No game files are bundled.

## How it works
- `GamePackageManager` finds the installed game, extracts its native libs from the
  installed APK splits and mounts its assets.
- `MinecraftActivity` loads those libs, then `shin` (`app/src/main/cpp`) maps
  `libminecraftpe.so`, installs a frame counter and loads enabled mods.
- HUD (`hud/`): FPS (real presented frames), CPS, clock, battery, RAM. Configure in the HUD tab.
- Mods (`mods/`, Mods tab): arm64 `.so` files stored in app-private storage.

## Writing a mod
See `app/src/main/cpp/launcher_mod_api.h` and `examples/hello_mod`. Export
`LauncherModInit(const LauncherApi*)`; use `hook_got`, `scan`, `find_symbol`.
Signature patterns and offsets change every game update, so scan, don't hardcode.

## Building
CI builds a debug APK on every push (`.github/workflows/build.yml`).
Locally: `./gradlew :app:assembleDebug` (JDK 17, Android SDK 36, NDK 27, CMake 3.22.1).
