package io.kitsuri.pelauncher.Launcher

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.res.AssetManager
import android.util.Log
import androidx.core.content.pm.PackageInfoCompat
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipFile

class GameNotInstalledException :
    IllegalStateException("Minecraft Bedrock isn't installed. Install it from Google Play first.")

/** Lightweight description of the player's installed game. */
data class GameInfo(val packageName: String, val versionName: String, val versionCode: Long)

/**
 * Wraps the Minecraft the player already has installed: its native libraries
 * are extracted from the installed APK(s) and its assets are mounted, nothing
 * from the game is bundled in this launcher.
 */
class GamePackageManager private constructor(private val context: Context) {

    val info: GameInfo = detect(context) ?: throw GameNotInstalledException()
    val versionName: String get() = info.versionName

    val nativeLibDir: String
    private val assetManager: AssetManager

    init {
        val appInfo = context.packageManager.getApplicationInfo(info.packageName, 0)
        val apks = mutableListOf<String>()
        appInfo.sourceDir?.let { apks.add(it) }
        appInfo.splitSourceDirs?.forEach { apks.add(it) }
        nativeLibDir = extractNatives(apks).absolutePath
        assetManager = try {
            val gameCtx = context.createPackageContext(
                info.packageName,
                Context.CONTEXT_IGNORE_SECURITY
            )
            Log.i(TAG, "Using createPackageContext assets for ${info.packageName}")
            gameCtx.assets
        } catch (e: Exception) {
            Log.w(TAG, "createPackageContext failed, fallback addAssetPath: ${e.message}")
            buildAssetManager(apks)
        }
        Log.i(TAG, "Game ${info.packageName} ${info.versionName}, natives=$nativeLibDir, apks=${apks.size}")
    }

    // ---- natives -----------------------------------------------------------

    private fun extractNatives(apks: List<String>): File {
        val pkgInfo = context.packageManager.getPackageInfo(info.packageName, 0)
        val dir = File(context.filesDir, "natives/${info.packageName}-${info.versionCode}-${pkgInfo.lastUpdateTime}")
        val marker = File(dir, ".complete")
        if (marker.exists() && File(dir, MC_LIB).exists()) return dir

        // A new game version arrived: drop older extractions.
        File(context.filesDir, "natives").listFiles()?.forEach { if (it != dir) it.deleteRecursively() }
        dir.mkdirs()

        for (apk in apks) {
            try {
                ZipFile(apk).use { zip ->
                    for (entry in java.util.Collections.list(zip.entries())) {
                        val name = entry.name
                        if (!name.startsWith("lib/$ABI/") || !name.endsWith(".so")) continue
                        val soName = name.substringAfterLast('/')
                        // Skip anti-cheat / integrity libs that SIGSEGV or abort
                        // outside the official com.mojang.minecraftpe process.
                        if (soName in SKIP_EXTRACT_LIBS) continue
                        val out = File(dir, soName)
                        zip.getInputStream(entry).use { input ->
                            FileOutputStream(out).use { input.copyTo(it) }
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Extract failed for $apk: ${e.message}")
            }
        }

        check(File(dir, MC_LIB).exists()) {
            "Couldn't find $MC_LIB for $ABI in the installed game. This launcher only supports 64-bit ARM devices."
        }
        marker.createNewFile()
        return dir
    }

    fun loadAllLibraries() {
        // Remove previously extracted crashy libs (old installs).
        for (bad in SKIP_EXTRACT_LIBS) {
            File(nativeLibDir, bad).delete()
        }

        for (name in LOAD_ORDER) {
            CrashLogger.breadcrumb(context, "Loading $name")
            try {
                when {
                    name == "libpairipcore.so" -> {
                        // Tiny stub from this APK's jniLibs.
                        System.loadLibrary("pairipcore")
                        Log.d(TAG, "Loaded pairipcore STUB from APK")
                    }
                    name in SKIP_LOAD_LIBS -> {
                        Log.w(TAG, "Skipping $name (crashes outside official MC)")
                        CrashLogger.breadcrumb(context, "Skipped $name")
                    }
                    else -> {
                        val file = File(nativeLibDir, name)
                        if (file.exists()) {
                            System.load(file.absolutePath)
                        } else if (name == MC_LIB) {
                            throw IllegalStateException("$MC_LIB missing")
                        } else {
                            System.loadLibrary(name.removePrefix("lib").removeSuffix(".so"))
                        }
                        Log.d(TAG, "Loaded $name")
                    }
                }
            } catch (e: Throwable) {
                if (name == MC_LIB) throw e
                Log.w(TAG, "Skipping $name: ${e.message}")
                CrashLogger.breadcrumb(context, "Skip $name: ${e.message}")
            }
        }
    }

    fun getMinecraftPePath(): String = File(nativeLibDir, MC_LIB).absolutePath

    // ---- assets ------------------------------------------------------------

    private fun buildAssetManager(apks: List<String>): AssetManager {
        val assets = AssetManager::class.java.getDeclaredConstructor().newInstance()
        val addAssetPath = AssetManager::class.java
            .getDeclaredMethod("addAssetPath", String::class.java)
            .also { it.isAccessible = true }

        (apks + context.packageResourcePath).forEach { path ->
            try {
                addAssetPath.invoke(assets, path)
            } catch (e: Exception) {
                Log.w(TAG, "addAssetPath failed for $path: ${e.message}")
            }
        }
        return assets
    }

    fun getAssets(): AssetManager = assetManager

    companion object {
        private const val TAG = "GamePackageManager"
        private const val ABI = "arm64-v8a"
        private const val MC_LIB = "libminecraftpe.so"

        // Order matters: dependencies first, the game last.
        private val LOAD_ORDER = listOf(
            "libc++_shared.so",
            "libpairipcore.so",
            "libfmod.so",
            "libMediaDecoders_Android.so",
            "libconscrypt_jni.so",
            "libHttpClient.Android.so",
            "libmaesdk.so",
            "libPlayFabMultiplayer.so",
            MC_LIB
        )

        private val KNOWN_PACKAGES = listOf(
            "com.mojang.minecraftpe",
            "com.mojang.minecraftpe.beta",
            "com.mojang.minecraftpe.preview"
        )

        @Volatile private var instance: GamePackageManager? = null

        /** Cheap check, safe to call from the UI thread. Null if no Minecraft is installed. */
        fun detect(context: Context): GameInfo? {
            val pm = context.packageManager
            for (pkg in KNOWN_PACKAGES) {
                val pi: PackageInfo = try {
                    pm.getPackageInfo(pkg, 0)
                } catch (_: PackageManager.NameNotFoundException) {
                    continue
                }
                return GameInfo(pkg, pi.versionName ?: "unknown", PackageInfoCompat.getLongVersionCode(pi))
            }
            return null
        }

        /** Heavy on first call after a game update (extracts natives): call off the main thread. */
        fun getInstance(context: Context): GamePackageManager =
            instance ?: synchronized(this) {
                instance ?: GamePackageManager(context.applicationContext).also { instance = it }
            }
    }
}
