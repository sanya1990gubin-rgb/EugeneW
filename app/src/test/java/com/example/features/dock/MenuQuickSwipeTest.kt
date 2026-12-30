package com.example.features.dock

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MenuQuickSwipeTest {

    @Test
    fun buildQuickMenuItems_ordersNewTabClosestToThumb() {
        val homeItems = buildQuickMenuItems(isHome = true, isBookmarked = false)
        assertEquals(QuickMenuAction.SETTINGS, homeItems.first().action)
        assertEquals(QuickMenuAction.NEW_TAB, homeItems.last().action)
        assertFalse(homeItems.any { it.action == QuickMenuAction.RELOAD })
        assertFalse(homeItems.any { it.action == QuickMenuAction.TOGGLE_BOOKMARK })

        val webItems = buildQuickMenuItems(isHome = false, isBookmarked = true)
        assertEquals(QuickMenuAction.SETTINGS, webItems.first().action)
        assertEquals(QuickMenuAction.NEW_TAB, webItems.last().action)
        assertTrue(webItems.any { it.action == QuickMenuAction.RELOAD })
        assertTrue(webItems.any { it.action == QuickMenuAction.TOGGLE_BOOKMARK })
        assertEquals(7, webItems.size)
    }

    @Test
    fun resolveQuickMenuHoveredIndex_hitsCorrectRowAndRespectsTolerance() {
        val bounds = listOf(
            Rect(left = 100f, top = 200f, right = 320f, bottom = 248f),
            Rect(left = 100f, top = 248f, right = 320f, bottom = 296f),
            Rect(left = 100f, top = 296f, right = 320f, bottom = 344f),
        )

        assertEquals(0, resolveQuickMenuHoveredIndex(Offset(210f, 224f), bounds))
        assertEquals(1, resolveQuickMenuHoveredIndex(Offset(210f, 270f), bounds))
        assertEquals(2, resolveQuickMenuHoveredIndex(Offset(380f, 320f), bounds)) // within 150px horizontal tolerance
        assertNull(resolveQuickMenuHoveredIndex(Offset(520f, 224f), bounds)) // too far right
        assertNull(resolveQuickMenuHoveredIndex(Offset(210f, 120f), bounds)) // above menu
        assertNull(resolveQuickMenuHoveredIndex(Offset(210f, 400f), bounds)) // below menu
        assertNull(resolveQuickMenuHoveredIndex(Offset(210f, 224f), emptyList()))
    }
}
