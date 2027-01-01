package com.example.features.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
class GoogleSearchTest {

    @Test
    fun detectsGoogleHostsAndSearchOrHomeUrls() {
        assertTrue(GoogleSearchUrlHelper.isGoogleSearchOrHomeUrl("https://www.google.com/"))
        assertTrue(GoogleSearchUrlHelper.isGoogleSearchOrHomeUrl("https://www.google.ru/search?q=android"))
        assertTrue(GoogleSearchUrlHelper.isGoogleSearchOrHomeUrl("https://m.google.co.uk/search?q=cat"))
        assertTrue(GoogleSearchUrlHelper.isGoogleSearchOrHomeUrl("https://google.com/webhp"))
        assertFalse(GoogleSearchUrlHelper.isGoogleSearchOrHomeUrl("https://example.com/search?q=test"))
        assertFalse(GoogleSearchUrlHelper.isGoogleSearchOrHomeUrl("https://mail.google.com/"))
        assertFalse(GoogleSearchUrlHelper.isGoogleSearchOrHomeUrl("https://consent.google.com/m?continue=https://www.google.com/"))
    }

    @Test
    fun handlesUnencodedSpacesAndSpecialCharsInUrls() {
        val raw = "https://www.google.com/search?q=cat photo [cute]"
        assertTrue(GoogleSearchUrlHelper.isGoogleSearchOrHomeUrl(raw))
        assertEquals("cat photo [cute]", GoogleSearchUrlHelper.extractQuery(raw))
    }

    @Test
    fun distinguishesHomepageFromSearchResults() {
        assertTrue(GoogleSearchUrlHelper.isGoogleHomepageUrl("https://www.google.com/"))
        assertTrue(GoogleSearchUrlHelper.isGoogleHomepageUrl("https://www.google.ru/webhp"))
        assertFalse(GoogleSearchUrlHelper.isGoogleHomepageUrl("https://www.google.com/search?q=compose"))
        assertFalse(GoogleSearchUrlHelper.isGoogleHomepageUrl("https://www.google.com/?q=kotlin"))
    }

    @Test
    fun extractsQueryTabOffsetStableKeyAndBuildsUrls() {
        val url = "https://www.google.ru/search?q=jetpack+compose&udm=2&tbs=qdr%3Aw&start=20"
        assertEquals("jetpack compose", GoogleSearchUrlHelper.extractQuery(url))
        assertEquals(GoogleSearchTab.IMAGES, GoogleSearchUrlHelper.extractTab(url))
        assertEquals(GoogleTimeFilter.WEEK, GoogleSearchUrlHelper.extractTimeFilter(url))
        assertEquals(20, GoogleSearchUrlHelper.extractStartOffset(url))

        // Harmless replaceState params produce identical stable key
        val mutated = "https://www.google.com/search?q=Cat&sei=xyz123&oq=Cat"
        assertEquals(
            GoogleSearchUrlHelper.searchStateKey("https://www.google.com/search?q=cat"),
            GoogleSearchUrlHelper.searchStateKey(mutated),
        )

        val rebuilt = GoogleSearchUrlHelper.buildGoogleUrl(
            baseOrigin = "https://www.google.ru",
            query = "kotlin flow",
            tab = GoogleSearchTab.NEWS,
            start = 10,
            timeFilter = GoogleTimeFilter.DAY,
        )
        assertTrue(rebuilt.startsWith("https://www.google.ru/search?"))
        assertTrue(rebuilt.contains("q=kotlin+flow"))
        assertTrue(rebuilt.contains("tbm=nws"))
        assertTrue(rebuilt.contains("start=10"))
    }

    @Test
    fun unwrapsGoogleRedirectProtocolRelativeAndImgresLinks() {
        val wrapped = "https://www.google.com/url?q=https%3A%2F%2Fdeveloper.android.com%2Fcompose&sa=U"
        assertEquals("https://developer.android.com/compose", GoogleSearchUrlHelper.unwrapGoogleRedirect(wrapped))

        val gotoLink = "/goto?url=https%3A%2F%2Fen.wikipedia.org%2Fwiki%2FCat"
        assertEquals("https://en.wikipedia.org/wiki/Cat", GoogleSearchUrlHelper.unwrapGoogleRedirect(gotoLink))

        assertEquals(
            "https://en.wikipedia.org/wiki/Cat",
            GoogleSearchUrlHelper.unwrapGoogleRedirect("//en.wikipedia.org/wiki/Cat"),
        )

        val imgRes = "/imgres?imgurl=https%3A%2F%2Fcdn.example.com%2Fcat.jpg&imgrefurl=https%3A%2F%2Fexample.com%2Fcats"
        assertEquals("https://example.com/cats", GoogleSearchUrlHelper.unwrapGoogleRedirect(imgRes))
        assertEquals("https://cdn.example.com/cat.jpg", GoogleSearchUrlHelper.extractImageFullUrlFromHref(imgRes))
        assertEquals("", GoogleSearchUrlHelper.unwrapGoogleRedirect("javascript:alert(1)"))
    }

    @Test
    fun parsesExtractedJsonIncludingKnowledgeCardInlineImagesAndNoResults() {
        val inlineThumb = "data:image/jpeg;base64," + "A".repeat(800)
        val innerJson = """
            {
              "cap": false,
              "empty": false,
              "q": "Cat",
              "st": "About 3,120,000,000 results",
              "kp": {
                "t": "Cat",
                "s": "Domestic animal",
                "d": "The cat is a domestic species of small carnivorous mammal.",
                "u": "/url?q=https%3A%2F%2Fen.wikipedia.org%2Fwiki%2FCat",
                "im": "$inlineThumb"
              },
              "res": [
                {
                  "t": "Cat - Wikipedia",
                  "u": "/url?q=https%3A%2F%2Fen.wikipedia.org%2Fwiki%2FCat&sa=U",
                  "d": "en.wikipedia.org",
                  "sn": "The cat (Felis catus) is a domestic species.",
                  "sl": [{"t": "Anatomy", "u": "https://en.wikipedia.org/wiki/Cat#Anatomy"}],
                  "src": "Wikipedia",
                  "dur": "",
                  "pr": ""
                },
                {
                  "t": "Funny Cats Compilation",
                  "u": "https://www.youtube.com/watch?v=123",
                  "d": "youtube.com",
                  "sn": "Cute cats playing together.",
                  "sl": [],
                  "src": "YouTube",
                  "dur": "4:12",
                  "pr": ""
                }
              ],
              "img": [
                {
                  "t": "Cute tabby cat",
                  "i": "$inlineThumb",
                  "u": "/imgres?imgurl=https%3A%2F%2Fcdn.example.com%2Fcat.jpg&imgrefurl=https%3A%2F%2Fexample.com%2Fcats"
                }
              ],
              "rel": ["cat breeds", "kitten"],
              "pu": "",
              "nu": "/search?q=Cat&start=10"
            }
        """.trimIndent()
        val quotedForEvalJs = org.json.JSONObject.quote(innerJson)

        val parsed = GoogleSearchExtractor.parseExtractedJson(
            rawJsResult = quotedForEvalJs,
            pageUrl = "https://www.google.com/search?q=Cat",
        )
        assertNotNull(parsed)
        parsed!!
        assertEquals("Cat", parsed.query)
        assertTrue(parsed.hasAnyContent)
        assertFalse(parsed.isCaptchaOrConsent)
        val kp = parsed.knowledgeCard
        assertNotNull(kp)
        assertEquals("Domestic animal", kp!!.subtitle)
        assertEquals("https://en.wikipedia.org/wiki/Cat", kp.sourceUrl)
        assertEquals(2, parsed.results.size)
        assertEquals("https://en.wikipedia.org/wiki/Cat", parsed.results[0].url)
        assertEquals("4:12", parsed.results[1].videoDuration)
        assertEquals(1, parsed.images.size)
        assertEquals("example.com", parsed.images[0].sourceDomain)
        assertEquals("https://cdn.example.com/cat.jpg", parsed.images[0].fullImageUrl)
        assertEquals("https://cdn.example.com/cat.jpg", parsed.images[0].bestImageUrl)
        assertEquals(listOf("cat breeds", "kitten"), parsed.relatedQueries)
        assertTrue(parsed.hasNext)
        assertEquals("https://www.google.com/search?q=Cat&start=10", parsed.nextUrl)

        val emptyJson = org.json.JSONObject.quote("""{"cap":false,"empty":true,"q":"zzznomatch","res":[],"img":[],"rel":[]}""")
        val emptyParsed = GoogleSearchExtractor.parseExtractedJson(emptyJson, "https://www.google.com/search?q=zzznomatch")
        assertNotNull(emptyParsed)
        assertTrue(emptyParsed!!.isExplicitNoResults)
        assertFalse(emptyParsed.hasAnyContent)
    }

    @Test
    fun buildsAndExtractsCombinedSubmenuFilters() {
        val url = GoogleSearchUrlHelper.buildGoogleUrl(
            baseOrigin = "https://www.google.com",
            query = "black and white cat",
            tab = GoogleSearchTab.IMAGES,
            timeFilter = GoogleTimeFilter.MONTH,
            imageSize = GoogleImageSizeFilter.LARGE,
            imageType = GoogleImageTypeFilter.PHOTO,
            imageColor = GoogleImageColorFilter.GRAY,
            language = GoogleLanguageFilter.RU,
            safeSearch = true,
            verbatim = true,
        )
        assertEquals(GoogleSearchTab.IMAGES, GoogleSearchUrlHelper.extractTab(url))
        assertEquals(GoogleTimeFilter.MONTH, GoogleSearchUrlHelper.extractTimeFilter(url))
        assertEquals(GoogleImageSizeFilter.LARGE, GoogleSearchUrlHelper.extractImageSizeFilter(url))
        assertEquals(GoogleImageTypeFilter.PHOTO, GoogleSearchUrlHelper.extractImageTypeFilter(url))
        assertEquals(GoogleImageColorFilter.GRAY, GoogleSearchUrlHelper.extractImageColorFilter(url))
        assertEquals(GoogleLanguageFilter.RU, GoogleSearchUrlHelper.extractLanguageFilter(url))
        assertTrue(GoogleSearchUrlHelper.extractSafeSearch(url))
        assertTrue(GoogleSearchUrlHelper.extractVerbatim(url))

        // Different submenu filters produce distinct stable state keys
        val plain = GoogleSearchUrlHelper.buildGoogleUrl(
            baseOrigin = "https://www.google.com",
            query = "black and white cat",
            tab = GoogleSearchTab.IMAGES,
        )
        assertTrue(GoogleSearchUrlHelper.searchStateKey(url) != GoogleSearchUrlHelper.searchStateKey(plain))
    }
}
