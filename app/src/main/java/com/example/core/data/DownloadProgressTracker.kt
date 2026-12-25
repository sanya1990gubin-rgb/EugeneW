package com.example.core.data

import android.app.DownloadManager
import android.content.Context
import android.os.SystemClock
import androidx.compose.runtime.Immutable
import java.util.Locale
import kotlin.math.ceil

@Immutable
data class DownloadProgressState(
    val systemDownloadId: Long,
    val status: Int,
    val bytesDownloaded: Long,
    val totalBytes: Long,
    val speedBytesPerSec: Long = 0L,
    val etaSeconds: Long = -1L,
) {
    val isActive: Boolean
        get() = status == DownloadManager.STATUS_PENDING ||
            status == DownloadManager.STATUS_RUNNING ||
            status == DownloadManager.STATUS_PAUSED

    val isRunning: Boolean
        get() = status == DownloadManager.STATUS_PENDING ||
            status == DownloadManager.STATUS_RUNNING

    val isPaused: Boolean
        get() = status == DownloadManager.STATUS_PAUSED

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

data class DownloadSpeedSnapshot(
    val speedBytesPerSec: Long,
    val etaSeconds: Long,
)

/**
 * Pure Kotlin speed & ETA estimator with EMA smoothing and chunk-aware zero-delta holding
 * so DownloadManager progress updates produce stable, non-jittery readings.
 */
class DownloadSpeedEstimator(
    private val emaAlpha: Double = 0.35,
    private val minSampleIntervalMs: Long = 250L,
    private val holdZeroDeltaMs: Long = 900L,
) {
    private data class Sample(
        val bytes: Long,
        val timestampMs: Long,
        val smoothedSpeed: Double,
    )

    private val samples = mutableMapOf<Long, Sample>()

    @Synchronized
    fun update(
        id: Long,
        bytesDownloaded: Long,
        totalBytes: Long,
        isRunning: Boolean,
        nowMs: Long,
    ): DownloadSpeedSnapshot {
        if (!isRunning) {
            samples.remove(id)
            return DownloadSpeedSnapshot(speedBytesPerSec = 0L, etaSeconds = -1L)
        }

        val safeBytes = bytesDownloaded.coerceAtLeast(0L)
        val prev = samples[id]
        if (prev == null) {
            samples[id] = Sample(bytes = safeBytes, timestampMs = nowMs, smoothedSpeed = 0.0)
            return DownloadSpeedSnapshot(speedBytesPerSec = 0L, etaSeconds = -1L)
        }

        val dtMs = nowMs - prev.timestampMs
        if (dtMs < minSampleIntervalMs) {
            return buildSnapshot(safeBytes, totalBytes, prev.smoothedSpeed)
        }

        val deltaBytes = safeBytes - prev.bytes
        val nextSpeed: Double
        val nextTimestamp: Long

        when {
            deltaBytes < 0L -> {
                // Download restarted or reset by system.
                nextSpeed = 0.0
                nextTimestamp = nowMs
            }
            deltaBytes == 0L -> {
                if (dtMs < holdZeroDeltaMs) {
                    // Wait for the next chunk from DownloadManager without decaying immediately.
                    return buildSnapshot(safeBytes, totalBytes, prev.smoothedSpeed)
                }
                val decay = if (dtMs < 2000L) 0.80 else 0.55
                val decayed = prev.smoothedSpeed * decay
                nextSpeed = if (decayed < 256.0) 0.0 else decayed
                nextTimestamp = nowMs
            }
            else -> {
                val instantSpeed = (deltaBytes.toDouble() * 1000.0) / dtMs.toDouble()
                nextSpeed = if (prev.smoothedSpeed <= 0.0) {
                    instantSpeed
                } else {
                    prev.smoothedSpeed * (1.0 - emaAlpha) + instantSpeed * emaAlpha
                }
                nextTimestamp = nowMs
            }
        }

        samples[id] = Sample(bytes = safeBytes, timestampMs = nextTimestamp, smoothedSpeed = nextSpeed)
        return buildSnapshot(safeBytes, totalBytes, nextSpeed)
    }

    @Synchronized
    fun prune(activeIds: Set<Long>) {
        samples.keys.retainAll(activeIds)
    }

    @Synchronized
    fun clear() {
        samples.clear()
    }

    private fun buildSnapshot(
        bytesDownloaded: Long,
        totalBytes: Long,
        smoothedSpeed: Double,
    ): DownloadSpeedSnapshot {
        val speedLong = smoothedSpeed.toLong().coerceAtLeast(0L)
        val etaSeconds = if (totalBytes > 0L && bytesDownloaded < totalBytes && smoothedSpeed > 100.0) {
            val remaining = (totalBytes - bytesDownloaded).toDouble()
            ceil(remaining / smoothedSpeed).toLong().coerceAtLeast(1L)
        } else {
            -1L
        }
        return DownloadSpeedSnapshot(speedBytesPerSec = speedLong, etaSeconds = etaSeconds)
    }
}

object DownloadFormatters {
    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 Б"
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        val gb = mb / 1024.0
        return when {
            gb >= 1.0 -> String.format(Locale.US, "%.2f ГБ", gb)
            mb >= 1.0 -> String.format(Locale.US, "%.1f МБ", mb)
            kb >= 1.0 -> String.format(Locale.US, "%.0f КБ", kb)
            else -> "$bytes Б"
        }
    }

    fun formatSpeed(bytesPerSec: Long): String {
        if (bytesPerSec <= 0L) return "0 Б/с"
        return "${formatBytes(bytesPerSec)}/с"
    }

    fun formatEta(etaSeconds: Long): String {
        if (etaSeconds <= 0L) return ""
        val hours = etaSeconds / 3600L
        val minutes = (etaSeconds % 3600L) / 60L
        val seconds = etaSeconds % 60L
        return when {
            hours > 0L && minutes > 0L -> "~${hours} ч ${minutes} мин"
            hours > 0L -> "~${hours} ч"
            minutes > 0L && seconds > 0L -> "~${minutes} мин ${seconds} с"
            minutes > 0L -> "~${minutes} мин"
            else -> "~${seconds} с"
        }
    }
}

object DownloadProgressTracker {
    private val speedEstimator = DownloadSpeedEstimator()

    fun query(context: Context, downloadIds: Collection<Long>): Map<Long, DownloadProgressState> {
        val validIds = downloadIds.filter { it > 0L }.distinct()
        if (validIds.isEmpty()) {
            speedEstimator.clear()
            return emptyMap()
        }
        val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
            ?: return emptyMap()
        val nowMs = SystemClock.elapsedRealtime()
        return try {
            val query = DownloadManager.Query().setFilterById(*validIds.toLongArray())
            val results = mutableMapOf<Long, DownloadProgressState>()
            val runningIds = mutableSetOf<Long>()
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
                    val isRunning = status == DownloadManager.STATUS_PENDING ||
                        status == DownloadManager.STATUS_RUNNING
                    if (isRunning) runningIds.add(id)
                    val speedSnap = speedEstimator.update(
                        id = id,
                        bytesDownloaded = downloaded,
                        totalBytes = total,
                        isRunning = isRunning,
                        nowMs = nowMs,
                    )
                    results[id] = DownloadProgressState(
                        systemDownloadId = id,
                        status = status,
                        bytesDownloaded = downloaded,
                        totalBytes = total,
                        speedBytesPerSec = speedSnap.speedBytesPerSec,
                        etaSeconds = speedSnap.etaSeconds,
                    )
                }
            }
            speedEstimator.prune(runningIds)
            results
        } catch (_: Exception) {
            emptyMap()
        }
    }
}

