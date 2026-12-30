package com.example.features.downloads

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadFileOpenerTest {

    @Test
    fun isApkDownload_detectsByExtensionCaseInsensitive() {
        assertTrue(isApkDownload("app-release.apk", "application/octet-stream"))
        assertTrue(isApkDownload("MyApp.APK ", ""))
        assertTrue(isApkDownload("bundle.apk?version=2", "*/*"))
    }

    @Test
    fun isApkDownload_detectsByMimeTypeWithParameters() {
        assertTrue(isApkDownload("downloaded_file", "application/vnd.android.package-archive"))
        assertTrue(isApkDownload("downloaded_file", "APPLICATION/VND.ANDROID.PACKAGE-ARCHIVE; charset=utf-8"))
    }

    @Test
    fun isApkDownload_returnsFalseForNonApkFiles() {
        assertFalse(isApkDownload("app.apk.zip", "application/zip"))
        assertFalse(isApkDownload("document.pdf", "application/pdf"))
        assertFalse(isApkDownload("photo.jpg", "image/jpeg"))
        assertFalse(isApkDownload("archive.tar.gz", "application/octet-stream"))
    }

    @Test
    fun resolveDownloadMimeType_preservesSpecificMimeType() {
        assertEquals(
            "application/pdf",
            resolveDownloadMimeType("unknown.bin", "Application/PDF; charset=UTF-8") { null },
        )
    }

    @Test
    fun resolveDownloadMimeType_infersFromExtensionWhenGenericOrBlank() {
        assertEquals(
            "application/pdf",
            resolveDownloadMimeType("report.PDF", "application/octet-stream") { null },
        )
        assertEquals(
            "image/jpeg",
            resolveDownloadMimeType("photo.jpg", "") { null },
        )
        assertEquals(
            "application/zip",
            resolveDownloadMimeType("backup.zip", "*/*") { null },
        )
        assertEquals(
            "video/custom",
            resolveDownloadMimeType("clip.xyz", "application/octet-stream") { ext ->
                if (ext == "xyz") "VIDEO/CUSTOM" else null
            },
        )
    }

    @Test
    fun resolveDownloadMimeType_fallsBackToWildcardForUnknownFiles() {
        assertEquals("*/*", resolveDownloadMimeType("noext", "") { null })
        assertEquals("*/*", resolveDownloadMimeType("file.unknownext", "application/octet-stream") { null })
    }
}
