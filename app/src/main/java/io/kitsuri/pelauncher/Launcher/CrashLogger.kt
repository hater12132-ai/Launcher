package io.kitsuri.pelauncher.Launcher

import android.app.ActivityManager
import android.app.Application
import android.app.ApplicationExitInfo
import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Log
import android.widget.Toast
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.concurrent.thread

/**
 * Writes a crash report to Downloads when the app (or the game running inside it) crashed.
 *
 * - Java crashes are caught by an uncaught-exception handler.
 * - Native crashes (the usual case for game/lib problems) kill the process without any Java
 *   trace, so on the next start we read Android's process exit history, the app's own logcat
 *   and a "breadcrumb" file that records the last startup step reached.
 */
object CrashLogger {
    private const val TAG = "CrashLogger"
    private const val JAVA_CRASH = "java_crash.txt"
    private const val CRUMBS = "breadcrumbs.txt"
    private const val PREFS = "crashlog"
    private val main = Handler(Looper.getMainLooper())

    fun install(app: Application) {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                File(app.filesDir, JAVA_CRASH)
                    .writeText("Thread: ${thread.name}\n${Log.getStackTraceString(error)}")
            } catch (_: Throwable) {
            }
            previous?.uncaughtException(thread, error)
        }
    }

    fun resetBreadcrumbs(context: Context) {
        File(context.filesDir, CRUMBS).delete()
    }

    /** Appended straight to disk so it survives a native crash. */
    fun breadcrumb(context: Context, message: String) {
        try {
            val time = SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date())
            File(context.filesDir, CRUMBS).appendText("$time  $message\n")
        } catch (_: Throwable) {
        }
    }

    /** Call at app start: saves a report to Downloads if the previous run crashed. */
    fun exportIfCrashed(context: Context) {
        val app = context.applicationContext
        thread(name = "crash-export") {
            try {
                val reason = detectCrash(app) ?: return@thread
                val where = write(app, reason)
                File(app.filesDir, CRUMBS).delete()  // don't report the same launch twice
                toast(app, "Crash log saved to $where")
            } catch (e: Throwable) {
                Log.w(TAG, "Crash export failed", e)
            }
        }
    }

    /** Saves the current debug log to Downloads on demand. */
    fun exportNow(context: Context) {
        val app = context.applicationContext
        thread(name = "log-export") {
            try {
                toast(app, "Log saved to ${write(app, "Manual export")}")
            } catch (e: Throwable) {
                toast(app, "Couldn't save log: ${e.message}")
            }
        }
    }

    private fun toast(context: Context, text: String) {
        main.post { Toast.makeText(context, text, Toast.LENGTH_LONG).show() }
    }

    private fun isCrashLike(info: ApplicationExitInfo): Boolean = when (info.reason) {
        ApplicationExitInfo.REASON_CRASH,
        ApplicationExitInfo.REASON_CRASH_NATIVE,
        ApplicationExitInfo.REASON_SIGNALED,
        ApplicationExitInfo.REASON_INITIALIZATION_FAILURE,
        ApplicationExitInfo.REASON_ANR -> true
        ApplicationExitInfo.REASON_EXIT_SELF -> info.status != 0
        else -> false
    }

    private fun reasonName(reason: Int): String = when (reason) {
        ApplicationExitInfo.REASON_CRASH -> "CRASH (Java exception)"
        ApplicationExitInfo.REASON_CRASH_NATIVE -> "CRASH_NATIVE (native crash)"
        ApplicationExitInfo.REASON_SIGNALED -> "SIGNALED (killed by signal)"
        ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "INITIALIZATION_FAILURE"
        ApplicationExitInfo.REASON_ANR -> "ANR (not responding)"
        ApplicationExitInfo.REASON_EXIT_SELF -> "EXIT_SELF (app exited itself)"
        ApplicationExitInfo.REASON_LOW_MEMORY -> "LOW_MEMORY"
        ApplicationExitInfo.REASON_USER_REQUESTED -> "USER_REQUESTED"
        ApplicationExitInfo.REASON_USER_STOPPED -> "USER_STOPPED"
        else -> "OTHER ($reason)"
    }

    private fun exitHistory(app: Context): List<ApplicationExitInfo> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return emptyList()
        val am = app.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        return am.getHistoricalProcessExitReasons(app.packageName, 0, 10)
    }

    private fun detectCrash(app: Context): String? {
        var found: String? = null
        if (File(app.filesDir, JAVA_CRASH).exists()) found = "Java exception"

        // A launch that never reached "onCreate finished" died (or was killed) during startup,
        // even if Android's exit history doesn't call it a crash.
        val crumbs = File(app.filesDir, CRUMBS)
        if (found == null && crumbs.exists()) {
            val lines = crumbs.readLines().filter { it.isNotBlank() }
            if (lines.isNotEmpty() && lines.none { it.contains("onCreate finished") }) {
                found = "Startup did not finish. Last step: ${lines.last().trim()}"
            }
        }

        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val lastSeen = prefs.getLong("last_exit_ts", 0L)
        val history = exitHistory(app)
        history.filter { it.timestamp > lastSeen }.firstOrNull { isCrashLike(it) }?.let {
            if (found == null) found = "${reasonName(it.reason)}: ${it.description ?: "no description"}"
        }
        history.maxOfOrNull { it.timestamp }?.let { prefs.edit().putLong("last_exit_ts", it).apply() }
        return found
    }

    private fun readLogcat(): String = try {
        val p = ProcessBuilder("logcat", "-d", "-v", "threadtime", "-t", "3000")
            .redirectErrorStream(true).start()
        val text = p.inputStream.bufferedReader().readText()
        p.waitFor()
        text
    } catch (e: Throwable) {
        "(could not read logcat: ${e.message})"
    }

    private fun buildReport(app: Context, reason: String): String = buildString {
        val launcherVersion = try {
            app.packageManager.getPackageInfo(app.packageName, 0).versionName
        } catch (_: Throwable) { "?" }
        val game = GamePackageManager.detect(app)

        appendLine("=== Launcher crash report ===")
        appendLine("Time:     ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())}")
        appendLine("Reason:   $reason")
        appendLine("Device:   ${Build.MANUFACTURER} ${Build.MODEL}")
        appendLine("Android:  ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT}), ABIs ${Build.SUPPORTED_ABIS.joinToString()}")
        appendLine("Launcher: $launcherVersion")
        appendLine("Game:     ${game?.let { "${it.packageName} ${it.versionName} (${it.versionCode})" } ?: "not installed"}")
        appendLine()

        val javaCrash = File(app.filesDir, JAVA_CRASH)
        if (javaCrash.exists()) {
            appendLine("--- Java crash ---")
            appendLine(javaCrash.readText())
            javaCrash.delete()
        }

        appendLine("--- Startup breadcrumbs (last step reached = where it died) ---")
        val crumbs = File(app.filesDir, CRUMBS)
        appendLine(if (crumbs.exists()) crumbs.readText() else "(none)")

        appendLine("--- Process exit history ---")
        val history = exitHistory(app)
        if (history.isEmpty()) appendLine("(unavailable)")
        history.forEach {
            val time = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(it.timestamp))
            appendLine("$time  ${reasonName(it.reason)}  status=${it.status}  pid=${it.pid}  ${it.description ?: ""}")
        }
        appendLine()

        appendLine("--- Logcat (this app only, last 3000 lines) ---")
        append(readLogcat())
    }

    private fun write(app: Context, reason: String): String {
        val name = "Launcher-crash-${SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())}.txt"
        val bytes = try {
            buildReport(app, reason).toByteArray()
        } catch (t: Throwable) {
            // Even report building can fail; still save something.
            ("Launcher crash report (partial)\nReason: $reason\nError building full report: ${t.message}\n").toByteArray()
        }

        // 1) Prefer public Downloads (Android 10+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                    put(MediaStore.MediaColumns.MIME_TYPE, "text/plain")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                }
                val uri = app.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                if (uri != null) {
                    app.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                    return "Downloads/$name"
                }
            } catch (t: Throwable) {
                Log.w(TAG, "MediaStore Downloads failed: ${t.message}")
            }
        }

        // 2) App external files (no special permission)
        try {
            val dir = File(app.getExternalFilesDir(null), "crash-logs").apply { mkdirs() }
            val file = File(dir, name)
            file.writeBytes(bytes)
            return file.absolutePath
        } catch (t: Throwable) {
            Log.w(TAG, "externalFilesDir failed: ${t.message}")
        }

        // 3) Internal filesDir last resort
        val file = File(app.filesDir, name)
        file.writeBytes(bytes)
        return file.absolutePath
    }
}
