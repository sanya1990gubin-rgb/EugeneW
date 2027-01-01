package com.example.features.browser

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.TextDecrease
import androidx.compose.material.icons.rounded.TextIncrease
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.model.AnimationMode
import com.example.core.motion.LocalEffectiveAnimationMode
import com.example.core.motion.MotionProfile
import org.json.JSONObject
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

data class ReaderArticle(
    val title: String,
    val byline: String,
    val domain: String,
    val sourceUrl: String,
    val blocks: List<ReaderBlock>,
) {
    val estimatedMinutes: Int
        get() {
            val words = blocks.sumOf { it.text.split(Regex("\\s+")).count { w -> w.isNotBlank() } }
            return (words / 180).coerceAtLeast(1)
        }
}

data class ReaderBlock(
    val isHeading: Boolean,
    val text: String,
)

enum class ReaderSurface(val label: String) {
    PAPER("Светлая"),
    SEPIA("Серая"),
    NIGHT("Тёмная"),
}

private data class ReaderDustParticle(
    val startX: Float,
    val startY: Float,
    val angle: Float,
    val speed: Float,
    val radius: Float,
)

/**
 * №4 «Режим чтения»: баннеры и боковые меню рассыпаются на точки,
 * а текст плавно собирается по центру с выбором фона и кегля.
 */
@Composable
fun ReaderModeOverlay(
    article: ReaderArticle,
    accentColor: Color,
    onClipText: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val animationMode = LocalEffectiveAnimationMode.current
    var surface by remember { mutableStateOf(ReaderSurface.PAPER) }
    var fontScale by remember { mutableFloatStateOf(1f) }
    val enterProgress = remember(article.sourceUrl) {
        Animatable(if (animationMode == AnimationMode.OFF) 1f else 0f)
    }

    val dustParticles = remember(article.sourceUrl) {
        val rng = Random(article.sourceUrl.hashCode())
        List(56) { idx ->
            val onEdgeBand = idx % 3 != 0
            val x = if (onEdgeBand) {
                if (rng.nextBoolean()) rng.nextFloat() * 0.24f else 0.76f + rng.nextFloat() * 0.24f
            } else {
                rng.nextFloat()
            }
            val y = if (idx % 4 == 0) rng.nextFloat() * 0.16f else rng.nextFloat()
            ReaderDustParticle(
                startX = x,
                startY = y,
                angle = rng.nextFloat() * (Math.PI.toFloat() * 2f),
                speed = 45f + rng.nextFloat() * 140f,
                radius = 2f + rng.nextFloat() * 3.8f,
            )
        }
    }

    LaunchedEffect(article.sourceUrl, animationMode) {
        if (animationMode == AnimationMode.OFF) {
            enterProgress.snapTo(1f)
        } else {
            val ms = (760 * MotionProfile.durationScale(animationMode)).toInt().coerceAtLeast(240)
            enterProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = ms, easing = FastOutSlowInEasing),
            )
        }
    }

    val bg = when (surface) {
        ReaderSurface.PAPER -> Color(0xFFF8F8FA)
        ReaderSurface.SEPIA -> Color(0xFFE6E6EA)
        ReaderSurface.NIGHT -> Color(0xFF141417)
    }
    val fg = when (surface) {
        ReaderSurface.PAPER -> Color(0xFF18181B)
        ReaderSurface.SEPIA -> Color(0xFF232327)
        ReaderSurface.NIGHT -> Color(0xFFEDEDEF)
    }
    val muted = fg.copy(alpha = 0.62f)
    val t = enterProgress.value
    val textEase = ((t - 0.14f) / 0.86f).coerceIn(0f, 1f)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bg.copy(alpha = 0.98f * t.coerceIn(0.2f, 1f)))
            .statusBarsPadding()
            .navigationBarsPadding()
            .displayCutoutPadding()
            .testTag("reader_mode_overlay"),
    ) {
        // Анимация рассыпающихся точек (баннеры и меню превращаются в лёгкую пыль)
        if (MotionProfile.allowParticles(animationMode) && t < 0.98f) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val scatter = t * t
                val dotAlpha = (1f - t).coerceIn(0f, 1f) * 0.52f
                dustParticles.forEach { p ->
                    val bx = p.startX * size.width
                    val by = p.startY * size.height
                    val dx = cos(p.angle) * p.speed * scatter
                    val dy = sin(p.angle) * p.speed * scatter - 36f * scatter
                    drawCircle(
                        color = accentColor.copy(alpha = dotAlpha),
                        radius = p.radius * (1f - t * 0.45f),
                        center = Offset(bx + dx, by + dy),
                    )
                }
            }
        }

        Column(modifier = Modifier.fillMaxSize()) {
            // Верхняя панель управления
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    IconButton(
                        onClick = { fontScale = (fontScale - 0.1f).coerceAtLeast(0.82f) },
                        modifier = Modifier.testTag("reader_font_decrease"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.TextDecrease,
                            contentDescription = "Уменьшить шрифт",
                            tint = fg,
                        )
                    }
                    IconButton(
                        onClick = { fontScale = (fontScale + 0.1f).coerceAtMost(1.42f) },
                        modifier = Modifier.testTag("reader_font_increase"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.TextIncrease,
                            contentDescription = "Увеличить шрифт",
                            tint = fg,
                        )
                    }
                }

                // Выбор темы чтения
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ReaderSurface.entries.forEach { mode ->
                        val chipColor = when (mode) {
                            ReaderSurface.PAPER -> Color(0xFFF8F8FA)
                            ReaderSurface.SEPIA -> Color(0xFFD9D9DF)
                            ReaderSurface.NIGHT -> Color(0xFF1C1C20)
                        }
                        val selected = mode == surface
                        val chipInteraction = remember { MutableInteractionSource() }
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable(
                                    interactionSource = chipInteraction,
                                    indication = null,
                                    onClick = { surface = mode },
                                )
                                .testTag("reader_surface_${mode.name.lowercase()}"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = chipColor,
                                shadowElevation = if (selected) 2.dp else 0.dp,
                                border = androidx.compose.foundation.BorderStroke(
                                    width = if (selected) 2.dp else 1.dp,
                                    color = if (selected) accentColor else fg.copy(alpha = 0.25f),
                                ),
                                modifier = Modifier.size(30.dp),
                            ) {}
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            val snippet = buildString {
                                if (article.title.isNotBlank()) append(article.title).append("\n\n")
                                article.blocks.take(2).forEach { append(it.text).append(' ') }
                            }.trim().take(360)
                            if (snippet.isNotBlank()) onClipText(snippet)
                        },
                        modifier = Modifier.testTag("reader_clip_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.BookmarkAdd,
                            contentDescription = "Сохранить вырезку на полку",
                            tint = accentColor,
                        )
                    }
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("reader_close_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Закрыть режим чтения",
                            tint = fg,
                        )
                    }
                }
            }

            // Плавно собирающийся по центру текст
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp, vertical = 12.dp)
                    .graphicsLayer {
                        alpha = textEase
                        translationY = (1f - textEase) * 44f
                        scaleX = 0.96f + 0.04f * textEase
                        scaleY = 0.96f + 0.04f * textEase
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                SelectionContainer {
                    Column(
                        modifier = Modifier.widthIn(max = 640.dp),
                    ) {
                        Text(
                            text = "${article.domain} · ~${article.estimatedMinutes} мин",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                            color = accentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = article.title,
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontFamily = FontFamily.Serif,
                                fontWeight = FontWeight.Bold,
                                fontSize = (26f * fontScale).sp,
                                lineHeight = (33f * fontScale).sp,
                            ),
                            color = fg,
                        )
                        if (article.byline.isNotBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = article.byline,
                                style = MaterialTheme.typography.bodySmall,
                                color = muted,
                            )
                        }
                        Spacer(modifier = Modifier.height(20.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.28f)
                                .height(2.dp)
                                .clip(CircleShape)
                                .background(accentColor.copy(alpha = 0.45f)),
                        )
                        Spacer(modifier = Modifier.height(20.dp))

                        if (article.blocks.isEmpty()) {
                            Text(
                                text = "Не удалось выделить основной текст статьи на этой странице.",
                                style = MaterialTheme.typography.bodyLarge,
                                color = muted,
                            )
                        } else {
                            article.blocks.forEach { block ->
                                if (block.isHeading) {
                                    Spacer(modifier = Modifier.height(14.dp))
                                    Text(
                                        text = block.text,
                                        style = MaterialTheme.typography.titleLarge.copy(
                                            fontFamily = FontFamily.Serif,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = (20f * fontScale).sp,
                                            lineHeight = (27f * fontScale).sp,
                                        ),
                                        color = fg,
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                } else {
                                    Text(
                                        text = block.text,
                                        style = MaterialTheme.typography.bodyLarge.copy(
                                            fontFamily = FontFamily.Serif,
                                            fontSize = (17.5f * fontScale).sp,
                                            lineHeight = (28f * fontScale).sp,
                                        ),
                                        color = fg.copy(alpha = 0.92f),
                                    )
                                    Spacer(modifier = Modifier.height(14.dp))
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(88.dp))
                    }
                }
            }
        }
    }
}

object ReaderExtractor {
    /** Компактный JS для извлечения заголовка и чистого текста статьи без addJavascriptInterface. */
    const val EXTRACT_READER_ARTICLE_JS: String = """
        (function() {
          try {
            var root = document.querySelector('article') || document.querySelector('main') || document.body;
            var titleEl = document.querySelector('h1') || document.querySelector('meta[property="og:title"]');
            var title = titleEl ? (titleEl.content || titleEl.innerText || document.title) : document.title;
            var authorEl = document.querySelector('meta[name="author"]') || document.querySelector('[rel="author"]');
            var byline = authorEl ? (authorEl.content || authorEl.innerText || '') : '';
            var nodes = root.querySelectorAll('h2, h3, p, blockquote, li');
            var blocks = [];
            for (var i = 0; i < nodes.length && blocks.length < 140; i++) {
              var n = nodes[i];
              if (n.closest('nav, header, footer, aside, [role="navigation"], [role="banner"]')) continue;
              var t = (n.innerText || '').replace(/\s+/g, ' ').trim();
              if (t.length < 24 && !/^H[23]$/.test(n.tagName)) continue;
              if (t.length < 4) continue;
              blocks.push({ h: /^H[23]$/.test(n.tagName), t: t });
            }
            if (blocks.length === 0) {
              var raw = (root.innerText || '').split(/\n+/).map(function(s){ return s.trim(); }).filter(function(s){ return s.length > 40; }).slice(0, 60);
              for (var j = 0; j < raw.length; j++) { blocks.push({ h: false, t: raw[j] }); }
            }
            return JSON.stringify({ title: (title || '').trim(), byline: (byline || '').trim(), blocks: blocks });
          } catch (e) {
            return '';
          }
        })();
    """

    fun parseExtractedJson(rawJsResult: String?, sourceUrl: String): ReaderArticle? {
        if (rawJsResult.isNullOrBlank() || rawJsResult == "null" || rawJsResult == "\"\"") return null
        val jsonText = try {
            val unescaped = if (rawJsResult.startsWith("\"")) {
                JSONObject("{\"v\":$rawJsResult}").getString("v")
            } else {
                rawJsResult
            }
            if (unescaped.isBlank()) return null
            unescaped
        } catch (_: Exception) {
            return null
        }

        return try {
            val obj = JSONObject(jsonText)
            val title = obj.optString("title").trim().ifBlank { sourceUrl }
            val byline = obj.optString("byline").trim()
            val arr = obj.optJSONArray("blocks")
            val blocks = buildList {
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val b = arr.optJSONObject(i) ?: continue
                        val text = b.optString("t").trim()
                        if (text.isNotEmpty()) {
                            add(ReaderBlock(isHeading = b.optBoolean("h"), text = text))
                        }
                    }
                }
            }
            val domain = try {
                (android.net.Uri.parse(sourceUrl).host ?: sourceUrl).removePrefix("www.")
            } catch (_: Exception) {
                sourceUrl
            }
            ReaderArticle(
                title = title,
                byline = byline,
                domain = domain,
                sourceUrl = sourceUrl,
                blocks = blocks,
            )
        } catch (_: Exception) {
            null
        }
    }
}
