package io.kitsuri.pelauncher

import android.app.Application
import android.content.Context

/**
 * Reports com.mojang.minecraftpe as the package name to Xbox/XAL/Minecraft
 * services while keeping the real applicationId for installation.
 */
class ShinApp : Application() {
    override fun getPackageName(): String = SPOOF

    override fun getOpPackageName(): String = SPOOF

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
    }

    companion object {
        const val SPOOF = "com.mojang.minecraftpe"
    }
}
