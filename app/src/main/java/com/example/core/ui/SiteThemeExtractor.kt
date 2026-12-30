package com.example.core.ui

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb

/**
 * Быстрое извлечение фирменного цвета сайта из `<meta name="theme-color">`
 * или из фавиконки (с защитой контрастности для светлой и тёмной темы).
 */
object SiteThemeExtractor {

    /**
     * Парсит CSS-цвет вида `#rgb`, `#rrggbb`, `#rrggbbaa`, `rgb(r,g,b)` или `rgba(r,g,b,a)`.
     */
    fun parseCssColor(raw: String?): Long? {
        val text = raw?.trim()?.trim('"', '\'')?.lowercase() ?: return null
        if (text.isEmpty() || text == "null" || text == "undefined" || text == "transparent") {
            return null
        }
        return try {
            val argb = when {
                text.startsWith("#") -> {
                    val hex = text.removePrefix("#")
                    when (hex.length) {
                        3 -> {
                            val r = hex[0].toString().repeat(2)
                            val g = hex[1].toString().repeat(2)
                            val b = hex[2].toString().repeat(2)
                            AndroidColor.parseColor("#$r$g$b")
                        }
                        6 -> AndroidColor.parseColor("#$hex")
                        8 -> AndroidColor.parseColor("#${hex.substring(0, 6)}")
                        else -> return null
                    }
                }
                text.startsWith("rgb") -> {
                    val inner = text.substringAfter('(').substringBefore(')')
                    val parts = inner.split(',').mapNotNull { it.trim().toFloatOrNull()?.toInt() }
                    if (parts.size < 3) return null
                    AndroidColor.rgb(
                        parts[0].coerceIn(0, 255),
                        parts[1].coerceIn(0, 255),
                        parts[2].coerceIn(0, 255),
                    )
                }
                else -> return null
            }
            if (isUsableAccent(argb)) {
                (argb.toLong() and 0xFFFFFFFFL)
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Выбирает самый выразительный цвет из фавиконки сайта без тяжёлых зависимостей.
     */
    fun extractFromFavicon(bitmap: Bitmap?): Long? {
        if (bitmap == null || bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) {
            return null
        }
        return try {
            val w = bitmap.width
            val h = bitmap.height
            val stepX = (w / 10).coerceAtLeast(1)
            val stepY = (h / 10).coerceAtLeast(1)
            val hsv = FloatArray(3)
            var bestScore = 0f
            var bestColor = 0
            var y = 0
            while (y < h) {
                var x = 0
                while (x < w) {
                    val pixel = bitmap.getPixel(x, y)
                    val a = AndroidColor.alpha(pixel)
                    if (a >= 160) {
                        AndroidColor.colorToHSV(pixel, hsv)
                        val sat = hsv[1]
                        val valLum = hsv[2]
                        if (sat > 0.18f && valLum in 0.18f..0.95f) {
                            val centerBias = 1f - 0.35f * kotlin.math.abs(valLum - 0.56f)
                            val score = sat * sat * centerBias
                            if (score > bestScore) {
                                bestScore = score
                                bestColor = pixel or (0xFF shl 24)
                            }
                        }
                    }
                    x += stepX
                }
                y += stepY
            }
            if (bestScore > 0.08f) {
                (bestColor.toLong() and 0xFFFFFFFFL)
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun isUsableAccent(argb: Int): Boolean {
        val hsv = FloatArray(3)
        AndroidColor.colorToHSV(argb, hsv)
        // Игнорируем чисто белый/чёрный фон без оттенка
        return hsv[1] >= 0.08f || hsv[2] in 0.18f..0.84f
    }

    /**
     * Мягко адаптирует цвет сайта под текущую тему, чтобы текст и иконки оставались читаемыми.
     */
    fun adaptForTheme(rawArgb: Long?, isDark: Boolean, fallback: Color): Color {
        if (rawArgb == null) return fallback
        val hsv = FloatArray(3)
        AndroidColor.colorToHSV(rawArgb.toInt(), hsv)
        hsv[1] = hsv[1].coerceIn(0.22f, 0.72f)
        hsv[2] = if (isDark) {
            hsv[2].coerceIn(0.58f, 0.88f)
        } else {
            hsv[2].coerceIn(0.30f, 0.58f)
        }
        return Color(AndroidColor.HSVToColor(255, hsv))
    }

    fun toArgbLong(color: Color): Long = color.toArgb().toLong() and 0xFFFFFFFFL

    /** Компактный JS для чтения `<meta name="theme-color">` (без `addJavascriptInterface`). */
    const val EXTRACT_THEME_COLOR_JS: String = """
        (function() {
          try {
            var m = document.querySelector('meta[name="theme-color"]');
            if (m && m.content) return m.content;
            var ms = document.querySelector('meta[name="msapplication-TileColor"]');
            if (ms && ms.content) return ms.content;
            return '';
          } catch (e) { return ''; }
        })();
    """
}
