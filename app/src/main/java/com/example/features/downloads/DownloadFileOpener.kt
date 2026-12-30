package com.example.features.downloads

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.provider.DocumentsContract
import android.webkit.MimeTypeMap
import android.widget.Toast
import com.example.R
import com.example.core.data.DownloadProgressState

internal const val APK_MIME_TYPE = "application/vnd.android.package-archive"
private const val GENERIC_OCTET_STREAM = "application/octet-stream"
private const val EXTERNAL_STORAGE_DOCUMENTS_AUTHORITY = "com.android.externalstorage.documents"
private const val DOWNLOAD_FOLDER_DOC_ID = "primary:Download"

private val EXTENSION_MIME_FALLBACK = mapOf(
    "apk" to APK_MIME_TYPE,
    "pdf" to "application/pdf",
    "zip" to "application/zip",
    "rar" to "application/vnd.rar",
    "7z" to "application/x-7z-compressed",
    "tar" to "application/x-tar",
    "gz" to "application/gzip",
    "txt" to "text/plain",
    "csv" to "text/csv",
    "json" to "application/json",
    "xml" to "application/xml",
    "html" to "text/html",
    "htm" to "text/html",
    "jpg" to "image/jpeg",
    "jpeg" to "image/jpeg",
    "png" to "image/png",
    "webp" to "image/webp",
    "gif" to "image/gif",
    "svg" to "image/svg+xml",
    "bmp" to "image/bmp",
    "mp4" to "video/mp4",
    "mkv" to "video/x-matroska",
    "webm" to "video/webm",
    "mov" to "video/quicktime",
    "mp3" to "audio/mpeg",
    "m4a" to "audio/mp4",
    "ogg" to "audio/ogg",
    "wav" to "audio/wav",
    "flac" to "audio/flac",
    "doc" to "application/msword",
    "docx" to "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
    "xls" to "application/vnd.ms-excel",
    "xlsx" to "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
    "ppt" to "application/vnd.ms-powerpoint",
    "pptx" to "application/vnd.openxmlformats-officedocument.presentationml.presentation",
    "epub" to "application/epub+zip",
)

/**
 * Strips parameters such as `; charset=utf-8` and normalizes casing/whitespace.
 */
internal fun normalizeMimeType(rawMimeType: String): String {
    return rawMimeType.substringBefore(';').trim().lowercase()
}

/**
 * Extracts lowercase extension without dot, or empty string if absent.
 */
internal fun extractFileExtension(fileName: String): String {
    val cleanName = fileName.trim().substringBefore('?').substringBefore('#')
    val lastDot = cleanName.lastIndexOf('.')
    if (lastDot <= 0 || lastDot == cleanName.lastIndex) return ""
    return cleanName.substring(lastDot + 1).lowercase()
}

/**
 * Returns true when the downloaded file is an Android package (APK).
 * APKs are handed off to the standard system file explorer instead of requesting
 * restricted install permissions inside the browser.
 */
internal fun isApkDownload(fileName: String, mimeType: String): Boolean {
    if (normalizeMimeType(mimeType) == APK_MIME_TYPE) return true
    return extractFileExtension(fileName) == "apk"
}

/**
 * Resolves the best MIME type for launching the Android app-chooser sheet.
 */
internal fun resolveDownloadMimeType(
    fileName: String,
    mimeType: String,
    platformMimeResolver: (String) -> String? = ::systemMimeFromExtension,
): String {
    val normalized = normalizeMimeType(mimeType)
    if (normalized.isNotEmpty() && normalized != "*/*" && normalized != GENERIC_OCTET_STREAM) {
        return normalized
    }
    val ext = extractFileExtension(fileName)
    if (ext.isNotEmpty()) {
        val fromPlatform = platformMimeResolver(ext)?.let(::normalizeMimeType)
        if (!fromPlatform.isNullOrEmpty() && fromPlatform != GENERIC_OCTET_STREAM) {
            return fromPlatform
        }
        EXTENSION_MIME_FALLBACK[ext]?.let { return it }
    }
    return "*/*"
}

private fun systemMimeFromExtension(extension: String): String? {
    return try {
        MimeTypeMap.getSingleton()?.getMimeTypeFromExtension(extension)
    } catch (_: Exception) {
        null
    }
}

/**
 * Opens a downloaded item according to its type:
 * - Active or failed downloads show a concise status hint.
 * - APK files open in the standard system Downloads/file explorer so the user can install them there
 *   (no REQUEST_INSTALL_PACKAGES permission required).
 * - All other files open via the Android app chooser (`Intent.createChooser`) with inferred MIME type.
 */
fun openDownloadedFile(
    context: Context,
    systemDownloadId: Long,
    fileName: String,
    mimeType: String,
    progressState: DownloadProgressState?,
) {
    if (progressState?.isActive == true) {
        Toast.makeText(context, R.string.download_wait_until_finished, Toast.LENGTH_SHORT).show()
        return
    }
    if (progressState?.isFailed == true) {
        Toast.makeText(context, R.string.download_failed_cannot_open, Toast.LENGTH_SHORT).show()
        return
    }

    if (isApkDownload(fileName, mimeType)) {
        val opened = openSystemDownloadsExplorer(context, showFallbackToast = false)
        val message = if (opened) {
            context.getString(R.string.download_apk_open_in_explorer, fileName.ifBlank { "APK" })
        } else {
            context.getString(R.string.download_open_explorer_hint)
        }
        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        return
    }

    if (systemDownloadId > 0L) {
        val uri = try {
            val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
            dm?.getUriForDownloadedFile(systemDownloadId)
        } catch (_: Exception) {
            null
        }
        if (uri != null) {
            val resolvedMime = resolveDownloadMimeType(fileName, mimeType)
            val chooserTitle = context.getString(R.string.download_open_with_title)
            val launched = launchWithChooser(context, uri, resolvedMime, chooserTitle) ||
                (resolvedMime != "*/*" && launchWithChooser(context, uri, "*/*", chooserTitle))
            if (launched) return

            Toast.makeText(context, R.string.download_no_app_opening_folder, Toast.LENGTH_SHORT).show()
            openSystemDownloadsExplorer(context)
            return
        }
    }

    Toast.makeText(context, R.string.download_not_found_opening_folder, Toast.LENGTH_SHORT).show()
    openSystemDownloadsExplorer(context)
}

private fun launchWithChooser(
    context: Context,
    uri: android.net.Uri,
    mimeType: String,
    chooserTitle: String,
): Boolean {
    return try {
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooserIntent = Intent.createChooser(viewIntent, chooserTitle).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooserIntent)
        true
    } catch (_: Exception) {
        false
    }
}

/**
 * Opens the standard system Downloads / Files explorer without needing storage permissions.
 * Returns true if an explorer activity was successfully launched.
 */
fun openSystemDownloadsExplorer(
    context: Context,
    showFallbackToast: Boolean = true,
): Boolean {
    try {
        val downloadsIntent = Intent(DownloadManager.ACTION_VIEW_DOWNLOADS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(downloadsIntent)
        return true
    } catch (_: Exception) {
    }

    try {
        val folderUri = DocumentsContract.buildDocumentUri(
            EXTERNAL_STORAGE_DOCUMENTS_AUTHORITY,
            DOWNLOAD_FOLDER_DOC_ID,
        )
        val explorerIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(folderUri, DocumentsContract.Document.MIME_TYPE_DIR)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(explorerIntent)
        return true
    } catch (_: Exception) {
    }

    if (showFallbackToast) {
        Toast.makeText(context, R.string.download_open_explorer_hint, Toast.LENGTH_SHORT).show()
    }
    return false
}
