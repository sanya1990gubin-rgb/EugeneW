package com.example.core.security

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdBlockerEngineTest {

    @Test
    fun blocksKnownAdNetworksAndSubdomains() {
        assertTrue(AdBlockerEngine.isBlockedAdRequest("pagead2.googlesyndication.com", "/pagead/js/adsbygoogle.js", "example.com"))
        assertTrue(AdBlockerEngine.isBlockedAdRequest("an.yandex.ru", "/system/context.js", "news.example.org"))
        assertTrue(AdBlockerEngine.isBlockedAdRequest("banners.adfox.ru", "/getCode", "site.ru"))
        assertTrue(AdBlockerEngine.isBlockedAdRequest("sub.doubleclick.net", "/gampad/ads", "example.com"))
        assertTrue(AdBlockerEngine.isBlockedAdRequest("cdn.adsterra.com", "/banner.js", "movies.example"))
        assertTrue(AdBlockerEngine.isBlockedAdRequest("ads.unknown-site.io", "/banner.png", "example.com"))
    }

    @Test
    fun blocksThirdPartyAdPathsWithoutBlockingFirstParty() {
        assertTrue(AdBlockerEngine.isBlockedAdRequest("cdn.thirdparty.net", "/pagead/show_ads.js", "example.com"))
        assertTrue(AdBlockerEngine.isBlockedAdRequest("media.vendor.org", "/vast.xml", "example.com"))
        assertFalse(AdBlockerEngine.isBlockedAdRequest("example.com", "/ads/banner.png", "example.com"))
        assertFalse(AdBlockerEngine.isBlockedAdRequest("static.example.com", "/js/app.js", "example.com"))
        assertFalse(AdBlockerEngine.isBlockedAdRequest("github.com", "/sanya1990gubin-rgb/EugeneW", "github.com"))
    }

    @Test
    fun blocksPopunderRedirectors() {
        assertTrue(AdBlockerEngine.isBlockedPopunderNavigation("https://www.popads.net/pop.js"))
        assertTrue(AdBlockerEngine.isBlockedPopunderNavigation("https://go.adsterra.com/click"))
        assertTrue(AdBlockerEngine.isBlockedPopunderNavigation("https://clickadu.com/redirect"))
        assertFalse(AdBlockerEngine.isBlockedPopunderNavigation("https://wikipedia.org/wiki/Kotlin"))
    }
}
