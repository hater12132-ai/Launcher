package io.kitsuri.pelauncher.Launcher

import android.content.res.AssetManager
import android.os.Bundle
import android.util.Log
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Toast
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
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
        // Fullscreen before content so GameActivity surface matches the window
        // (avoids 2560x1600 window vs 2560x1440 surface touch mismatch on tablets).
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        hideSystemBars()

        CrashLogger.resetBreadcrumbs(this)
        CrashLogger.breadcrumb(this, "MinecraftActivity.onCreate start")
        try {
            gameManager = GamePackageManager.getInstance(applicationContext)
            CrashLogger.breadcrumb(
                this,
                "Game found: ${gameManager.info.packageName} ${gameManager.versionName}"
            )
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

            val hooked = nativeInstallFrameCounter()
            Log.i(TAG, "Frame counter hooked: $hooked")

            CrashLogger.breadcrumb(this, "Frame counter done; loading mods")
            val mods = ModManager(this).enabledPaths()
            if (mods.isNotEmpty()) {
                Log.i(
                    TAG,
                    "Loaded ${nativeLoadMods(mods.toTypedArray(), gameManager.versionName)} of ${mods.size} mod(s)"
                )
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

        // Force content root to fill the window after GameActivity creates the surface.
        forceContentFullscreen()
        hideSystemBars()

        attachHud()
        CrashLogger.breadcrumb(this, "onCreate finished")
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            hideSystemBars()
            forceContentFullscreen()
        }
    }

    private fun hideSystemBars() {
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }

    private fun forceContentFullscreen() {
        val content = findViewById<ViewGroup>(android.R.id.content) ?: return
        content.fitsSystemWindows = false
        for (i in 0 until content.childCount) {
            val child = content.getChildAt(i)
            val lp = child.layoutParams
            if (lp != null) {
                lp.width = ViewGroup.LayoutParams.MATCH_PARENT
                lp.height = ViewGroup.LayoutParams.MATCH_PARENT
                child.layoutParams = lp
            }
            child.fitsSystemWindows = false
        }
        content.requestLayout()
        val dm = resources.displayMetrics
        CrashLogger.breadcrumb(
            this,
            "Window ${dm.widthPixels}x${dm.heightPixels} contentChildren=${content.childCount}"
        )
    }

    private fun attachHud() {
        val config = HudConfig(this)
        if (!config.enabled) return
        val overlay = HudOverlayView(this, config, clicks) { nativeGetFrameCount() }
        overlay.isClickable = false
        overlay.isFocusable = false
        overlay.setOnTouchListener { _, _ -> false }
        addContentView(
            overlay,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        overlay.elevation = 0f
    }

    override fun dispatchTouchEvent(ev: MotionEvent?): Boolean {
        if (ev != null) {
            if (ev.actionMasked == MotionEvent.ACTION_DOWN ||
                ev.actionMasked == MotionEvent.ACTION_POINTER_DOWN
            ) {
                clicks.record()
                // Log first downs so exported crash/debug log shows if taps land on UI
                CrashLogger.breadcrumb(
                    this,
                    "Touch DOWN x=${ev.x.toInt()} y=${ev.y.toInt()} raw=${ev.rawX.toInt()},${ev.rawY.toInt()}"
                )
            }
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
