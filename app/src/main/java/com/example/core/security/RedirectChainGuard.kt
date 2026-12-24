package com.example.core.security

import com.example.core.model.RedirectChainAlert

/**
 * Detects multi-domain redirect chains (A -> B -> C) within a short time window
 * per tab, ignoring explicit user navigations and same-domain hops.
 *
 * When 3 or more distinct registrable domains are hopped in one chain, returns
 * a [RedirectChainAlert] listing all involved domains so the UI can warn the
 * user in the bottom panel and revoke permissions for every site in the chain.
 */
class RedirectChainGuard(
    private val windowMs: Long = DEFAULT_WINDOW_MS,
    private val minDistinctDomains: Int = DEFAULT_MIN_DISTINCT_DOMAINS,
    private val nowProvider: () -> Long = { System.currentTimeMillis() }
) {
    private data class TabChainState(
        val domains: MutableList<String> = mutableListOf(),
        var lastEventMs: Long = 0L,
        var lastAlertSignature: String = ""
    )

    private val chainsByTab = HashMap<String, TabChainState>()

    /**
     * Call whenever the user explicitly types a URL, taps a bookmark, or starts
     * a new intentional navigation so previous redirects do not carry over.
     */
    @Synchronized
    fun onUserInitiatedNavigation(tabId: String, targetUrl: String? = null) {
        val state = chainsByTab.getOrPut(tabId) { TabChainState() }
        state.domains.clear()
        state.lastAlertSignature = ""
        val now = nowProvider()
        state.lastEventMs = now
        val domain = targetUrl?.let { BrowserSecurity.extractRegistrableDomain(it) }
        if (!domain.isNullOrBlank()) {
            state.domains.add(domain)
        }
    }

    /**
     * Call on page navigation starts / HTTP redirects from WebView callbacks.
     * Returns a [RedirectChainAlert] when the chain crosses [minDistinctDomains]
     * distinct registrable domains within [windowMs].
     */
    @Synchronized
    fun onNavigationHop(tabId: String, url: String): RedirectChainAlert? {
        val domain = BrowserSecurity.extractRegistrableDomain(url) ?: return null
        if (domain.isBlank()) return null

        val now = nowProvider()
        val state = chainsByTab.getOrPut(tabId) { TabChainState() }

        if (state.lastEventMs > 0L && now - state.lastEventMs > windowMs) {
            state.domains.clear()
            state.lastAlertSignature = ""
        }
        state.lastEventMs = now

        if (state.domains.lastOrNull() == domain) {
            return null
        }

        // Ignore returning back to the exact previous domain unless already a long chain
        if (state.domains.contains(domain)) {
            val distinct = state.domains.distinct()
            if (distinct.size < minDistinctDomains) {
                return null
            }
        } else {
            state.domains.add(domain)
        }

        if (state.domains.size > MAX_TRACKED_HOPS) {
            state.domains.removeAt(0)
        }

        val distinctDomains = state.domains.distinct()
        if (distinctDomains.size >= minDistinctDomains) {
            val signature = distinctDomains.joinToString("->")
            if (signature == state.lastAlertSignature) {
                return null
            }
            state.lastAlertSignature = signature
            return RedirectChainAlert(
                chainDomains = distinctDomains,
                timestampMs = now,
                permissionsRevoked = true
            )
        }
        return null
    }

    @Synchronized
    fun clearTab(tabId: String) {
        chainsByTab.remove(tabId)
    }

    @Synchronized
    fun resetAll() {
        chainsByTab.clear()
    }

    companion object {
        const val DEFAULT_WINDOW_MS = 12_000L
        const val DEFAULT_MIN_DISTINCT_DOMAINS = 3
        private const val MAX_TRACKED_HOPS = 12
    }
}
