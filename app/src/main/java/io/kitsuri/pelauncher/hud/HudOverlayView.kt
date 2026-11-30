package io.kitsuri.pelauncher.hud

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.BatteryManager
import android.os.Process
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Transparent overlay drawn over the game. It never consumes touches.
 * FPS comes from the native frame counter (frames the game actually presents),
 * so it shows "n/a" instead of a made-up number if the hook didn't attach.
 */
class HudOverlayView(
    context: Context,
    private val config: HudConfig,
    private val clicks: ClickTracker,
    private val frameCounter: () -> Long
) : View(context) {

    private val density = resources.displayMetrics.density
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        typeface = Typeface.MONOSPACE
    }
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }
    private val box = RectF()
    private val clockFormat = SimpleDateFormat("HH:mm", Locale.getDefault())

    private var lines: List<String> = emptyList()

    private var lastFrames = 0L
    private var lastFrameTime = 0L
    private var fps: Int? = null
    private var attachedAt = 0L

    private var ramMb = 0L
    private var lastRamTime = 0L
    private var battery = -1
    private var lastBatteryTime = 0L

    private val tick = object : Runnable {
        override fun run() {
            update()
            postDelayed(this, 250)
        }
    }

    init {
        isClickable = false
        isFocusable = false
        isFocusableInTouchMode = false
        isEnabled = true
        // Critical: do not become the touch target above the game SurfaceView.
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    /** Never claim a touch stream — let events fall through to the game. */
    override fun dispatchTouchEvent(event: MotionEvent?): Boolean = false

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        attachedAt = SystemClock.elapsedRealtime()
        lastFrames = frameCounter()
        lastFrameTime = attachedAt
        post(tick)
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(tick)
        super.onDetachedFromWindow()
    }

    override fun onTouchEvent(event: MotionEvent?): Boolean = false

    private fun update() {
        val now = SystemClock.elapsedRealtime()

        if (now - lastFrameTime >= 500) {
            val frames = frameCounter()
            fps = if (frames == 0L && now - attachedAt > 5000) null
            else ((frames - lastFrames) * 1000.0 / (now - lastFrameTime)).roundToInt()
            lastFrames = frames
            lastFrameTime = now
        }
        if (config.showRam && now - lastRamTime >= 2000) {
            lastRamTime = now
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            ramMb = am.getProcessMemoryInfo(intArrayOf(Process.myPid())).firstOrNull()?.totalPss?.div(1024L) ?: 0L
        }
        if (config.showBattery && now - lastBatteryTime >= 10_000) {
            lastBatteryTime = now
            val i: Intent? = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val level = i?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = i?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
            battery = if (level >= 0 && scale > 0) level * 100 / scale else -1
        }

        lines = buildList {
            if (config.showFps) add(fps?.let { "FPS $it" } ?: "FPS n/a")
            if (config.showCps) add("CPS ${clicks.cps()}")
            if (config.showClock) add(clockFormat.format(Date()))
            if (config.showBattery && battery >= 0) add("BAT $battery%")
            if (config.showRam) add("RAM ${ramMb}MB")
        }
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        if (lines.isEmpty()) return

        val textSize = 13f * density * config.scale
        textPaint.textSize = textSize
        val pad = 6f * density * config.scale
        val margin = 8f * density
        val lineHeight = textSize * 1.25f
        val width = (lines.maxOf { textPaint.measureText(it) }) + pad * 2
        val height = lineHeight * lines.size + pad * 2 - (lineHeight - textSize)

        val left = when (config.corner) {
            HudCorner.TOP_LEFT, HudCorner.BOTTOM_LEFT -> margin
            else -> this.width - margin - width
        }
        val top = when (config.corner) {
            HudCorner.TOP_LEFT, HudCorner.TOP_RIGHT -> margin
            else -> this.height - margin - height
        }

        val opacity = config.opacity
        bgPaint.alpha = (opacity * 0.45f * 255).toInt()
        textPaint.alpha = (opacity * 255).toInt()
        box.set(left, top, left + width, top + height)
        canvas.drawRoundRect(box, pad, pad, bgPaint)

        var y = top + pad + textSize
        for (line in lines) {
            canvas.drawText(line, left + pad, y, textPaint)
            y += lineHeight
        }
    }
}
