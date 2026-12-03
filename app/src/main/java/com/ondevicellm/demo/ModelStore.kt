package com.ondevicellm.demo

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File

/**
 * Model files live in the app's external files dir, which `adb push` can write to:
 *   /sdcard/Android/data/com.ondevicellm.demo/files/models/
 * The app never downloads anything; files arrive bundled in the APK (app/src/main/assets/models/),
 * by adb push, or by the "Import" button.
 */
class ModelStore(private val context: Context) {

    val dir: File = File(context.getExternalFilesDir(null), "models").apply { mkdirs() }

    fun list(): List<File> =
        dir.listFiles { f -> f.isFile && f.name.endsWith(".litertlm") }
            ?.sortedBy { it.length() } // smallest first, so the 270M model is the default
            .orEmpty()

    /** Model files packed into the APK under assets/models/ (empty if none were bundled). */
    fun bundledNames(): List<String> =
        context.assets.list(BUNDLED_DIR).orEmpty().filter { it.endsWith(".litertlm") }

    /**
     * LiteRT-LM needs a real file path, so bundled models are copied out of the APK once.
     * Skipped when a file of the same size is already there. Blocking: call off the UI thread.
     */
    fun installBundled(onProgress: (String, Long) -> Unit): List<File> = bundledNames().map { name ->
        val target = File(dir, name)
        val size = runCatching { context.assets.openFd("$BUNDLED_DIR/$name").use { it.length } }.getOrNull()
        if (target.exists() && (size == null || target.length() == size)) return@map target
        val tmp = File(dir, "$name.part")
        context.assets.open("$BUNDLED_DIR/$name").use { input ->
            tmp.outputStream().use { out -> copy(input, out) { onProgress(name, it) } }
        }
        check(tmp.renameTo(target)) { "Could not save $name" }
        target
    }

    /** Copies a file picked with the system file picker into [dir]. Blocking: call off the UI thread. */
    fun import(uri: Uri, onProgress: (Long) -> Unit): File {
        val name = displayName(uri) ?: "imported.litertlm"
        require(name.endsWith(".litertlm")) { "Pick a .litertlm file (got $name)" }
        val target = File(dir, name)
        val tmp = File(dir, "$name.part")
        context.contentResolver.openInputStream(uri).use { input ->
            requireNotNull(input) { "Cannot open $uri" }
            tmp.outputStream().use { out -> copy(input, out, onProgress) }
        }
        check(tmp.renameTo(target)) { "Could not save $name" }
        return target
    }

    private fun copy(input: java.io.InputStream, out: java.io.OutputStream, onProgress: (Long) -> Unit) {
        val buf = ByteArray(1 shl 20)
        var total = 0L
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            out.write(buf, 0, n)
            total += n
            onProgress(total)
        }
    }

    private fun displayName(uri: Uri): String? =
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }

    companion object {
        const val BUNDLED_DIR = "models"
    }
}
