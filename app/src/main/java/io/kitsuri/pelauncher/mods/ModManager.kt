package io.kitsuri.pelauncher.mods

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File

data class ModEntry(val name: String, val file: File, val enabled: Boolean)

/**
 * Stores native mods (.so, arm64) in app-private storage.
 * Mods run inside the game process, so only import ones you trust.
 */
class ModManager(context: Context) {
    private val ctx = context.applicationContext
    private val dir = File(ctx.filesDir, "mods").apply { mkdirs() }
    private val prefs = ctx.getSharedPreferences("mods", Context.MODE_PRIVATE)

    private fun disabled(): Set<String> = prefs.getStringSet("disabled", emptySet()) ?: emptySet()

    fun list(): List<ModEntry> {
        val off = disabled()
        return dir.listFiles { f -> f.isFile && f.name.endsWith(".so") }
            ?.sortedBy { it.name.lowercase() }
            ?.map { ModEntry(it.name, it, it.name !in off) }
            ?: emptyList()
    }

    fun enabledPaths(): List<String> = list().filter { it.enabled }.map { it.file.absolutePath }

    fun setEnabled(name: String, enabled: Boolean) {
        val set = disabled().toMutableSet()
        if (enabled) set.remove(name) else set.add(name)
        prefs.edit().putStringSet("disabled", set).apply()
    }

    fun delete(name: String) {
        val f = File(dir, name)
        f.setWritable(true)
        f.delete()
        setEnabled(name, true)
    }

    /** Copies a picked file in after checking it really is a 64-bit ARM shared library. */
    fun import(uri: Uri): Result<String> = runCatching {
        val displayName = ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
            ?: uri.lastPathSegment
            ?: "mod.so"
        val name = displayName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        require(name.endsWith(".so") && name.length > 3) { "Mods must be .so files" }

        val target = File(dir, name)
        val tmp = File(dir, "$name.tmp")
        ctx.contentResolver.openInputStream(uri)!!.use { input ->
            tmp.outputStream().use { input.copyTo(it) }
        }

        val header = tmp.inputStream().use { s -> ByteArray(20).also { s.read(it) } }
        val isElf = header[0] == 0x7F.toByte() && header[1] == 'E'.code.toByte() &&
                header[2] == 'L'.code.toByte() && header[3] == 'F'.code.toByte()
        val is64 = header[4] == 2.toByte()
        val isArm64 = (header[18].toInt() and 0xFF) == 183 && header[19].toInt() == 0
        if (!isElf || !is64 || !isArm64) {
            tmp.delete()
            throw IllegalArgumentException("Not an arm64-v8a shared library")
        }

        target.setWritable(true)
        target.delete()
        check(tmp.renameTo(target)) { "Couldn't save the mod" }
        // Android 14+ refuses to load writable native libraries.
        target.setReadOnly()
        name
    }
}
