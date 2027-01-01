package com.example.features.settings

import com.example.core.model.BrowserSettings
import com.example.core.model.SiteSecurityPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SitePermissionsTest {

    @Test
    fun `falls back to global browser settings when no site policy exists`() {
        val settings = BrowserSettings(
            blockAds = true,
            blockTrackers = true,
            httpsOnlyMode = true,
            javaScriptEnabled = true,
            thirdPartyCookies = false,
        )

        val effective = resolveEffectiveSitePolicy(settings = settings, policy = null)

        assertTrue(effective.blockAds)
        assertTrue(effective.blockTrackers)
        assertTrue(effective.httpsOnly)
        assertTrue(effective.javaScriptEnabled)
        assertFalse(effective.thirdPartyCookies)
        assertFalse(effective.allowCamera)
        assertFalse(effective.allowMic)
        assertFalse(effective.allowLocation)
        assertFalse(effective.permissionsRevoked)
        assertFalse(effective.hasCustomOverrides)
    }

    @Test
    fun `applies per-site overrides and detects custom configuration`() {
        val settings = BrowserSettings(
            blockAds = true,
            blockTrackers = true,
            httpsOnlyMode = true,
            javaScriptEnabled = true,
            thirdPartyCookies = false,
        )
        val policy = SiteSecurityPolicy(
            blockAdsOverride = false,
            javaScriptEnabledOverride = false,
            thirdPartyCookiesOverride = true,
            allowCamera = true,
            allowLocation = true,
        )

        val effective = resolveEffectiveSitePolicy(settings = settings, policy = policy)

        assertFalse(effective.blockAds)
        assertTrue(effective.blockTrackers)
        assertTrue(effective.httpsOnly)
        assertFalse(effective.javaScriptEnabled)
        assertTrue(effective.thirdPartyCookies)
        assertTrue(effective.allowCamera)
        assertFalse(effective.allowMic)
        assertTrue(effective.allowLocation)
        assertTrue(effective.hasCustomOverrides)
    }

    @Test
    fun `revoked permissions disable camera mic and location even if flags were true`() {
        val settings = BrowserSettings()
        val policy = SiteSecurityPolicy(
            allowCamera = true,
            allowMic = true,
            allowLocation = true,
            permissionsRevoked = true,
        )

        val effective = resolveEffectiveSitePolicy(settings = settings, policy = policy)

        assertFalse(effective.allowCamera)
        assertFalse(effective.allowMic)
        assertFalse(effective.allowLocation)
        assertTrue(effective.permissionsRevoked)
        assertTrue(effective.hasCustomOverrides)
    }

    @Test
    fun `default empty policy equals no custom overrides`() {
        val settings = BrowserSettings()
        val effective = resolveEffectiveSitePolicy(settings = settings, policy = SiteSecurityPolicy())
        assertEquals(false, effective.hasCustomOverrides)
    }
}
