package com.example.core.share

import com.example.core.security.BrowserSecurity
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.charset.StandardCharsets

/**
 * Pure Kotlin wire protocol for reliable EugeneW link sharing:
 * - Bluetooth RFCOMM frame: `EWLP` (4B) + version=1 (1B) + byteLength (4B big-endian) + UTF-8 URL bytes
 * - Receiver replies with single ACK byte `0x06` on valid safe URL receipt, or `0x15` (NAK) on rejection.
 * - NFC Forum Type 4 Tag NDEF URI encoding/decoding & ISO-DEP APDU state helper.
 */
object NearbyShareProtocol {
    val MAGIC: ByteArray = byteArrayOf('E'.code.toByte(), 'W'.code.toByte(), 'L'.code.toByte(), 'P'.code.toByte())
    const val VERSION: Byte = 1
    const val ACK_BYTE: Byte = 0x06
    const val NAK_BYTE: Byte = 0x15
    const val MAX_URL_BYTES: Int = 8192

    // ---- Bluetooth RFCOMM Framing ----

    fun encodeFrame(url: String, httpsOnly: Boolean = false): ByteArray {
        val safeUrl = BrowserSecurity.sanitizeAndUpgradeUrl(url, httpsOnly = httpsOnly)
            ?: throw IllegalArgumentException("Unsupported or unsafe URL")
        val payload = safeUrl.toByteArray(StandardCharsets.UTF_8)
        require(payload.size in 1..MAX_URL_BYTES) { "URL length out of bounds: ${payload.size}" }

        val out = ByteArray(MAGIC.size + 1 + 4 + payload.size)
        System.arraycopy(MAGIC, 0, out, 0, MAGIC.size)
        out[4] = VERSION
        val len = payload.size
        out[5] = ((len ushr 24) and 0xFF).toByte()
        out[6] = ((len ushr 16) and 0xFF).toByte()
        out[7] = ((len ushr 8) and 0xFF).toByte()
        out[8] = (len and 0xFF).toByte()
        System.arraycopy(payload, 0, out, 9, len)
        return out
    }

    fun writeFrameAndAwaitAck(
        output: OutputStream,
        input: InputStream,
        url: String,
    ): Boolean {
        val frame = encodeFrame(url, httpsOnly = false)
        output.write(frame)
        output.flush()
        val ack = input.read()
        return ack == ACK_BYTE.toInt()
    }

    fun readFrameAndSendAck(
        input: InputStream,
        output: OutputStream,
        httpsOnly: Boolean = false,
    ): String? {
        val dis = DataInputStream(input)
        val header = ByteArray(MAGIC.size)
        dis.readFully(header)
        if (!header.contentEquals(MAGIC)) {
            safeWriteByte(output, NAK_BYTE)
            return null
        }
        val version = dis.readByte()
        if (version != VERSION) {
            safeWriteByte(output, NAK_BYTE)
            return null
        }
        val len = dis.readInt()
        if (len !in 1..MAX_URL_BYTES) {
            safeWriteByte(output, NAK_BYTE)
            return null
        }
        val payload = ByteArray(len)
        dis.readFully(payload)
        val rawUrl = String(payload, StandardCharsets.UTF_8).trim()
        val safeUrl = BrowserSecurity.sanitizeAndUpgradeUrl(rawUrl, httpsOnly = httpsOnly)
        if (safeUrl == null) {
            safeWriteByte(output, NAK_BYTE)
            return null
        }
        safeWriteByte(output, ACK_BYTE)
        return safeUrl
    }

    private fun safeWriteByte(output: OutputStream, b: Byte) {
        try {
            val dos = DataOutputStream(output)
            dos.writeByte(b.toInt())
            dos.flush()
        } catch (_: Exception) {
        }
    }

    // ---- NFC Forum Type 4 Tag NDEF URI Helpers ----

    /**
     * Builds an NDEF Message containing a single Well-Known URI record (`U`).
     * Supports prefix compression for `http://www.` (0x01), `https://www.` (0x02),
     * `http://` (0x03), and `https://` (0x04).
     */
    fun buildNdefUriMessage(url: String): ByteArray {
        val (prefixCode, body) = when {
            url.startsWith("https://www.", ignoreCase = true) -> 0x02.toByte() to url.substring(12)
            url.startsWith("http://www.", ignoreCase = true) -> 0x01.toByte() to url.substring(11)
            url.startsWith("https://", ignoreCase = true) -> 0x04.toByte() to url.substring(8)
            url.startsWith("http://", ignoreCase = true) -> 0x03.toByte() to url.substring(7)
            else -> 0x00.toByte() to url
        }
        val bodyBytes = body.toByteArray(StandardCharsets.UTF_8)
        val payload = ByteArray(1 + bodyBytes.size)
        payload[0] = prefixCode
        System.arraycopy(bodyBytes, 0, payload, 1, bodyBytes.size)

        val isShortRecord = payload.size <= 255
        // MB=1, ME=1, CF=0, SR=(1 if short), IL=0, TNF=0x01 (Well-Known)
        val header = (if (isShortRecord) 0xD1 else 0xC1).toByte()
        val typeLen: Byte = 0x01
        val typeByte: Byte = 0x55 // 'U'

        return if (isShortRecord) {
            val msg = ByteArray(4 + payload.size)
            msg[0] = header
            msg[1] = typeLen
            msg[2] = payload.size.toByte()
            msg[3] = typeByte
            System.arraycopy(payload, 0, msg, 4, payload.size)
            msg
        } else {
            val len = payload.size
            val msg = ByteArray(7 + payload.size)
            msg[0] = header
            msg[1] = typeLen
            msg[2] = ((len ushr 24) and 0xFF).toByte()
            msg[3] = ((len ushr 16) and 0xFF).toByte()
            msg[4] = ((len ushr 8) and 0xFF).toByte()
            msg[5] = (len and 0xFF).toByte()
            msg[6] = typeByte
            System.arraycopy(payload, 0, msg, 7, payload.size)
            msg
        }
    }

    /**
     * Wraps an NDEF Message with the 2-byte big-endian NLEN header used by Type 4 Tag NDEF file (`E104`).
     */
    fun buildType4NdefFile(url: String): ByteArray {
        val ndef = buildNdefUriMessage(url)
        val file = ByteArray(2 + ndef.size)
        file[0] = ((ndef.size ushr 8) and 0xFF).toByte()
        file[1] = (ndef.size and 0xFF).toByte()
        System.arraycopy(ndef, 0, file, 2, ndef.size)
        return file
    }

    /**
     * Parses a Well-Known URI record payload (first byte = URI identifier code) back into a URL string.
     */
    fun decodeUriRecordPayload(payload: ByteArray): String? {
        if (payload.isEmpty()) return null
        val prefix = when (payload[0].toInt() and 0xFF) {
            0x01 -> "http://www."
            0x02 -> "https://www."
            0x03 -> "http://"
            0x04 -> "https://"
            0x00 -> ""
            else -> return null
        }
        val body = String(payload, 1, payload.size - 1, StandardCharsets.UTF_8)
        return prefix + body
    }

    /**
     * Parses an NDEF Well-Known URI message created by [buildNdefUriMessage].
     */
    fun parseNdefUriMessage(message: ByteArray): String? {
        if (message.size < 4) return null
        val flags = message[0].toInt() and 0xFF
        val tnf = flags and 0x07
        if (tnf != 0x01) return null
        val isShort = (flags and 0x10) != 0
        val typeLen = message[1].toInt() and 0xFF
        if (typeLen != 1) return null

        val payloadLen: Int
        val typeIndex: Int
        if (isShort) {
            payloadLen = message[2].toInt() and 0xFF
            typeIndex = 3
        } else {
            if (message.size < 7) return null
            payloadLen = ((message[2].toInt() and 0xFF) shl 24) or
                ((message[3].toInt() and 0xFF) shl 16) or
                ((message[4].toInt() and 0xFF) shl 8) or
                (message[5].toInt() and 0xFF)
            typeIndex = 6
        }
        if (typeIndex >= message.size || message[typeIndex] != 0x55.toByte()) return null
        val payloadStart = typeIndex + 1
        if (payloadStart + payloadLen > message.size) return null
        return decodeUriRecordPayload(message.copyOfRange(payloadStart, payloadStart + payloadLen))
    }

    /** Capability Container (`E103`) for NFC Forum Type 4 Tag v2.0 (read-only NDEF file `E104`). */
    val TYPE_4_CC_FILE: ByteArray = byteArrayOf(
        0x00, 0x0F,       // CCLEN = 15 bytes
        0x20,             // Mapping Version 2.0
        0x00, 0xF6.toByte(), // MLe max R-APDU data size (246)
        0x00, 0xF6.toByte(), // MLc max C-APDU data size (246)
        0x04, 0x06,       // NDEF File Control TLV (T=04, L=06)
        0xE1.toByte(), 0x04, // File Identifier = E104
        0x20, 0x00,       // Max NDEF file size = 8192 bytes
        0x00,             // Read access: granted without security
        0xFF.toByte(),    // Write access: denied (read-only)
    )

    val SELECT_NDEF_AID: ByteArray = byteArrayOf(
        0x00, 0xA4.toByte(), 0x04, 0x00, 0x07,
        0xD2.toByte(), 0x76, 0x00, 0x00, 0x85.toByte(), 0x01, 0x01,
    )

    val SELECT_CC_FILE: ByteArray = byteArrayOf(
        0x00, 0xA4.toByte(), 0x00, 0x0C, 0x02,
        0xE1.toByte(), 0x03,
    )

    val SELECT_NDEF_FILE: ByteArray = byteArrayOf(
        0x00, 0xA4.toByte(), 0x00, 0x0C, 0x02,
        0xE1.toByte(), 0x04,
    )

    val SW_OK: ByteArray = byteArrayOf(0x90.toByte(), 0x00)
    val SW_FILE_NOT_FOUND: ByteArray = byteArrayOf(0x6A, 0x82.toByte())
    val SW_WRONG_PARAMS: ByteArray = byteArrayOf(0x6B, 0x00)
    val SW_INS_NOT_SUPPORTED: ByteArray = byteArrayOf(0x6D, 0x00)

    fun startsWithBytes(target: ByteArray, prefix: ByteArray): Boolean {
        if (target.size < prefix.size) return false
        for (i in prefix.indices) {
            if (target[i] != prefix[i]) return false
        }
        return true
    }

    /** Slices [file] for an ISO-DEP READ BINARY command and appends SW1/SW2. */
    fun handleReadBinary(file: ByteArray, commandApdu: ByteArray): ByteArray {
        if (commandApdu.size < 5) return SW_WRONG_PARAMS
        val offset = ((commandApdu[2].toInt() and 0xFF) shl 8) or (commandApdu[3].toInt() and 0xFF)
        var le = commandApdu[4].toInt() and 0xFF
        if (le == 0) le = 256
        if (offset >= file.size) return SW_WRONG_PARAMS
        val count = minOf(le, file.size - offset)
        val response = ByteArray(count + 2)
        System.arraycopy(file, offset, response, 0, count)
        response[count] = SW_OK[0]
        response[count + 1] = SW_OK[1]
        return response
    }
}
