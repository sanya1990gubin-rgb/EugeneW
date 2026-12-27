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
        "yabs.yandex.ru",
        "bs.yandex.ru",
        "yastatic.net/partner-code",
        "adfox.ru",
        "banners.adfox.ru",
        "ads.vk.com",
        "target.my.com",
        "ad.mail.ru",
        "r.mail.ru",
        "r.mradx.net",
        "top-fwz1.mail.ru",
        "relap.io",
        "mgid.com",
        "marketgid.com",
        "teasernet.com",
        "redtram.com",
        "redtram.ru",
        "directadvert.ru",
        "lentainform.com",
        "smi2.ru",
        "smi2.net",
        "smi24.net",
        "advmaker.net",
        "bodyclick.ru",
        "luxup.ru",
        "kadam.net",
        "trafmag.com",
        "bannerbank.ru",
        "adriver.ru",
        "mediasniper.ru",
        "betweenx.com",
        "hybrid.ai",
        "otm-r.com",
        "buzzoola.com",
        "nativeroll.tv",
        "viqeo.tv",
        "moe.video",
        "adhigh.net",
        "acint.net",
        "admixer.net",
        // Popunders, fullscreen interstitials & clickjacking networks
        "popads.net",
        "popcash.net",
        "popmyads.com",
        "popunder.net",
        "clicksor.com",
        "propellerads.com",
        "propellerpops.com",
        "onclkds.com",
        "onclickmax.com",
        "onclickalgo.com",
        "onclicksuper.com",
        "alwingulla.com",
        "grookloud.com",
        "itweepin.com",
        "thaudray.com",
        "whoursie.com",
        "outoctillery.com",
        "dolohen.com",
        "nap5k.com",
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
        "magsrv.com",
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
        "smartclip.net",
        "spotxchange.com",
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
        "popmyads.com",
        "popunder.net",
        "propellerads.com",
        "propellerpops.com",
        "onclkds.com",
        "onclickmax.com",
        "onclickalgo.com",
        "onclicksuper.com",
        "alwingulla.com",
        "grookloud.com",
        "itweepin.com",
        "thaudray.com",
        "whoursie.com",
        "outoctillery.com",
        "dolohen.com",
        "nap5k.com",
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
        "magsrv.com",
    )

    private val thirdPartyAdPathTokens = listOf(
        "/pagead/",
        "/adsense/",
        "/adserver/",
        "/adservice/",
        "/popunder",
        "/interstitial",
        "/vignette",
        "/vast.xml",
        "/vmap.xml",
        "/prebid",
        "/gpt/pubads",
        "/partner-code-bundles/",
        "/rtb/banner",
        "/ads/banner",
        "/doubleclick/",
        "/adfox/",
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

    private val adHostSet: Set<String> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        adDomains.filterTo(HashSet()) { !it.contains('/') }
    }

    private val adPathPatterns: List<String> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        adDomains.filter { it.contains('/') }
    }

    private fun matchesDomainSuffix(host: String, domainSet: Set<String>): Boolean {
        if (host in domainSet) return true
        var dotIdx = host.indexOf('.')
        while (dotIdx > 0 && dotIdx + 1 < host.length) {
            val candidate = host.substring(dotIdx + 1)
            if (candidate in domainSet) return true
            dotIdx = host.indexOf('.', dotIdx + 1)
        }
        return false
    }

    fun isBlockedAdRequest(
        requestHost: String?,
        requestPath: String?,
        pageHost: String?,
    ): Boolean {
        val pageRoot = pageHost?.let { BrowserSecurity.extractRegistrableDomainFromHost(it) }
        return isBlockedAdRequestPrecomputed(requestHost, requestPath, pageRoot)
    }

    fun isBlockedAdRequestPrecomputed(
        requestHost: String?,
        requestPath: String?,
        pageRootDomain: String?,
    ): Boolean {
        val req = requestHost?.trim()?.lowercase(Locale.ROOT)?.trimEnd('.') ?: return false
        if (req.isEmpty()) return false

        if (!pageRootDomain.isNullOrEmpty()) {
            val reqRoot = BrowserSecurity.extractRegistrableDomainFromHost(req)
            if (reqRoot == pageRootDomain) return false
        }

        if (matchesDomainSuffix(req, adHostSet)) {
            return true
        }

        for (i in 0 until adSubdomainPrefixes.size) {
            if (req.startsWith(adSubdomainPrefixes[i])) return true
        }

        if (!requestPath.isNullOrEmpty()) {
            val path = requestPath.lowercase(Locale.ROOT)
            if (adPathPatterns.isNotEmpty()) {
                val fullHostPath = "$req$path"
                for (i in 0 until adPathPatterns.size) {
                    if (fullHostPath.contains(adPathPatterns[i])) return true
                }
            }
            for (i in 0 until thirdPartyAdPathTokens.size) {
                if (path.contains(thirdPartyAdPathTokens[i])) return true
            }
        }

        return false
    }

    fun isBlockedPopunderNavigation(url: String?): Boolean {
        val host = BrowserSecurity.extractHost(url)?.lowercase(Locale.ROOT) ?: return false
        return matchesDomainSuffix(host, popunderNavigationDomains)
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
            'amp-ad',
            'amp-auto-ads',
            'amp-sticky-ad',
            '[id^="google_ads_"]',
            '[id^="google_vignette"]',
            '[id^="div-gpt-ad"]',
            '[id^="yandex_rtb_"]',
            '[id^="yandex_ad"]',
            '[class*="yandex-rtb"]',
            '[class*="yandex-ad"]',
            '[class*="ya-rtb"]',
            '[id^="adfox_"]',
            '[class*="adfox"]',
            '[data-ad-slot]',
            '[data-ad-client]',
            '[data-ad-unit]',
            '[data-ad-name]',
            '[data-yandex-rtb]',
            '[data-google-query-id]',
            '[data-taboola-options]',
            '.taboola-widget',
            '.OUTBRAIN',
            '.mgid-widget',
            '[id*="MarketGid"]',
            '[id*="M301"]',
            '.ad-banner',
            '.ad_banner',
            '.ads-banner',
            '.ads_banner',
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
            '.ad-fullscreen',
            '.ads-fullscreen',
            '.interstitial-ad',
            '.ad-interstitial',
            '.modal-ad',
            '.ad-modal',
            '.popup-ad',
            '.ad-popup',
            '.sticky-ad',
            '.ad-sticky',
            '.sticky-banner',
            '.bottom-banner',
            '.floating-banner',
            '.fixed-banner',
            '.banner-fixed',
            '.floating-ad',
            '.bottom-ad',
            '.top-ad',
            '.video-ad-overlay',
            '.outstream-ad',
            '.teaser-block',
            '.teaser_block',
            '.banner-ad',
            '.banner_ad',
            '.reklama',
            '.b-banner',
            '[aria-label="Advertisement"]',
            '[aria-label="Реклама"]',
            'iframe[id*="aswift_"]',
            'iframe[name*="google_ads_iframe"]',
            'iframe[src*="doubleclick.net"]',
            'iframe[src*="googlesyndication.com"]',
            'iframe[src*="googleadservices.com"]',
            'iframe[src*="yandexadexchange.net"]',
            'iframe[src*="an.yandex.ru"]',
            'iframe[src*="yabs.yandex.ru"]',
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
            'iframe[src*="monetag"]',
            'iframe[src*="magsrv"]'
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

          var adHintRe = /(doubleclick|googlesyndication|googleadservices|yandexadexchange|yabs\.yandex|adfox|adsterra|popads|popcash|popmyads|propellerads|onclickmax|alwingulla|exoclick|magsrv|mgid|taboola|outbrain|juicyads|hilltopads|clickadu|admaven|monetag|fullscreen[_-]?ad|interstitial[_-]?ad|vignette|popunder|overlay[_-]?ad|reklama|sticky[_-]?banner)/i;

          if (!window.__eugenewOpenWrapped && typeof window.open === 'function') {
            window.__eugenewOpenWrapped = true;
            var origOpen = window.open;
            window.open = function(url, target, features) {
              try {
                if (typeof url === 'string' && adHintRe.test(url)) {
                  return null;
                }
              } catch (e) {}
              return origOpen.apply(this, arguments);
            };
          }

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

          function isFullscreenAdOverlay(el, st, idCls) {
            var z = parseInt(st.zIndex, 10);
            if (!(z >= 900)) return false;
            if (!adHintRe.test(idCls)) return false;
            if (el.querySelector('video,main,article,form,input')) return false;
            var r = el.getBoundingClientRect();
            return r.width >= window.innerWidth * 0.68 && r.height >= window.innerHeight * 0.55;
          }

          function sweep() {
            ensureStyle();
            var removedFullscreen = false;
            try {
              var ampNodes = document.querySelectorAll('amp-ad, amp-sticky-ad');
              for (var a = 0; a < ampNodes.length; a++) {
                ampNodes[a].remove();
              }
              var iframes = document.querySelectorAll('iframe');
              var maxIf = Math.min(iframes.length, 40);
              for (var f = 0; f < maxIf; f++) {
                var fr = iframes[f];
                var src = (fr.getAttribute('src') || '') + ' ' + (fr.id || '') + ' ' + (fr.name || '') + ' ' + (typeof fr.className === 'string' ? fr.className : '');
                if (adHintRe.test(src)) {
                  fr.remove();
                }
              }
              // Avoid forcing getComputedStyle on hundreds of normal DOM nodes:
              // only inspect elements with inline fixed/z-index hints or ad-like id/class.
              var overlayCandidates = document.querySelectorAll('[style*="z-index"], [style*="position:fixed"], [style*="position: fixed"], [id*="ad"], [class*="ad-"], [class*="reklama"], [class*="interstitial"], [class*="vignette"]');
              var maxOv = Math.min(overlayCandidates.length, 64);
              for (var i = 0; i < maxOv; i++) {
                var el = overlayCandidates[i];
                if (!el || el.nodeType !== 1) continue;
                var tag = el.tagName;
                if (tag !== 'DIV' && tag !== 'SECTION' && tag !== 'ASIDE' && tag !== 'A') continue;
                var idCls = (el.id || '') + ' ' + (typeof el.className === 'string' ? el.className : '') + ' ' + (el.getAttribute('aria-label') || '');
                var st = window.getComputedStyle(el);
                if (st.position !== 'fixed' && st.position !== 'absolute') continue;
                var z = parseInt(st.zIndex, 10);
                if (isTransparentClickShield(el, st)) {
                  el.remove();
                  removedFullscreen = true;
                  continue;
                }
                if (isFullscreenAdOverlay(el, st, idCls)) {
                  el.style.setProperty('display', 'none', 'important');
                  el.style.setProperty('pointer-events', 'none', 'important');
                  removedFullscreen = true;
                  continue;
                }
                if (z >= 900 && adHintRe.test(idCls) && !el.querySelector('video,main,article')) {
                  var rect = el.getBoundingClientRect();
                  if (rect.width > 100 && rect.height > 36) {
                    el.style.setProperty('display', 'none', 'important');
                    el.style.setProperty('pointer-events', 'none', 'important');
                  }
                }
              }
              if (removedFullscreen) {
                if (document.body && document.body.style.overflow === 'hidden') {
                  document.body.style.overflow = '';
                }
                if (document.documentElement && document.documentElement.style.overflow === 'hidden') {
                  document.documentElement.style.overflow = '';
                }
              }
            } catch (e) {}
          }

          window.__eugenewSweepAds = sweep;
          sweep();

          var debounceTimer = null;
          var mutationSweeps = 0;
          if (typeof MutationObserver !== 'undefined' && document.documentElement) {
            var observer = new MutationObserver(function() {
              if (debounceTimer || mutationSweeps >= 8) return;
              debounceTimer = setTimeout(function() {
                debounceTimer = null;
                mutationSweeps++;
                if (typeof window.requestIdleCallback === 'function') {
                  window.requestIdleCallback(sweep, { timeout: 600 });
                } else {
                  sweep();
                }
                if (mutationSweeps >= 8) {
                  observer.disconnect();
                }
              }, 1200);
            });
            observer.observe(document.documentElement, { childList: true, subtree: true });
          }
        })();
    """.trimIndent()

    val domainCount: Int
        get() = adDomains.count { !it.contains('/') }
}
