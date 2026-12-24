package com.example.core.security

import java.util.Locale

/**
 * Built-in ad, banner, popunder, and fullscreen interstitial blocker for Android WebView.
 *
 * Works in three coordinated layers (zero `addJavascriptInterface`):
 * 1. Network sub-resource filtering in `shouldInterceptRequest` (ad domains + safe 3P path heuristics).
 * 2. Navigation / popunder filtering in `shouldOverrideUrlLoading` (blocks known popunder redirectors).
 * 3. Lightweight cosmetic CSS + safe DOM overlay cleanup injected into pages with JS enabled.
 */
object AdBlockerEngine {

    private val adDomains: Set<String> = hashSetOf(
        // Google Ads & DoubleClick
        "doubleclick.net",
        "adservice.google.com",
        "googleadservices.com",
        "googlesyndication.com",
        "pagead2.googlesyndication.com",
        "tpc.googlesyndication.com",
        "ads.google.com",
        "imasdk.googleapis.com",
        "admob.com",
        "2mdn.net",
        // Yandex & Runet ad networks
        "an.yandex.ru",
        "yandexadexchange.net",
        "ads.yandex.ru",
        "yastatic.net/partner-code",
        "adfox.ru",
        "banners.adfox.ru",
        "ads.vk.com",
        "target.my.com",
        "r.mradx.net",
        "top-fwz1.mail.ru",
        "mgid.com",
        "marketgid.com",
        "teasernet.com",
        "redtram.com",
        "directadvert.ru",
        "lentainform.com",
        "smi2.ru",
        "advmaker.net",
        "bodyclick.ru",
        "luxup.ru",
        "kadam.net",
        "trafmag.com",
        "bannerbank.ru",
        "adriver.ru",
        // Popunders, fullscreen interstitials & clickjacking networks
        "popads.net",
        "popcash.net",
        "propellerads.com",
        "onclkds.com",
        "adsterra.com",
        "highperformanceformat.com",
        "highcpmrevenuegate.com",
        "effectivegatecpm.com",
        "profitabledisplaynetwork.com",
        "exoclick.com",
        "syndication.exoclick.com",
        "exosrv.com",
        "juicyads.com",
        "trafficjunky.net",
        "trafficjunky.com",
        "hilltopads.net",
        "hilltopads.com",
        "clickadu.com",
        "admaven.com",
        "ad-maven.com",
        "richads.com",
        "pushprofit.net",
        "galaksion.com",
        "evadav.com",
        "monetag.com",
        "a-ads.com",
        "coinzilla.com",
        "bitmedia.io",
        "tsyndicate.com",
        "realsrv.com",
        "pemsrv.com",
        "bidgear.com",
        "vdo.ai",
        "anyclip.com",
        // Major programmatic SSP/DSP & native banners
        "taboola.com",
        "outbrain.com",
        "revcontent.com",
        "criteo.com",
        "criteo.net",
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
        "moatads.com",
        "serving-sys.com",
        "adform.net",
        "zedo.com",
        "undertone.com",
        "triplelift.com",
        "indexww.com",
        "bidswitch.net",
        "33across.com",
        "sharethrough.com",
        "sovrn.com",
        "lijit.com",
        "gumgum.com",
        "inmobi.com",
        "applovin.com",
        "unityads.unity3d.com",
        "ironsrc.com",
        "vungle.com",
        "chartboost.com",
    )

    private val popunderNavigationDomains: Set<String> = hashSetOf(
        "popads.net",
        "popcash.net",
        "propellerads.com",
        "onclkds.com",
        "adsterra.com",
        "highperformanceformat.com",
        "highcpmrevenuegate.com",
        "effectivegatecpm.com",
        "profitabledisplaynetwork.com",
        "hilltopads.net",
        "hilltopads.com",
        "clickadu.com",
        "admaven.com",
        "ad-maven.com",
        "galaksion.com",
        "evadav.com",
        "monetag.com",
        "exoclick.com",
        "exosrv.com",
        "juicyads.com",
        "trafficjunky.com",
        "trafficjunky.net",
        "tsyndicate.com",
        "realsrv.com",
        "pemsrv.com",
    )

    private val thirdPartyAdPathTokens = listOf(
        "/pagead/",
        "/adsense/",
        "/adserver/",
        "/adservice/",
        "/popunder",
        "/interstitial",
        "/vast.xml",
        "/vmap.xml",
        "/prebid",
        "/gpt/pubads",
        "/partner-code-bundles/",
        "/rtb/banner",
        "/ads/banner",
        "/doubleclick/",
    )

    private val adSubdomainPrefixes = listOf(
        "ads.",
        "ad.",
        "adserver.",
        "adservice.",
        "banners.",
        "banner.",
        "pop.",
        "pops.",
        "track.",
        "pixel.",
        "syndication.",
    )

    fun isBlockedAdRequest(
        requestHost: String?,
        requestPath: String?,
        pageHost: String?,
    ): Boolean {
        val req = requestHost?.trim()?.lowercase(Locale.ROOT)?.trimEnd('.') ?: return false
        if (req.isEmpty()) return false

        val reqRoot = BrowserSecurity.extractRegistrableDomainFromHost(req)
        val pageRoot = pageHost?.let { BrowserSecurity.extractRegistrableDomainFromHost(it) }
        val isSameSite = !pageRoot.isNullOrEmpty() && reqRoot == pageRoot
        if (isSameSite) return false

        for (blocked in adDomains) {
            if (blocked.contains('/')) continue
            if (req == blocked || req.endsWith(".$blocked")) {
                return true
            }
        }

        if (adSubdomainPrefixes.any { req.startsWith(it) }) {
            return true
        }

        val path = requestPath?.lowercase(Locale.ROOT).orEmpty()
        if (path.isNotEmpty()) {
            val fullHostPath = "$req$path"
            if (adDomains.any { it.contains('/') && fullHostPath.contains(it) }) {
                return true
            }
            if (thirdPartyAdPathTokens.any { path.contains(it) }) {
                return true
            }
        }

        return false
    }

    fun isBlockedPopunderNavigation(url: String?): Boolean {
        val host = BrowserSecurity.extractHost(url)?.lowercase(Locale.ROOT) ?: return false
        return popunderNavigationDomains.any { host == it || host.endsWith(".$it") }
    }

    /**
     * Safe cosmetic CSS + lightweight fullscreen ad overlay cleanup script.
     * Uses zero native bridges (`addJavascriptInterface`).
     */
    val cosmeticAdBlockScript: String = """
        (function() {
          if (window.__eugenewAdBlockActive) {
            if (typeof window.__eugenewSweepAds === 'function') window.__eugenewSweepAds();
            return;
          }
          window.__eugenewAdBlockActive = true;

          var css = [
            'ins.adsbygoogle',
            '.adsbygoogle',
            '[id^="google_ads_"]',
            '[id^="div-gpt-ad"]',
            '[id^="yandex_rtb_"]',
            '[class*="yandex-rtb"]',
            '[class*="ya-rtb"]',
            '[id^="adfox_"]',
            '[class*="adfox"]',
            '[data-ad-slot]',
            '[data-ad-client]',
            '[data-google-query-id]',
            '[data-taboola-options]',
            '.taboola-widget',
            '.OUTBRAIN',
            '.mgid-widget',
            '[id*="MarketGid"]',
            '[id*="M301"]',
            '.ad-banner',
            '.ads-banner',
            '.ad-container',
            '.ads-container',
            '.ad-wrapper',
            '.ad-slot',
            '.ad-box',
            '.ad-block',
            '.ad-overlay',
            '.ads-overlay',
            '.fullscreen-ad',
            '.full-screen-ad',
            '.interstitial-ad',
            '.ad-interstitial',
            '.popup-ad',
            '.ad-popup',
            '.sticky-ad',
            '.floating-ad',
            '.bottom-ad',
            '.top-ad',
            '.video-ad-overlay',
            '.banner-ad',
            '.banner_ad',
            '.reklama',
            '.b-banner',
            '[aria-label="Advertisement"]',
            '[aria-label="Реклама"]',
            'iframe[src*="doubleclick.net"]',
            'iframe[src*="googlesyndication.com"]',
            'iframe[src*="googleadservices.com"]',
            'iframe[src*="yandexadexchange.net"]',
            'iframe[src*="an.yandex.ru"]',
            'iframe[src*="adfox.ru"]',
            'iframe[src*="adsterra.com"]',
            'iframe[src*="exoclick.com"]',
            'iframe[src*="popads.net"]',
            'iframe[src*="popcash.net"]',
            'iframe[src*="propellerads.com"]',
            'iframe[src*="mgid.com"]',
            'iframe[src*="taboola.com"]',
            'iframe[src*="outbrain.com"]',
            'iframe[src*="criteo.com"]',
            'iframe[src*="juicyads.com"]',
            'iframe[src*="trafficjunky"]',
            'iframe[src*="hilltopads"]',
            'iframe[src*="clickadu"]',
            'iframe[src*="admaven"]',
            'iframe[src*="monetag"]'
          ].join(',') + '{display:none!important;visibility:hidden!important;opacity:0!important;pointer-events:none!important;max-height:0!important;min-height:0!important;height:0!important;overflow:hidden!important;}';

          function ensureStyle() {
            if (!document.head && !document.documentElement) return;
            var existing = document.getElementById('eugenew-adblock-style');
            if (existing) return;
            var style = document.createElement('style');
            style.id = 'eugenew-adblock-style';
            style.textContent = css;
            (document.head || document.documentElement).appendChild(style);
          }

          var adHintRe = /(doubleclick|googlesyndication|googleadservices|yandexadexchange|adfox|adsterra|popads|popcash|propellerads|exoclick|mgid|taboola|outbrain|juicyads|hilltopads|clickadu|admaven|monetag|fullscreen[_-]?ad|interstitial[_-]?ad|popunder|overlay[_-]?ad)/i;

          function isTransparentClickShield(el, st) {
            if (el.tagName !== 'A' && el.tagName !== 'DIV') return false;
            var z = parseInt(st.zIndex, 10);
            if (!(z >= 9999)) return false;
            var r = el.getBoundingClientRect();
            if (r.width < window.innerWidth * 0.65 || r.height < window.innerHeight * 0.65) return false;
            if (el.querySelector('video,input,textarea,form,article,main')) return false;
            var bg = st.backgroundColor || '';
            var isClearBg = bg === 'transparent' || bg === 'rgba(0, 0, 0, 0)' || parseFloat(st.opacity) < 0.05;
            var hasMinimalText = (el.innerText || '').trim().length < 24;
            return isClearBg && hasMinimalText;
          }

          function sweep() {
            ensureStyle();
            try {
              var candidates = document.querySelectorAll('iframe, div, section, aside, a');
              var max = Math.min(candidates.length, 400);
              for (var i = 0; i < max; i++) {
                var el = candidates[i];
                if (!el || el.nodeType !== 1) continue;
                var tag = el.tagName;
                if (tag === 'IFRAME') {
                  var src = (el.getAttribute('src') || '') + ' ' + (el.getAttribute('id') || '') + ' ' + (el.getAttribute('class') || '');
                  if (adHintRe.test(src)) {
                    el.remove();
                  }
                  continue;
                }
                var st = window.getComputedStyle(el);
                if (st.position !== 'fixed' && st.position !== 'absolute') continue;
                var idCls = (el.id || '') + ' ' + (typeof el.className === 'string' ? el.className : '');
                var z = parseInt(st.zIndex, 10);
                if (isTransparentClickShield(el, st)) {
                  el.remove();
                  continue;
                }
                if (z >= 900 && adHintRe.test(idCls) && !el.querySelector('video,main,article')) {
                  var rect = el.getBoundingClientRect();
                  if (rect.width > 120 && rect.height > 40) {
                    el.style.setProperty('display', 'none', 'important');
                    el.style.setProperty('pointer-events', 'none', 'important');
                  }
                }
              }
            } catch (e) {}
          }

          window.__eugenewSweepAds = sweep;
          sweep();

          var debounceTimer = null;
          if (typeof MutationObserver !== 'undefined' && document.documentElement) {
            var observer = new MutationObserver(function() {
              if (debounceTimer) return;
              debounceTimer = setTimeout(function() {
                debounceTimer = null;
                sweep();
              }, 260);
            });
            observer.observe(document.documentElement, { childList: true, subtree: true });
          }
        })();
    """.trimIndent()

    val domainCount: Int
        get() = adDomains.count { !it.contains('/') }
}
