package com.example.features.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TabletWindowManagerTest {

    private val w = 1280f
    private val h = 800f
    private val edge = 46f
    private val corner = 126f

    @Test
    fun detectSnapZone_corners() {
        assertEquals(WindowSnapZone.TOP_LEFT, detectSnapZone(10f, 20f, w, h, edge, corner))
        assertEquals(WindowSnapZone.TOP_RIGHT, detectSnapZone(w - 10f, 20f, w, h, edge, corner))
        assertEquals(WindowSnapZone.BOTTOM_LEFT, detectSnapZone(10f, h - 20f, w, h, edge, corner))
        assertEquals(WindowSnapZone.BOTTOM_RIGHT, detectSnapZone(w - 10f, h - 20f, w, h, edge, corner))
    }

    @Test
    fun detectSnapZone_edgesAndCenter() {
        assertEquals(WindowSnapZone.LEFT_HALF, detectSnapZone(12f, h * 0.5f, w, h, edge, corner))
        assertEquals(WindowSnapZone.RIGHT_HALF, detectSnapZone(w - 12f, h * 0.5f, w, h, edge, corner))
        assertEquals(WindowSnapZone.MAXIMIZED, detectSnapZone(w * 0.5f, 12f, w, h, edge, corner))
        assertEquals(WindowSnapZone.FLOATING, detectSnapZone(w * 0.5f, h * 0.5f, w, h, edge, corner))
    }

    @Test
    fun computeSnappedRect_quadrantsDoNotOverlapAndStayPositive() {
        val margin = 10f
        val gap = 10f
        val tl = computeSnappedRect(WindowSnapZone.TOP_LEFT, w, h, margin, gap)
        val tr = computeSnappedRect(WindowSnapZone.TOP_RIGHT, w, h, margin, gap)
        val bl = computeSnappedRect(WindowSnapZone.BOTTOM_LEFT, w, h, margin, gap)
        val br = computeSnappedRect(WindowSnapZone.BOTTOM_RIGHT, w, h, margin, gap)

        assertTrue(tl.width > 0f && tl.height > 0f)
        assertTrue(tl.x + tl.width <= tr.x)
        assertTrue(tl.y + tl.height <= bl.y)
        assertEquals(tr.x, br.x, 0.01f)
        assertEquals(bl.y, br.y, 0.01f)
    }

    @Test
    fun computeSnappedRect_tinyContainerRemainsValid() {
        val rect = computeSnappedRect(WindowSnapZone.BOTTOM_RIGHT, 100f, 100f, 10f, 10f)
        assertTrue(rect.width > 0f && rect.height > 0f)
    }

    @Test
    fun clampFloatingBounds_keepsWindowInsideViewport() {
        val clamped = clampFloatingBounds(NormalizedWindowRect(0.95f, 0.95f, 0.5f, 0.5f))
        assertTrue(clamped.xFrac + clamped.wFrac <= 1.0f)
        assertTrue(clamped.yFrac + clamped.hFrac <= 1.0f)
        assertTrue(clamped.wFrac >= 0.28f && clamped.hFrac >= 0.28f)
    }

    @Test
    fun computeDefaultFloatingBounds_cascadesWindows() {
        val first = computeDefaultFloatingBounds(0)
        val second = computeDefaultFloatingBounds(1)
        assertTrue(second.xFrac > first.xFrac)
        assertTrue(second.yFrac > first.yFrac)
    }
}
