package com.example

import com.example.core.data.AppUpdateChecker
import com.example.core.security.BrowserSecurity
import com.example.core.security.ProxyAndDiagnostics
import com.example.core.security.RedirectChainGuard
import com.example.core.security.TrackerBlocklist
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SecurityHardeningTest {

    // ---- BrowserSecurity ----

    @Test
    fun sanitizeAndUpgradeUrl_blocksDangerousSchemesAndControlChars() {
        assertNull(BrowserSecurity.sanitizeAndUpgradeUrl("javascript:alert(1)", httpsOnly = true))
        assertNull(BrowserSecurity.sanitizeAndUpgradeUrl("data:text/html,<script>x</script>", httpsOnly = true))
        assertNull(BrowserSecurity.sanitizeAndUpgradeUrl("file:///etc/passwd", httpsOnly = true))
        assertNull(BrowserSecurity.sanitizeAndUpgradeUrl("content://com.android.contacts/data", httpsOnly = true))
        assertNull(BrowserSecurity.sanitizeAndUpgradeUrl("https://example.com/\u202Eevil", httpsOnly = true))
        assertNull(BrowserSecurity.sanitizeAndUpgradeUrl("https://example.com/\nheader", httpsOnly = true))
    }

    @Test
    fun sanitizeAndUpgradeUrl_upgradesHttpExceptLoopback() {
        assertEquals(
            "https://example.com/path?a=1",
            BrowserSecurity.sanitizeAndUpgradeUrl("http://example.com/path?a=1", httpsOnly = true),
        )
        assertEquals(
            "http://example.com/path",
            BrowserSecurity.sanitizeAndUpgradeUrl("http://example.com/path", httpsOnly = false),
        )
        assertEquals(
            "http://localhost:8080/test",
            BrowserSecurity.sanitizeAndUpgradeUrl("http://localhost:8080/test", httpsOnly = true),
        )
        assertEquals(
            "http://127.0.0.1:3000/",
            BrowserSecurity.sanitizeAndUpgradeUrl("http://127.0.0.1:3000/", httpsOnly = true),
        )
    }

    @Test
    fun isLoopbackHost_catchesIpv6AndAlternateForms() {
        assertTrue(BrowserSecurity.isLoopbackHost("localhost"))
        assertTrue(BrowserSecurity.isLoopbackHost("127.0.0.1"))
        assertTrue(BrowserSecurity.isLoopbackHost("127.0.1.1"))
        assertTrue(BrowserSecurity.isLoopbackHost("[::1]"))
        assertTrue(BrowserSecurity.isLoopbackHost("0.0.0.0"))
        assertTrue(BrowserSecurity.isLoopbackHost("0x7f000001"))
        assertTrue(BrowserSecurity.isLoopbackHost("2130706433"))
        assertFalse(BrowserSecurity.isLoopbackHost("example.com"))
    }

    @Test
    fun detectSpoofWarning_flagsCredentialsPunycodeAndMixedScripts() {
        assertNotNull(BrowserSecurity.detectSpoofWarning("https://google.com@evil.example/login"))
        assertNotNull(BrowserSecurity.detectSpoofWarning("https://xn--pple-43d.com/"))
        assertNotNull(BrowserSecurity.detectSpoofWarning("https://g\u043Eogle.com/")) // Cyrillic 'о'
        assertNull(BrowserSecurity.detectSpoofWarning("https://example.com/path"))
        assertNull(BrowserSecurity.detectSpoofWarning("https://привет.рф/")) // pure Cyrillic is fine
    }

    @Test
    fun sanitizeFileName_stripsBiDiOverridesAndTraversal() {
        val sneaky = "../../evil\u202Egpj.apk"
        val cleaned = BrowserSecurity.sanitizeFileName(sneaky)
        assertFalse(cleaned.contains('\u202E'))
        assertFalse(cleaned.contains('/'))
        assertFalse(cleaned.contains(".."))
        assertTrue(cleaned.endsWith(".apk"))
    }

    @Test
    fun isExecutableOrApkDownload_detectsApkAndScripts() {
        assertTrue(BrowserSecurity.isExecutableOrApkDownload("update.apk", "application/octet-stream"))
        assertTrue(BrowserSecurity.isExecutableOrApkDownload("file.bin", "application/vnd.android.package-archive"))
        assertTrue(BrowserSecurity.isExecutableOrApkDownload("bundle.xapk", "application/octet-stream"))
        assertTrue(BrowserSecurity.isExecutableOrApkDownload("script.sh", "text/plain"))
        assertFalse(BrowserSecurity.isExecutableOrApkDownload("photo.jpg", "image/jpeg"))
        assertFalse(BrowserSecurity.isExecutableOrApkDownload("report.pdf", "application/pdf"))
    }

    @Test
    fun stripTrackingParams_removesAnalyticsButKeepsFunctionalParams() {
        val raw = "https://example.com/page?id=42&utm_source=tg&fbclid=abc123&gclid=xyz&lang=ru#top"
        assertEquals(
            "https://example.com/page?id=42&lang=ru#top",
            BrowserSecurity.stripTrackingParams(raw),
        )
        assertEquals(
            "https://example.com/clean",
            BrowserSecurity.stripTrackingParams("https://example.com/clean?utm_campaign=x&si=99"),
        )
    }

    @Test
    fun externalSchemeAndGitHubHostAllowlists_workStrictly() {
        assertTrue(BrowserSecurity.isValidExternalScheme("mailto"))
        assertTrue(BrowserSecurity.isValidExternalScheme("tel"))
        assertTrue(BrowserSecurity.isValidExternalScheme("tg"))
        assertFalse(BrowserSecurity.isValidExternalScheme("intent"))
        assertFalse(BrowserSecurity.isValidExternalScheme("javascript"))
        assertFalse(BrowserSecurity.isValidExternalScheme("unknownapp"))

        assertTrue(BrowserSecurity.isAllowedGitHubHost("https://api.github.com/repos/a/b"))
        assertTrue(BrowserSecurity.isAllowedGitHubHost("https://github.com/a/b/releases"))
        assertTrue(BrowserSecurity.isAllowedGitHubHost("https://objects.githubusercontent.com/asset"))
        assertFalse(BrowserSecurity.isAllowedGitHubHost("http://github.com/a/b"))
        assertFalse(BrowserSecurity.isAllowedGitHubHost("https://github.com@evil.com/a/b"))
        assertFalse(BrowserSecurity.isAllowedGitHubHost("https://evil.com/github.com"))
    }

    // ---- RedirectChainGuard ----

    @Test
    fun redirectChainGuard_triggersAlertAtThreeDistinctDomainsAndIgnoresSameDomain() {
        var now = 1_000L
        val guard = RedirectChainGuard(windowMs = 12_000L, minDistinctDomains = 3, nowProvider = { now })

        // Same-domain hops should never trigger
        assertNull(guard.onNavigationHop("t1", "https://a.example/step1"))
        now += 500
        assertNull(guard.onNavigationHop("t1", "https://www.a.example/step2"))
        now += 500
        assertNull(guard.onNavigationHop("t1", "https://sub.a.example/step3"))

        // Second domain still no alert
        now += 500
        assertNull(guard.onNavigationHop("t1", "https://b.example/hop"))

        // Third distinct domain triggers alert listing all 3 domains
        now += 500
        val alert = guard.onNavigationHop("t1", "https://c.example/landing")
        assertNotNull(alert)
        assertEquals(listOf("a.example", "b.example", "c.example"), alert?.chainDomains)
        assertTrue(alert?.permissionsRevoked == true)
    }

    @Test
    fun redirectChainGuard_resetsOnUserInitiatedNavigationAndWindowExpiry() {
        var now = 1_000L
        val guard = RedirectChainGuard(windowMs = 10_000L, minDistinctDomains = 3, nowProvider = { now })

        assertNull(guard.onNavigationHop("t1", "https://first.example/"))
        now += 500
        assertNull(guard.onNavigationHop("t1", "https://second.example/"))
        // User intentionally navigates to third domain -> chain resets, no alert
        now += 500
        guard.onUserInitiatedNavigation("t1", "https://third.example/")
        assertNull(guard.onNavigationHop("t1", "https://third.example/"))

        // Window expiry resets chain
        now += 20_000L
        assertNull(guard.onNavigationHop("t1", "https://fourth.example/"))
    }

    // ---- TrackerBlocklist ----

    @Test
    fun trackerBlocklist_blocksThirdPartyTrackersAndAllowsFirstParty() {
        assertTrue(TrackerBlocklist.isBlockedTracker("www.google-analytics.com", "news.example.com"))
        assertTrue(TrackerBlocklist.isBlockedTracker("mc.yandex.ru", "shop.example.org"))
        assertTrue(TrackerBlocklist.isBlockedTracker("pixel.facebook.com", "blog.example.net"))
        assertFalse(TrackerBlocklist.isBlockedTracker("mc.yandex.ru", "yandex.ru"))
        assertFalse(TrackerBlocklist.isBlockedTracker("cdn.example.com", "example.com"))
    }

    // ---- Proxy validation & UpdateChecker ----

    @Test
    fun proxyValidation_acceptsValidHostPortAndRejectsJunk() {
        assertTrue(ProxyAndDiagnostics.isValidProxyHostPort("127.0.0.1:8118"))
        assertTrue(ProxyAndDiagnostics.isValidProxyHostPort("http://127.0.0.1:8080"))
        assertEquals("127.0.0.1:8080", ProxyAndDiagnostics.normalizeProxyAddress("http://127.0.0.1:8080"))
        assertFalse(ProxyAndDiagnostics.isValidProxyHostPort("127.0.0.1:99999"))
        assertFalse(ProxyAndDiagnostics.isValidProxyHostPort("user:pass@127.0.0.1:8080"))
        assertFalse(ProxyAndDiagnostics.isValidProxyHostPort("127.0.0.1:8080/path"))
    }

    @Test
    fun appUpdateChecker_comparesSemanticVersions() {
        assertTrue(AppUpdateChecker.isNewerVersion("1.1", "1.2"))
        assertTrue(AppUpdateChecker.isNewerVersion("1.1.0", "v1.1.1"))
        assertFalse(AppUpdateChecker.isNewerVersion("1.2", "1.2.0"))
        assertFalse(AppUpdateChecker.isNewerVersion("2.0", "1.9.9"))
    }
}
