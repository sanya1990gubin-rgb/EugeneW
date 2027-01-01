package com.example.features.saved

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

/**
 * Компактное локальное хранилище логотипов (favicon) сохранённых сайтов.
 * Работает полностью офлайн, без сторонних библиотек: PNG хранятся в filesDir/saved_favicons,
 * а декодированные ImageBitmap кэшируются в памяти для плавных 120 FPS анимаций.
 */
object SavedFaviconStore {
    private const val DIR_NAME = "saved_favicons"
    private const val MAX_MEM_ENTRIES = 64

    private val memoryCache = LruCache<String, ImageBitmap>(MAX_MEM_ENTRIES)

    fun hostKey(url: String): String? {
        val rawHost = try {
            Uri.parse(url).host?.lowercase()?.removePrefix("www.")
        } catch (_: Exception) {
            null
        }
        val clean = rawHost?.trim().orEmpty()
        if (clean.isEmpty()) return null
        return sha256Short(clean)
    }

    private fun sha256Short(value: String): String {
        return try {
            val bytes = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
            buildString(16) {
                for (i in 0 until 8) {
                    append(String.format("%02x", bytes[i]))
                }
            }
        } catch (_: Exception) {
            value.hashCode().toUInt().toString(16)
        }
    }

    private fun fileFor(context: Context, key: String): File {
        val dir = File(context.filesDir, DIR_NAME)
        if (!dir.exists()) dir.mkdirs()
        return File(dir, "$key.png")
    }

    fun peekMemory(url: String): ImageBitmap? {
        val key = hostKey(url) ?: return null
        return memoryCache.get(key)
    }

    suspend fun load(context: Context, url: String): ImageBitmap? {
        val key = hostKey(url) ?: return null
        memoryCache.get(key)?.let { return it }
        return withContext(Dispatchers.IO) {
            try {
                val file = fileFor(context, key)
                if (!file.exists()) return@withContext null
                val decoded = BitmapFactory.decodeFile(file.absolutePath) ?: return@withContext null
                val img = decoded.asImageBitmap()
                memoryCache.put(key, img)
                img
            } catch (_: Exception) {
                null
            }
        }
    }

    suspend fun save(context: Context, url: String, bitmap: Bitmap?) {
        if (bitmap == null || bitmap.isRecycled) return
        val key = hostKey(url) ?: return
        val appContext = context.applicationContext
        withContext(Dispatchers.IO) {
            try {
                val copy = if (bitmap.isRecycled) return@withContext else bitmap.copy(Bitmap.Config.ARGB_8888, false)
                memoryCache.put(key, copy.asImageBitmap())
                val file = fileFor(appContext, key)
                FileOutputStream(file).use { out ->
                    copy.compress(Bitmap.CompressFormat.PNG, 92, out)
                }
            } catch (_: Exception) {
            }
        }
    }

    suspend fun removeIfUnused(context: Context, removedUrl: String, remainingUrls: List<String>) {
        val key = hostKey(removedUrl) ?: return
        val stillUsed = remainingUrls.any { hostKey(it) == key }
        if (stillUsed) return
        memoryCache.remove(key)
        val appContext = context.applicationContext
        withContext(Dispatchers.IO) {
            try {
                val file = fileFor(appContext, key)
                if (file.exists()) file.delete()
            } catch (_: Exception) {
            }
        }
    }
}
