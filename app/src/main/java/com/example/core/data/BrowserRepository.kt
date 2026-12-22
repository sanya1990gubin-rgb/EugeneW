package com.example.core.data

import com.example.core.model.BookmarkItem
import com.example.core.model.DownloadItem
import com.example.core.model.HistoryItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class BrowserRepository(private val dao: BrowserDao) {
    val history: Flow<List<HistoryItem>> = dao.observeHistory().map { list ->
        list.map { HistoryItem(id = it.id, url = it.url, title = it.title, visitedAt = it.visitedAt) }
    }

    val bookmarks: Flow<List<BookmarkItem>> = dao.observeBookmarks().map { list ->
        list.map { BookmarkItem(id = it.id, url = it.url, title = it.title, createdAt = it.createdAt) }
    }

    val downloads: Flow<List<DownloadItem>> = dao.observeDownloads().map { list ->
        list.map {
            DownloadItem(
                id = it.id,
                url = it.url,
                fileName = it.fileName,
                mimeType = it.mimeType,
                sizeBytes = it.sizeBytes,
                systemDownloadId = it.systemDownloadId,
                createdAt = it.createdAt,
            )
        }
    }

    suspend fun recordVisit(url: String, title: String) {
        if (url.isBlank() || url.startsWith("about:")) return
        dao.deleteHistoryByUrl(url)
        dao.insertHistory(
            HistoryEntity(
                url = url,
                title = title.ifBlank { url },
                visitedAt = System.currentTimeMillis(),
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
        dao.insertBookmark(
            BookmarkEntity(
                url = url,
                title = title.ifBlank { url },
                createdAt = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun removeBookmark(url: String) {
        dao.deleteBookmarkByUrl(url)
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
                url = url,
                fileName = fileName.ifBlank { "download" },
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
