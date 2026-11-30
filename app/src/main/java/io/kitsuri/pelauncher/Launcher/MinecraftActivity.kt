package io.kitsuri.pelauncher.Launcher

import android.content.res.AssetManager
import android.os.Bundle
import android.util.Log
import android.view.MotionEvent
import android.view.ViewGroup
import android.widget.Toast
import com.mojang.minecraftpe.MainActivity
import io.kitsuri.pelauncher.hud.ClickTracker
import io.kitsuri.pelauncher.hud.HudConfig
import io.kitsuri.pelauncher.hud.HudOverlayView
import io.kitsuri.pelauncher.mods.ModManager
import org.conscrypt.Conscrypt
import org.fmod.FMOD
import java.security.Security

class MinecraftActivity : MainActivity() {

    private lateinit var gameManager: GamePackageManager
    private val clicks = ClickTracker()

    override fun onCreate(savedInstanceState: Bundle?) {
        CrashLogger.resetBreadcrumbs(this)
        CrashLogger.breadcrumb(this, "MinecraftActivity.onCreate start")
        try {
            gameManager = GamePackageManager.getInstance(applicationContext)
            CrashLogger.breadcrumb(this, "Game found: ${gameManager.info.packageName} ${gameManager.versionName}")
            Log.i(TAG, "Launching ${gameManager.info.packageName} ${gameManager.versionName}")

            try {
                Security.insertProviderAt(Conscrypt.newProvider(), 1)
            } catch (e: Exception) {
                Log.w(TAG, "Conscrypt init failed: ${e.message}")
            }

            FMOD.init(this)
            gameManager.loadAllLibraries()
            CrashLogger.breadcrumb(this, "Game libraries loaded; loading shin")
            System.loadLibrary("shin")
            CrashLogger.breadcrumb(this, "shin loaded; mapping libminecraftpe.so")
            nativeOnLauncherLoaded(gameManager.getMinecraftPePath())
            CrashLogger.breadcrumb(this, "libminecraftpe.so mapped; installing frame counter")

            // Real in-game frame counter for the FPS HUD.
            val hooked = nativeInstallFrameCounter()
            Log.i(TAG, "Frame counter hooked: $hooked")

            CrashLogger.breadcrumb(this, "Frame counter done; loading mods")
            // Native mods get to install their hooks before the game runs.
            val mods = ModManager(this).enabledPaths()
            if (mods.isNotEmpty()) {
                Log.i(TAG, "Loaded ${nativeLoadMods(mods.toTypedArray(), gameManager.versionName)} of ${mods.size} mod(s)")
            }
        } catch (e: Throwable) {
            CrashLogger.breadcrumb(this, "FAILED: ${e.javaClass.simpleName}: ${e.message}")
            Log.e(TAG, "Failed to initialize game", e)
            Toast.makeText(this, "Failed to load game: ${e.message}", Toast.LENGTH_LONG).show()
            finish()
            return
        }
        CrashLogger.breadcrumb(this, "Init OK; calling super.onCreate (game starts)")
        super.onCreate(savedInstanceState)
        CrashLogger.breadcrumb(this, "super.onCreate returned; attaching HUD")
        attachHud()
        CrashLogger.breadcrumb(this, "onCreate finished")
    }

    private fun attachHud() {
        val config = HudConfig(this)
        if (!config.enabled) return
        val overlay = HudOverlayView(this, config, clicks) { nativeGetFrameCount() }
        // Keep overlay out of the touch hierarchy as much as possible.
        overlay.isClickable = false
        overlay.isFocusable = false
        overlay.setOnTouchListener { _, _ -> false }
        addContentView(
            overlay,
            ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )
        // Re-order: ensure game content keeps focus for input.
        overlay.elevation = 0f
    }

    override fun dispatchTouchEvent(ev: MotionEvent?): Boolean {
        if (ev != null && (ev.actionMasked == MotionEvent.ACTION_DOWN ||
                    ev.actionMasked == MotionEvent.ACTION_POINTER_DOWN)
        ) {
            clicks.record()
        }
        return super.dispatchTouchEvent(ev)
    }

    override fun getAssets(): AssetManager {
        return if (::gameManager.isInitialized) gameManager.getAssets() else super.getAssets()
    }

    private external fun nativeOnLauncherLoaded(libPath: String)
    private external fun nativeInstallFrameCounter(): Boolean
    private external fun nativeGetFrameCount(): Long
    private external fun nativeLoadMods(paths: Array<String>, gameVersion: String): Int

    companion object {
        private const val TAG = "MinecraftActivity"
    }
}
