package com.example.features.tutorial

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.annotation.DrawableRes
import kotlin.math.abs
import kotlin.math.sqrt

internal data class LogoSamplePoint(
    val nx: Float, // normalized -0.5..+0.5 relative to logo width
    val ny: Float, // normalized -0.5..+0.5 relative to logo height
    val isContour: Boolean = true,
)

/**
 * Pure normalized fallback silhouette of the EW + arrow logo so intro assembly
 * works reliably even if bitmap decoding is unavailable (e.g. JVM tests).
 */
internal fun fallbackEwLogoPoints(maxCount: Int = 172): List<LogoSamplePoint> {
    val raw = buildList {
        // E spine & three horizontal bars
        for (i in 0..16) add(LogoSamplePoint(-0.46f, -0.35f + i * 0.044f, isContour = true))
        for (i in 0..10) add(LogoSamplePoint(-0.46f + i * 0.025f, -0.35f, isContour = true))
        for (i in 0..8) add(LogoSamplePoint(-0.46f + i * 0.025f, 0.0f, isContour = true))
        for (i in 0..10) add(LogoSamplePoint(-0.46f + i * 0.025f, 0.35f, isContour = true))
        // W left-down, mid-up, right-down
        for (i in 0..14) add(LogoSamplePoint(-0.15f + i * 0.009f, -0.33f + i * 0.050f, isContour = true))
        for (i in 1..14) add(LogoSamplePoint(-0.02f + i * 0.009f, 0.37f - i * 0.050f, isContour = true))
        for (i in 1..14) add(LogoSamplePoint(0.10f + i * 0.009f, -0.33f + i * 0.050f, isContour = true))
        // Rising arrow stem & head
        for (i in 1..16) add(LogoSamplePoint(0.22f + i * 0.015f, 0.35f - i * 0.046f, isContour = true))
        add(LogoSamplePoint(0.35f, -0.33f, isContour = true))
        add(LogoSamplePoint(0.47f, -0.25f, isContour = true))
        add(LogoSamplePoint(0.44f, -0.46f, isContour = true))
        // Interior fill anchors
        for (i in 1..4) {
            add(LogoSamplePoint(-0.42f + i * 0.045f, -0.29f, isContour = false))
            add(LogoSamplePoint(-0.42f + i * 0.036f, 0.04f, isContour = false))
            add(LogoSamplePoint(-0.42f + i * 0.045f, 0.29f, isContour = false))
        }
    }
    return raw.take(maxCount.coerceAtLeast(0)).sortedBy { it.nx + it.ny * 0.08f }
}

private fun gcd(a: Int, b: Int): Int {
    var x = abs(a)
    var y = abs(b)
    while (y != 0) {
        val t = x % y
        x = y
        y = t
    }
    return x
}

/**
 * Deterministic golden-ratio permutation so blue-noise thinning distributes
 * droplets uniformly across the full height and width instead of saturating at the top.
 */
internal fun <T> goldenShuffle(items: List<T>): List<T> {
    val n = items.size
    if (n <= 2) return items
    var step = (n * 0.6180339887).toInt().coerceAtLeast(1)
    while (gcd(step, n) != 1) {
        step++
    }
    return List(n) { i -> items[(i * step) % n] }
}

private fun blueNoiseThin(
    candidates: List<LogoSamplePoint>,
    target: Int,
    startDist: Float,
    aspectRatio: Float,
    existing: List<LogoSamplePoint> = emptyList(),
): List<LogoSamplePoint> {
    if (target <= 0 || candidates.isEmpty()) return emptyList()
    var minDist = startDist
    var best: List<LogoSamplePoint> = emptyList()
    repeat(12) {
        val selected = ArrayList<LogoSamplePoint>(target)
        val minDistSq = minDist * minDist
        val existingDistSq = (minDist * 0.85f) * (minDist * 0.85f)
        for (i in 0 until candidates.size) {
            val p = candidates[i]
            val py = p.ny * aspectRatio
            var tooClose = false
            for (j in 0 until existing.size) {
                val q = existing[j]
                val dx = p.nx - q.nx
                val dy = py - q.ny * aspectRatio
                if (dx * dx + dy * dy < existingDistSq) {
                    tooClose = true
                    break
                }
            }
            if (tooClose) continue
            for (j in 0 until selected.size) {
                val q = selected[j]
                val dx = p.nx - q.nx
                val dy = py - q.ny * aspectRatio
                if (dx * dx + dy * dy < minDistSq) {
                    tooClose = true
                    break
                }
            }
            if (!tooClose) {
                selected.add(p)
                if (selected.size >= target) break
            }
        }
        best = selected
        if (selected.size >= target - 3) return selected
        minDist *= 0.89f
    }
    return best
}

/**
 * Decodes the real EW logo PNG at crisp resolution and samples:
 * 1) High-precision outer contour points so droplets hug the exact curves, corners & arrow tips.
 * 2) Eroded interior points so the liquid droplets fuse into solid bars without overflowing.
 * Ordered left-to-right so assembly sweeps cleanly across E -> W -> arrow.
 */
internal fun sampleEwLogoPoints(
    context: Context,
    @DrawableRes resId: Int,
    targetCount: Int = 172,
): List<LogoSamplePoint> {
    return try {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeResource(context.resources, resId, opts)
        val rawW = opts.outWidth
        val rawH = opts.outHeight
        if (rawW <= 0 || rawH <= 0) return fallbackEwLogoPoints(targetCount)

        val sampleW = 144
        val sampleH = (sampleW * rawH / rawW).coerceIn(48, 144)
        val aspectRatio = sampleH.toFloat() / sampleW.toFloat()

        val decoded = BitmapFactory.decodeResource(context.resources, resId)
            ?: return fallbackEwLogoPoints(targetCount)
        val scaled = Bitmap.createScaledBitmap(decoded, sampleW, sampleH, true)
        if (scaled !== decoded) decoded.recycle()

        val pixels = IntArray(sampleW * sampleH)
        scaled.getPixels(pixels, 0, sampleW, 0, 0, sampleW, sampleH)
        scaled.recycle()

        fun isSolid(x: Int, y: Int): Boolean {
            if (x < 0 || x >= sampleW || y < 0 || y >= sampleH) return false
            val alpha = (pixels[y * sampleW + x] ushr 24) and 0xFF
            return alpha > 140
        }

        val contourCandidates = ArrayList<LogoSamplePoint>(1024)
        val interiorCandidates = ArrayList<LogoSamplePoint>(2048)

        for (y in 0 until sampleH) {
            val ny = (y + 0.5f) / sampleH.toFloat() - 0.5f
            for (x in 0 until sampleW) {
                if (!isSolid(x, y)) continue
                val nx = (x + 0.5f) / sampleW.toFloat() - 0.5f
                val isEdge = !isSolid(x - 1, y) || !isSolid(x + 1, y) || !isSolid(x, y - 1) || !isSolid(x, y + 1)
                if (isEdge) {
                    contourCandidates.add(LogoSamplePoint(nx = nx, ny = ny, isContour = true))
                } else {
                    val isDeepInterior =
                        isSolid(x - 2, y) && isSolid(x + 2, y) && isSolid(x, y - 2) && isSolid(x, y + 2)
                    if (isDeepInterior) {
                        interiorCandidates.add(LogoSamplePoint(nx = nx, ny = ny, isContour = false))
                    }
                }
            }
        }

        if (contourCandidates.size < 20) return fallbackEwLogoPoints(targetCount)

        val contourTarget = (targetCount * 0.64f).toInt().coerceAtLeast(16)
        val interiorTarget = (targetCount - contourTarget).coerceAtLeast(0)

        val selectedContour = blueNoiseThin(
            candidates = goldenShuffle(contourCandidates),
            target = contourTarget,
            startDist = 0.068f,
            aspectRatio = aspectRatio,
        )
        val selectedInterior = blueNoiseThin(
            candidates = goldenShuffle(interiorCandidates),
            target = interiorTarget,
            startDist = 0.072f,
            aspectRatio = aspectRatio,
            existing = selectedContour,
        )

        val combined = ArrayList<LogoSamplePoint>(selectedContour.size + selectedInterior.size)
        combined.addAll(selectedContour)
        combined.addAll(selectedInterior)
        if (combined.size < 24) return fallbackEwLogoPoints(targetCount)

        combined.sortWith(compareBy<LogoSamplePoint> { it.nx + it.ny * 0.08f }.thenBy { abs(it.ny) })
        combined
    } catch (_: Exception) {
        fallbackEwLogoPoints(targetCount)
    }
}

/**
 * Normalizes the progress of an intro sub-phase cleanly in [0, 1].
 */
internal fun phaseProgress(elapsedSec: Float, startSec: Float, endSec: Float): Float {
    val span = (endSec - startSec).coerceAtLeast(0.001f)
    return ((elapsedSec - startSec) / span).coerceIn(0f, 1f)
}

internal fun smoothEaseInOut(t: Float): Float {
    val c = t.coerceIn(0f, 1f)
    return c * c * (3f - 2f * c)
}

internal fun smoothEaseOutCubic(t: Float): Float {
    val c = t.coerceIn(0f, 1f)
    val inv = 1f - c
    return 1f - inv * inv * inv
}

internal fun dist2d(ax: Float, ay: Float, bx: Float, by: Float): Float {
    val dx = bx - ax
    val dy = by - ay
    return sqrt(dx * dx + dy * dy)
}
