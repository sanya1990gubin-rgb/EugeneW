package com.example.features.home

import kotlin.math.PI

internal const val DROPLET_MODE_NONE = 0
internal const val DROPLET_MODE_TENDRILS = 1
internal const val DROPLET_MODE_BRIDGE = 2

internal const val DROPLET_SPLIT_CLOSENESS = 0.26f
internal const val DROPLET_FUSE_CLOSENESS = 0.30f

internal const val DEPTH_LAYER_COUNT = 3
internal const val DEPTH_DETACH_DELTA = 0.24f

internal fun layerCenterZ(layer: Int): Float = when (layer) {
    0 -> 0f
    1 -> 0.5f
    else -> 1f
}

internal fun depthToLayerIndex(z: Float): Int = when {
    z < 0.25f -> 0
    z < 0.75f -> 1
    else -> 2
}

internal fun layerAlpha(layer: Int): Float = when (layer) {
    0 -> 0.26f
    1 -> 0.50f
    else -> 0.78f
}

internal fun layerSpeedScale(layer: Int): Float = when (layer) {
    0 -> 0.68f
    1 -> 1.00f
    else -> 1.24f
}

internal fun depthScale(z: Float): Float = 0.68f + 0.58f * z.coerceIn(0f, 1f)

internal fun depthAlpha(z: Float): Float = 0.26f + 0.52f * z.coerceIn(0f, 1f)

internal fun depthParallax(z: Float): Float = 0.38f + 1.54f * z.coerceIn(0f, 1f)

internal fun depthSpeedScale(z: Float): Float = 0.68f + 0.56f * z.coerceIn(0f, 1f)

internal fun isNodeSettledOnLayer(z: Float, targetZ: Float): Boolean {
    return kotlin.math.abs(z - targetZ) <= 0.055f
}

internal fun depthProximityFactor(zA: Float, zB: Float): Float {
    val diff = kotlin.math.abs(zA - zB)
    if (diff >= DEPTH_DETACH_DELTA) return 0f
    val t = 1f - diff / DEPTH_DETACH_DELTA
    return t * t * (3f - 2f * t)
}

/**
 * Pure geometry description for a sticky liquid bridge or retracting teardrop tendrils
 * between two constellation droplets.
 */
internal data class DropletLinkMetrics(
    val mode: Int,
    val closeness: Float,
    val waistHalfWidth: Float,
    val baseHalfAngleA: Float,
    val baseHalfAngleB: Float,
    val tendrilReach: Float,
    val alpha01: Float,
)

private fun smoothStep(t: Float): Float {
    val c = t.coerceIn(0f, 1f)
    return c * c * (3f - 2f * c)
}

/**
 * Computes continuous metaball/droplet morph metrics between two circles so bridges:
 * - flare seamlessly out of both dot circumferences when close,
 * - thin gracefully into a concave hourglass waist as dots separate,
 * - split cleanly at the midpoint into two retracting teardrop tendrils before vanishing,
 * - never pop into view as blunt straight lines.
 */
internal fun computeDropletLinkMetrics(
    dist: Float,
    radiusA: Float,
    radiusB: Float,
    connectDist: Float,
    linkStrength: Float,
): DropletLinkMetrics {
    val strength = linkStrength.coerceIn(0f, 1f)
    if (connectDist <= 0.001f || strength <= 0.02f || dist >= connectDist) {
        return DropletLinkMetrics(DROPLET_MODE_NONE, 0f, 0f, 0f, 0f, 0f, 0f)
    }

    val safeR_A = radiusA.coerceAtLeast(0.5f)
    val safeR_B = radiusB.coerceAtLeast(0.5f)
    val minR = minOf(safeR_A, safeR_B)
    val rawCloseness = (1f - dist / connectDist).coerceIn(0f, 1f)
    val effCloseness = rawCloseness * strength

    if (effCloseness <= 0.025f) {
        return DropletLinkMetrics(DROPLET_MODE_NONE, effCloseness, 0f, 0f, 0f, 0f, 0f)
    }

    val surfaceGap = (dist - safeR_A - safeR_B).coerceAtLeast(0f)

    // Detaching / approaching range: two opposing teardrop tendrils emerge from dot rims
    // and smoothly kiss right at DROPLET_SPLIT_CLOSENESS.
    if (effCloseness <= DROPLET_SPLIT_CLOSENESS) {
        val t = smoothStep((effCloseness - 0.025f) / (DROPLET_SPLIT_CLOSENESS - 0.025f))
        val reach = surfaceGap * (0.50f * t)
        val halfAngle = 0.24f + 0.34f * t
        val alpha = (0.14f + 0.28f * t) * strength
        return DropletLinkMetrics(
            mode = DROPLET_MODE_TENDRILS,
            closeness = effCloseness,
            waistHalfWidth = minR * (0.04f + 0.14f * t),
            baseHalfAngleA = halfAngle,
            baseHalfAngleB = halfAngle,
            tendrilReach = reach,
            alpha01 = alpha.coerceIn(0f, 0.72f),
        )
    }

    // Connected liquid bridge range: smooth concave metaball neck between both droplets.
    val bridgeT = smoothStep((effCloseness - DROPLET_SPLIT_CLOSENESS) / (1f - DROPLET_SPLIT_CLOSENESS))
    val maxAngle = (PI.toFloat() * 0.48f) // ~86 deg so close droplets melt into one seamless blob
    val baseAngleA = (0.56f + (maxAngle - 0.56f) * bridgeT).coerceIn(0.35f, maxAngle)
    val baseAngleB = (0.56f + (maxAngle - 0.56f) * bridgeT).coerceIn(0.35f, maxAngle)
    // Waist swells seamlessly from tendril pinch up to full droplet thickness
    val waistHalf = minR * (0.20f + 0.96f * bridgeT)
    val alpha = (0.34f + 0.46f * bridgeT) * strength

    return DropletLinkMetrics(
        mode = DROPLET_MODE_BRIDGE,
        closeness = effCloseness,
        waistHalfWidth = waistHalf,
        baseHalfAngleA = baseAngleA,
        baseHalfAngleB = baseAngleB,
        tendrilReach = surfaceGap * 0.5f,
        alpha01 = alpha.coerceIn(0f, 0.76f),
    )
}
