package com.example.features.tutorial

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IntroLogoSamplerTest {

    @Test
    fun fallbackEwLogoPoints_areNormalizedAndSortedLeftToRight() {
        val points = fallbackEwLogoPoints(maxCount = 172)
        assertTrue("Expected dense logo points", points.size >= 80)
        assertTrue("Expected at most 172 points", points.size <= 172)
        assertTrue("Expected contour points", points.any { it.isContour })
        assertTrue("Expected interior points", points.any { !it.isContour })

        for (p in points) {
            assertTrue("nx out of bounds: ${p.nx}", p.nx in -0.5f..0.5f)
            assertTrue("ny out of bounds: ${p.ny}", p.ny in -0.5f..0.5f)
        }

        for (i in 1 until points.size) {
            val prevKey = points[i - 1].nx + points[i - 1].ny * 0.08f
            val currKey = points[i].nx + points[i].ny * 0.08f
            assertTrue("Points should be sorted left-to-right", currKey >= prevKey - 1e-5f)
        }
    }

    @Test
    fun goldenShuffle_preservesEveryElementWithoutDuplicates() {
        val source = (0 until 101).toList()
        val shuffled = goldenShuffle(source)
        assertEquals(source.size, shuffled.size)
        assertEquals(source.toSet(), shuffled.toSet())
        assertTrue("Expected order to be mixed", shuffled != source)
    }

    @Test
    fun fallbackEwLogoPoints_respectsMaxCountLimit() {
        val limited = fallbackEwLogoPoints(maxCount = 12)
        assertEquals(12, limited.size)
    }

    @Test
    fun phaseProgress_clampsToUnitInterval() {
        assertEquals(0f, phaseProgress(elapsedSec = -1f, startSec = 1f, endSec = 3f), 1e-5f)
        assertEquals(0f, phaseProgress(elapsedSec = 1f, startSec = 1f, endSec = 3f), 1e-5f)
        assertEquals(0.5f, phaseProgress(elapsedSec = 2f, startSec = 1f, endSec = 3f), 1e-5f)
        assertEquals(1f, phaseProgress(elapsedSec = 3f, startSec = 1f, endSec = 3f), 1e-5f)
        assertEquals(1f, phaseProgress(elapsedSec = 8f, startSec = 1f, endSec = 3f), 1e-5f)
    }

    @Test
    fun phaseProgress_handlesZeroSpanSafely() {
        assertEquals(0f, phaseProgress(elapsedSec = 1f, startSec = 2f, endSec = 2f), 1e-5f)
        assertEquals(1f, phaseProgress(elapsedSec = 2.1f, startSec = 2f, endSec = 2f), 1e-5f)
    }

    @Test
    fun easingHelpers_mapEndpointsAndStayMonotonic() {
        assertEquals(0f, smoothEaseInOut(-0.5f), 1e-5f)
        assertEquals(0f, smoothEaseInOut(0f), 1e-5f)
        assertEquals(0.5f, smoothEaseInOut(0.5f), 1e-5f)
        assertEquals(1f, smoothEaseInOut(1f), 1e-5f)
        assertEquals(1f, smoothEaseInOut(1.5f), 1e-5f)

        assertEquals(0f, smoothEaseOutCubic(-0.2f), 1e-5f)
        assertEquals(0f, smoothEaseOutCubic(0f), 1e-5f)
        assertEquals(1f, smoothEaseOutCubic(1f), 1e-5f)
        assertEquals(1f, smoothEaseOutCubic(1.5f), 1e-5f)

        var prevInOut = smoothEaseInOut(0f)
        var prevOutCubic = smoothEaseOutCubic(0f)
        for (step in 1..20) {
            val t = step / 20f
            val currInOut = smoothEaseInOut(t)
            val currOutCubic = smoothEaseOutCubic(t)
            assertTrue("smoothEaseInOut not monotonic at $t", currInOut >= prevInOut - 1e-6f)
            assertTrue("smoothEaseOutCubic not monotonic at $t", currOutCubic >= prevOutCubic - 1e-6f)
            prevInOut = currInOut
            prevOutCubic = currOutCubic
        }
    }

    @Test
    fun dist2d_computesEuclideanDistance() {
        assertEquals(5f, dist2d(0f, 0f, 3f, 4f), 1e-5f)
        assertEquals(0f, dist2d(2f, -3f, 2f, -3f), 1e-5f)
    }
}
