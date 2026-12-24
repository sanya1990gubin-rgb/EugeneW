package com.example

import com.example.core.share.NearbyShareProtocol
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class NearbyShareProtocolTest {

    @Test
    fun rfcommRoundTrip_sendsAckAndDecodesUtf8Url() {
        val url = "https://example.org/path?q=привет&lang=ru"
        val frame = NearbyShareProtocol.encodeFrame(url)
        val out = ByteArrayOutputStream()

        val decoded = NearbyShareProtocol.readFrameAndSendAck(
            input = ByteArrayInputStream(frame),
            output = out,
            httpsOnly = false,
        )

        assertEquals(url, decoded)
        assertArrayEquals(byteArrayOf(NearbyShareProtocol.ACK_BYTE), out.toByteArray())
    }

    @Test
    fun rfcommRoundTrip_writeFrameAndAwaitAck_handlesAckAndNak() {
        val out = ByteArrayOutputStream()
        val ok = NearbyShareProtocol.writeFrameAndAwaitAck(
            output = out,
            input = ByteArrayInputStream(byteArrayOf(NearbyShareProtocol.ACK_BYTE)),
            url = "https://example.com/hello",
        )
        assertTrue(ok)

        val rejected = NearbyShareProtocol.writeFrameAndAwaitAck(
            output = ByteArrayOutputStream(),
            input = ByteArrayInputStream(byteArrayOf(NearbyShareProtocol.NAK_BYTE)),
            url = "https://example.com/hello",
        )
        assertTrue(!rejected)
    }

    @Test
    fun rfcommRejects_badMagic_sendsNak() {
        val frame = NearbyShareProtocol.encodeFrame("https://example.org")
        frame[0] = 'X'.code.toByte()
        val out = ByteArrayOutputStream()

        val decoded = NearbyShareProtocol.readFrameAndSendAck(
            input = ByteArrayInputStream(frame),
            output = out,
        )

        assertNull(decoded)
        assertArrayEquals(byteArrayOf(NearbyShareProtocol.NAK_BYTE), out.toByteArray())
    }

    @Test
    fun rfcommRejects_badVersion_sendsNak() {
        val frame = NearbyShareProtocol.encodeFrame("https://example.org")
        frame[4] = 99
        val out = ByteArrayOutputStream()

        val decoded = NearbyShareProtocol.readFrameAndSendAck(
            input = ByteArrayInputStream(frame),
            output = out,
        )

        assertNull(decoded)
        assertArrayEquals(byteArrayOf(NearbyShareProtocol.NAK_BYTE), out.toByteArray())
    }

    @Test
    fun rfcommRejects_unsafeSchemePayload_sendsNak() {
        val badPayload = "javascript:alert(1)".toByteArray(Charsets.UTF_8)
        val rawFrame = ByteArray(9 + badPayload.size)
        System.arraycopy(NearbyShareProtocol.MAGIC, 0, rawFrame, 0, 4)
        rawFrame[4] = NearbyShareProtocol.VERSION
        rawFrame[5] = 0
        rawFrame[6] = 0
        rawFrame[7] = 0
        rawFrame[8] = badPayload.size.toByte()
        System.arraycopy(badPayload, 0, rawFrame, 9, badPayload.size)

        val out = ByteArrayOutputStream()
        val decoded = NearbyShareProtocol.readFrameAndSendAck(
            input = ByteArrayInputStream(rawFrame),
            output = out,
        )

        assertNull(decoded)
        assertArrayEquals(byteArrayOf(NearbyShareProtocol.NAK_BYTE), out.toByteArray())
    }

    @Test
    fun rfcommRejects_oversizedLengthHeader_sendsNak() {
        val badHeader = byteArrayOf(
            'E'.code.toByte(),
            'W'.code.toByte(),
            'L'.code.toByte(),
            'P'.code.toByte(),
            NearbyShareProtocol.VERSION,
            0x01, 0x00, 0x00, 0x00, // 16 MiB > MAX_URL_BYTES
        )
        val out = ByteArrayOutputStream()

        val decoded = NearbyShareProtocol.readFrameAndSendAck(
            input = ByteArrayInputStream(badHeader),
            output = out,
        )

        assertNull(decoded)
        assertArrayEquals(byteArrayOf(NearbyShareProtocol.NAK_BYTE), out.toByteArray())
    }

    @Test
    fun ndefUri_roundTripsHttpsWwwHttpAndLongUrls() {
        val urls = listOf(
            "https://example.com/article",
            "https://www.example.com/news/2026",
            "http://www.legacy-site.org/index.html",
            "http://plain.example.net/a/b",
            "https://example.com/" + "a".repeat(320) + "?ok=1",
        )

        for (url in urls) {
            val ndef = NearbyShareProtocol.buildNdefUriMessage(url)
            val parsed = NearbyShareProtocol.parseNdefUriMessage(ndef)
            assertEquals("Failed round-trip for length ${url.length}", url, parsed)
        }
    }

    @Test
    fun type4NdefFile_handleReadBinary_slicesAndReturnsSwOk() {
        val url = "https://example.com/nfc-test"
        val file = NearbyShareProtocol.buildType4NdefFile(url)

        val readHeaderCmd = byteArrayOf(0x00, 0xB0.toByte(), 0x00, 0x00, 0x02)
        val headerResp = NearbyShareProtocol.handleReadBinary(file, readHeaderCmd)
        assertEquals(4, headerResp.size)
        val declaredLen = ((headerResp[0].toInt() and 0xFF) shl 8) or (headerResp[1].toInt() and 0xFF)
        assertEquals(file.size - 2, declaredLen)
        assertEquals(0x90.toByte(), headerResp[2])
        assertEquals(0x00.toByte(), headerResp[3])

        val readBodyCmd = byteArrayOf(0x00, 0xB0.toByte(), 0x00, 0x02, declaredLen.toByte())
        val bodyResp = NearbyShareProtocol.handleReadBinary(file, readBodyCmd)
        val ndefBody = bodyResp.copyOfRange(0, bodyResp.size - 2)
        assertEquals(url, NearbyShareProtocol.parseNdefUriMessage(ndefBody))
        assertEquals(0x90.toByte(), bodyResp[bodyResp.size - 2])
        assertEquals(0x00.toByte(), bodyResp[bodyResp.size - 1])
    }

    @Test
    fun type4NdefFile_handleReadBinary_outOfBoundsReturnsErrorStatus() {
        val file = NearbyShareProtocol.buildType4NdefFile("https://example.com")
        val offset = file.size + 10
        val cmd = byteArrayOf(
            0x00, 0xB0.toByte(),
            ((offset ushr 8) and 0xFF).toByte(),
            (offset and 0xFF).toByte(),
            0x04,
        )
        val resp = NearbyShareProtocol.handleReadBinary(file, cmd)
        assertEquals(2, resp.size)
        assertArrayEquals(NearbyShareProtocol.SW_WRONG_PARAMS, resp)
    }

    @Test
    fun encodeFrame_rejectsOversizedUrl() {
        val tooLong = "https://example.com/" + "x".repeat(NearbyShareProtocol.MAX_URL_BYTES + 10)
        val thrown = runCatching { NearbyShareProtocol.encodeFrame(tooLong) }.exceptionOrNull()
        assertNotNull(thrown)
        assertTrue(thrown is IllegalArgumentException)
    }
}
