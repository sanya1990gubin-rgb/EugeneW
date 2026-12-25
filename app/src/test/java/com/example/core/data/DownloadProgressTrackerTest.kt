package com.example.core.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadProgressTrackerTest {

    @Test
    fun speedEstimatorComputesSteadySpeedAndEta() {
        val estimator = DownloadSpeedEstimator()
        val total = 10L * 1024L * 1024L // 10 MB

        // Initial baseline sample yields zero speed and unknown ETA
        val s0 = estimator.update(id = 1L, bytesDownloaded = 0L, totalBytes = total, isRunning = true, nowMs = 1000L)
        assertEquals(0L, s0.speedBytesPerSec)
        assertEquals(-1L, s0.etaSeconds)

        // +1 MB in 1000ms => ~1 MB/s, ~9s left
        val s1 = estimator.update(
            id = 1L,
            bytesDownloaded = 1024L * 1024L,
            totalBytes = total,
            isRunning = true,
            nowMs = 2000L,
        )
        assertEquals(1024L * 1024L, s1.speedBytesPerSec)
        assertEquals(9L, s1.etaSeconds)

        // Brief zero-delta pause (500ms) holds speed steady instead of dropping to zero
        val sHold = estimator.update(
            id = 1L,
            bytesDownloaded = 1024L * 1024L,
            totalBytes = total,
            isRunning = true,
            nowMs = 2500L,
        )
        assertEquals(s1.speedBytesPerSec, sHold.speedBytesPerSec)
    }

    @Test
    fun speedEstimatorDecaysOnLongStallAndResetsWhenStopped() {
        val estimator = DownloadSpeedEstimator()
        val total = 5L * 1024L * 1024L

        estimator.update(id = 7L, bytesDownloaded = 0L, totalBytes = total, isRunning = true, nowMs = 0L)
        val initial = estimator.update(
            id = 7L,
            bytesDownloaded = 1024L * 1024L,
            totalBytes = total,
            isRunning = true,
            nowMs = 1000L,
        )
        assertTrue(initial.speedBytesPerSec > 0L)

        val stalled = estimator.update(
            id = 7L,
            bytesDownloaded = 1024L * 1024L,
            totalBytes = total,
            isRunning = true,
            nowMs = 3500L,
        )
        assertTrue(stalled.speedBytesPerSec < initial.speedBytesPerSec)

        val paused = estimator.update(
            id = 7L,
            bytesDownloaded = 1024L * 1024L,
            totalBytes = total,
            isRunning = false,
            nowMs = 4000L,
        )
        assertEquals(0L, paused.speedBytesPerSec)
        assertEquals(-1L, paused.etaSeconds)
    }

    @Test
    fun formattersProduceCompactRussianLabels() {
        assertEquals("0 Б", DownloadFormatters.formatBytes(0L))
        assertEquals("512 КБ", DownloadFormatters.formatBytes(512L * 1024L))
        assertEquals("2.5 МБ", DownloadFormatters.formatBytes((2.5 * 1024 * 1024).toLong()))
        assertEquals("1.50 ГБ", DownloadFormatters.formatBytes((1.5 * 1024 * 1024 * 1024).toLong()))

        assertEquals("0 Б/с", DownloadFormatters.formatSpeed(0L))
        assertEquals("2.0 МБ/с", DownloadFormatters.formatSpeed(2L * 1024L * 1024L))

        assertEquals("", DownloadFormatters.formatEta(-1L))
        assertEquals("~12 с", DownloadFormatters.formatEta(12L))
        assertEquals("~2 мин", DownloadFormatters.formatEta(120L))
        assertEquals("~2 мин 15 с", DownloadFormatters.formatEta(135L))
        assertEquals("~1 ч 5 мин", DownloadFormatters.formatEta(3900L))
    }
}
