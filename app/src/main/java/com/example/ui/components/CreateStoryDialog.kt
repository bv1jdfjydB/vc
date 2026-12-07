package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.MediaPlayer
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.ui.theme.IndigoAccent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*

/**
 * Professional Story Creation Studio:
 * - Camera / Gallery photo capture
 * - Real-time ColorMatrix filter carousel & live preview
 * - Zero-permission device song picker (OpenDocument audio MIME) with live preview playback & start-time trim
 * - 24-hour ephemeral TTL & Firebase Firestore sync
 */
@Composable
fun CreateStoryDialog(
    defaultIsBusiness: Boolean = true,
    onDismiss: () -> Unit,
    onPostStory: (
        caption: String,
        mediaUrl: String,
        isBusiness: Boolean,
        ttlHours: Int,
        filterId: String,
        musicTitle: String,
        musicArtist: String,
        musicUri: String,
        musicStartMs: Long,
        showMusicSticker: Boolean,
        showMusicLyrics: Boolean,
        musicLyrics: String,
        musicPosX: Float,
        musicPosY: Float,
        fontStyleId: String
    ) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var caption by remember { mutableStateOf("") }
    var isBusiness by remember(defaultIsBusiness) { mutableStateOf(defaultIsBusiness) }
    var capturedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var capturedMediaUri by remember { mutableStateOf<String?>(null) }
    var selectedFilter by remember { mutableStateOf(StoryFilter.NONE) }
    var selectedFontStyle by remember { mutableStateOf(StoryFontStyle.CLASSIC) }

    // Device song studio state
    var selectedAudio by remember { mutableStateOf<StoryAudioTrack?>(null) }
    var songTitleInput by remember { mutableStateOf("") }
    var songArtistInput by remember { mutableStateOf("") }
    var musicStartMs by remember { mutableLongStateOf(0L) }
    var showMusicSticker by remember { mutableStateOf(true) }
    var showMusicLyrics by remember { mutableStateOf(false) }
    var musicLyricsInput by remember { mutableStateOf("") }
    var musicPosX by remember { mutableFloatStateOf(0.5f) }
    var musicPosY by remember { mutableFloatStateOf(0.76f) }
    var previewCanvasSize by remember { mutableStateOf(IntSize.Zero) }
    var stickerWidgetSize by remember { mutableStateOf(IntSize.Zero) }
    var isImportingAudio by remember { mutableStateOf(false) }
    var isAudioPreviewPlaying by remember { mutableStateOf(false) }
    var previewPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var showMusicSelectionSheet by remember { mutableStateOf(false) }
    var isPosting by remember { mutableStateOf(false) }

    fun stopAudioPreview() {
        try {
            previewPlayer?.stop()
        } catch (_: Exception) {
        }
        try {
            previewPlayer?.release()
        } catch (_: Exception) {
        }
        previewPlayer = null
        isAudioPreviewPlaying = false
    }

    fun toggleAudioPreview() {
        val track = selectedAudio ?: return
        if (isAudioPreviewPlaying) {
            stopAudioPreview()
        } else {
            stopAudioPreview()
            isAudioPreviewPlaying = true
            previewPlayer = StoryMediaHelper.startStoryAudioPlayer(
                context = context,
                uriOrPath = track.uri,
                startMs = musicStartMs
            )
            if (previewPlayer == null) {
                isAudioPreviewPlaying = false
                Toast.makeText(context, "تعذر تشغيل المقطع الصوتي للمعاينة", Toast.LENGTH_SHORT).show()
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            stopAudioPreview()
        }
    }

    val instaGradient = remember {
        Brush.linearGradient(
            colors = listOf(Color(0xFFF58529), Color(0xFFDD2A7B), Color(0xFF8134AF))
        )
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap: Bitmap? ->
        if (bitmap != null) {
            capturedBitmap = bitmap
            capturedMediaUri = StoryMediaHelper.saveBitmapToLocalCache(context, bitmap)
            Toast.makeText(context, "تم التقاط الصورة بنجاح", Toast.LENGTH_SHORT).show()
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            capturedMediaUri = uri.toString()
            capturedBitmap = null
            Toast.makeText(context, "تم اختيار الصورة من المعرض", Toast.LENGTH_SHORT).show()
        }
    }

    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            isImportingAudio = true
            stopAudioPreview()
            scope.launch {
                val track = withContext(Dispatchers.IO) {
                    StoryMediaHelper.copyPickedAudioToAppStorage(context, uri)
                }
                isImportingAudio = false
                if (track != null) {
                    selectedAudio = track
                    songTitleInput = track.title
                    songArtistInput = track.artist
                    musicStartMs = 0L
                    musicLyricsInput = StoryMediaHelper.defaultLyricsForTrack(track.title, track.artist)
                    Toast.makeText(context, "تم إضافة الأغنية: ${track.title}", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "تعذر استيراد الملف الصوتي، جرب ملفاً آخر", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            cameraLauncher.launch(null)
        } else {
            Toast.makeText(context, "إذن الكاميرا مطلوب لالتقاط صور للستوري", Toast.LENGTH_LONG).show()
        }
    }

    fun launchCamera() {
        val hasPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (hasPermission) cameraLauncher.launch(null)
        else permissionLauncher.launch(Manifest.permission.CAMERA)
    }

    val expirationTimestamp = remember { System.currentTimeMillis() + 24 * 3600 * 1000L }
    val formattedExpiration = remember(expirationTimestamp) {
        SimpleDateFormat("h:mm a - EEEE", Locale("ar")).format(Date(expirationTimestamp))
    }

    Dialog(
        onDismissRequest = {
            if (!isPosting) {
                stopAudioPreview()
                onDismiss()
            }
        },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.93f)
                .padding(vertical = 12.dp)
                .testTag("create_story_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "ستوديو القصة الاحترافي",
                            fontWeight = FontWeight.Black,
                            fontSize = 20.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "فلاتر بصرية • مكتبة موسيقى وكلمات • litpro",
                            fontSize = 11.sp,
                            color = IndigoAccent,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    IconButton(
                        onClick = {
                            stopAudioPreview()
                            onDismiss()
                        },
                        enabled = !isPosting,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("close_story_dialog_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "إغلاق",
                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                        )
                    }
                }

                // Live Story Canvas Preview with Filter, Font Style & Draggable Music/Lyrics Sticker
                val isDarkPreviewTheme = com.example.ui.theme.LocalIsDarkTheme.current
                val previewCanvasColors = if (isDarkPreviewTheme) {
                    listOf(Color(0xFF000000), Color(0xFF0E0E10), Color(0xFF000000))
                } else {
                    listOf(Color(0xFFFFFFFF), Color(0xFFF4F4F5), Color(0xFFFFFFFF))
                }
                val previewTextColor = if (isDarkPreviewTheme) Color.White else Color.Black

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(300.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(Brush.verticalGradient(previewCanvasColors))
                        .border(1.dp, selectedFilter.accentColor.copy(alpha = 0.45f), RoundedCornerShape(22.dp))
                        .onSizeChanged { previewCanvasSize = it }
                ) {
                    val activeColorFilter = remember(selectedFilter) { selectedFilter.toComposeColorFilter() }
                    val activeOverlay = remember(selectedFilter) { selectedFilter.overlayBrush() }

                    if (capturedBitmap != null) {
                        Image(
                            bitmap = capturedBitmap!!.asImageBitmap(),
                            contentDescription = "معاينة الصورة",
                            contentScale = ContentScale.Crop,
                            colorFilter = activeColorFilter,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else if (capturedMediaUri != null) {
                        AsyncImage(
                            model = capturedMediaUri,
                            contentDescription = "معاينة الصورة المختارة",
                            contentScale = ContentScale.Crop,
                            colorFilter = activeColorFilter,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        // Artistic Text Story Preview Mode
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .background(instaGradient)
                                    .clickable { launchCamera() }
                                    .testTag("launch_camera_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PhotoCamera,
                                    contentDescription = "التقاط صورة",
                                    tint = Color.White,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = caption.ifBlank { "التقط صورة أو اختر من المعرض لتطبيق الفلتر" },
                                style = selectedFontStyle.toTextStyle(
                                    accentColor = selectedFilter.accentColor,
                                    fontSize = 15.sp,
                                    textColor = if (selectedFontStyle.hasSolidPill) Color(0xFF09090B) else previewTextColor,
                                    textAlign = TextAlign.Center
                                ),
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .then(
                                        if (selectedFontStyle.hasSolidPill) {
                                            Modifier
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(Color.White.copy(alpha = 0.9f))
                                                .padding(horizontal = 10.dp, vertical = 4.dp)
                                        } else {
                                            Modifier
                                        }
                                    )
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = { launchCamera() },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = IndigoAccent),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                    modifier = Modifier.heightIn(min = 40.dp)
                                ) {
                                    Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text("الكاميرا", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = {
                                        galleryLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, previewTextColor.copy(alpha = 0.55f)),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                    modifier = Modifier.heightIn(min = 40.dp)
                                ) {
                                    Icon(Icons.Default.PhotoLibrary, contentDescription = null, tint = previewTextColor, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text("المعرض", fontSize = 12.sp, color = previewTextColor, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    if (activeOverlay != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(activeOverlay)
                        )
                    }

                    // Top Preview Overlay Bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = Color.Black.copy(alpha = 0.62f),
                            border = BorderStroke(1.dp, selectedFilter.accentColor.copy(alpha = 0.5f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    tint = selectedFilter.accentColor,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "فلتر: ${selectedFilter.labelAr}",
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        if (capturedBitmap != null || capturedMediaUri != null) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                IconButton(
                                    onClick = { launchCamera() },
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.62f))
                                ) {
                                    Icon(Icons.Default.CameraAlt, contentDescription = "تبديل بالكاميرا", tint = Color.White, modifier = Modifier.size(17.dp))
                                }
                                IconButton(
                                    onClick = {
                                        galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                    },
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.62f))
                                ) {
                                    Icon(Icons.Default.PhotoLibrary, contentDescription = "تبديل من المعرض", tint = Color.White, modifier = Modifier.size(17.dp))
                                }
                                IconButton(
                                    onClick = {
                                        capturedBitmap = null
                                        capturedMediaUri = null
                                    },
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xCCEF4444))
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = "حذف الصورة", tint = Color.White, modifier = Modifier.size(17.dp))
                                }
                            }
                        }
                    }

                    // Draggable Music / Lyrics Widget positioned anywhere on the canvas
                    if (selectedAudio != null && showMusicSticker) {
                        val stickerOffset = computeNormalizedChildOffset(
                            containerSize = previewCanvasSize,
                            childSize = stickerWidgetSize,
                            posX = musicPosX,
                            posY = musicPosY
                        )
                        Box(
                            modifier = Modifier
                                .offset { stickerOffset }
                                .onSizeChanged { stickerWidgetSize = it }
                                .widthIn(max = 260.dp)
                                .pointerInput(previewCanvasSize) {
                                    detectDragGestures { change, dragAmount ->
                                        change.consume()
                                        if (previewCanvasSize.width > 0 && previewCanvasSize.height > 0) {
                                            musicPosX = (musicPosX + dragAmount.x / previewCanvasSize.width.toFloat())
                                                .coerceIn(0.14f, 0.86f)
                                            musicPosY = (musicPosY + dragAmount.y / previewCanvasSize.height.toFloat())
                                                .coerceIn(0.16f, 0.88f)
                                        }
                                    }
                                }
                                .testTag("draggable_music_sticker")
                        ) {
                            StoryMusicOverlayWidget(
                                title = songTitleInput.ifBlank { selectedAudio!!.title },
                                artist = songArtistInput.ifBlank { selectedAudio!!.artist },
                                showLyrics = showMusicLyrics,
                                lyricsText = musicLyricsInput,
                                fontStyle = selectedFontStyle,
                                accentColor = selectedFilter.accentColor,
                                isPlaying = isAudioPreviewPlaying,
                                modifier = Modifier.testTag("preview_music_sticker")
                            )
                        }
                    } else if (selectedAudio != null && !showMusicSticker) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.Black.copy(alpha = 0.58f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(10.dp)
                                .testTag("hidden_music_badge")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Default.VolumeUp, contentDescription = null, tint = Color(0xFF34D399), modifier = Modifier.size(13.dp))
                                Text("صوت بالخلفية (البطاقة مخفية)", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    // Bottom Caption Preview on Photo
                    if ((capturedBitmap != null || capturedMediaUri != null) && caption.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (selectedFontStyle.hasSolidPill) Color.White.copy(alpha = 0.92f) else Color.Black.copy(alpha = 0.65f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .padding(12.dp)
                        ) {
                            Text(
                                text = caption,
                                style = selectedFontStyle.toTextStyle(
                                    accentColor = selectedFilter.accentColor,
                                    fontSize = 13.5.sp,
                                    textColor = if (selectedFontStyle.hasSolidPill) Color(0xFF0F172A) else Color.White,
                                    textAlign = TextAlign.Center
                                ),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                }

                // Instagram-Style Font Picker Strip
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Default.TextFields, contentDescription = null, tint = IndigoAccent, modifier = Modifier.size(18.dp))
                            Text(
                                text = "نوع الخط",
                                fontWeight = FontWeight.Black,
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = "${selectedFontStyle.labelAr} • ${selectedFontStyle.labelEn}",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = IndigoAccent
                        )
                    }

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("story_font_styles_carousel")
                    ) {
                        items(StoryFontStyle.entries, key = { it.id }) { fontOption ->
                            val isSelected = selectedFontStyle == fontOption
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (isSelected) IndigoAccent else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                border = BorderStroke(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) IndigoAccent else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                                ),
                                modifier = Modifier
                                    .clickable { selectedFontStyle = fontOption }
                                    .testTag("story_font_${fontOption.id}")
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "Aa أب",
                                        style = fontOption.toTextStyle(
                                            accentColor = if (isSelected) Color.White else IndigoAccent,
                                            fontSize = 14.sp,
                                            textColor = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface
                                        )
                                    )
                                    Text(
                                        text = fontOption.labelAr,
                                        fontSize = 10.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) Color.White.copy(alpha = 0.92f) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
                                    )
                                }
                            }
                        }
                    }
                }

                // Professional Filter Strip
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Default.Tune, contentDescription = null, tint = IndigoAccent, modifier = Modifier.size(18.dp))
                            Text(
                                text = "اختر الفلتر الاحترافي",
                                fontWeight = FontWeight.Black,
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = selectedFilter.labelAr,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = selectedFilter.accentColor
                        )
                    }

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("story_filters_carousel")
                    ) {
                        items(StoryFilter.entries, key = { it.id }) { filter ->
                            val isSelected = selectedFilter == filter
                            val thumbFilter = remember(filter) { filter.toComposeColorFilter() }
                            val thumbOverlay = remember(filter) { filter.overlayBrush() }
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .width(72.dp)
                                    .clickable { selectedFilter = filter }
                                    .testTag("story_filter_${filter.id}")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(66.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .border(
                                            width = if (isSelected) 2.5.dp else 1.dp,
                                            color = if (isSelected) filter.accentColor else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
                                            shape = RoundedCornerShape(14.dp)
                                        )
                                        .background(
                                            Brush.linearGradient(
                                                listOf(Color(0xFF312E81), filter.accentColor.copy(alpha = 0.8f))
                                            )
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (capturedBitmap != null) {
                                        Image(
                                            bitmap = capturedBitmap!!.asImageBitmap(),
                                            contentDescription = filter.labelAr,
                                            contentScale = ContentScale.Crop,
                                            colorFilter = thumbFilter,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else if (capturedMediaUri != null) {
                                        AsyncImage(
                                            model = capturedMediaUri,
                                            contentDescription = filter.labelAr,
                                            contentScale = ContentScale.Crop,
                                            colorFilter = thumbFilter,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Default.AutoAwesome,
                                            contentDescription = filter.labelAr,
                                            tint = Color.White,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                    if (thumbOverlay != null) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(thumbOverlay)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = filter.labelAr,
                                    fontSize = 10.5.sp,
                                    fontWeight = if (isSelected) FontWeight.Black else FontWeight.Medium,
                                    color = if (isSelected) IndigoAccent else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // Device Audio / Song Studio
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(
                        1.dp,
                        if (selectedAudio != null) IndigoAccent.copy(alpha = 0.5f)
                        else MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = IndigoAccent.copy(alpha = 0.16f),
                                modifier = Modifier.size(38.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.MusicNote,
                                        contentDescription = null,
                                        tint = IndigoAccent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "إرفاق موسيقى للستوري",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.5.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (selectedAudio == null) {
                                        "اختر من مكتبة الموسيقى أونلاين أو من ملفات هاتفك"
                                    } else {
                                        "المقطع المختار (${StoryMediaHelper.formatAudioTime(selectedAudio!!.durationMs)})"
                                    },
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.68f)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    stopAudioPreview()
                                    showMusicSelectionSheet = true
                                },
                                enabled = !isImportingAudio && !isPosting,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = IndigoAccent),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("open_music_api_picker_button")
                            ) {
                                Icon(Icons.Default.LibraryMusic, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "مكتبة الموسيقى",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }

                            OutlinedButton(
                                onClick = { audioPickerLauncher.launch(arrayOf("audio/*")) },
                                enabled = !isImportingAudio && !isPosting,
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("pick_story_audio_button")
                            ) {
                                if (isImportingAudio) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "من جهازك",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        AnimatedVisibility(visible = selectedAudio != null) {
                            val track = selectedAudio
                            if (track != null) {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        FilledTonalButton(
                                            onClick = { toggleAudioPreview() },
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("preview_story_audio_button")
                                        ) {
                                            Icon(
                                                imageVector = if (isAudioPreviewPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                                contentDescription = if (isAudioPreviewPlaying) "إيقاف المعاينة" else "معاينة الأغنية"
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = if (isAudioPreviewPlaying) "إيقاف المعاينة" else "استماع للمقطع",
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }

                                        OutlinedButton(
                                            onClick = {
                                                stopAudioPreview()
                                                selectedAudio = null
                                                songTitleInput = ""
                                                songArtistInput = ""
                                                musicStartMs = 0L
                                            },
                                            shape = RoundedCornerShape(12.dp),
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("remove_story_audio_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Close,
                                                contentDescription = "إزالة الأغنية",
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("إزالة", fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                                        }
                                    }

                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedTextField(
                                            value = songTitleInput,
                                            onValueChange = { songTitleInput = it },
                                            label = { Text("عنوان الأغنية", fontSize = 11.5.sp) },
                                            singleLine = true,
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.weight(1f)
                                        )
                                        OutlinedTextField(
                                            value = songArtistInput,
                                            onValueChange = { songArtistInput = it },
                                            label = { Text("الفنان / المؤدي", fontSize = 11.5.sp) },
                                            singleLine = true,
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.weight(1f)
                                        )
                                    }

                                    val maxStartMs = (track.durationMs - 5_000L).coerceAtLeast(1_000L)
                                    Column {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "بداية تشغيل المقطع في القصة",
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
                                            )
                                            Text(
                                                text = StoryMediaHelper.formatAudioTime(musicStartMs),
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Black,
                                                color = IndigoAccent
                                            )
                                        }
                                        Slider(
                                            value = musicStartMs.toFloat().coerceIn(0f, maxStartMs.toFloat()),
                                            onValueChange = { newVal ->
                                                musicStartMs = newVal.toLong()
                                            },
                                            onValueChangeFinished = {
                                                if (isAudioPreviewPlaying) {
                                                    try {
                                                        previewPlayer?.seekTo(musicStartMs.toInt())
                                                    } catch (_: Exception) {
                                                    }
                                                }
                                            },
                                            valueRange = 0f..maxStartMs.toFloat(),
                                            modifier = Modifier.testTag("story_audio_start_slider")
                                        )
                                    }

                                    // Music Visibility, Lyrics Toggle & Canvas Position Controls (Instagram Style)
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            // 1. Show or Hide Music Card on Story
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = "إظهار الأغنية على القصة",
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 12.5.sp,
                                                        color = MaterialTheme.colorScheme.onSurface
                                                    )
                                                    Text(
                                                        text = if (showMusicSticker) {
                                                            "البطاقة ظاهرة على القصة ويمكن سحبها لأي مكان"
                                                        } else {
                                                            "مخفية: الأغنية تشتغل في الخلفية بدون بطاقة"
                                                        },
                                                        fontSize = 10.5.sp,
                                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.68f)
                                                    )
                                                }
                                                Switch(
                                                    checked = showMusicSticker,
                                                    onCheckedChange = { showMusicSticker = it },
                                                    modifier = Modifier.testTag("toggle_music_visibility_switch")
                                                )
                                            }

                                            // 2. With Lyrics vs Card Without Lyrics
                                            AnimatedVisibility(visible = showMusicSticker) {
                                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.16f))

                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.SpaceBetween
                                                    ) {
                                                        Column(modifier = Modifier.weight(1f)) {
                                                            Text(
                                                                text = "عرض بالكلمات (Lyrics)",
                                                                fontWeight = FontWeight.Bold,
                                                                fontSize = 12.5.sp,
                                                                color = MaterialTheme.colorScheme.onSurface
                                                            )
                                                            Text(
                                                                text = if (showMusicLyrics) {
                                                                    "تظهر كلمات الأغنية بالخط المختار"
                                                                } else {
                                                                    "بطاقة الأغنية فقط بدون كلمات"
                                                                },
                                                                fontSize = 10.5.sp,
                                                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.68f)
                                                            )
                                                        }
                                                        Switch(
                                                            checked = showMusicLyrics,
                                                            onCheckedChange = { enabled ->
                                                                showMusicLyrics = enabled
                                                                if (enabled && musicLyricsInput.isBlank()) {
                                                                    musicLyricsInput = StoryMediaHelper.defaultLyricsForTrack(
                                                                        songTitleInput.ifBlank { track.title },
                                                                        songArtistInput.ifBlank { track.artist }
                                                                    )
                                                                }
                                                            },
                                                            modifier = Modifier.testTag("toggle_music_lyrics_switch")
                                                        )
                                                    }

                                                    AnimatedVisibility(visible = showMusicLyrics) {
                                                        OutlinedTextField(
                                                            value = musicLyricsInput,
                                                            onValueChange = { musicLyricsInput = it },
                                                            label = { Text("كلمات الأغنية على القصة", fontSize = 11.5.sp) },
                                                            placeholder = { Text("اكتب أو عدّل كلمات المقطع...") },
                                                            minLines = 2,
                                                            maxLines = 4,
                                                            shape = RoundedCornerShape(12.dp),
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .testTag("story_music_lyrics_input")
                                                        )
                                                    }

                                                    // 3. Quick Placement Presets + Drag Hint
                                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                        Text(
                                                            text = "مكان الأغنية على القصة (اسحبها في المعاينة أو اختر موضعاً)",
                                                            fontSize = 11.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f)
                                                        )
                                                        Row(
                                                            modifier = Modifier.fillMaxWidth(),
                                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                        ) {
                                                            listOf(
                                                                Triple("أعلى", 0.5f, 0.24f),
                                                                Triple("وسط", 0.5f, 0.50f),
                                                                Triple("أسفل", 0.5f, 0.78f),
                                                                Triple("يسار", 0.28f, 0.50f),
                                                                Triple("يمين", 0.72f, 0.50f)
                                                            ).forEach { (label, px, py) ->
                                                                val isNear = kotlin.math.abs(musicPosX - px) < 0.08f && kotlin.math.abs(musicPosY - py) < 0.08f
                                                                FilterChip(
                                                                    selected = isNear,
                                                                    onClick = {
                                                                        musicPosX = px
                                                                        musicPosY = py
                                                                    },
                                                                    label = { Text(label, fontSize = 10.5.sp) },
                                                                    modifier = Modifier.testTag("music_pos_preset_$label")
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Caption Input
                OutlinedTextField(
                    value = caption,
                    onValueChange = { caption = it },
                    label = { Text("اكتب تعليقاً على القصة...") },
                    placeholder = { Text("شارك لحظتك، إنجازك، أو حالتك اليوم...") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 90.dp)
                        .testTag("story_caption_input"),
                    shape = RoundedCornerShape(14.dp)
                )

                // Publish Button
                Button(
                    onClick = {
                        stopAudioPreview()
                        val finalCaption = caption.ifBlank { "قصة جديدة" }
                        isPosting = true
                        onPostStory(
                            finalCaption,
                            capturedMediaUri ?: "",
                            isBusiness,
                            24,
                            selectedFilter.id,
                            songTitleInput.trim().ifBlank { selectedAudio?.title.orEmpty() },
                            songArtistInput.trim().ifBlank { selectedAudio?.artist.orEmpty() },
                            selectedAudio?.uri.orEmpty(),
                            musicStartMs,
                            showMusicSticker,
                            showMusicLyrics,
                            musicLyricsInput.trim(),
                            musicPosX,
                            musicPosY,
                            selectedFontStyle.id
                        )
                        Toast.makeText(
                            context,
                            "تم نشر القصة بنجاح مع المؤثرات المختارة",
                            Toast.LENGTH_LONG
                        ).show()
                    },
                    enabled = (caption.isNotBlank() || capturedMediaUri != null || selectedAudio != null) && !isPosting,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = IndigoAccent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("publish_story_button")
                ) {
                    if (isPosting) {
                        CircularProgressIndicator(color = Color.White, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("جاري النشر...", fontWeight = FontWeight.Bold)
                    } else {
                        Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("نشر القصة الاحترافية", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    if (showMusicSelectionSheet) {
        MusicSelectionSheet(
            selectedTrackUri = selectedAudio?.uri.orEmpty(),
            onTrackSelected = { track ->
                stopAudioPreview()
                selectedAudio = StoryAudioTrack(
                    uri = track.previewUrl,
                    title = track.title,
                    artist = track.artist,
                    durationMs = track.durationMs
                )
                songTitleInput = track.title
                songArtistInput = track.artist
                musicStartMs = 0L
                musicLyricsInput = StoryMediaHelper.defaultLyricsForTrack(track.title, track.artist)
                Toast.makeText(context, "تم إرفاق: ${track.title}", Toast.LENGTH_SHORT).show()
            },
            onPickLocalAudioClick = {
                audioPickerLauncher.launch(arrayOf("audio/*"))
            },
            onDismiss = { showMusicSelectionSheet = false }
        )
    }
}
