package com.example.core.share

import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.nfc.NdefMessage
import android.nfc.NdefRecord
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.nfc.cardemulation.HostApduService
import android.nfc.tech.IsoDep
import android.nfc.tech.Ndef
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import com.example.core.security.BrowserSecurity
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicInteger

/**
 * In-memory state holder for NFC Host Card Emulation (Type 4 Tag).
 * Cleared automatically when the NFC share sheet closes so old URLs are never broadcast silently.
 */
object NfcShareState {
    @Volatile
    private var activeNdefFile: ByteArray? = null

    @Volatile
    var activeUrl: String? = null
        private set

    val readCount = AtomicInteger(0)

    @Volatile
    var onTagServedListener: (() -> Unit)? = null

    fun startBroadcasting(url: String) {
        val safeUrl = BrowserSecurity.sanitizeAndUpgradeUrl(url, httpsOnly = false) ?: return
        activeUrl = safeUrl
        activeNdefFile = NearbyShareProtocol.buildType4NdefFile(safeUrl)
        readCount.set(0)
    }

    fun stopBroadcasting() {
        activeUrl = null
        activeNdefFile = null
        onTagServedListener = null
    }

    internal fun currentNdefFile(): ByteArray? = activeNdefFile
}

/**
 * Emulates an NFC Forum Type 4 Tag containing an NDEF URI record (`D2760000850101`).
 * Works on modern Android (including Android 14/15/Poco F6 where Android Beam was removed).
 * Any NFC-capable Android or iPhone tapping the sender's back reads the shared URL directly.
 */
class NfcLinkHostApduService : HostApduService() {
    private enum class SelectedFile { NONE, CC, NDEF }

    private var selectedFile = SelectedFile.NONE

    override fun processCommandApdu(commandApdu: ByteArray?, extras: Bundle?): ByteArray {
        val cmd = commandApdu ?: return NearbyShareProtocol.SW_INS_NOT_SUPPORTED
        val ndefFile = NfcShareState.currentNdefFile() ?: return NearbyShareProtocol.SW_FILE_NOT_FOUND

        // SELECT NDEF Application AID
        if (NearbyShareProtocol.startsWithBytes(cmd, NearbyShareProtocol.SELECT_NDEF_AID)) {
            selectedFile = SelectedFile.NONE
            return NearbyShareProtocol.SW_OK
        }

        // SELECT Capability Container (E103)
        if (NearbyShareProtocol.startsWithBytes(cmd, NearbyShareProtocol.SELECT_CC_FILE)) {
            selectedFile = SelectedFile.CC
            return NearbyShareProtocol.SW_OK
        }

        // SELECT NDEF File (E104)
        if (NearbyShareProtocol.startsWithBytes(cmd, NearbyShareProtocol.SELECT_NDEF_FILE)) {
            selectedFile = SelectedFile.NDEF
            return NearbyShareProtocol.SW_OK
        }

        // READ BINARY (00 B0 P1 P2 Le)
        if (cmd.size >= 5 && cmd[0] == 0x00.toByte() && cmd[1] == 0xB0.toByte()) {
            return when (selectedFile) {
                SelectedFile.CC -> NearbyShareProtocol.handleReadBinary(
                    NearbyShareProtocol.TYPE_4_CC_FILE,
                    cmd,
                )
                SelectedFile.NDEF -> {
                    val response = NearbyShareProtocol.handleReadBinary(ndefFile, cmd)
                    if (response.size >= 2 &&
                        response[response.size - 2] == NearbyShareProtocol.SW_OK[0] &&
                        response[response.size - 1] == NearbyShareProtocol.SW_OK[1]
                    ) {
                        val offset = ((cmd[2].toInt() and 0xFF) shl 8) or (cmd[3].toInt() and 0xFF)
                        val bytesRead = response.size - 2
                        if (offset + bytesRead >= ndefFile.size) {
                            NfcShareState.readCount.incrementAndGet()
                            val listener = NfcShareState.onTagServedListener
                            if (listener != null) {
                                Handler(Looper.getMainLooper()).post { listener.invoke() }
                            }
                        }
                    }
                    response
                }
                SelectedFile.NONE -> NearbyShareProtocol.SW_FILE_NOT_FOUND
            }
        }

        return NearbyShareProtocol.SW_INS_NOT_SUPPORTED
    }

    override fun onDeactivated(reason: Int) {
        selectedFile = SelectedFile.NONE
    }
}

data class NfcDeviceCapability(
    val hasNfcHardware: Boolean,
    val hasHceSupport: Boolean,
    val isEnabled: Boolean,
)

object NfcNearbyHelper {
    fun getCapability(context: Context): NfcDeviceCapability {
        return try {
            val pm = context.packageManager
            val hasNfc = pm.hasSystemFeature(PackageManager.FEATURE_NFC)
            val hasHce = pm.hasSystemFeature(PackageManager.FEATURE_NFC_HOST_CARD_EMULATION)
            val adapter = NfcAdapter.getDefaultAdapter(context)
            NfcDeviceCapability(
                hasNfcHardware = hasNfc && adapter != null,
                hasHceSupport = hasHce,
                isEnabled = adapter?.isEnabled == true,
            )
        } catch (_: Throwable) {
            NfcDeviceCapability(hasNfcHardware = false, hasHceSupport = false, isEnabled = false)
        }
    }

    fun enableReaderMode(
        activity: Activity,
        onUrlReceived: (String) -> Unit,
    ): Boolean {
        val adapter = try {
            NfcAdapter.getDefaultAdapter(activity)
        } catch (_: Throwable) {
            null
        } ?: return false
        val enabled = try {
            adapter.isEnabled
        } catch (_: Throwable) {
            false
        }
        if (!enabled) return false
        val flags = NfcAdapter.FLAG_READER_NFC_A or
            NfcAdapter.FLAG_READER_NFC_B or
            NfcAdapter.FLAG_READER_NFC_F or
            NfcAdapter.FLAG_READER_NFC_V
        return try {
            adapter.enableReaderMode(
                activity,
                { tag ->
                    val url = readUrlFromTag(tag) ?: return@enableReaderMode
                    val safe = BrowserSecurity.sanitizeAndUpgradeUrl(url, httpsOnly = false)
                        ?: return@enableReaderMode
                    activity.runOnUiThread { onUrlReceived(safe) }
                },
                flags,
                null,
            )
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun disableReaderMode(activity: Activity) {
        try {
            NfcAdapter.getDefaultAdapter(activity)?.disableReaderMode(activity)
        } catch (_: Throwable) {
        }
    }

    private fun readUrlFromTag(tag: Tag): String? {
        // 1. Try standard Android NDEF reader first
        try {
            val ndef = Ndef.get(tag)
            if (ndef != null) {
                ndef.use {
                    it.connect()
                    val msg: NdefMessage? = it.ndefMessage ?: it.cachedNdefMessage
                    val url = msg?.records?.firstNotNullOfOrNull(::extractUrlFromRecord)
                    if (!url.isNullOrBlank()) return url
                }
            }
        } catch (_: Throwable) {
        }

        // 2. Fallback: raw ISO-DEP Type 4 Tag read (reliable for phone-to-phone HCE!)
        return try {
            val isoDep = IsoDep.get(tag) ?: return null
            isoDep.use {
                it.timeout = 2500
                it.connect()
                if (!isOk(it.transceive(NearbyShareProtocol.SELECT_NDEF_AID))) return null
                if (!isOk(it.transceive(NearbyShareProtocol.SELECT_NDEF_FILE))) return null
                val lenResp = it.transceive(byteArrayOf(0x00, 0xB0.toByte(), 0x00, 0x00, 0x02))
                if (!isOk(lenResp) || lenResp.size < 4) return null
                val ndefLen = ((lenResp[0].toInt() and 0xFF) shl 8) or (lenResp[1].toInt() and 0xFF)
                if (ndefLen !in 1..NearbyShareProtocol.MAX_URL_BYTES) return null

                val buffer = ByteArray(ndefLen)
                var offset = 0
                while (offset < ndefLen) {
                    val fileOffset = offset + 2
                    val chunkLen = minOf(200, ndefLen - offset)
                    val readCmd = byteArrayOf(
                        0x00,
                        0xB0.toByte(),
                        ((fileOffset ushr 8) and 0xFF).toByte(),
                        (fileOffset and 0xFF).toByte(),
                        chunkLen.toByte(),
                    )
                    val chunk = it.transceive(readCmd)
                    if (!isOk(chunk) || chunk.size <= 2) return null
                    val dataBytes = chunk.size - 2
                    System.arraycopy(chunk, 0, buffer, offset, minOf(dataBytes, ndefLen - offset))
                    offset += dataBytes
                }
                NearbyShareProtocol.parseNdefUriMessage(buffer)
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun extractUrlFromRecord(record: NdefRecord): String? {
        if (record.tnf == NdefRecord.TNF_WELL_KNOWN && record.type.contentEquals(NdefRecord.RTD_URI)) {
            return NearbyShareProtocol.decodeUriRecordPayload(record.payload)
        }
        if (record.tnf == NdefRecord.TNF_ABSOLUTE_URI) {
            return String(record.payload, StandardCharsets.UTF_8)
        }
        return null
    }

    private fun isOk(resp: ByteArray): Boolean =
        resp.size >= 2 &&
            resp[resp.size - 2] == NearbyShareProtocol.SW_OK[0] &&
            resp[resp.size - 1] == NearbyShareProtocol.SW_OK[1]
}
