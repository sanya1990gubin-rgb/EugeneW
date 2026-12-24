package com.example.core.share

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import androidx.core.content.FileProvider
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.io.File
import java.io.FileOutputStream

/**
 * Offline native QR code generator backed by ZXing Core (no network, no extra permissions).
 */
object QrCodeGenerator {
    fun generateQrBitmap(
        content: String,
        sizePx: Int = 720,
        darkColor: Int = Color.parseColor("#111318"),
        lightColor: Int = Color.WHITE,
        marginModules: Int = 2,
    ): Bitmap? {
        val trimmed = content.trim()
        if (trimmed.isEmpty()) return null
        return try {
            val hints = mapOf(
                EncodeHintType.CHARACTER_SET to "UTF-8",
                EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
                EncodeHintType.MARGIN to marginModules,
            )
            val matrix = QRCodeWriter().encode(trimmed, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
            val w = matrix.width
            val h = matrix.height
            val pixels = IntArray(w * h)
            for (y in 0 until h) {
                val offset = y * w
                for (x in 0 until w) {
                    pixels[offset + x] = if (matrix.get(x, y)) darkColor else lightColor
                }
            }
            val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
            bitmap
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Saves the QR bitmap into app cache (`shared_qr/`) and returns a shareable
     * `FileProvider` URI without requesting any storage permissions.
     */
    fun saveQrForSharing(context: Context, bitmap: Bitmap, label: String): Uri? {
        return try {
            val dir = File(context.cacheDir, "shared_qr").apply { mkdirs() }
            val safeName = label.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(32).ifBlank { "link" }
            val file = File(dir, "eugenew_qr_$safeName.png")
            val padded = addQuietCardPadding(bitmap)
            FileOutputStream(file).use { out ->
                padded.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        } catch (_: Throwable) {
            null
        }
    }

    private fun addQuietCardPadding(source: Bitmap): Bitmap {
        val pad = (source.width * 0.08f).toInt().coerceAtLeast(24)
        val out = Bitmap.createBitmap(
            source.width + pad * 2,
            source.height + pad * 2,
            Bitmap.Config.ARGB_8888,
        )
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        canvas.drawRect(0f, 0f, out.width.toFloat(), out.height.toFloat(), paint)
        canvas.drawBitmap(source, pad.toFloat(), pad.toFloat(), null)
        return out
    }

    fun buildShareQrIntent(uri: Uri, url: String): Intent = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_TEXT, url)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
}
