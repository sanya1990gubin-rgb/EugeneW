package com.example.features.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DropletBridgeMathTest {

    @Test
    fun beyondConnectDist_returnsNone() {
        val m = computeDropletLinkMetrics(
            dist = 200f,
            radiusA = 8f,
            radiusB = 8f,
            connectDist = 180f,
            linkStrength = 1f,
        )
        assertEquals(DROPLET_MODE_NONE, m.mode)
        assertEquals(0f, m.alpha01, 0.0001f)
    }

    @Test
    fun zeroStrength_returnsNone() {
        val m = computeDropletLinkMetrics(
            dist = 40f,
            radiusA = 8f,
            radiusB = 8f,
            connectDist = 180f,
            linkStrength = 0f,
        )
        assertEquals(DROPLET_MODE_NONE, m.mode)
    }

    @Test
    fun detachingRange_returnsRetractingTendrils() {
        val closeTendril = computeDropletLinkMetrics(
            dist = 140f, // closeness ~ 0.22
            radiusA = 8f,
            radiusB = 8f,
            connectDist = 180f,
            linkStrength = 1f,
        )
        val farTendril = computeDropletLinkMetrics(
            dist = 166f, // closeness ~ 0.08
            radiusA = 8f,
            radiusB = 8f,
            connectDist = 180f,
            linkStrength = 1f,
        )
        assertEquals(DROPLET_MODE_TENDRILS, closeTendril.mode)
        assertEquals(DROPLET_MODE_TENDRILS, farTendril.mode)
        assertTrue(closeTendril.tendrilReach > farTendril.tendrilReach)
        assertTrue(closeTendril.alpha01 > farTendril.alpha01)
    }

    @Test
    fun closeRange_returnsBridgeWithThickeningWaist() {
        val pinched = computeDropletLinkMetrics(
            dist = 120f, // closeness ~ 0.33
            radiusA = 8f,
            radiusB = 8f,
            connectDist = 180f,
            linkStrength = 1f,
        )
        val fused = computeDropletLinkMetrics(
            dist = 32f, // closeness ~ 0.82
            radiusA = 8f,
            radiusB = 8f,
            connectDist = 180f,
            linkStrength = 1f,
        )
        assertEquals(DROPLET_MODE_BRIDGE, pinched.mode)
        assertEquals(DROPLET_MODE_BRIDGE, fused.mode)
        assertTrue(fused.waistHalfWidth > pinched.waistHalfWidth)
        assertTrue(fused.baseHalfAngleA > pinched.baseHalfAngleA)
        assertTrue(fused.alpha01 > pinched.alpha01)
    }

    @Test
    fun tendrilsMeetBridgeContinuouslyNearSplitThreshold() {
        val justBelow = computeDropletLinkMetrics(
            dist = 180f * (1f - (DROPLET_SPLIT_CLOSENESS - 0.005f)),
            radiusA = 8f,
            radiusB = 8f,
            connectDist = 180f,
            linkStrength = 1f,
        )
        val justAbove = computeDropletLinkMetrics(
            dist = 180f * (1f - (DROPLET_SPLIT_CLOSENESS + 0.005f)),
            radiusA = 8f,
            radiusB = 8f,
            connectDist = 180f,
            linkStrength = 1f,
        )
        assertEquals(DROPLET_MODE_TENDRILS, justBelow.mode)
        assertEquals(DROPLET_MODE_BRIDGE, justAbove.mode)
        // Waist width must stay smooth across the transition from tendrils to bridge
        assertTrue(kotlin.math.abs(justAbove.waistHalfWidth - justBelow.waistHalfWidth) < 1.0f)
    }

    @Test
    fun depthLayersScaleAlphaAndParallaxIncreaseNearCamera() {
        assertTrue(depthScale(0f) < depthScale(0.5f))
        assertTrue(depthScale(0.5f) < depthScale(1f))
        assertTrue(depthAlpha(0f) < depthAlpha(0.5f))
        assertTrue(depthAlpha(0.5f) < depthAlpha(1f))
        assertTrue(depthParallax(0f) < depthParallax(0.5f))
        assertTrue(depthParallax(0.5f) < depthParallax(1f))
    }

    @Test
    fun depthProximityDetachesCleanlyAcrossLayers() {
        assertEquals(1f, depthProximityFactor(0.5f, 0.5f), 0.0001f)
        assertEquals(0f, depthProximityFactor(0f, 0.5f), 0.0001f)
        assertEquals(0f, depthProximityFactor(0.5f, 1f), 0.0001f)
        val partial = depthProximityFactor(0.5f, 0.62f)
        assertTrue(partial > 0f && partial < 1f)
    }

    @Test
    fun settledLayerCheckDetectsTransitioningDroplets() {
        assertTrue(isNodeSettledOnLayer(0.5f, 0.5f))
        assertTrue(isNodeSettledOnLayer(0.48f, 0.5f))
        assertTrue(!isNodeSettledOnLayer(0.25f, 0.5f))
    }
}
