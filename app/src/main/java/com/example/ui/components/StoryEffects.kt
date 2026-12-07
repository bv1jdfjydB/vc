package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.AudioAttributes
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.math.roundToInt

enum class StoryFontStyle(
    val id: String,
    val labelAr: String,
    val labelEn: String,
    val fontFamily: FontFamily,
    val fontWeight: FontWeight,
    val fontStyle: FontStyle = FontStyle.Normal,
    val letterSpacingSp: Float = 0f,
    val hasGlow: Boolean = false,
    val hasSolidPill: Boolean = false
) {
    CLASSIC(
        id = "CLASSIC",
        labelAr = "كلاسيك",
        labelEn = "Classic",
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold
    ),
    MODERN(
        id = "MODERN",
        labelAr = "مودرن",
        labelEn = "Modern",
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.ExtraBold,
        letterSpacingSp = 1.4f
    ),
    NEON(
        id = "NEON",
        labelAr = "نيون",
        labelEn = "Neon",
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Black,
        letterSpacingSp = 0.5f,
        hasGlow = true
    ),
    TYPEWRITER(
        id = "TYPEWRITER",
        labelAr = "آلة كاتبة",
        labelEn = "Typewriter",
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.SemiBold,
        letterSpacingSp = 0.3f
    ),
    EDITORIAL(
        id = "EDITORIAL",
        labelAr = "أدبي",
        labelEn = "Serif",
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Bold,
        fontStyle = FontStyle.Italic,
        letterSpacingSp = 0.4f
    ),
    STRONG(
        id = "STRONG",
        labelAr = "بارز",
        labelEn = "Strong",
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Black,
        letterSpacingSp = 0.4f,
        hasSolidPill = true
    ),
    SIGNATURE(
        id = "SIGNATURE",
        labelAr = "توقيع",
        labelEn = "Cursive",
        fontFamily = FontFamily.Cursive,
        fontWeight = FontWeight.Bold,
        letterSpacingSp = 0.5f
    );

    fun toTextStyle(
        accentColor: Color = Color(0xFF818CF8),
        fontSize: TextUnit = 15.sp,
        textColor: Color = Color.White,
        textAlign: TextAlign = TextAlign.Center
    ): TextStyle {
        val shadow = when {
            hasGlow -> Shadow(
                color = accentColor.copy(alpha = 0.95f),
                offset = Offset.Zero,
                blurRadius = 18f
            )
            else -> Shadow(
                color = Color.Black.copy(alpha = 0.55f),
                offset = Offset(0f, 2f),
                blurRadius = 6f
            )
        }
        return TextStyle(
            fontFamily = fontFamily,
            fontWeight = fontWeight,
            fontStyle = fontStyle,
            fontSize = fontSize,
            lineHeight = fontSize * 1.4f,
            letterSpacing = letterSpacingSp.sp,
            color = textColor,
            textAlign = textAlign,
            shadow = shadow
        )
    }

    companion object {
        fun fromId(rawId: String?): StoryFontStyle {
            return entries.firstOrNull { it.id == rawId } ?: CLASSIC
        }
    }
}

enum class StoryFilter(
    val id: String,
    val labelAr: String,
    val accentColor: Color
) {
    NONE("NONE", "طبيعي", Color(0xFF94A3B8)),
    CLARENDON("CLARENDON", "كول برو", Color(0xFF38BDF8)),
    WARM_SAHARA("WARM_SAHARA", "ذهبي دافئ", Color(0xFFF59E0B)),
    NOIR("NOIR", "أبيض وأسود", Color(0xFFE2E8F0)),
    VINTAGE_FILM("VINTAGE_FILM", "فينتاج", Color(0xFFD97706)),
    CYBER_NEON("CYBER_NEON", "نيون ليلي", Color(0xFFC084FC)),
    EMERALD_GLOW("EMERALD_GLOW", "زمردي فخم", Color(0xFF10B981)),
    FADED_LUXE("FADED_LUXE", "مات فاخر", Color(0xFFF43F5E));

    fun toComposeColorFilter(): ColorFilter? {
        val matrix = when (this) {
            NONE -> return null
            CLARENDON -> ColorMatrix(
                floatArrayOf(
                    1.15f, 0f, 0f, 0f, -8f,
                    0f, 1.12f, 0f, 0f, -4f,
                    0f, 0f, 1.24f, 0f, 8f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            WARM_SAHARA -> ColorMatrix(
                floatArrayOf(
                    1.22f, 0.08f, 0f, 0f, 14f,
                    0.04f, 1.08f, 0f, 0f, 6f,
                    0f, 0f, 0.84f, 0f, -10f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            NOIR -> {
                val bw = ColorMatrix().apply { setToSaturation(0f) }
                val contrast = ColorMatrix(
                    floatArrayOf(
                        1.28f, 0f, 0f, 0f, -22f,
                        0f, 1.28f, 0f, 0f, -22f,
                        0f, 0f, 1.28f, 0f, -22f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                bw.timesAssign(contrast)
                bw
            }
            VINTAGE_FILM -> ColorMatrix(
                floatArrayOf(
                    0.96f, 0.28f, 0.10f, 0f, 12f,
                    0.12f, 0.88f, 0.08f, 0f, 6f,
                    0.05f, 0.14f, 0.72f, 0f, -4f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            CYBER_NEON -> ColorMatrix(
                floatArrayOf(
                    1.08f, 0f, 0.18f, 0f, 4f,
                    0f, 0.94f, 0.12f, 0f, -6f,
                    0.14f, 0.06f, 1.32f, 0f, 16f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            EMERALD_GLOW -> ColorMatrix(
                floatArrayOf(
                    0.94f, 0.06f, 0f, 0f, -6f,
                    0.04f, 1.20f, 0.08f, 0f, 8f,
                    0f, 0.08f, 1.08f, 0f, 4f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            FADED_LUXE -> ColorMatrix(
                floatArrayOf(
                    0.95f, 0.05f, 0.04f, 0f, 22f,
                    0.02f, 0.92f, 0.04f, 0f, 16f,
                    0.04f, 0.04f, 0.98f, 0f, 20f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        }
        return ColorFilter.colorMatrix(matrix)
    }

    fun overlayBrush(): Brush? = when (this) {
        NONE, NOIR -> null
        CLARENDON -> Brush.verticalGradient(
            listOf(Color(0x1838BDF8), Color.Transparent, Color(0x220EA5E9))
        )
        WARM_SAHARA -> Brush.verticalGradient(
            listOf(Color(0x24F59E0B), Color.Transparent, Color(0x24EA580C))
        )
        VINTAGE_FILM -> Brush.radialGradient(
            listOf(Color(0x12FDE68A), Color(0x3078350F))
        )
        CYBER_NEON -> Brush.linearGradient(
            listOf(Color(0x289333EA), Color.Transparent, Color(0x2806B6D4))
        )
        EMERALD_GLOW -> Brush.verticalGradient(
            listOf(Color(0x1810B981), Color.Transparent, Color(0x240F766E))
        )
        FADED_LUXE -> Brush.verticalGradient(
            listOf(Color(0x1AF43F5E), Color(0x12FFFFFF), Color(0x1E881337))
        )
    }

    companion object {
        fun fromId(rawId: String?): StoryFilter {
            return entries.firstOrNull { it.id == rawId } ?: NONE
        }
    }
}

data class StoryAudioTrack(
    val uri: String,
    val title: String,
    val artist: String,
    val durationMs: Long
)

object StoryMediaHelper {
    private const val MAX_AUDIO_BYTES = 25L * 1024L * 1024L

    fun copyPickedAudioToAppStorage(context: Context, uri: Uri): StoryAudioTrack? {
        return try {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) {
                // Non-persistable providers still allow immediate InputStream copy
            }

            var displayName = "مقطع صوتي"
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) {
                            displayName = cursor.getString(idx)?.takeIf { it.isNotBlank() } ?: displayName
                        }
                    }
                }

            val mimeType = context.contentResolver.getType(uri)
            val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType)
                ?: displayName.substringAfterLast('.', "mp3").take(5).ifBlank { "mp3" }

            val audioDir = File(context.filesDir, "story_audio").apply { if (!exists()) mkdirs() }
            val destFile = File(audioDir, "story_song_${System.currentTimeMillis()}.$ext")

            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    val buffer = ByteArray(8192)
                    var total = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        total += read
                        if (total > MAX_AUDIO_BYTES) break
                        output.write(buffer, 0, read)
                    }
                }
            } ?: return null

            if (!destFile.exists() || destFile.length() == 0L) return null

            var metaTitle: String? = null
            var metaArtist: String? = null
            var durationMs = 0L
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(destFile.absolutePath)
                metaTitle = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                metaArtist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull() ?: 0L
            } catch (_: Exception) {
            } finally {
                try {
                    retriever.release()
                } catch (_: Exception) {
                }
            }

            val fallbackTitle = displayName.substringBeforeLast('.').ifBlank { "أغنية من جهازك" }
            StoryAudioTrack(
                uri = destFile.absolutePath,
                title = metaTitle?.trim()?.takeIf { it.isNotBlank() } ?: fallbackTitle,
                artist = metaArtist?.trim()?.takeIf { it.isNotBlank() } ?: "من جهازك",
                durationMs = durationMs.coerceAtLeast(15_000L)
            )
        } catch (_: Exception) {
            null
        }
    }

    fun isPlayableAudioSource(uriOrPath: String): Boolean {
        if (uriOrPath.isBlank()) return false
        return when {
            uriOrPath.startsWith("http://") || uriOrPath.startsWith("https://") || uriOrPath.startsWith("content://") -> true
            else -> File(uriOrPath).let { it.exists() && it.length() > 0L }
        }
    }

    fun startStoryAudioPlayer(
        context: Context,
        uriOrPath: String,
        startMs: Long,
        onPrepared: (MediaPlayer) -> Unit = {}
    ): MediaPlayer? {
        if (!isPlayableAudioSource(uriOrPath)) return null
        return try {
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                isLooping = true
                if (uriOrPath.startsWith("content://") || uriOrPath.startsWith("http")) {
                    setDataSource(context, Uri.parse(uriOrPath))
                } else {
                    setDataSource(uriOrPath)
                }
                setOnPreparedListener { mp ->
                    val safeSeek = startMs.toInt().coerceIn(0, (mp.duration - 1000).coerceAtLeast(0))
                    if (safeSeek > 0) {
                        mp.seekTo(safeSeek)
                    }
                    mp.start()
                    onPrepared(mp)
                }
                setOnErrorListener { mp, _, _ ->
                    try {
                        mp.release()
                    } catch (_: Exception) {
                    }
                    true
                }
                prepareAsync()
            }
            player
        } catch (_: Exception) {
            null
        }
    }

    fun formatAudioTime(ms: Long): String {
        val totalSeconds = (ms.coerceAtLeast(0L) / 1000L).toInt()
        val minutes = totalSeconds / 60
        val seconds = totalSeconds % 60
        return String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }

    fun saveBitmapToLocalCache(context: Context, bitmap: Bitmap): String {
        return try {
            val cacheDir = File(context.cacheDir, "stories").apply { if (!exists()) mkdirs() }
            val file = File(cacheDir, "story_${System.currentTimeMillis()}.jpg")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
            }
            file.absolutePath
        } catch (_: Exception) {
            ""
        }
    }

    fun defaultLyricsForTrack(title: String, artist: String): String {
        val safeTitle = title.trim().ifBlank { "أغنية القصة" }
        val safeArtist = artist.trim().ifBlank { "مقطع موسيقي" }
        return "♪ $safeTitle ♪\n$safeArtist\nلحظة تعيش تفاصيلها بصوتها"
    }
}

@Composable
fun StoryMusicStickerPill(
    title: String,
    artist: String,
    isPlaying: Boolean,
    isAudioAvailableOnDevice: Boolean = true,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "story_music_anim")
    val discAngle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "disc_rotation"
    )
    val bar1 by transition.animateFloat(
        initialValue = 0.3f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(420), RepeatMode.Reverse),
        label = "eq_bar_1"
    )
    val bar2 by transition.animateFloat(
        initialValue = 0.9f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(tween(520), RepeatMode.Reverse),
        label = "eq_bar_2"
    )
    val bar3 by transition.animateFloat(
        initialValue = 0.4f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(360), RepeatMode.Reverse),
        label = "eq_bar_3"
    )

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color.Black.copy(alpha = 0.68f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF6366F1).copy(alpha = 0.28f))
                    .rotate(if (isPlaying) discAngle else 0f),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Album,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }

            Column(modifier = Modifier.weight(1f, fill = false)) {
                Text(
                    text = title.ifBlank { "أغنية مرفقة" },
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = buildString {
                        append(artist.ifBlank { "موسيقى الستوري" })
                        if (!isAudioAvailableOnDevice) append(" • صوت محلي على جهاز الناشر")
                    },
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (isPlaying) {
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.height(14.dp)
                ) {
                    listOf(bar1, bar2, bar3).forEach { level ->
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height((14f * level).dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(Color(0xFF34D399))
                        )
                    }
                }
            } else {
                Icon(
                    imageVector = Icons.Default.MusicNote,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.8f),
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

/**
 * Unified Instagram-style Story Music Widget supporting:
 * - Visibility toggle (hidden audio-only vs visible sticker)
 * - Compact music card vs Lyrics overlay mode
 * - Instagram-inspired typography styles (StoryFontStyle)
 */
@Composable
fun StoryMusicOverlayWidget(
    title: String,
    artist: String,
    showLyrics: Boolean,
    lyricsText: String,
    fontStyle: StoryFontStyle,
    accentColor: Color,
    isPlaying: Boolean,
    isAudioAvailableOnDevice: Boolean = true,
    modifier: Modifier = Modifier
) {
    if (!showLyrics) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = if (fontStyle.hasSolidPill) Color.White.copy(alpha = 0.92f) else Color.Black.copy(alpha = 0.72f),
            border = BorderStroke(
                1.dp,
                if (fontStyle.hasGlow) accentColor.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.25f)
            ),
            modifier = modifier
        ) {
            val contentColor = if (fontStyle.hasSolidPill) Color(0xFF0F172A) else Color.White
            val transition = rememberInfiniteTransition(label = "story_music_overlay_anim")
            val discAngle by transition.animateFloat(
                initialValue = 0f,
                targetValue = 360f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 3600, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart
                ),
                label = "overlay_disc_rotation"
            )
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.28f))
                        .rotate(if (isPlaying) discAngle else 0f),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Album,
                        contentDescription = null,
                        tint = contentColor,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f, fill = false)) {
                    Text(
                        text = title.ifBlank { "أغنية مرفقة" },
                        style = fontStyle.toTextStyle(
                            accentColor = accentColor,
                            fontSize = 12.5.sp,
                            textColor = contentColor,
                            textAlign = TextAlign.Start
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            append(artist.ifBlank { "موسيقى الستوري" })
                            if (!isAudioAvailableOnDevice) append(" • صوت محلي")
                        },
                        color = contentColor.copy(alpha = 0.72f),
                        fontSize = 10.sp,
                        fontFamily = fontStyle.fontFamily,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Icon(
                    imageVector = Icons.Default.MusicNote,
                    contentDescription = null,
                    tint = if (isPlaying) Color(0xFF34D399) else contentColor.copy(alpha = 0.85f),
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    } else {
        // Lyrics Mode (Instagram Lyrics Overlay Style)
        val displayLyrics = lyricsText.trim().ifBlank {
            StoryMediaHelper.defaultLyricsForTrack(title, artist)
        }
        val lyricsBg = when {
            fontStyle.hasSolidPill -> Color.White.copy(alpha = 0.92f)
            fontStyle.hasGlow -> Color(0xAA09090B)
            else -> Color.Black.copy(alpha = 0.56f)
        }
        val lyricsTextColor = if (fontStyle.hasSolidPill) Color(0xFF0F172A) else Color.White

        Surface(
            shape = RoundedCornerShape(18.dp),
            color = lyricsBg,
            border = BorderStroke(
                width = if (fontStyle.hasGlow) 1.5.dp else 1.dp,
                color = if (fontStyle.hasGlow) accentColor.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.22f)
            ),
            modifier = modifier
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.MusicNote,
                        contentDescription = null,
                        tint = if (isPlaying) Color(0xFF34D399) else accentColor,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = "${title.ifBlank { "أغنية" }} • ${artist.ifBlank { "فنان" }}",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = lyricsTextColor.copy(alpha = 0.78f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Text(
                    text = displayLyrics,
                    style = fontStyle.toTextStyle(
                        accentColor = accentColor,
                        fontSize = 14.5.sp,
                        textColor = lyricsTextColor,
                        textAlign = TextAlign.Center
                    ),
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Helper offset calculation for placing a widget at normalized (posX, posY) in [0f..1f]
 * inside a parent container of pixel size [containerSize], clamped within bounds.
 */
fun computeNormalizedChildOffset(
    containerSize: IntSize,
    childSize: IntSize,
    posX: Float,
    posY: Float
): IntOffset {
    if (containerSize.width <= 0 || containerSize.height <= 0) return IntOffset.Zero
    val centerX = (posX.coerceIn(0.08f, 0.92f) * containerSize.width).roundToInt()
    val centerY = (posY.coerceIn(0.10f, 0.90f) * containerSize.height).roundToInt()
    val maxLeft = (containerSize.width - childSize.width).coerceAtLeast(0)
    val maxTop = (containerSize.height - childSize.height).coerceAtLeast(0)
    val left = (centerX - childSize.width / 2).coerceIn(0, maxLeft)
    val top = (centerY - childSize.height / 2).coerceIn(0, maxTop)
    return IntOffset(left, top)
}

