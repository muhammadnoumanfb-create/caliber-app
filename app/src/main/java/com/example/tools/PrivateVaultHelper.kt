package com.example.tools

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest

/**
 * Private PIN-locked media vault stored inside app-private filesDir so locked videos,
 * audio, and thumbnails never appear in Gallery, WhatsApp, or file managers.
 */
object PrivateVaultHelper {
    private const val PREFS = "caliber_private_vault_prefs"
    private const val KEY_PIN_HASH = "vault_pin_sha256"
    private const val VAULT_DIR = "private_vault"

    private fun vaultDir(context: Context): File =
        File(context.applicationContext.filesDir, VAULT_DIR).apply { if (!exists()) mkdirs() }

    private fun sha256(input: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(input.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    fun isPinSet(context: Context): Boolean =
        !context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_PIN_HASH, null).isNullOrBlank()

    fun setPin(context: Context, pin: String) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_PIN_HASH, sha256("caliber:$pin")).apply()
    }

    fun verifyPin(context: Context, pin: String): Boolean {
        val saved = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_PIN_HASH, null) ?: return true
        return saved == sha256("caliber:$pin")
    }

    suspend fun moveToVault(
        context: Context,
        mediaStoreUri: String,
        preferredFileName: String
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val uri = Uri.parse(mediaStoreUri)
            val safeName = preferredFileName
                .replace(Regex("[\\\\/:*?\"<>|]"), "_")
                .ifBlank { "vault_${System.currentTimeMillis()}.mp4" }
            val dest = File(vaultDir(context), safeName)
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(dest).use { out -> input.copyTo(out, 64 * 1024) }
            } ?: error("Could not read file to lock.")
            // Remove from public MediaStore so it disappears from Gallery/WhatsApp
            runCatching { context.contentResolver.delete(uri, null, null) }
            dest
        }
    }

    fun listVaultFiles(context: Context): List<File> =
        vaultDir(context).listFiles()
            ?.filter { it.isFile && it.length() > 0L }
            ?.sortedByDescending { it.lastModified() }
            .orEmpty()

    suspend fun restoreToGallery(context: Context, file: File): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val ext = file.extension.lowercase()
            val (mime, baseDir, collection) = when (ext) {
                "mp3" -> Triple("audio/mpeg", Environment.DIRECTORY_MUSIC, MediaStore.Audio.Media.EXTERNAL_CONTENT_URI)
                "m4a" -> Triple("audio/mp4", Environment.DIRECTORY_MUSIC, MediaStore.Audio.Media.EXTERNAL_CONTENT_URI)
                "jpg", "jpeg" -> Triple("image/jpeg", Environment.DIRECTORY_PICTURES, MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
                "png" -> Triple("image/png", Environment.DIRECTORY_PICTURES, MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
                "gif" -> Triple("image/gif", Environment.DIRECTORY_PICTURES, MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
                else -> Triple("video/mp4", Environment.DIRECTORY_MOVIES, MediaStore.Video.Media.EXTERNAL_CONTENT_URI)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, file.name)
                    put(MediaStore.MediaColumns.MIME_TYPE, mime)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, "$baseDir/Caliber")
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(collection, values) ?: error("Could not restore file.")
                try {
                    resolver.openOutputStream(uri)?.use { out ->
                        FileInputStream(file).use { input -> input.copyTo(out, 64 * 1024) }
                    } ?: error("Could not write restored file.")
                    values.clear()
                    values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                } catch (t: Throwable) {
                    runCatching { resolver.delete(uri, null, null) }
                    throw t
                }
            } else {
                val dest = File(Environment.getExternalStoragePublicDirectory(baseDir), "Caliber/${file.name}")
                dest.parentFile?.mkdirs()
                FileInputStream(file).use { input -> FileOutputStream(dest).use { out -> input.copyTo(out, 64 * 1024) } }
            }
            file.delete()
            "Restored ${file.name} to $baseDir/Caliber"
        }
    }

    fun deleteVaultFile(file: File): Boolean = runCatching { file.delete() }.getOrDefault(false)
}
