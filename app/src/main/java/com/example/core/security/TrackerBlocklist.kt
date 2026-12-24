package com.example.core.security

import java.util.Locale

/**
 * Curated best-effort list of known cross-site ad, telemetry, and tracking domains.
 * Note: Android WebView's `shouldInterceptRequest` only inspects sub-resource loads
 * and cannot replicate a full Chromium/uBlock content-blocking engine.
 */
object TrackerBlocklist {
    private val trackerDomains: Set<String> = hashSetOf(
        // Analytics & telemetry
        "google-analytics.com",
        "analytics.google.com",
        "googletagmanager.com",
        "googletagservices.com",
        "mc.yandex.ru",
        "an.yandex.ru",
        "metrika.yandex.ru",
        "top-fwz1.mail.ru",
        "counter.yadro.ru",
        "stats.wp.com",
        "scorecardresearch.com",
        "quantserve.com",
        "hotjar.com",
        "mouseflow.com",
        "fullstory.com",
        "clarity.ms",
        "mixpanel.com",
        "amplitude.com",
        "segment.io",
        "segment.com",
        "heapanalytics.com",
        "kissmetrics.com",
        "optimizely.com",
        "bugsnag.com",
        "sentry-cdn.com",
        "newrelic.com",
        "nr-data.net",
        "bat.bing.com",
        "branch.io",
        "appsflyer.com",
        "adjust.com",
        "kochava.com",
        "singular.net",
        // Ad networks & pixels
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "adservice.google.com",
        "pagead2.googlesyndication.com",
        "connect.facebook.net",
        "graph.facebook.com",
        "pixel.facebook.com",
        "analytics.tiktok.com",
        "ads.tiktok.com",
        "ads-twitter.com",
        "analytics.twitter.com",
        "ads.linkedin.com",
        "px.ads.linkedin.com",
        "snap.licdn.com",
        "tr.snapchat.com",
        "sc-static.net",
        "criteo.com",
        "criteo.net",
        "taboola.com",
        "outbrain.com",
        "pubmatic.com",
        "rubiconproject.com",
        "openx.net",
        "casalemedia.com",
        "adnxs.com",
        "adsrvr.org",
        "amazon-adsystem.com",
        "media.net",
        "adroll.com",
        "smartadserver.com",
        "yieldlab.net",
        "teads.tv",
        "mgid.com",
        "popads.net",
        "popcash.net",
        "propellerads.com",
        "exoclick.com",
        "adsterra.com",
        "yandexadexchange.net",
        "ads.vk.com",
        "target.my.com",
        "mail.ru/tracker"
    )

    /**
     * Returns true if [requestHost] matches a known tracker domain and is not
     * same-site with [pageHost] (never blocks first-party resources).
     */
    fun isBlockedTracker(requestHost: String?, pageHost: String?): Boolean {
        val req = requestHost?.trim()?.lowercase(Locale.ROOT)?.trimEnd('.') ?: return false
        if (req.isEmpty()) return false

        val reqRoot = BrowserSecurity.extractRegistrableDomainFromHost(req)
        val pageRoot = pageHost?.let { BrowserSecurity.extractRegistrableDomainFromHost(it) }
        if (!pageRoot.isNullOrEmpty() && reqRoot == pageRoot) {
            return false
        }

        for (blocked in trackerDomains) {
            if (blocked.contains('/')) continue
            if (req == blocked || req.endsWith(".$blocked")) {
                return true
            }
        }
        return false
    }

    val domainCount: Int
        get() = trackerDomains.count { !it.contains('/') }
}
