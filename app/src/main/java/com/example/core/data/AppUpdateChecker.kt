package com.example.core.data

import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

/**
 * Проверка обновлений EugeneW brauzer через официальный GitHub API репозитория.
 */
object AppUpdateChecker {
    const val GITHUB_REPO_URL = "https://github.com/sanya1990gubin-rgb/EugeneW"
    const val GITHUB_RELEASES_URL = "https://github.com/sanya1990gubin-rgb/EugeneW/releases"
    private const val LATEST_RELEASE_API = "https://api.github.com/repos/sanya1990gubin-rgb/EugeneW/releases/latest"
    private const val TAGS_API = "https://api.github.com/repos/sanya1990gubin-rgb/EugeneW/tags?per_page=1"
    private const val TIMEOUT_MS = 8000

    sealed interface UpdateState {
        data object Idle : UpdateState
        data object Checking : UpdateState
        data class UpToDate(
            val currentVersion: String,
            val latestVersion: String,
        ) : UpdateState

        data class UpdateAvailable(
            val currentVersion: String,
            val latestVersion: String,
            val releaseName: String,
            val releaseNotes: String,
            val releaseUrl: String,
            val assetDownloadUrl: String?,
        ) : UpdateState

        data class NoReleasesYet(
            val currentVersion: String,
            val repoUrl: String = GITHUB_REPO_URL,
        ) : UpdateState

        data class Error(
            val currentVersion: String,
            val details: String,
        ) : UpdateState
    }

    val currentVersionName: String
        get() = BuildConfig.VERSION_NAME.ifBlank { "1.2" }

    suspend fun checkForUpdates(
        currentVersion: String = currentVersionName,
    ): UpdateState = withContext(Dispatchers.IO) {
        try {
            val latestResult = httpGet(LATEST_RELEASE_API)
            when (latestResult.code) {
                HttpURLConnection.HTTP_OK -> {
                    val json = JSONObject(latestResult.body)
                    val tagName = json.optString("tag_name").trim()
                    if (tagName.isBlank()) {
                        return@withContext UpdateState.NoReleasesYet(currentVersion)
                    }
                    val releaseName = json.optString("name").ifBlank { tagName }.trim()
                    val releaseNotes = json.optString("body").trim()
                    val htmlUrl = sanitizeGitHubUrl(json.optString("html_url")) ?: GITHUB_RELEASES_URL
                    val apkAssetUrl = extractApkDownloadUrl(json.optJSONArray("assets"))

                    val cleanLatest = normalizeVersionLabel(tagName)
                    if (isNewerVersion(currentVersion, tagName)) {
                        UpdateState.UpdateAvailable(
                            currentVersion = normalizeVersionLabel(currentVersion),
                            latestVersion = cleanLatest,
                            releaseName = releaseName,
                            releaseNotes = releaseNotes,
                            releaseUrl = htmlUrl,
                            assetDownloadUrl = apkAssetUrl,
                        )
                    } else {
                        UpdateState.UpToDate(
                            currentVersion = normalizeVersionLabel(currentVersion),
                            latestVersion = cleanLatest,
                        )
                    }
                }

                HttpURLConnection.HTTP_NOT_FOUND -> {
                    val tagsResult = httpGet(TAGS_API)
                    if (tagsResult.code == HttpURLConnection.HTTP_OK) {
                        val tags = JSONArray(tagsResult.body)
                        if (tags.length() > 0) {
                            val tagObj = tags.optJSONObject(0)
                            val tagName = tagObj?.optString("name").orEmpty().trim()
                            if (tagName.isNotBlank()) {
                                val cleanLatest = normalizeVersionLabel(tagName)
                                return@withContext if (isNewerVersion(currentVersion, tagName)) {
                                    UpdateState.UpdateAvailable(
                                        currentVersion = normalizeVersionLabel(currentVersion),
                                        latestVersion = cleanLatest,
                                        releaseName = "v$cleanLatest",
                                        releaseNotes = "",
                                        releaseUrl = "$GITHUB_REPO_URL/releases/tag/$tagName",
                                        assetDownloadUrl = null,
                                    )
                                } else {
                                    UpdateState.UpToDate(
                                        currentVersion = normalizeVersionLabel(currentVersion),
                                        latestVersion = cleanLatest,
                                    )
                                }
                            }
                        }
                    }
                    UpdateState.NoReleasesYet(normalizeVersionLabel(currentVersion))
                }

                else -> {
                    UpdateState.Error(
                        currentVersion = normalizeVersionLabel(currentVersion),
                        details = "HTTP ${latestResult.code}",
                    )
                }
            }
        } catch (e: Exception) {
            UpdateState.Error(
                currentVersion = normalizeVersionLabel(currentVersion),
                details = e.localizedMessage?.take(120).orEmpty(),
            )
        }
    }

    private fun extractApkDownloadUrl(assets: JSONArray?): String? {
        if (assets == null) return null
        for (i in 0 until assets.length()) {
            val asset = assets.optJSONObject(i) ?: continue
            val name = asset.optString("name").lowercase()
            if (name.endsWith(".apk")) {
                val url = sanitizeGitHubUrl(asset.optString("browser_download_url"))
                if (url != null) return url
            }
        }
        return null
    }

    private fun sanitizeGitHubUrl(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        return if (com.example.core.security.BrowserSecurity.isAllowedGitHubHost(trimmed)) {
            trimmed
        } else {
            null
        }
    }

    private fun normalizeVersionLabel(raw: String): String =
        raw.trim().removePrefix("v").removePrefix("V").ifBlank { "1.2" }

    internal fun isNewerVersion(currentRaw: String, candidateRaw: String): Boolean {
        val currentParts = parseNumericParts(currentRaw)
        val candidateParts = parseNumericParts(candidateRaw)
        if (candidateParts.isEmpty()) return false
        val maxLen = maxOf(currentParts.size, candidateParts.size)
        for (i in 0 until maxLen) {
            val cur = currentParts.getOrElse(i) { 0 }
            val cand = candidateParts.getOrElse(i) { 0 }
            if (cand > cur) return true
            if (cand < cur) return false
        }
        return false
    }

    private fun parseNumericParts(raw: String): List<Int> {
        val cleaned = normalizeVersionLabel(raw)
        val core = cleaned.substringBefore('-').substringBefore('+')
        return core.split('.')
            .mapNotNull { segment -> segment.filter { it.isDigit() }.toIntOrNull() }
    }

    private data class HttpResult(val code: Int, val body: String)

    private const val MAX_REDIRECT_HOPS = 5

    private fun httpGet(initialUrl: String): HttpResult {
        var currentUrl = initialUrl
        repeat(MAX_REDIRECT_HOPS + 1) {
            if (!com.example.core.security.BrowserSecurity.isAllowedGitHubHost(currentUrl)) {
                return HttpResult(code = HttpURLConnection.HTTP_FORBIDDEN, body = "")
            }
            val connection = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                instanceFollowRedirects = false
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "EugeneW-Browser-Android/${currentVersionName}")
            }
            try {
                val code = connection.responseCode
                if (code in listOf(
                        HttpURLConnection.HTTP_MOVED_PERM,
                        HttpURLConnection.HTTP_MOVED_TEMP,
                        HttpURLConnection.HTTP_SEE_OTHER,
                        307,
                        308,
                    )
                ) {
                    val location = connection.getHeaderField("Location")?.trim().orEmpty()
                    if (location.isEmpty() || !com.example.core.security.BrowserSecurity.isAllowedGitHubHost(location)) {
                        return HttpResult(code = HttpURLConnection.HTTP_FORBIDDEN, body = "")
                    }
                    currentUrl = location
                    return@repeat
                }
                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                val body = if (stream != null) {
                    BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
                } else {
                    ""
                }
                return HttpResult(code = code, body = body)
            } finally {
                connection.disconnect()
            }
        }
        return HttpResult(code = HttpURLConnection.HTTP_FORBIDDEN, body = "")
    }
}
