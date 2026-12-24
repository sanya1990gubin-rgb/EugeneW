package com.example.core.data

import android.app.DownloadManager
import android.content.Context
import androidx.compose.runtime.Immutable

@Immutable
data class DownloadProgressState(
    val systemDownloadId: Long,
    val status: Int,
    val bytesDownloaded: Long,
    val totalBytes: Long,
) {
    val isActive: Boolean
        get() = status == DownloadManager.STATUS_PENDING ||
            status == DownloadManager.STATUS_RUNNING ||
            status == DownloadManager.STATUS_PAUSED

    val isRunning: Boolean
        get() = status == DownloadManager.STATUS_PENDING ||
            status == DownloadManager.STATUS_RUNNING

    val isSuccess: Boolean
        get() = status == DownloadManager.STATUS_SUCCESSFUL

    val isFailed: Boolean
        get() = status == DownloadManager.STATUS_FAILED

    val progressFraction: Float
        get() = if (totalBytes > 0L) {
            (bytesDownloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
        } else {
            -1f // indeterminate
        }
}

object DownloadProgressTracker {
    fun query(context: Context, downloadIds: Collection<Long>): Map<Long, DownloadProgressState> {
        val validIds = downloadIds.filter { it > 0L }.distinct()
        if (validIds.isEmpty()) return emptyMap()
        val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
            ?: return emptyMap()
        return try {
            val query = DownloadManager.Query().setFilterById(*validIds.toLongArray())
            val results = mutableMapOf<Long, DownloadProgressState>()
            manager.query(query)?.use { cursor ->
                val idIdx = cursor.getColumnIndex(DownloadManager.COLUMN_ID)
                val statusIdx = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS)
                val dlIdx = cursor.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
                val totalIdx = cursor.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
                while (cursor.moveToNext()) {
                    if (idIdx < 0 || statusIdx < 0) continue
                    val id = cursor.getLong(idIdx)
                    val status = cursor.getInt(statusIdx)
                    val downloaded = if (dlIdx >= 0) cursor.getLong(dlIdx).coerceAtLeast(0L) else 0L
                    val total = if (totalIdx >= 0) cursor.getLong(totalIdx).coerceAtLeast(-1L) else -1L
                    results[id] = DownloadProgressState(
                        systemDownloadId = id,
                        status = status,
                        bytesDownloaded = downloaded,
                        totalBytes = total,
                    )
                }
            }
            results
        } catch (_: Exception) {
            emptyMap()
        }
    }
}
