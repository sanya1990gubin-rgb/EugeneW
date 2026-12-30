package com.example.core.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageDownloaderTest {

    @Test
    fun supportedImageSources_acceptsHttpHttpsAndBase64ImagesOnly() {
        assertTrue(ImageDownloader.isSupportedImageSource("https://example.com/photo.jpg"))
        assertTrue(ImageDownloader.isSupportedImageSource("http://example.com/img?id=1"))
        assertTrue(ImageDownloader.isSupportedImageSource("data:image/jpeg;base64,/9j/4AAQSkZJRg=="))
        assertTrue(ImageDownloader.isSupportedImageSource("data:image/webp;base64,UklGRh4AAABXRUJQ"))
        assertTrue(ImageDownloader.isSupportedImageSource("data:image/png;charset=utf-8;base64,iVBORw0KGgo="))

        assertFalse(ImageDownloader.isSupportedImageSource("javascript:alert(1)"))
        assertFalse(ImageDownloader.isSupportedImageSource("file:///etc/passwd"))
        assertFalse(ImageDownloader.isSupportedImageSource("data:text/html;base64,PHNjcmlwdD4="))
        assertFalse(ImageDownloader.isSupportedImageSource(""))
    }

    @Test
    fun extractGoogleFullResUrl_extractsOriginalFromGoogleAndYandexWrappers() {
        val googleWrap = "https://www.google.com/imgres?imgurl=https%3A%2F%2Fcdn.example.org%2Ffull_cat.jpg&imgrefurl=https%3A%2F%2Fexample.org&w=1920&h=1080"
        val thumb = "https://encrypted-tbn0.gstatic.com/images?q=tbn:ANd9GcQ123"
        assertEquals(
            "https://cdn.example.org/full_cat.jpg",
            ImageDownloader.extractGoogleFullResUrl(googleWrap, thumb),
        )

        val yandexWrap = "https://yandex.ru/images/search?img_url=https%3A%2F%2Fimg.example.net%2Fpic.png&text=cat"
        assertEquals(
            "https://img.example.net/pic.png",
            ImageDownloader.extractGoogleFullResUrl(yandexWrap, thumb),
        )

        // Falls back to thumbnail when link is not an image wrapper
        assertEquals(
            thumb,
            ImageDownloader.extractGoogleFullResUrl("https://example.com/article", thumb),
        )

        // Rejects unsafe imgurl scheme
        val evilWrap = "https://www.google.com/imgres?imgurl=javascript%3Aalert(1)"
        assertEquals(thumb, ImageDownloader.extractGoogleFullResUrl(evilWrap, thumb))
        assertNull(ImageDownloader.extractGoogleFullResUrl(evilWrap, null))
    }

    @Test
    fun sniffImageFormat_detectsMagicBytesAndHeadersAndFallbacks() {
        val pngBytes = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0)
        assertEquals("png", ImageDownloader.sniffImageFormat(pngBytes, "application/octet-stream", "https://encrypted-tbn0.gstatic.com/images?q=1").extension)

        val jpgBytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0, 0, 0, 0, 0, 0, 0, 0)
        assertEquals("jpg", ImageDownloader.sniffImageFormat(jpgBytes, null, "https://example.com/noext").extension)

        val webpBytes = byteArrayOf(0x52, 0x49, 0x46, 0x46, 0, 0, 0, 0, 0x57, 0x45, 0x42, 0x50)
        assertEquals("webp", ImageDownloader.sniffImageFormat(webpBytes, null, "https://example.com/pic").extension)

        assertEquals("gif", ImageDownloader.sniffImageFormat(null, "image/gif; charset=binary", "https://example.com/a").extension)
        assertEquals("png", ImageDownloader.sniffImageFormat(null, null, "data:image/png;base64,AAAA").extension)
        assertEquals("webp", ImageDownloader.sniffImageFormat(null, null, "https://example.com/photo.webp?size=lg").extension)
        assertEquals("jpg", ImageDownloader.sniffImageFormat(null, null, "https://encrypted-tbn0.gstatic.com/images?q=tbn").extension)
    }

    @Test
    fun buildImageFileName_usesTimestampForGenericOrDataImages() {
        val jpg = ImageFormat("image/jpeg", "jpg", "JPG")
        assertEquals(
            "eugenew_photo_12345.jpg",
            ImageDownloader.buildImageFileName("https://encrypted-tbn0.gstatic.com/images?q=tbn:123", jpg, 12345L),
        )
        assertEquals(
            "eugenew_photo_999.jpg",
            ImageDownloader.buildImageFileName("data:image/jpeg;base64,/9j/4A==", jpg, 999L),
        )
        assertEquals(
            "sunset_beach.jpg",
            ImageDownloader.buildImageFileName("https://example.com/gallery/sunset_beach.jpeg?download=1", jpg, 999L),
        )
    }

    @Test
    fun parseExtractedImagesJson_filtersUnsafeEntries() {
        val raw = "\"[\\\"https://example.com/a.jpg\\\",\\\"javascript:alert(1)\\\",\\\"data:image/png;base64,AAAA\\\",\\\"file:///x\\\"]\""
        val list = ImageDownloader.parseExtractedImagesJson(raw)
        assertEquals(
            listOf("https://example.com/a.jpg", "data:image/png;base64,AAAA"),
            list,
        )
    }
}
