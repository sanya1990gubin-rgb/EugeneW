package com.example.core.data

import com.example.core.security.KeystoreVault
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.atomic.AtomicLong
import javax.crypto.KeyGenerator

class BookmarkRepositoryTest {

    private class FakeBrowserDao : BrowserDao {
        private val nextId = AtomicLong(1L)
        private val bookmarksFlow = MutableStateFlow<List<BookmarkEntity>>(emptyList())
        private val historyFlow = MutableStateFlow<List<HistoryEntity>>(emptyList())
        private val downloadsFlow = MutableStateFlow<List<DownloadEntity>>(emptyList())

        override fun observeHistory(): Flow<List<HistoryEntity>> = historyFlow
        override suspend fun insertHistory(entry: HistoryEntity) {
            historyFlow.value = listOf(entry.copy(id = nextId.getAndIncrement())) + historyFlow.value
        }
        override suspend fun deleteHistoryByUrl(url: String) {
            historyFlow.value = historyFlow.value.filterNot { it.url == url }
        }
        override suspend fun deleteHistoryById(id: Long) {
            historyFlow.value = historyFlow.value.filterNot { it.id == id }
        }
        override suspend fun clearHistory() {
            historyFlow.value = emptyList()
        }

        override fun observeBookmarks(): Flow<List<BookmarkEntity>> = bookmarksFlow
        override suspend fun insertBookmark(bookmark: BookmarkEntity) {
            bookmarksFlow.value = listOf(bookmark.copy(id = nextId.getAndIncrement())) + bookmarksFlow.value
        }
        override suspend fun deleteBookmarkByUrl(url: String) {
            bookmarksFlow.value = bookmarksFlow.value.filterNot { it.url == url }
        }
        override suspend fun deleteBookmarkById(id: Long) {
            bookmarksFlow.value = bookmarksFlow.value.filterNot { it.id == id }
        }

        override fun observeDownloads(): Flow<List<DownloadEntity>> = downloadsFlow
        override suspend fun insertDownload(download: DownloadEntity) {
            downloadsFlow.value = listOf(download.copy(id = nextId.getAndIncrement())) + downloadsFlow.value
        }
        override suspend fun deleteDownloadById(id: Long) {
            downloadsFlow.value = downloadsFlow.value.filterNot { it.id == id }
        }
        override suspend fun clearDownloads() {
            downloadsFlow.value = emptyList()
        }
    }

    @Before
    fun setUp() {
        val kg = KeyGenerator.getInstance("AES")
        kg.init(256)
        KeystoreVault.setTestKeyForTesting(null) // test plaintext fallback in pure JVM
    }

    @After
    fun tearDown() {
        KeystoreVault.setTestKeyForTesting(null)
    }

    @Test
    fun addDeduplicateAndRemoveBookmarksWithTrailingSlashNormalization() = runTest {
        val repo = BrowserRepository(FakeBrowserDao())

        repo.addBookmark("https://example.com/", "Example")
        var items = repo.bookmarks.first()
        assertEquals(1, items.size)
        assertEquals("https://example.com/", items.first().url)
        assertEquals("Example", items.first().title)

        // Adding the same root URL without trailing slash deduplicates cleanly
        repo.addBookmark("https://example.com", "Example Updated")
        items = repo.bookmarks.first()
        assertEquals(1, items.size)
        assertEquals("Example Updated", items.first().title)

        // Removing with trailing slash deletes it
        repo.removeBookmark("https://example.com/")
        assertTrue(repo.bookmarks.first().isEmpty())
    }

    @Test
    fun normalizeBookmarkUrlTrimsRootTrailingSlashOnly() {
        assertEquals("https://example.com", BrowserRepository.normalizeBookmarkUrl("  https://example.com/ "))
        assertEquals("https://example.com/docs/page/", BrowserRepository.normalizeBookmarkUrl("https://example.com/docs/page/"))
    }
}
