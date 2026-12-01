package io.kitsuri.pelauncher.Launcher

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import androidx.preference.PreferenceManager
import com.google.android.material.color.DynamicColors

class LauncherApplication : Application() {

    /**
     * Report official Minecraft package to Xbox / XAL / MC services so
     * post-login "Connecting…" can finish. Real applicationId is unchanged.
     */
    override fun getPackageName(): String = SPOOF_PACKAGE

    override fun getOpPackageName(): String = SPOOF_PACKAGE

    override fun onCreate() {
        super.onCreate()
        CrashLogger.install(this)
        CrashLogger.exportIfCrashed(this)
        context = applicationContext
        preferences = PreferenceManager.getDefaultSharedPreferences(this)
        DynamicColors.applyToActivitiesIfAvailable(this)
    }

    companion object {
        const val SPOOF_PACKAGE = "com.mojang.minecraftpe"

        @JvmStatic
        lateinit var context: Context
            private set

        @JvmStatic
        lateinit var preferences: SharedPreferences
            private set
    }
}
