package com.example.core.data

import com.example.core.model.BookmarkItem
import com.example.core.model.DownloadItem
import com.example.core.model.HistoryItem
import com.example.core.security.KeystoreVault
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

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

    suspend fun addBookmark(url: String, title: String) {
        if (url.isBlank()) return
        val existing = dao.observeBookmarks().first()
        existing.filter { KeystoreVault.decrypt(it.url) == url }
            .forEach { dao.deleteBookmarkById(it.id) }
        dao.insertBookmark(
            BookmarkEntity(
                url = KeystoreVault.encrypt(url),
                title = KeystoreVault.encrypt(title.ifBlank { url }),
                createdAt = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun removeBookmark(url: String) {
        val existing = dao.observeBookmarks().first()
        val matches = existing.filter { KeystoreVault.decrypt(it.url) == url }
        if (matches.isEmpty()) {
            dao.deleteBookmarkByUrl(url)
        } else {
            matches.forEach { dao.deleteBookmarkById(it.id) }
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
