package com.example.core.data

import com.example.core.model.BookmarkItem
import com.example.core.model.DownloadItem
import com.example.core.model.HistoryItem
import com.example.core.security.KeystoreVault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * Encrypts sensitive URLs, titles, and download file names at rest using
 * [KeystoreVault] (AES-256-GCM backed by Android Keystore).
 * Existing plaintext rows are decrypted transparently for migration.
 */
class BrowserRepository(private val dao: BrowserDao) {
    val history: Flow<List<HistoryItem>> = dao.observeHistory().map { list ->
        list.mapNotNull { entity ->
            val url = KeystoreVault.decrypt(entity.url)
            if (url.isBlank()) return@mapNotNull null
            val title = KeystoreVault.decrypt(entity.title).ifBlank { url }
            HistoryItem(
                id = entity.id,
                url = url,
                title = title,
                visitedAt = entity.visitedAt,
                deviceName = entity.deviceName.ifBlank { com.example.core.sync.LocalDeviceLabel.current() },
            )
        }
    }

    val bookmarks: Flow<List<BookmarkItem>> = dao.observeBookmarks().map { list ->
        list.mapNotNull { entity ->
            val url = KeystoreVault.decrypt(entity.url)
            if (url.isBlank()) return@mapNotNull null
            val title = KeystoreVault.decrypt(entity.title).ifBlank { url }
            BookmarkItem(id = entity.id, url = url, title = title, createdAt = entity.createdAt)
        }
    }

    val downloads: Flow<List<DownloadItem>> = dao.observeDownloads().map { list ->
        list.mapNotNull { entity ->
            val url = KeystoreVault.decrypt(entity.url)
            if (url.isBlank()) return@mapNotNull null
            val fileName = KeystoreVault.decrypt(entity.fileName).ifBlank { "download" }
            DownloadItem(
                id = entity.id,
                url = url,
                fileName = fileName,
                mimeType = entity.mimeType,
                sizeBytes = entity.sizeBytes,
                systemDownloadId = entity.systemDownloadId,
                createdAt = entity.createdAt,
            )
        }
    }

    suspend fun recordVisit(url: String, title: String) {
        if (url.isBlank() || url.startsWith("about:")) return
        val existing = dao.observeHistory().first()
        existing.filter { KeystoreVault.decrypt(it.url) == url }
            .forEach { dao.deleteHistoryById(it.id) }
        dao.insertHistory(
            HistoryEntity(
                url = KeystoreVault.encrypt(url),
                title = KeystoreVault.encrypt(title.ifBlank { url }),
                visitedAt = System.currentTimeMillis(),
                deviceName = com.example.core.sync.LocalDeviceLabel.current(),
            ),
        )
    }

    suspend fun deleteHistoryItem(id: Long) {
        dao.deleteHistoryById(id)
    }

    suspend fun clearHistory() {
        dao.clearHistory()
    }

    suspend fun addBookmark(url: String, title: String) = withContext(Dispatchers.IO) {
        val cleanUrl = url.trim()
        if (cleanUrl.isBlank() || cleanUrl.startsWith("about:", ignoreCase = true)) return@withContext
        val targetNorm = normalizeBookmarkUrl(cleanUrl)
        val existing = dao.observeBookmarks().first()
        existing.filter { entity ->
            val decrypted = KeystoreVault.decrypt(entity.url)
            decrypted.isBlank() && KeystoreVault.isEncrypted(entity.url) ||
                (decrypted.isNotBlank() && normalizeBookmarkUrl(decrypted) == targetNorm)
        }.forEach { dao.deleteBookmarkById(it.id) }
        dao.insertBookmark(
            BookmarkEntity(
                url = KeystoreVault.encrypt(cleanUrl),
                title = KeystoreVault.encrypt(title.trim().ifBlank { cleanUrl }),
                createdAt = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun removeBookmark(url: String) = withContext(Dispatchers.IO) {
        val cleanUrl = url.trim()
        if (cleanUrl.isBlank()) return@withContext
        val targetNorm = normalizeBookmarkUrl(cleanUrl)
        val existing = dao.observeBookmarks().first()
        val matches = existing.filter { entity ->
            val decrypted = KeystoreVault.decrypt(entity.url)
            decrypted.isNotBlank() && normalizeBookmarkUrl(decrypted) == targetNorm
        }
        if (matches.isEmpty()) {
            dao.deleteBookmarkByUrl(cleanUrl)
        } else {
            matches.forEach { dao.deleteBookmarkById(it.id) }
        }
    }

    companion object {
        fun normalizeBookmarkUrl(rawUrl: String): String {
            val trimmed = rawUrl.trim()
            if (trimmed.isEmpty()) return ""
            return if (trimmed.endsWith("/") && trimmed.count { it == '/' } <= 3) {
                trimmed.trimEnd('/')
            } else {
                trimmed
            }
        }
    }

    suspend fun recordDownload(
        url: String,
        fileName: String,
        mimeType: String,
        sizeBytes: Long,
        systemDownloadId: Long,
    ) {
        if (url.isBlank()) return
        dao.insertDownload(
            DownloadEntity(
                url = KeystoreVault.encrypt(url),
                fileName = KeystoreVault.encrypt(fileName.ifBlank { "download" }),
                mimeType = mimeType.ifBlank { "*/*" },
                sizeBytes = sizeBytes.coerceAtLeast(0L),
                systemDownloadId = systemDownloadId,
                createdAt = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun deleteDownload(id: Long) {
        dao.deleteDownloadById(id)
    }

    suspend fun clearDownloads() {
        dao.clearDownloads()
    }
}
