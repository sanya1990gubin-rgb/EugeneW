package com.example.core.media

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import android.webkit.CookieManager
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.FileProvider
import com.example.core.security.BrowserSecurity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.util.Locale

data class ImageFormat(
    val mimeType: String,
    val extension: String,
    val badge: String,
)

sealed class ImageDownloadResult {
    data class Success(
        val uri: Uri,
        val fileName: String,
        val mimeType: String,
        val sizeBytes: Long,
        val sourceUrl: String,
    ) : ImageDownloadResult()

    data class Error(val message: String) : ImageDownloadResult()
}

private data class FetchedImageBytes(
    val bytes: ByteArray,
    val contentType: String?,
    val resolvedUrl: String,
)

object ImageDownloader {

    private const val MAX_IMAGE_BYTES = 25 * 1024 * 1024 // 25 MB
    private const val CONNECT_TIMEOUT_MS = 12_000
    private const val READ_TIMEOUT_MS = 20_000
    private const val MAX_REDIRECTS = 5
    private const val GALLERY_SUBDIR = "EugeneW"
    private const val SHARE_CACHE_SUBDIR = "shared_images"

    private val DATA_IMAGE_REGEX = Regex(
        pattern = "^data:image/(jpeg|jpg|png|webp|gif|bmp|avif|svg\\+xml)(?:;[^,]*)?;base64,",
        option = RegexOption.IGNORE_CASE,
    )

    private val DEFAULT_FORMAT = ImageFormat(
        mimeType = "image/jpeg",
        extension = "jpg",
        badge = "JPG",
    )

    /**
     * JS-скрипт для безопасного извлечения уникальных изображений со страницы
     * (используется через `evaluateJavascript`, без `addJavascriptInterface`).
     */
    const val EXTRACT_PAGE_IMAGES_JS: String = """
        (function() {
            try {
                var seen = {};
                var out = [];
                function add(raw) {
                    if (!raw || typeof raw !== 'string') return;
                    var s = raw.trim();
                    if (!s) return;
                    if (s.indexOf('data:image/') === 0) {
                        if (s.length > 200 && s.length < 400000 && !seen[s]) {
                            seen[s] = true;
                            out.push(s);
                        }
                        return;
                    }
                    try {
                        var u = new URL(s, location.href).href;
                        if ((u.indexOf('https://') === 0 || u.indexOf('http://') === 0) && !seen[u]) {
                            seen[u] = true;
                            out.push(u);
                        }
                    } catch (e) {}
                }
                var og = document.querySelector('meta[property="og:image"], meta[name="twitter:image"]');
                if (og) add(og.getAttribute('content'));
                var imgs = document.querySelectorAll('img');
                for (var i = 0; i < imgs.length && out.length < 80; i++) {
                    var img = imgs[i];
                    var w = img.naturalWidth || img.width || 0;
                    var h = img.naturalHeight || img.height || 0;
                    if (w > 0 && h > 0 && (w < 48 || h < 48)) continue;
                    var candidate = img.currentSrc || img.getAttribute('src') || img.getAttribute('data-src') || img.getAttribute('data-original') || img.getAttribute('data-lazy-src');
                    add(candidate);
                }
                var sources = document.querySelectorAll('picture source[srcset]');
                for (var j = 0; j < sources.length && out.length < 80; j++) {
                    var ss = sources[j].getAttribute('srcset') || '';
                    var parts = ss.split(',');
                    var best = parts[parts.length - 1];
                    if (best) add(best.trim().split(/\s+/)[0]);
                }
                var bgEls = document.querySelectorAll('[style*="background-image"]');
                for (var k = 0; k < bgEls.length && out.length < 80; k++) {
                    var st = bgEls[k].getAttribute('style') || '';
                    var m = st.match(/url\(['"]?([^'")]+)['"]?\)/i);
                    if (m && m[1]) add(m[1]);
                }
                return JSON.stringify(out);
            } catch (e) {
                return '[]';
            }
        })();
    """

    fun isDataImageUrl(raw: String?): Boolean {
        if (raw.isNullOrBlank()) return false
        return DATA_IMAGE_REGEX.containsMatchIn(raw.trim())
    }

    fun isSupportedImageSource(raw: String?): Boolean {
        if (raw.isNullOrBlank()) return false
        val trimmed = raw.trim()
        if (isDataImageUrl(trimmed)) return true
        return BrowserSecurity.isSafeWebUrl(trimmed)
    }

    /**
     * Извлекает ссылку на оригинал фото в высоком качестве из обёрток Google Images (`imgres?imgurl=...`)
     * и Яндекс Картинок (`img_url=...`).
     */
    fun extractGoogleFullResUrl(linkUrl: String?, imgSrc: String?): String? {
        if (!linkUrl.isNullOrBlank()) {
            val extracted = extractQueryParam(linkUrl, "imgurl")
                ?: extractQueryParam(linkUrl, "img_url")
                ?: extractQueryParam(linkUrl, "mediaurl")
            if (!extracted.isNullOrBlank() && BrowserSecurity.isSafeWebUrl(extracted)) {
                return extracted
            }
        }
        return imgSrc?.takeIf { isSupportedImageSource(it) }
    }

    private fun extractQueryParam(urlString: String, paramName: String): String? {
        val qIdx = urlString.indexOf('?')
        if (qIdx < 0 || qIdx == urlString.lastIndex) return null
        val fragmentIdx = urlString.indexOf('#', qIdx)
        val query = if (fragmentIdx > qIdx) {
            urlString.substring(qIdx + 1, fragmentIdx)
        } else {
            urlString.substring(qIdx + 1)
        }
        val targetPrefix = "$paramName="
        for (pair in query.split('&')) {
            if (pair.startsWith(targetPrefix, ignoreCase = true)) {
                val rawValue = pair.substring(targetPrefix.length)
                if (rawValue.isBlank()) return null
                return try {
                    URLDecoder.decode(rawValue, "UTF-8")
                } catch (_: Exception) {
                    null
                }
            }
        }
        return null
    }

    fun sniffImageFormat(
        bytes: ByteArray?,
        contentType: String?,
        sourceUrl: String?,
    ): ImageFormat {
        // 1. Magic bytes (самый надёжный способ для Google Images без расширения в URL)
        if (bytes != null && bytes.size >= 12) {
            when {
                bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() && bytes[2] == 0xFF.toByte() ->
                    return ImageFormat("image/jpeg", "jpg", "JPG")
                bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() &&
                    bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte() ->
                    return ImageFormat("image/png", "png", "PNG")
                bytes[0] == 0x47.toByte() && bytes[1] == 0x49.toByte() &&
                    bytes[2] == 0x46.toByte() && bytes[3] == 0x38.toByte() ->
                    return ImageFormat("image/gif", "gif", "GIF")
                bytes[0] == 0x52.toByte() && bytes[1] == 0x49.toByte() &&
                    bytes[2] == 0x46.toByte() && bytes[3] == 0x46.toByte() &&
                    bytes[8] == 0x57.toByte() && bytes[9] == 0x45.toByte() &&
                    bytes[10] == 0x42.toByte() && bytes[11] == 0x50.toByte() ->
                    return ImageFormat("image/webp", "webp", "WEBP")
                bytes[0] == 0x42.toByte() && bytes[1] == 0x4D.toByte() ->
                    return ImageFormat("image/bmp", "bmp", "BMP")
                bytes[4] == 0x66.toByte() && bytes[5] == 0x74.toByte() &&
                    bytes[6] == 0x79.toByte() && bytes[7] == 0x70.toByte() &&
                    bytes[8] == 0x61.toByte() && bytes[9] == 0x76.toByte() &&
                    bytes[10] == 0x69.toByte() ->
                    return ImageFormat("image/avif", "avif", "AVIF")
            }
        }

        // 2. Content-Type или data:image/<type>
        val rawMime = when {
            !contentType.isNullOrBlank() -> contentType.substringBefore(';').trim().lowercase(Locale.ROOT)
            !sourceUrl.isNullOrBlank() && sourceUrl.startsWith("data:image/", ignoreCase = true) ->
                sourceUrl.substringAfter("data:").substringBefore(';').substringBefore(',').trim().lowercase(Locale.ROOT)
            else -> ""
        }
        formatFromMime(rawMime)?.let { return it }

        // 3. Расширение из URL
        if (!sourceUrl.isNullOrBlank() && !isDataImageUrl(sourceUrl)) {
            val cleanPath = sourceUrl.substringBefore('?').substringBefore('#').lowercase(Locale.ROOT)
            val ext = cleanPath.substringAfterLast('/', "").substringAfterLast('.', "")
            when (ext) {
                "jpg", "jpeg" -> return ImageFormat("image/jpeg", "jpg", "JPG")
                "png" -> return ImageFormat("image/png", "png", "PNG")
                "webp" -> return ImageFormat("image/webp", "webp", "WEBP")
                "gif" -> return ImageFormat("image/gif", "gif", "GIF")
                "bmp" -> return ImageFormat("image/bmp", "bmp", "BMP")
                "avif" -> return ImageFormat("image/avif", "avif", "AVIF")
                "svg" -> return ImageFormat("image/svg+xml", "svg", "SVG")
            }
        }

        return DEFAULT_FORMAT
    }

    private fun formatFromMime(mime: String): ImageFormat? = when (mime) {
        "image/jpeg", "image/jpg", "image/pjpeg" -> ImageFormat("image/jpeg", "jpg", "JPG")
        "image/png" -> ImageFormat("image/png", "png", "PNG")
        "image/webp" -> ImageFormat("image/webp", "webp", "WEBP")
        "image/gif" -> ImageFormat("image/gif", "gif", "GIF")
        "image/bmp", "image/x-ms-bmp" -> ImageFormat("image/bmp", "bmp", "BMP")
        "image/avif" -> ImageFormat("image/avif", "avif", "AVIF")
        "image/svg+xml" -> ImageFormat("image/svg+xml", "svg", "SVG")
        else -> null
    }

    fun extractHostLabel(imageUrl: String): String {
        if (isDataImageUrl(imageUrl)) return "Встроенное фото"
        return try {
            val host = URL(imageUrl).host.orEmpty()
            host.removePrefix("www.").ifBlank { "Фото" }
        } catch (_: Exception) {
            "Фото"
        }
    }

    fun buildImageFileName(
        sourceUrl: String,
        format: ImageFormat,
        timestampMs: Long = System.currentTimeMillis(),
    ): String {
        val rawStem = if (isDataImageUrl(sourceUrl)) {
            "eugenew_photo_$timestampMs"
        } else {
            val pathPart = sourceUrl.substringBefore('?').substringBefore('#').substringAfterLast('/', "")
            val decoded = try {
                URLDecoder.decode(pathPart, "UTF-8")
            } catch (_: Exception) {
                pathPart
            }
            val withoutExt = decoded.substringBeforeLast('.')
            val cleaned = withoutExt
                .replace(Regex("[^A-Za-zА-Яа-яЁё0-9._-]"), "_")
                .trim('_', '.', '-')
                .take(48)
            if (cleaned.length < 3 || cleaned.equals("images", ignoreCase = true) || cleaned.equals("img", ignoreCase = true)) {
                "eugenew_photo_$timestampMs"
            } else {
                cleaned
            }
        }
        return BrowserSecurity.sanitizeFileName("$rawStem.${format.extension}")
    }

    fun parseExtractedImagesJson(rawJson: String?): List<String> {
        if (rawJson.isNullOrBlank() || rawJson == "null") return emptyList()
        val trimmed = rawJson.trim()
        val arrayText = if (trimmed.length >= 2 && trimmed.first() == '"' && trimmed.last() == '"') {
            unescapeJsonString(trimmed.substring(1, trimmed.length - 1))
        } else {
            trimmed
        }
        if (!arrayText.startsWith("[") || !arrayText.endsWith("]")) return emptyList()
        val items = parseJsonStringArray(arrayText)
        return items.asSequence()
            .map { it.trim() }
            .filter { isSupportedImageSource(it) }
            .distinct()
            .toList()
    }

    private fun parseJsonStringArray(arrayText: String): List<String> {
        val result = ArrayList<String>()
        var i = 1 // skip '['
        val end = arrayText.length - 1
        while (i < end) {
            while (i < end && (arrayText[i].isWhitespace() || arrayText[i] == ',')) i++
            if (i >= end || arrayText[i] != '"') break
            i++ // skip opening '"'
            val sb = StringBuilder()
            var closed = false
            while (i < end) {
                val ch = arrayText[i++]
                if (ch == '\\' && i < end) {
                    when (val esc = arrayText[i++]) {
                        '"' -> sb.append('"')
                        '\\' -> sb.append('\\')
                        '/' -> sb.append('/')
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> if (i + 4 <= end) {
                            val hex = arrayText.substring(i, i + 4)
                            hex.toIntOrNull(16)?.let { sb.append(it.toChar()) }
                            i += 4
                        }
                        else -> sb.append(esc)
                    }
                } else if (ch == '"') {
                    closed = true
                    break
                } else {
                    sb.append(ch)
                }
            }
            if (closed) result.add(sb.toString())
        }
        return result
    }

    private fun unescapeJsonString(raw: String): String {
        val sb = StringBuilder(raw.length)
        var i = 0
        while (i < raw.length) {
            val ch = raw[i++]
            if (ch == '\\' && i < raw.length) {
                when (val esc = raw[i++]) {
                    '"' -> sb.append('"')
                    '\\' -> sb.append('\\')
                    '/' -> sb.append('/')
                    'b' -> sb.append('\b')
                    'f' -> sb.append('\u000C')
                    'n' -> sb.append('\n')
                    'r' -> sb.append('\r')
                    't' -> sb.append('\t')
                    'u' -> if (i + 4 <= raw.length) {
                        val hex = raw.substring(i, i + 4)
                        hex.toIntOrNull(16)?.let { sb.append(it.toChar()) }
                        i += 4
                    }
                    else -> sb.append(esc)
                }
            } else {
                sb.append(ch)
            }
        }
        return sb.toString()
    }

    /**
     * Загружает изображение в галерею устройства (`Pictures/EugeneW`) через MediaStore без разрешений
     * на хранилище (API 29+). На старых API сохраняет в app-scoped Pictures с FileProvider URI.
     */
    suspend fun saveImageToGallery(
        context: Context,
        imageUrl: String,
        pageUrl: String,
        userAgent: String,
    ): ImageDownloadResult = withContext(Dispatchers.IO) {
        if (!isSupportedImageSource(imageUrl)) {
            return@withContext ImageDownloadResult.Error("Неподдерживаемая ссылка на изображение")
        }
        val fetched = fetchImageBytes(imageUrl, pageUrl, userAgent)
            ?: return@withContext ImageDownloadResult.Error("Не удалось загрузить фото с сайта")

        if (fetched.bytes.isEmpty()) {
            return@withContext ImageDownloadResult.Error("Файл изображения пуст")
        }

        val format = sniffImageFormat(fetched.bytes, fetched.contentType, fetched.resolvedUrl)
        val fileName = buildImageFileName(fetched.resolvedUrl, format)

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, format.mimeType)
                    put(
                        MediaStore.Images.Media.RELATIVE_PATH,
                        "${Environment.DIRECTORY_PICTURES}/$GALLERY_SUBDIR",
                    )
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val itemUri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return@withContext ImageDownloadResult.Error("Не удалось создать файл в галерее")
                try {
                    resolver.openOutputStream(itemUri)?.use { out ->
                        out.write(fetched.bytes)
                    } ?: run {
                        resolver.delete(itemUri, null, null)
                        return@withContext ImageDownloadResult.Error("Не удалось записать изображение")
                    }
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(itemUri, values, null, null)
                    ImageDownloadResult.Success(
                        uri = itemUri,
                        fileName = fileName,
                        mimeType = format.mimeType,
                        sizeBytes = fetched.bytes.size.toLong(),
                        sourceUrl = fetched.resolvedUrl,
                    )
                } catch (e: Exception) {
                    try {
                        resolver.delete(itemUri, null, null)
                    } catch (_: Exception) {
                    }
                    ImageDownloadResult.Error("Ошибка сохранения: ${e.message ?: "неизвестно"}")
                }
            } else {
                val dir = File(
                    context.getExternalFilesDir(Environment.DIRECTORY_PICTURES),
                    GALLERY_SUBDIR,
                ).apply { mkdirs() }
                val file = File(dir, fileName)
                file.writeBytes(fetched.bytes)
                ImageDownloadResult.Success(
                    uri = Uri.fromFile(file),
                    fileName = fileName,
                    mimeType = format.mimeType,
                    sizeBytes = fetched.bytes.size.toLong(),
                    sourceUrl = fetched.resolvedUrl,
                )
            }
        } catch (e: Exception) {
            ImageDownloadResult.Error("Не удалось сохранить фото: ${e.message ?: "ошибка"}")
        }
    }

    /**
     * Сохраняет изображение во временный кеш (`shared_images/`) и возвращает content:// URI
     * через `FileProvider` для безопасной отправки другим приложениям.
     */
    suspend fun prepareShareImageUri(
        context: Context,
        imageUrl: String,
        pageUrl: String,
        userAgent: String,
    ): Pair<Uri, String>? = withContext(Dispatchers.IO) {
        if (!isSupportedImageSource(imageUrl)) return@withContext null
        val fetched = fetchImageBytes(imageUrl, pageUrl, userAgent) ?: return@withContext null
        val format = sniffImageFormat(fetched.bytes, fetched.contentType, fetched.resolvedUrl)
        val fileName = buildImageFileName(fetched.resolvedUrl, format)
        try {
            val cacheFolder = File(context.cacheDir, SHARE_CACHE_SUBDIR).apply { mkdirs() }
            // Чистим старые временные фото, чтобы не раздувать кеш
            val now = System.currentTimeMillis()
            cacheFolder.listFiles()?.forEach { f ->
                if (now - f.lastModified() > 24L * 60L * 60L * 1000L) {
                    f.delete()
                }
            }
            val file = File(cacheFolder, fileName)
            file.writeBytes(fetched.bytes)
            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file,
            )
            contentUri to format.mimeType
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Загружает миниатюру изображения (с cookies и referer, включая `data:image;base64`).
     */
    suspend fun loadPreviewBitmap(
        imageUrl: String,
        pageUrl: String,
        userAgent: String,
        maxDimPx: Int = 720,
    ): ImageBitmap? = withContext(Dispatchers.IO) {
        if (!isSupportedImageSource(imageUrl)) return@withContext null
        val fetched = fetchImageBytes(imageUrl, pageUrl, userAgent) ?: return@withContext null
        decodeScaledBitmap(fetched.bytes, maxDimPx)?.asImageBitmap()
    }

    private fun decodeScaledBitmap(bytes: ByteArray, maxDimPx: Int): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            val w = bounds.outWidth
            val h = bounds.outHeight
            if (w <= 0 || h <= 0) return null
            var sample = 1
            while ((w / sample) > maxDimPx || (h / sample) > maxDimPx) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchImageBytes(
        imageUrl: String,
        pageUrl: String,
        userAgent: String,
    ): FetchedImageBytes? {
        val trimmed = imageUrl.trim()
        if (isDataImageUrl(trimmed)) {
            return decodeDataImage(trimmed)
        }
        if (!BrowserSecurity.isSafeWebUrl(trimmed)) return null

        var currentUrl = trimmed
        val cookieManager = try {
            CookieManager.getInstance()
        } catch (_: Exception) {
            null
        }

        for (hop in 0..MAX_REDIRECTS) {
            var connection: HttpURLConnection? = null
            try {
                connection = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    connectTimeout = CONNECT_TIMEOUT_MS
                    readTimeout = READ_TIMEOUT_MS
                    requestMethod = "GET"
                    setRequestProperty("Accept", "image/avif,image/webp,image/apng,image/*,*/*;q=0.8")
                    if (userAgent.isNotBlank()) {
                        setRequestProperty("User-Agent", userAgent)
                    }
                    if (pageUrl.isNotBlank() && BrowserSecurity.isSafeWebUrl(pageUrl)) {
                        setRequestProperty("Referer", pageUrl)
                    }
                    val cookie = cookieManager?.getCookie(currentUrl)
                        ?.takeIf { it.isNotBlank() }
                        ?: cookieManager?.getCookie(pageUrl)?.takeIf { it.isNotBlank() }
                    if (!cookie.isNullOrBlank()) {
                        setRequestProperty("Cookie", cookie)
                    }
                }
                val code = connection.responseCode
                if (code in 300..399) {
                    val location = connection.getHeaderField("Location") ?: return null
                    val nextUrl = try {
                        URL(URL(currentUrl), location).toString()
                    } catch (_: Exception) {
                        return null
                    }
                    if (!BrowserSecurity.isSafeWebUrl(nextUrl)) return null
                    currentUrl = nextUrl
                    connection.disconnect()
                    continue
                }
                if (code !in 200..299) {
                    return null
                }
                val contentType = connection.contentType
                val declaredLength = connection.contentLengthLong
                if (declaredLength > MAX_IMAGE_BYTES) return null

                val bytes = connection.inputStream.use { input ->
                    val buffer = ByteArrayOutputStream()
                    val chunk = ByteArray(16 * 1024)
                    var total = 0
                    while (true) {
                        val read = input.read(chunk)
                        if (read < 0) break
                        total += read
                        if (total > MAX_IMAGE_BYTES) return null
                        buffer.write(chunk, 0, read)
                    }
                    buffer.toByteArray()
                }
                return FetchedImageBytes(bytes = bytes, contentType = contentType, resolvedUrl = currentUrl)
            } catch (_: Exception) {
                return null
            } finally {
                try {
                    connection?.disconnect()
                } catch (_: Exception) {
                }
            }
        }
        return null
    }

    private fun decodeDataImage(dataUrl: String): FetchedImageBytes? {
        val commaIdx = dataUrl.indexOf(',')
        if (commaIdx <= 0 || commaIdx >= dataUrl.lastIndex) return null
        val header = dataUrl.substring(5, commaIdx) // после "data:"
        val mime = header.substringBefore(';').trim().lowercase(Locale.ROOT)
        val payload = dataUrl.substring(commaIdx + 1)
        if (payload.length > (MAX_IMAGE_BYTES * 4) / 3) return null
        return try {
            val bytes = Base64.decode(payload, Base64.DEFAULT)
            if (bytes.size > MAX_IMAGE_BYTES) return null
            FetchedImageBytes(bytes = bytes, contentType = mime, resolvedUrl = dataUrl)
        } catch (_: Exception) {
            null
        }
    }
}
