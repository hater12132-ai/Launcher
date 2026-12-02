package io.kitsuri.pelauncher.Launcher

import android.content.res.AssetManager
import android.graphics.PixelFormat
import android.os.Bundle
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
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
    private var hudView: HudOverlayView? = null

    /**
     * Soft offline mode for a custom-package launcher.
     *
     * Official Xbox Live never fully accepts io.kitsuri.pelauncher, so after
     * Microsoft login the UI stays on "Connecting…". Reporting Edu mode makes
     * the game skip Xbox Live init (see MainActivity.initializeXboxLive) so
     * Play / Settings can open local worlds without that hang.
     *
     * Trade-off: online features (Realms, Marketplace, multiplayer matchmaking)
     * stay limited. Local / LAN play is the reliable path.
     */
    override fun isEduMode(): Boolean = true

    /** Extra safety: never run native Xbox Live init under this package. */
    override fun initializeXboxLive(xalInitArgs: Long, xblInitArgs: Long): Long {
        CrashLogger.breadcrumb(this, "initializeXboxLive skipped (soft offline)")
        Log.i(TAG, "initializeXboxLive skipped (soft offline / custom package)")
        return 0L
    }

    override fun onCreate(savedInstanceState: Bundle?) {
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
            try {
                CrashLogger.exportNow(this)
            } catch (_: Throwable) {
            }
            Toast.makeText(this, "Failed to load game: ${e.message}", Toast.LENGTH_LONG).show()
            finish()
            return
        }
        CrashLogger.breadcrumb(this, "Init OK; calling super.onCreate (game starts)")
        super.onCreate(savedInstanceState)
        CrashLogger.breadcrumb(this, "super.onCreate returned; attaching HUD")

        forceContentFullscreen()
        hideSystemBars()

        window.decorView.postDelayed({ attachHudViaWindowManager() }, 1500)

        CrashLogger.breadcrumb(this, "onCreate finished")
    }

    override fun onDestroy() {
        removeHud()
        super.onDestroy()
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

    private fun attachHudViaWindowManager() {
        if (hudView != null) return
        val config = HudConfig(this)
        if (!config.enabled) {
            CrashLogger.breadcrumb(this, "HUD disabled in config")
            return
        }
        val overlay = HudOverlayView(this, config, clicks) { nativeGetFrameCount() }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_PANEL,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        )
        params.gravity = Gravity.TOP or Gravity.START
        params.token = window.decorView.windowToken
        try {
            windowManager.addView(overlay, params)
            hudView = overlay
            CrashLogger.breadcrumb(this, "HUD attached via WindowManager (NOT_TOUCHABLE)")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to attach HUD", e)
            CrashLogger.breadcrumb(this, "HUD attach failed: ${e.message}")
        }
    }

    private fun removeHud() {
        val v = hudView ?: return
        try {
            windowManager.removeViewImmediate(v)
        } catch (_: Exception) {
        }
        hudView = null
    }

    override fun dispatchTouchEvent(ev: MotionEvent?): Boolean {
        if (ev != null &&
            (ev.actionMasked == MotionEvent.ACTION_DOWN ||
                ev.actionMasked == MotionEvent.ACTION_POINTER_DOWN)
        ) {
            clicks.record()
            CrashLogger.breadcrumb(
                this,
                "Touch DOWN x=${ev.x.toInt()} y=${ev.y.toInt()} children=${
                    findViewById<ViewGroup>(android.R.id.content)?.childCount ?: -1
                }"
            )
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
