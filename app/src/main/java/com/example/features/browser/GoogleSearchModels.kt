package com.example.features.browser

import org.json.JSONObject
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

enum class GoogleSearchTab(val label: String) {
    ALL("Все"),
    IMAGES("Картинки"),
    VIDEOS("Видео"),
    NEWS("Новости"),
    MAPS("Карты"),
    SHOPPING("Покупки"),
}

enum class GoogleTimeFilter(val label: String, val tbsParam: String?) {
    ANY("Любое время", null),
    HOUR("За час", "qdr:h"),
    DAY("За сутки", "qdr:d"),
    WEEK("За неделю", "qdr:w"),
    MONTH("За месяц", "qdr:m"),
    YEAR("За год", "qdr:y"),
}

enum class GoogleImageSizeFilter(val label: String, val tbsParam: String?) {
    ANY("Любой размер", null),
    LARGE("Большие", "isz:l"),
    MEDIUM("Средние", "isz:m"),
    ICON("Иконки", "isz:i"),
}

enum class GoogleImageTypeFilter(val label: String, val tbsParam: String?) {
    ANY("Любой тип", null),
    PHOTO("Фото", "itp:photo"),
    CLIPART("Клипарт", "itp:clipart"),
    LINEART("Рисунок", "itp:lineart"),
    ANIMATED("GIF", "itp:animated"),
}

enum class GoogleImageColorFilter(val label: String, val tbsParam: String?) {
    ANY("Любой тон", null),
    GRAY("Ч/Б", "ic:gray"),
    TRANS("Прозрачные", "ic:trans"),
}

enum class GoogleLanguageFilter(val label: String, val lrParam: String?) {
    ANY("Любой язык", null),
    RU("Русский", "lang_ru"),
    EN("English", "lang_en"),
}

data class GoogleSitelink(
    val title: String,
    val url: String,
)

data class GoogleSearchResult(
    val title: String,
    val url: String,
    val displayUrl: String,
    val snippet: String,
    val sitelinks: List<GoogleSitelink> = emptyList(),
    val sourceName: String = "",
    val videoDuration: String = "",
    val priceText: String = "",
)

data class GoogleImageResult(
    val title: String,
    val imageUrl: String,
    val sourceUrl: String,
    val sourceDomain: String,
    val fullImageUrl: String = "",
) {
    val bestImageUrl: String
        get() = fullImageUrl.ifBlank { imageUrl }
}

data class GoogleKnowledgeCard(
    val title: String,
    val subtitle: String,
    val description: String,
    val sourceUrl: String,
    val imageUrl: String = "",
)

data class GoogleSearchPageData(
    val query: String,
    val statsText: String,
    val tab: GoogleSearchTab,
    val currentPage: Int,
    val hasPrev: Boolean,
    val hasNext: Boolean,
    val prevUrl: String,
    val nextUrl: String,
    val knowledgeCard: GoogleKnowledgeCard?,
    val results: List<GoogleSearchResult>,
    val images: List<GoogleImageResult>,
    val relatedQueries: List<String>,
    val isCaptchaOrConsent: Boolean,
    val isExplicitNoResults: Boolean = false,
) {
    val hasAnyContent: Boolean
        get() = results.isNotEmpty() || images.isNotEmpty() || knowledgeCard != null
}

object GoogleSearchUrlHelper {
    private val googleHostRegex = Regex("^(www\\.|m\\.)?google\\.[a-z.]{2,8}$", RegexOption.IGNORE_CASE)
    private val safeInlineImagePrefixRegex = Regex("^data:image/(jpeg|jpg|png|webp);base64,", RegexOption.IGNORE_CASE)

    fun isGoogleHost(host: String?): Boolean {
        if (host.isNullOrBlank()) return false
        return googleHostRegex.matches(host.trim().lowercase().trimEnd('.'))
    }

    fun isGoogleSearchOrHomeUrl(rawUrl: String?): Boolean {
        val uri = parseUri(rawUrl) ?: return false
        if (!isGoogleHost(uri.host)) return false
        val path = uri.path.orEmpty().lowercase()
        return path.isEmpty() ||
            path == "/" ||
            path.startsWith("/search") ||
            path.startsWith("/webhp") ||
            path.startsWith("/m")
    }

    fun isGoogleHomepageUrl(rawUrl: String?): Boolean {
        val uri = parseUri(rawUrl) ?: return false
        if (!isGoogleHost(uri.host)) return false
        val path = uri.path.orEmpty().lowercase()
        val hasQuery = !parseQueryParams(uri.rawQuery)["q"].isNullOrBlank()
        return !hasQuery && (path.isEmpty() || path == "/" || path.startsWith("/webhp"))
    }

    fun isSafeInlineImageUrl(url: String?): Boolean {
        if (url.isNullOrBlank() || url.length > 160_000) return false
        return safeInlineImagePrefixRegex.containsMatchIn(url)
    }

    fun extractOrigin(rawUrl: String?): String {
        val uri = parseUri(rawUrl) ?: return "https://www.google.com"
        return if (isGoogleHost(uri.host)) {
            "https://${uri.host.trimEnd('.')}"
        } else {
            "https://www.google.com"
        }
    }

    fun extractQuery(rawUrl: String?): String {
        val uri = parseUri(rawUrl) ?: return ""
        return parseQueryParams(uri.rawQuery)["q"].orEmpty().trim()
    }

    fun extractTab(rawUrl: String?): GoogleSearchTab {
        val uri = parseUri(rawUrl) ?: return GoogleSearchTab.ALL
        val params = parseQueryParams(uri.rawQuery)
        val udm = params["udm"]
        val tbm = params["tbm"]
        return when {
            tbm == "isch" || udm == "2" -> GoogleSearchTab.IMAGES
            tbm == "vid" || udm == "7" -> GoogleSearchTab.VIDEOS
            tbm == "nws" || udm == "12" -> GoogleSearchTab.NEWS
            tbm == "shop" || udm == "28" -> GoogleSearchTab.SHOPPING
            uri.path.orEmpty().contains("/maps", ignoreCase = true) -> GoogleSearchTab.MAPS
            else -> GoogleSearchTab.ALL
        }
    }

    fun extractTimeFilter(rawUrl: String?): GoogleTimeFilter {
        val uri = parseUri(rawUrl) ?: return GoogleTimeFilter.ANY
        val tbs = parseQueryParams(uri.rawQuery)["tbs"].orEmpty()
        return GoogleTimeFilter.entries.firstOrNull { it.tbsParam != null && tbs.contains(it.tbsParam) }
            ?: GoogleTimeFilter.ANY
    }

    fun extractImageSizeFilter(rawUrl: String?): GoogleImageSizeFilter {
        val uri = parseUri(rawUrl) ?: return GoogleImageSizeFilter.ANY
        val tbs = parseQueryParams(uri.rawQuery)["tbs"].orEmpty()
        return GoogleImageSizeFilter.entries.firstOrNull { it.tbsParam != null && tbs.contains(it.tbsParam) }
            ?: GoogleImageSizeFilter.ANY
    }

    fun extractImageTypeFilter(rawUrl: String?): GoogleImageTypeFilter {
        val uri = parseUri(rawUrl) ?: return GoogleImageTypeFilter.ANY
        val tbs = parseQueryParams(uri.rawQuery)["tbs"].orEmpty()
        return GoogleImageTypeFilter.entries.firstOrNull { it.tbsParam != null && tbs.contains(it.tbsParam) }
            ?: GoogleImageTypeFilter.ANY
    }

    fun extractImageColorFilter(rawUrl: String?): GoogleImageColorFilter {
        val uri = parseUri(rawUrl) ?: return GoogleImageColorFilter.ANY
        val tbs = parseQueryParams(uri.rawQuery)["tbs"].orEmpty()
        return GoogleImageColorFilter.entries.firstOrNull { it.tbsParam != null && tbs.contains(it.tbsParam) }
            ?: GoogleImageColorFilter.ANY
    }

    fun extractLanguageFilter(rawUrl: String?): GoogleLanguageFilter {
        val uri = parseUri(rawUrl) ?: return GoogleLanguageFilter.ANY
        val lr = parseQueryParams(uri.rawQuery)["lr"].orEmpty()
        return GoogleLanguageFilter.entries.firstOrNull { it.lrParam != null && lr.equals(it.lrParam, ignoreCase = true) }
            ?: GoogleLanguageFilter.ANY
    }

    fun extractSafeSearch(rawUrl: String?): Boolean {
        val uri = parseUri(rawUrl) ?: return false
        return parseQueryParams(uri.rawQuery)["safe"].equals("active", ignoreCase = true)
    }

    fun extractVerbatim(rawUrl: String?): Boolean {
        val uri = parseUri(rawUrl) ?: return false
        val tbs = parseQueryParams(uri.rawQuery)["tbs"].orEmpty()
        return tbs.split(',').any { it.trim().equals("li:1", ignoreCase = true) }
    }

    fun extractStartOffset(rawUrl: String?): Int {
        val uri = parseUri(rawUrl) ?: return 0
        return parseQueryParams(uri.rawQuery)["start"]?.toIntOrNull()?.coerceAtLeast(0) ?: 0
    }

    /**
     * Stable key for a Google SERP view so harmless history.replaceState parameter additions
     * (like &sei=... or &oq=...) don't wipe already-extracted results.
     */
    fun searchStateKey(rawUrl: String?): String {
        if (isGoogleHomepageUrl(rawUrl)) return "home:${extractOrigin(rawUrl)}"
        val q = extractQuery(rawUrl).lowercase()
        val tab = extractTab(rawUrl).name
        val start = extractStartOffset(rawUrl)
        val time = extractTimeFilter(rawUrl).name
        val isz = extractImageSizeFilter(rawUrl).name
        val itp = extractImageTypeFilter(rawUrl).name
        val ic = extractImageColorFilter(rawUrl).name
        val lr = extractLanguageFilter(rawUrl).name
        val safe = if (extractSafeSearch(rawUrl)) "1" else "0"
        val verb = if (extractVerbatim(rawUrl)) "1" else "0"
        return "serp:$tab:$time:$isz:$itp:$ic:$lr:$safe:$verb:$start:$q"
    }

    fun buildGoogleUrl(
        baseOrigin: String = "https://www.google.com",
        query: String,
        tab: GoogleSearchTab = GoogleSearchTab.ALL,
        start: Int = 0,
        timeFilter: GoogleTimeFilter = GoogleTimeFilter.ANY,
        imageSize: GoogleImageSizeFilter = GoogleImageSizeFilter.ANY,
        imageType: GoogleImageTypeFilter = GoogleImageTypeFilter.ANY,
        imageColor: GoogleImageColorFilter = GoogleImageColorFilter.ANY,
        language: GoogleLanguageFilter = GoogleLanguageFilter.ANY,
        safeSearch: Boolean = false,
        verbatim: Boolean = false,
    ): String {
        val cleanOrigin = baseOrigin.trimEnd('/').ifBlank { "https://www.google.com" }
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return "$cleanOrigin/"
        val encoded = URLEncoder.encode(trimmed, StandardCharsets.UTF_8.name())
        if (tab == GoogleSearchTab.MAPS) {
            return "$cleanOrigin/maps/search/$encoded"
        }
        val params = mutableListOf("q=$encoded")
        when (tab) {
            GoogleSearchTab.IMAGES -> params.add("udm=2")
            GoogleSearchTab.VIDEOS -> params.add("udm=7")
            GoogleSearchTab.NEWS -> params.add("tbm=nws")
            GoogleSearchTab.SHOPPING -> params.add("udm=28")
            GoogleSearchTab.ALL, GoogleSearchTab.MAPS -> Unit
        }
        val tbsParts = mutableListOf<String>()
        timeFilter.tbsParam?.let(tbsParts::add)
        if (tab == GoogleSearchTab.IMAGES) {
            imageSize.tbsParam?.let(tbsParts::add)
            imageType.tbsParam?.let(tbsParts::add)
            imageColor.tbsParam?.let(tbsParts::add)
        }
        if (verbatim) {
            tbsParts.add("li:1")
        }
        if (tbsParts.isNotEmpty()) {
            params.add("tbs=${URLEncoder.encode(tbsParts.joinToString(","), StandardCharsets.UTF_8.name())}")
        }
        language.lrParam?.let { lr ->
            params.add("lr=${URLEncoder.encode(lr, StandardCharsets.UTF_8.name())}")
        }
        if (safeSearch) {
            params.add("safe=active")
        }
        if (start > 0) {
            params.add("start=$start")
        }
        return "$cleanOrigin/search?${params.joinToString("&")}"
    }

    fun unwrapGoogleRedirect(rawHref: String?, baseOrigin: String = "https://www.google.com"): String {
        val href = rawHref?.trim().orEmpty()
        if (href.isEmpty()) return ""
        val lowerHref = href.lowercase()
        if (lowerHref.startsWith("javascript:") || lowerHref.startsWith("data:") || lowerHref.startsWith("about:")) {
            return ""
        }
        val cleanOrigin = baseOrigin.trimEnd('/').ifBlank { "https://www.google.com" }
        val normalizedHref = when {
            href.startsWith("//") -> "https:$href"
            href.startsWith("/") -> "$cleanOrigin$href"
            else -> href
        }
        val uri = parseUri(normalizedHref) ?: return normalizedHref
        val path = uri.path.orEmpty().lowercase()
        if (isGoogleHost(uri.host)) {
            if (path.startsWith("/url") || path.startsWith("/goto") || path.startsWith("/interstitial")) {
                val params = parseQueryParams(uri.rawQuery)
                val real = params["q"] ?: params["url"] ?: params["target"]
                if (!real.isNullOrBlank()) {
                    val decoded = if (real.startsWith("//")) "https:$real" else real
                    if (decoded.startsWith("http://", true) || decoded.startsWith("https://", true)) {
                        return decoded
                    }
                }
            }
            if (path.startsWith("/imgres")) {
                val params = parseQueryParams(uri.rawQuery)
                val refUrl = params["imgrefurl"] ?: params["imgurl"]
                if (!refUrl.isNullOrBlank() && (refUrl.startsWith("http://", true) || refUrl.startsWith("https://", true))) {
                    return refUrl
                }
            }
        }
        return normalizedHref
    }

    fun extractImageFullUrlFromHref(rawHref: String?): String? {
        val href = rawHref?.trim().orEmpty()
        if (href.isEmpty()) return null
        val normalized = when {
            href.startsWith("//") -> "https:$href"
            href.startsWith("/") -> "https://www.google.com$href"
            else -> href
        }
        val uri = parseUri(normalized) ?: return null
        if (!isGoogleHost(uri.host) || !uri.path.orEmpty().lowercase().startsWith("/imgres")) return null
        val imgUrl = parseQueryParams(uri.rawQuery)["imgurl"] ?: return null
        return imgUrl.takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) }
    }

    fun formatDomainFromUrl(rawUrl: String): String {
        val uri = parseUri(rawUrl) ?: return rawUrl
        return uri.host.orEmpty().removePrefix("www.").removePrefix("m.").ifBlank { rawUrl }
    }

    private fun parseUri(rawUrl: String?): URI? {
        val clean = rawUrl?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return try {
            URI(clean)
        } catch (_: Exception) {
            val sanitized = clean
                .replace(" ", "%20")
                .replace("|", "%7C")
                .replace("[", "%5B")
                .replace("]", "%5D")
                .replace("{", "%7B")
                .replace("}", "%7D")
                .replace("^", "%5E")
                .replace("`", "%60")
                .replace("\"", "%22")
                .replace("<", "%3C")
                .replace(">", "%3E")
                .replace("\\", "%5C")
            try {
                URI(sanitized)
            } catch (_: Exception) {
                null
            }
        }
    }

    private fun parseQueryParams(rawQuery: String?): Map<String, String> {
        if (rawQuery.isNullOrBlank()) return emptyMap()
        val out = LinkedHashMap<String, String>()
        rawQuery.split('&').forEach { pair ->
            if (pair.isEmpty()) return@forEach
            val idx = pair.indexOf('=')
            val key = if (idx >= 0) pair.substring(0, idx) else pair
            val value = if (idx >= 0) pair.substring(idx + 1) else ""
            try {
                out[URLDecoder.decode(key, StandardCharsets.UTF_8.name())] =
                    URLDecoder.decode(value, StandardCharsets.UTF_8.name())
            } catch (_: Exception) {
                out[key] = value
            }
        }
        return out
    }
}

object GoogleSearchExtractor {
    /**
     * Multi-strategy read-only JS extractor supporting modern desktop & mobile Google SERPs,
     * Images (including inline base64 thumbnails), Videos, News, Shopping, Knowledge Cards,
     * Featured Snippets, and a universal external-anchor fallback if Google changes CSS classes.
     */
    const val EXTRACT_SERP_JS: String = """
        (function() {
          try {
            var href = String(location.href || '');
            var lowerHref = href.toLowerCase();
            var bodyText = (document.body && document.body.innerText ? document.body.innerText : '');
            var lowerBody = bodyText.toLowerCase();

            var hasConsentDialog = false;
            var consentBtn = document.querySelector('#L2AGLb, #W0wltc, form[action*="consent"] button');
            if (consentBtn) {
              var cbRect = consentBtn.getBoundingClientRect ? consentBtn.getBoundingClientRect() : null;
              if (!cbRect || (cbRect.width > 0 && cbRect.height > 0)) {
                hasConsentDialog = true;
              }
            }
            if (!hasConsentDialog) {
              var dialogs = document.querySelectorAll('div[role="dialog"], div[aria-modal="true"]');
              for (var di = 0; di < dialogs.length; di++) {
                var dt = (dialogs[di].innerText || '').toLowerCase();
                if (dt.indexOf('before you continue') !== -1 || dt.indexOf('прежде чем перейти') !== -1) {
                  hasConsentDialog = true;
                  break;
                }
              }
            }

            var hasCaptcha = !!(
              document.querySelector('#recaptcha, .g-recaptcha, iframe[src*="recaptcha"], form[action*="sorry"], form[action*="consent"]') ||
              lowerHref.indexOf('/sorry/') !== -1 ||
              lowerHref.indexOf('consent.google.') !== -1 ||
              hasConsentDialog ||
              lowerBody.indexOf('unusual traffic from your computer') !== -1 ||
              lowerBody.indexOf('our systems have detected unusual traffic') !== -1 ||
              lowerBody.indexOf('необычный трафик') !== -1 ||
              lowerBody.indexOf('before you continue to google') !== -1 ||
              lowerBody.indexOf('прежде чем перейти к google') !== -1
            );

            var isNoResults = !!(
              lowerBody.indexOf('did not match any documents') !== -1 ||
              lowerBody.indexOf('ничего не найдено') !== -1 ||
              lowerBody.indexOf('по вашему запросу ничего не найдено') !== -1 ||
              lowerBody.indexOf('не дал результатов') !== -1
            );

            function normText(s) {
              return String(s || '').replace(/\s+/g, ' ').trim();
            }

            function isGoogleChromeHost(u) {
              try {
                if (!u || u.indexOf('http') !== 0) return false;
                var m = u.match(/^https?:\/\/([^\/:?#]+)/i);
                if (!m) return false;
                var h = m[1].toLowerCase();
                return h === 'google.com' || h === 'www.google.com' || h === 'm.google.com' ||
                  /^((www|m|accounts|policies|support|myaccount|consent|maps|play|books|translate|mail|drive|docs|photos|calendar|sites|cloud)\.)?google\.[a-z.]{2,8}$/.test(h);
              } catch (e) {
                return false;
              }
            }

            function isAdOrNavHref(raw) {
              if (!raw) return true;
              var l = raw.toLowerCase();
              if (l.indexOf('#') === 0 || l.indexOf('javascript:') === 0 || l.indexOf('mailto:') === 0 || l.indexOf('tel:') === 0) return true;
              if (l.indexOf('/aclk?') === 0 || l.indexOf('googleadservices.com') !== -1 || l.indexOf('doubleclick.net') !== -1) return true;
              var isRelOrGoogle = raw.indexOf('/') === 0 || isGoogleChromeHost(raw);
              if (isRelOrGoogle) {
                if (l.indexOf('/url?') === -1 && l.indexOf('/goto?') === -1) {
                  if (l.indexOf('/aclk?') !== -1 || l.indexOf('/search?') !== -1 || l.indexOf('/setprefs') !== -1 || l.indexOf('/preferences') !== -1 || l.indexOf('/advanced_search') !== -1 || l.indexOf('/imgres') !== -1 || l.indexOf('/webhp') !== -1) return true;
                }
                if (l.indexOf('accounts.google.') !== -1 || l.indexOf('policies.google.') !== -1 || l.indexOf('support.google.') !== -1 || l.indexOf('myaccount.google.') !== -1 || l.indexOf('consent.google.') !== -1) return true;
              }
              return false;
            }

            function isExternalOrWrappedResultUrl(raw) {
              if (!raw || isAdOrNavHref(raw)) return false;
              if (raw.indexOf('/url?') === 0 || raw.indexOf('/goto?') === 0) return true;
              if (raw.indexOf('http://') === 0 || raw.indexOf('https://') === 0) {
                if (raw.indexOf('/url?') !== -1 && isGoogleChromeHost(raw)) return true;
                return !isGoogleChromeHost(raw);
              }
              return false;
            }

            var qInput = document.querySelector('textarea[name="q"], input[name="q"]');
            var query = qInput ? normText(qInput.value) : '';
            var statsEl = document.querySelector('#result-stats');
            var stats = statsEl ? normText(statsEl.innerText) : '';

            // 1. Rich Knowledge Card / Featured Snippet / Calculator / Weather
            var knowledge = null;
            function findSafeImgSrc(root) {
              if (!root) return '';
              var imgs = root.querySelectorAll('img');
              for (var ii = 0; ii < imgs.length; ii++) {
                var im = imgs[ii];
                var s = im.currentSrc || im.getAttribute('src') || im.getAttribute('data-src') || '';
                if (!s) continue;
                var sl = s.toLowerCase();
                if (sl.indexOf('googlelogo') !== -1 || sl.indexOf('branding') !== -1 || sl.indexOf('svg+xml') !== -1) continue;
                if (s.indexOf('http') === 0) {
                  if (im.naturalWidth > 0 && im.naturalWidth < 60) continue;
                  return s;
                }
                if (s.indexOf('data:image/') === 0 && s.length <= 140000 && s.length > 400) {
                  return s;
                }
              }
              return '';
            }

            var calcEl = document.querySelector('#cwos');
            if (calcEl && normText(calcEl.innerText)) {
              var calcExprEl = document.querySelector('.vUGUtc');
              knowledge = {
                t: normText(calcEl.innerText).slice(0, 80),
                s: calcExprEl ? normText(calcExprEl.innerText).slice(0, 100) : 'Калькулятор',
                d: 'Результат вычисления Google',
                u: '',
                im: ''
              };
            }

            if (!knowledge) {
              var wobTemp = document.querySelector('#wob_tm');
              var wobLoc = document.querySelector('#wob_loc');
              if (wobTemp && normText(wobTemp.innerText)) {
                var wobDesc = document.querySelector('#wob_dc');
                var wobUnit = document.querySelector('.wob-unit span[aria-label]') || document.querySelector('#wob_t');
                knowledge = {
                  t: normText(wobTemp.innerText) + '°' + (wobUnit ? normText(wobUnit.innerText).slice(0, 1) : ''),
                  s: wobLoc ? normText(wobLoc.innerText) : 'Погода',
                  d: wobDesc ? normText(wobDesc.innerText) : '',
                  u: '',
                  im: findSafeImgSrc(document.querySelector('#wob_wc'))
                };
              }
            }

            if (!knowledge) {
              var kpContainer = document.querySelector('.kp-wholepage, .osrp-blk, [data-md="50"], [data-attrid="kc:/animal:"], .xpdopen .kp-blk, .ifM9O');
              if (kpContainer) {
                var kTitleEl = kpContainer.querySelector('[data-attrid="title"], .PZPZlf[data-attrid="title"], .SPZz6b h2, h2, h3, [role="heading"]');
                var kSubEl = kpContainer.querySelector('[data-attrid="subtitle"], .wwUB2c, .BNeawe.tAd8D');
                var kDescEl = kpContainer.querySelector('[data-attrid="description"] span, .kno-rdesc span, .hgKElc, .IZ6rdc, .LGOjhe, .BNeawe.s3v9rd');
                var kLinkEl = kpContainer.querySelector('a[href^="http"], a[href^="/url?"]');
                var kTitle = kTitleEl ? normText(kTitleEl.innerText) : '';
                var kDesc = kDescEl ? normText(kDescEl.innerText) : '';
                if (kTitle && kDesc && kDesc.length > 18) {
                  var kUrl = kLinkEl ? (kLinkEl.getAttribute('href') || kLinkEl.href || '') : '';
                  if (isAdOrNavHref(kUrl)) kUrl = '';
                  knowledge = {
                    t: kTitle.slice(0, 120),
                    s: kSubEl ? normText(kSubEl.innerText).slice(0, 100) : '',
                    d: kDesc.slice(0, 440),
                    u: kUrl,
                    im: findSafeImgSrc(kpContainer)
                  };
                }
              }
            }

            if (!knowledge) {
              var featEl = document.querySelector('.hgKElc, .IZ6rdc, .LGOjhe, [data-attrid="wa:/description"]');
              if (featEl) {
                var fParent = featEl.closest('.xpdopen, .MjjYud, .g, .mnr-c') || featEl.parentElement;
                var fText = normText(featEl.innerText);
                var fAnchor = fParent ? fParent.querySelector('a[href^="http"], a[href^="/url?"]') : null;
                var fTitleEl = fParent ? fParent.querySelector('h3, [role="heading"], .vvjwJb') : null;
                var fTitle = fTitleEl ? normText(fTitleEl.innerText) : (query || 'Быстрый ответ');
                var fUrl = fAnchor ? (fAnchor.getAttribute('href') || fAnchor.href || '') : '';
                if (fText.length > 24 && !isAdOrNavHref(fUrl)) {
                  knowledge = {
                    t: fTitle.slice(0, 120),
                    s: 'Быстрый ответ',
                    d: fText.slice(0, 440),
                    u: fUrl,
                    im: findSafeImgSrc(fParent)
                  };
                }
              }
            }

            // 2. Strategy A: Structured desktop + mobile organic result blocks
            var seen = {};
            var results = [];
            var titleSelector = 'h3, [role="heading"][aria-level="3"], [role="heading"][aria-level="2"], .vvjwJb, .BNeawe.vvjwJb, .oewGkc, .MBeuO, .CVA68e, .n0jPhd, .DKV0Md';
            var snippetSelector = '.VwiC3b, [data-sncf], .IsZvec, .st, .s3v9rd, .MUxGbd, .GI74Re, .yDYNvb, .lEBKkf, .BNeawe.s3v9rd.AP7Wnd';

            function pickBestAnchor(block, titleEl) {
              var direct = titleEl ? titleEl.closest('a[href]') : null;
              if (direct) {
                var dh = direct.getAttribute('href') || direct.href || '';
                if (isExternalOrWrappedResultUrl(dh)) return direct;
              }
              var anchors = block.querySelectorAll('a[href]');
              for (var ai = 0; ai < anchors.length; ai++) {
                var ah = anchors[ai].getAttribute('href') || anchors[ai].href || '';
                if (isExternalOrWrappedResultUrl(ah)) return anchors[ai];
              }
              return null;
            }

            function countDistinctHeadings(block) {
              var hs = block.querySelectorAll('h3, .vvjwJb, .BNeawe.vvjwJb, [role="heading"][aria-level="3"]');
              var map = {};
              var cnt = 0;
              for (var hi = 0; hi < hs.length && cnt < 4; hi++) {
                var ht = normText(hs[hi].innerText);
                if (ht && !map[ht]) { map[ht] = true; cnt++; }
              }
              return cnt;
            }

            function extractSnippet(block, title, displayUrl) {
              var snEls = block.querySelectorAll(snippetSelector);
              var best = '';
              for (var si = 0; si < snEls.length; si++) {
                var st = normText(snEls[si].innerText);
                if (!st || st === title || st === displayUrl) continue;
                if (st.length > best.length && st.length >= 20) best = st;
              }
              if (!best) {
                var rawBlockText = normText(block.innerText);
                if (rawBlockText && rawBlockText.length > title.length + 25) {
                  best = rawBlockText.replace(title, '').replace(displayUrl, '');
                  best = normText(best);
                }
              }
              return best.slice(0, 320);
            }

            function pushResultFromBlock(block, titleEl) {
              if (results.length >= 26) return;
              var anchor = pickBestAnchor(block, titleEl);
              if (!anchor) return;
              var url = anchor.getAttribute('href') || anchor.href || '';
              if (!isExternalOrWrappedResultUrl(url)) return;
              var title = normText(titleEl ? titleEl.innerText : anchor.innerText);
              if (!title || title.length < 2) return;
              var dedupKey = url.split('#')[0];
              if (seen[dedupKey]) return;
              seen[dedupKey] = true;

              var citeEl = block.querySelector('cite, .UPmit, .BNeawe.UPmit, .qLRx3b, .VuuXrf');
              var displayUrl = citeEl ? normText(citeEl.innerText) : '';
              var snippet = extractSnippet(block, title, displayUrl);

              var sourceEl = block.querySelector('.NUnG9d, .MgUUmf, .VuuXrf, .OSrXXb');
              var sourceName = sourceEl ? normText(sourceEl.innerText).slice(0, 48) : '';
              var durEl = block.querySelector('.J1mWY, .kSFuOd, .c8rnLc, .fY7dFc');
              var duration = durEl ? normText(durEl.innerText).slice(0, 16) : '';
              var priceEl = block.querySelector('.a8Pemb, .T14wmb, .HRLxBb');
              var price = priceEl ? normText(priceEl.innerText).slice(0, 28) : '';

              var sitelinks = [];
              var slSeen = {};
              var slAnchors = block.querySelectorAll('table a[href], .usJj9c a[href], .HiHjCd a[href], .sld a[href]');
              for (var s = 0; s < slAnchors.length && sitelinks.length < 6; s++) {
                var sa = slAnchors[s];
                var sh = sa.getAttribute('href') || sa.href || '';
                var st = normText(sa.innerText);
                if (st && isExternalOrWrappedResultUrl(sh) && sh !== url && !slSeen[sh] && st.length < 60) {
                  slSeen[sh] = true;
                  sitelinks.push({ t: st, u: sh });
                }
              }

              results.push({
                t: title.slice(0, 180),
                u: url,
                d: displayUrl.slice(0, 120),
                sn: snippet,
                sl: sitelinks,
                src: sourceName,
                dur: duration,
                pr: price
              });
            }

            var blockSelectors = '#search .g, #rso .MjjYud, #rso .g, #rso .xpd, #rso .mnr-c, #main .Gx5Zad, #main .ezO2md, #main .ZINbbc, #rso [data-sokoban-container], a.WlydOe';
            var blocks = document.querySelectorAll(blockSelectors);
            for (var i = 0; i < blocks.length && results.length < 26; i++) {
              var b = blocks[i];
              if (b.closest('.related-question-pair, #bres, footer, header, #top_nav, [role="navigation"]')) continue;
              if (b.tagName === 'A' && b.classList && b.classList.contains('WlydOe')) {
                var nt = b.querySelector(titleSelector) || b;
                pushResultFromBlock(b, nt);
                continue;
              }
              if (countDistinctHeadings(b) > 2) continue;
              var tEl = b.querySelector(titleSelector);
              if (!tEl) continue;
              pushResultFromBlock(b, tEl);
            }

            // 3. Strategy B: Universal external-anchor fallback (guarantees results even on changed mobile/lite DOM)
            if (results.length < 5 && !hasCaptcha && !isNoResults) {
              var scanRoot = document.querySelector('#rso, #search, #main, #cnt') || document.body;
              var allLinks = scanRoot ? scanRoot.querySelectorAll('a[href]') : [];
              for (var li = 0; li < allLinks.length && results.length < 22; li++) {
                var a = allLinks[li];
                if (a.closest('header, footer, nav, [role="navigation"], [role="banner"], #top_nav, #bres')) continue;
                var ah = a.getAttribute('href') || a.href || '';
                if (!isExternalOrWrappedResultUrl(ah)) continue;
                var dedup = ah.split('#')[0];
                if (seen[dedup]) continue;

                var headingInA = a.querySelector('h1, h2, h3, h4, [role="heading"], .vvjwJb, .BNeawe.vvjwJb, .MBeuO');
                var rawTitle = normText(headingInA ? headingInA.innerText : (a.innerText || a.getAttribute('aria-label') || a.getAttribute('title') || ''));
                if (!rawTitle || rawTitle.length < 4) continue;
                // Ignore pure URL strings that look like tiny breadcrumbs
                if (rawTitle.indexOf('http') === 0 && rawTitle.length < 18) continue;

                // Walk up to find a compact card container for snippet/cite
                var card = a;
                for (var up = 0; up < 4 && card.parentElement; up++) {
                  var parent = card.parentElement;
                  var pLen = (parent.innerText || '').length;
                  if (parent.id === 'rso' || parent.id === 'search' || parent.id === 'main' || parent.tagName === 'BODY' || pLen > 900) {
                    break;
                  }
                  card = parent;
                }
                var fCiteEl = card.querySelector('cite, .UPmit, .qLRx3b, .VuuXrf');
                var fDisp = fCiteEl ? normText(fCiteEl.innerText) : '';
                var fSnip = extractSnippet(card, rawTitle, fDisp);
                if (fSnip.length > 260) fSnip = fSnip.slice(0, 260);
                // Clean leading title duplication
                if (rawTitle.length > 140) rawTitle = rawTitle.slice(0, 140);

                seen[dedup] = true;
                results.push({
                  t: rawTitle,
                  u: ah,
                  d: fDisp.slice(0, 120),
                  sn: fSnip,
                  sl: [],
                  src: '',
                  dur: '',
                  pr: ''
                });
              }
            }

            // 4. Images extraction (supports both https:// and inline base64 data:image/ thumbnails)
            var images = [];
            var imgSeen = {};
            var isImagesTab = lowerHref.indexOf('udm=2') !== -1 || lowerHref.indexOf('tbm=isch') !== -1;
            var maxImages = isImagesTab ? 48 : 24;
            var imgEls = document.querySelectorAll('img');
            for (var k = 0; k < imgEls.length && images.length < maxImages; k++) {
              var im = imgEls[k];
              var src = im.currentSrc || im.getAttribute('src') || im.getAttribute('data-src') || im.getAttribute('data-iurl') || im.getAttribute('data-original') || im.getAttribute('data-lazy-src') || '';
              if (!src) {
                var ss = im.getAttribute('srcset') || '';
                if (ss) {
                  var ssParts = ss.split(',');
                  var lastPart = ssParts[ssParts.length - 1];
                  if (lastPart) src = normText(lastPart).split(/\s+/)[0] || '';
                }
              }
              if (!src) continue;
              var sl = src.toLowerCase();
              if (sl.indexOf('googlelogo') !== -1 || sl.indexOf('branding') !== -1 || sl.indexOf('ssl.gstatic.com/gb') !== -1 || sl.indexOf('gstatic.com/ui') !== -1 || sl.indexOf('svg+xml') !== -1 || sl.indexOf('favicon') !== -1) continue;
              var isHttp = src.indexOf('http://') === 0 || src.indexOf('https://') === 0;
              var isDataImg = (src.indexOf('data:image/jpeg;base64,') === 0 || src.indexOf('data:image/jpg;base64,') === 0 || src.indexOf('data:image/png;base64,') === 0 || src.indexOf('data:image/webp;base64,') === 0) && src.length > 600 && src.length <= 140000;
              if (!isHttp && !isDataImg) continue;
              if (isHttp && im.naturalWidth > 0 && im.naturalWidth < 68) continue;
              if (isHttp && im.naturalHeight > 0 && im.naturalHeight < 50) continue;
              var imgKey = isDataImg ? src.slice(0, 96) : src;
              if (imgSeen[imgKey]) continue;

              var parentLink = im.closest('a[href]');
              var pHref = parentLink ? (parentLink.getAttribute('href') || parentLink.href || '') : '';
              if (!pHref) {
                var tileWrap = im.closest('[data-tbnid], .isv-r, .ivg-i, .eA0Zlc, .F0uyec');
                if (tileWrap) {
                  var wrapLink = tileWrap.querySelector('a[href*="/imgres"], a[href^="http"]');
                  if (wrapLink) pHref = wrapLink.getAttribute('href') || wrapLink.href || '';
                }
              }
              var imgTitle = normText(im.alt || (parentLink ? (parentLink.getAttribute('aria-label') || parentLink.getAttribute('title') || '') : '') || '');
              var inImgCard = !!im.closest('[data-tbnid], .isv-r, .ivg-i, .eA0Zlc, .F0uyec, .uhHOwf, .YQ4gaf');
              if (isHttp && (sl.indexOf('gstatic.com/images') !== -1 || sl.indexOf('googleusercontent.com') !== -1 || inImgCard || (im.width >= 80 && im.height >= 56) || (im.naturalWidth >= 90 && im.naturalHeight >= 64))) {
                imgSeen[imgKey] = true;
                images.push({
                  t: imgTitle.slice(0, 110),
                  i: src,
                  u: pHref || src
                });
              } else if (isDataImg && ((im.width >= 64 && im.height >= 48) || parentLink || inImgCard)) {
                imgSeen[imgKey] = true;
                images.push({
                  t: imgTitle.slice(0, 110),
                  i: src,
                  u: pHref || ''
                });
              }
            }

            // 5. Related searches
            var related = [];
            var relSeen = {};
            var relEls = document.querySelectorAll('a.k8XOCe, #bres a, .s75CSd, [data-abe] a, a.BNeawe.s3v9rd, div.y6Uyqe a');
            for (var r = 0; r < relEls.length && related.length < 12; r++) {
              var rt = normText(relEls[r].innerText);
              if (rt && rt.length >= 2 && rt.length <= 64 && rt.toLowerCase() !== query.toLowerCase() && !relSeen[rt]) {
                relSeen[rt] = true;
                related.push(rt);
              }
            }

            var prevEl = document.querySelector('#pnprev, a[aria-label*="Previous"], a[aria-label*="Предыдущ"], a[aria-label*="Назад"]');
            var nextEl = document.querySelector('#pnnext, a[aria-label*="Next"], a[aria-label*="Следующ"], a[aria-label*="Дальше"]');

            return JSON.stringify({
              cap: hasCaptcha,
              empty: isNoResults,
              q: query,
              st: stats,
              kp: knowledge,
              res: results,
              img: images,
              rel: related,
              pu: prevEl ? (prevEl.getAttribute('href') || prevEl.href || '') : '',
              nu: nextEl ? (nextEl.getAttribute('href') || nextEl.href || '') : ''
            });
          } catch (e) {
            return '';
          }
        })();
    """

    fun parseExtractedJson(rawJsResult: String?, pageUrl: String): GoogleSearchPageData? {
        if (rawJsResult.isNullOrBlank()) return null
        val trimmedRaw = rawJsResult.trim()
        if (trimmedRaw == "null" || trimmedRaw == "\"\"") return null
        val jsonText = try {
            if (trimmedRaw.startsWith("\"")) {
                JSONObject("{\"v\":$trimmedRaw}").getString("v")
            } else {
                trimmedRaw
            }
        } catch (_: Exception) {
            return null
        }
        if (jsonText.isBlank()) return null

        val origin = GoogleSearchUrlHelper.extractOrigin(pageUrl)

        return try {
            val obj = JSONObject(jsonText)
            val query = obj.optString("q").trim().ifBlank { GoogleSearchUrlHelper.extractQuery(pageUrl) }
            val stats = obj.optString("st").trim()
            val hasCaptcha = obj.optBoolean("cap", false)
            val isExplicitNoResults = obj.optBoolean("empty", false)
            val tab = GoogleSearchUrlHelper.extractTab(pageUrl)
            val start = GoogleSearchUrlHelper.extractStartOffset(pageUrl)
            val currentPage = (start / 10) + 1

            val kpObj = obj.optJSONObject("kp")
            val knowledge = if (kpObj != null) {
                val kt = kpObj.optString("t").trim()
                val kd = kpObj.optString("d").trim()
                val kImg = kpObj.optString("im").trim()
                val safeImg = when {
                    kImg.startsWith("https://", true) || kImg.startsWith("http://", true) -> kImg
                    GoogleSearchUrlHelper.isSafeInlineImageUrl(kImg) -> kImg
                    else -> ""
                }
                if (kt.isNotEmpty() && (kd.isNotEmpty() || safeImg.isNotEmpty())) {
                    GoogleKnowledgeCard(
                        title = kt,
                        subtitle = kpObj.optString("s").trim(),
                        description = kd,
                        sourceUrl = GoogleSearchUrlHelper.unwrapGoogleRedirect(kpObj.optString("u"), origin),
                        imageUrl = safeImg,
                    )
                } else {
                    null
                }
            } else {
                null
            }

            val results = buildList {
                val arr = obj.optJSONArray("res")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val r = arr.optJSONObject(i) ?: continue
                        val title = r.optString("t").trim()
                        val url = GoogleSearchUrlHelper.unwrapGoogleRedirect(r.optString("u"), origin)
                        if (title.isEmpty() || url.isEmpty()) continue
                        val sitelinks = buildList {
                            val slArr = r.optJSONArray("sl")
                            if (slArr != null) {
                                for (s in 0 until slArr.length()) {
                                    val so = slArr.optJSONObject(s) ?: continue
                                    val st = so.optString("t").trim()
                                    val su = GoogleSearchUrlHelper.unwrapGoogleRedirect(so.optString("u"), origin)
                                    if (st.isNotEmpty() && su.isNotEmpty()) {
                                        add(GoogleSitelink(title = st, url = su))
                                    }
                                }
                            }
                        }
                        add(
                            GoogleSearchResult(
                                title = title,
                                url = url,
                                displayUrl = r.optString("d").trim()
                                    .ifBlank { GoogleSearchUrlHelper.formatDomainFromUrl(url) },
                                snippet = r.optString("sn").trim(),
                                sitelinks = sitelinks,
                                sourceName = r.optString("src").trim(),
                                videoDuration = r.optString("dur").trim(),
                                priceText = r.optString("pr").trim(),
                            ),
                        )
                    }
                }
            }

            val images = buildList {
                val arr = obj.optJSONArray("img")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val im = arr.optJSONObject(i) ?: continue
                        val rawImgUrl = im.optString("i").trim()
                        val rawHref = im.optString("u").trim()
                        val fullImg = GoogleSearchUrlHelper.extractImageFullUrlFromHref(rawHref).orEmpty()
                        val validImg = when {
                            rawImgUrl.startsWith("https://", true) || rawImgUrl.startsWith("http://", true) -> rawImgUrl
                            GoogleSearchUrlHelper.isSafeInlineImageUrl(rawImgUrl) -> rawImgUrl
                            else -> fullImg
                        }
                        if (validImg.isEmpty()) continue
                        val srcUrl = GoogleSearchUrlHelper.unwrapGoogleRedirect(rawHref, origin)
                            .takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) }
                            ?: if (validImg.startsWith("http", true)) validImg else ""
                        if (srcUrl.isEmpty()) continue
                        add(
                            GoogleImageResult(
                                title = im.optString("t").trim(),
                                imageUrl = validImg,
                                sourceUrl = srcUrl,
                                sourceDomain = GoogleSearchUrlHelper.formatDomainFromUrl(srcUrl),
                                fullImageUrl = fullImg,
                            ),
                        )
                    }
                }
            }

            val related = buildList {
                val arr = obj.optJSONArray("rel")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val text = arr.optString(i).trim()
                        if (text.isNotEmpty()) add(text)
                    }
                }
            }

            val prevUrl = GoogleSearchUrlHelper.unwrapGoogleRedirect(obj.optString("pu"), origin)
            val nextUrl = GoogleSearchUrlHelper.unwrapGoogleRedirect(obj.optString("nu"), origin)

            GoogleSearchPageData(
                query = query,
                statsText = stats,
                tab = tab,
                currentPage = currentPage,
                hasPrev = prevUrl.isNotBlank() || currentPage > 1,
                hasNext = nextUrl.isNotBlank() || results.size >= 6,
                prevUrl = prevUrl,
                nextUrl = nextUrl,
                knowledgeCard = knowledge,
                results = results,
                images = images,
                relatedQueries = related,
                isCaptchaOrConsent = hasCaptcha,
                isExplicitNoResults = isExplicitNoResults,
            )
        } catch (_: Exception) {
            null
        }
    }
}
