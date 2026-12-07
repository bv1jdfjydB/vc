package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import com.example.data.model.JobType
import com.example.ui.theme.*
import com.example.util.PostMediaHelper
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class CreateContentType {
    SELECT,
    POST,
    REEL,
    STORY,
    VOICE_POST
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateContentModal(
    onDismiss: () -> Unit,
    initialType: CreateContentType = CreateContentType.SELECT,
    onCreatePost: (caption: String, imageUrl: String, videoUrl: String, thumbnailUrl: String, wilaya: String) -> Unit = { _, _, _, _, _ -> },
    onCreateReel: (caption: String, mediaUrl: String, thumbnailUrl: String, audioTitle: String) -> Unit = { _, _, _, _ -> },
    onCreateStory: (mediaUrl: String, caption: String) -> Unit = { _, _ -> },
    onOpenStoryStudio: (() -> Unit)? = null,
    onCreateProject: (title: String, profession: String, desc: String, budget: String, wilaya: String, deadline: Int, hasVoice: Boolean) -> Unit = { _, _, _, _, _, _, _ -> },
    onCreateServiceOffer: (title: String, profession: String, desc: String, price: String, wilaya: String) -> Unit = { _, _, _, _, _ -> },
    onCreateFindWorkerRequest: (profession: String, desc: String, budget: String, wilaya: String) -> Unit = { _, _, _, _ -> },
    onCreateJob: (title: String, type: JobType, wilaya: String, salary: String, exp: String, desc: String) -> Unit = { _, _, _, _, _, _ -> },
    onCreateVoicePost: (content: String, durationSec: Int, profession: String, wilaya: String) -> Unit = { _, _, _, _ -> }
) {
    var currentType by remember(initialType) { mutableStateOf(initialType) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = { BottomSheetDefaults.DragHandle() },
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
                .verticalScroll(rememberScrollState())
        ) {
            when (currentType) {
                CreateContentType.SELECT -> {
                    Text(
                        text = "إنشاء محتوى جديد",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "شارك صورة، لحظة في قصتك، أو ملاحظة صوتية مع متابعيك على izexs",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                        modifier = Modifier.padding(top = 4.dp, bottom = 18.dp)
                    )

                    CreateOptionCard(
                        icon = Icons.Default.AddPhotoAlternate,
                        title = "نشر منشور جديد",
                        subtitle = "شارك صورة أو تدوينة سريعة مع متابعيك",
                        badge = "منشور",
                        badgeColor = Color(0xFF0095F6),
                        onClick = { currentType = CreateContentType.POST }
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    CreateOptionCard(
                        icon = Icons.Default.AutoStories,
                        title = "نشر قصة (Story)",
                        subtitle = "فلاتر احترافية، نصوص، وأغنية مع الكلمات",
                        badge = "قصة",
                        badgeColor = EphemeralTimerColor,
                        onClick = {
                            if (onOpenStoryStudio != null) {
                                onOpenStoryStudio()
                            } else {
                                currentType = CreateContentType.STORY
                            }
                        }
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    CreateOptionCard(
                        icon = Icons.Default.Movie,
                        title = "نشر ريلز (Reels)",
                        subtitle = "أنشئ مقطع ريلز قصير وشاركه مع الجميع",
                        badge = "ريلز",
                        badgeColor = Color(0xFFE11D48),
                        onClick = { currentType = CreateContentType.REEL }
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    CreateOptionCard(
                        icon = Icons.Default.Mic,
                        title = "منشور صوتي",
                        subtitle = "سجل مقطعاً صوتياً قصيراً بصوتك وشاركه في الرئيسية",
                        badge = "صوت",
                        badgeColor = EmeraldPrimary,
                        onClick = { currentType = CreateContentType.VOICE_POST }
                    )
                }

                CreateContentType.POST -> {
                    SocialPostForm(
                        onBack = { currentType = CreateContentType.SELECT },
                        onSubmit = { caption, imageUrl, videoUrl, thumbnailUrl, wilaya ->
                            onCreatePost(caption, imageUrl, videoUrl, thumbnailUrl, wilaya)
                            onDismiss()
                        }
                    )
                }

                CreateContentType.REEL -> {
                    ReelForm(
                        onBack = {
                            if (initialType == CreateContentType.REEL) onDismiss()
                            else currentType = CreateContentType.SELECT
                        },
                        onSubmit = { caption, mediaUrl, thumbnailUrl, audioTitle ->
                            onCreateReel(caption, mediaUrl, thumbnailUrl, audioTitle)
                            onDismiss()
                        }
                    )
                }

                CreateContentType.STORY -> {
                    StoryForm(
                        onBack = { currentType = CreateContentType.SELECT },
                        onSubmit = { mediaUrl, caption ->
                            onCreateStory(mediaUrl, caption)
                            onDismiss()
                        }
                    )
                }

                CreateContentType.VOICE_POST -> {
                    VoicePostForm(
                        onBack = { currentType = CreateContentType.SELECT },
                        onSubmit = { content, durationSec, wilaya ->
                            onCreateVoicePost(content, durationSec, "", wilaya)
                            onDismiss()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun CreateOptionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    badge: String,
    badgeColor: Color,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.28f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = badgeColor.copy(alpha = 0.15f),
                modifier = Modifier.size(46.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = badgeColor,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = title,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = badgeColor.copy(alpha = 0.18f)
                    ) {
                        Text(
                            text = badge,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = badgeColor,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.68f),
                    lineHeight = 16.sp,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }

            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
            )
        }
    }
}

@Composable
private fun SocialPostForm(
    onBack: () -> Unit,
    onSubmit: (caption: String, imageUrl: String, videoUrl: String, thumbnailUrl: String, wilaya: String) -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var caption by remember { mutableStateOf("") }
    var selectedMediaUri by remember { mutableStateOf("") }
    var isSelectedVideo by remember { mutableStateOf(false) }
    var previewThumbnail by remember { mutableStateOf("") }
    var isPreparingMedia by remember { mutableStateOf(false) }
    var locationText by remember { mutableStateOf("الجزائر (16)") }

    val mediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            selectedMediaUri = uri.toString()
            isSelectedVideo = PostMediaHelper.isVideoUri(context, uri)
            previewThumbnail = ""
        }
    }

    LaunchedEffect(selectedMediaUri, isSelectedVideo) {
        if (selectedMediaUri.isNotBlank() && isSelectedVideo) {
            previewThumbnail = PostMediaHelper.extractVideoThumbnailDataUri(context, selectedMediaUri)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        FormHeader(title = "منشور جديد", onBack = onBack)

        if (selectedMediaUri.isNotBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                val previewModel = if (isSelectedVideo) {
                    previewThumbnail.ifBlank { selectedMediaUri }
                } else {
                    selectedMediaUri
                }
                SubcomposeAsyncImage(
                    model = previewModel,
                    contentDescription = "معاينة المنشور",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                    loading = {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(modifier = Modifier.size(28.dp))
                        }
                    },
                    error = {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isSelectedVideo) Icons.Default.Videocam else Icons.Default.Image,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(44.dp)
                            )
                        }
                    }
                )
                if (isSelectedVideo) {
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.65f),
                        modifier = Modifier.size(52.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.PlayArrow, contentDescription = "فيديو", tint = Color.White, modifier = Modifier.size(30.dp))
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color.Black.copy(alpha = 0.65f),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Default.Videocam, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                            Text("فيديو جاهز", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                IconButton(
                    onClick = {
                        selectedMediaUri = ""
                        isSelectedVideo = false
                        previewThumbnail = ""
                    },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.6f))
                ) {
                    Icon(Icons.Default.Close, contentDescription = "إزالة الوسائط", tint = Color.White, modifier = Modifier.size(18.dp))
                }
            }
        }

        OutlinedButton(
            onClick = {
                mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
            },
            enabled = !isPreparingMedia,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
        ) {
            Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (selectedMediaUri.isBlank()) "إرفاق صورة أو فيديو من المعرض" else "تغيير الصورة أو الفيديو",
                fontWeight = FontWeight.SemiBold
            )
        }

        OutlinedTextField(
            value = caption,
            onValueChange = { caption = it },
            label = { Text("اكتب تعليقاً أو منشوراً...") },
            minLines = 3,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp)
        )

        OutlinedTextField(
            value = locationText,
            onValueChange = { locationText = it },
            label = { Text("الموقع / الولاية") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp)
        )

        Button(
            onClick = {
                if (isPreparingMedia) return@Button
                coroutineScope.launch {
                    isPreparingMedia = true
                    val prepared = if (selectedMediaUri.isNotBlank()) {
                        PostMediaHelper.preparePostMedia(context, selectedMediaUri)
                    } else {
                        null
                    }
                    isPreparingMedia = false
                    onSubmit(
                        caption.trim().ifBlank { "منشور جديد على litpro" },
                        prepared?.imageUrl.orEmpty(),
                        prepared?.videoUrl.orEmpty(),
                        prepared?.thumbnailUrl.orEmpty(),
                        locationText.trim().ifBlank { "الجزائر (16)" }
                    )
                }
            },
            enabled = !isPreparingMedia && (caption.isNotBlank() || selectedMediaUri.isNotBlank()),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0095F6)),
            shape = RoundedCornerShape(24.dp)
        ) {
            if (isPreparingMedia) {
                CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("جاري تحميل المنشور...", fontWeight = FontWeight.Bold, color = Color.White)
            } else {
                Text("نشر", fontWeight = FontWeight.Bold, color = Color.White)
            }
        }
    }
}

@Composable
private fun ReelForm(
    onBack: () -> Unit,
    onSubmit: (caption: String, mediaUrl: String, thumbnailUrl: String, audioTitle: String) -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var caption by remember { mutableStateOf("") }
    var audioTitle by remember { mutableStateOf("") }
    var selectedMediaUri by remember { mutableStateOf("") }
    var isSelectedVideo by remember { mutableStateOf(false) }
    var previewThumbnail by remember { mutableStateOf("") }
    var isPreparingMedia by remember { mutableStateOf(false) }

    val mediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            selectedMediaUri = uri.toString()
            isSelectedVideo = PostMediaHelper.isVideoUri(context, uri)
            previewThumbnail = ""
        }
    }

    LaunchedEffect(selectedMediaUri, isSelectedVideo) {
        if (selectedMediaUri.isNotBlank() && isSelectedVideo) {
            previewThumbnail = PostMediaHelper.extractVideoThumbnailDataUri(context, selectedMediaUri)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        FormHeader(title = "إنشاء ريلز جديد", onBack = onBack)

        if (selectedMediaUri.isNotBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                SubcomposeAsyncImage(
                    model = previewThumbnail.ifBlank { selectedMediaUri },
                    contentDescription = "معاينة الريلز",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                    loading = {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(modifier = Modifier.size(28.dp))
                        }
                    },
                    error = {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Movie, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(44.dp))
                        }
                    }
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color.Black.copy(alpha = 0.65f),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Default.Movie, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                        Text("ريلز جاهز", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
                IconButton(
                    onClick = {
                        selectedMediaUri = ""
                        isSelectedVideo = false
                        previewThumbnail = ""
                    },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.6f))
                ) {
                    Icon(Icons.Default.Close, contentDescription = "إزالة", tint = Color.White, modifier = Modifier.size(18.dp))
                }
            }
        }

        OutlinedButton(
            onClick = {
                mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
            },
            enabled = !isPreparingMedia,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
        ) {
            Icon(Icons.Default.VideoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (selectedMediaUri.isBlank()) "اختيار فيديو أو صورة للريلز" else "تغيير الوسائط ✓",
                fontWeight = FontWeight.SemiBold
            )
        }

        OutlinedTextField(
            value = caption,
            onValueChange = { caption = it },
            label = { Text("وصف الريلز...") },
            minLines = 3,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp)
        )

        OutlinedTextField(
            value = audioTitle,
            onValueChange = { audioTitle = it },
            label = { Text("اسم الصوت أو الأغنية (اختياري)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp)
        )

        Button(
            onClick = {
                if (isPreparingMedia) return@Button
                coroutineScope.launch {
                    isPreparingMedia = true
                    val prepared = if (selectedMediaUri.isNotBlank()) {
                        PostMediaHelper.preparePostMedia(context, selectedMediaUri)
                    } else {
                        null
                    }
                    isPreparingMedia = false
                    onSubmit(
                        caption.trim().ifBlank { "ريلز جديد على litpro" },
                        prepared?.videoUrl?.ifBlank { prepared.imageUrl } ?: selectedMediaUri,
                        prepared?.thumbnailUrl.orEmpty(),
                        audioTitle.trim()
                    )
                }
            },
            enabled = !isPreparingMedia && (caption.isNotBlank() || selectedMediaUri.isNotBlank()),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE11D48)),
            shape = RoundedCornerShape(24.dp)
        ) {
            if (isPreparingMedia) {
                CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("جاري معالجة الريلز...", fontWeight = FontWeight.Bold, color = Color.White)
            } else {
                Icon(Icons.Default.Movie, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("نشر الريلز", fontWeight = FontWeight.Bold, color = Color.White)
            }
        }
    }
}

@Composable
private fun StoryForm(
    onBack: () -> Unit,
    onSubmit: (mediaUrl: String, caption: String) -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var caption by remember { mutableStateOf("") }
    var selectedMediaUrl by remember { mutableStateOf("") }
    var isPreparingMedia by remember { mutableStateOf(false) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) selectedMediaUrl = uri.toString()
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        FormHeader(title = "نشر قصة جديدة", onBack = onBack)

        OutlinedButton(
            onClick = {
                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            enabled = !isPreparingMedia,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
        ) {
            Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(if (selectedMediaUrl.isBlank()) "اختيار صورة من المعرض" else "تم اختيار الصورة ✓")
        }

        OutlinedTextField(
            value = caption,
            onValueChange = { caption = it },
            label = { Text("أضف تعليقاً على القصة") },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp)
        )

        Button(
            onClick = {
                if (isPreparingMedia) return@Button
                coroutineScope.launch {
                    isPreparingMedia = true
                    val preparedMedia = if (selectedMediaUrl.isNotBlank()) {
                        val prepared = PostMediaHelper.preparePostMedia(context, selectedMediaUrl)
                        prepared.imageUrl.ifBlank { prepared.videoUrl.ifBlank { selectedMediaUrl } }
                    } else {
                        ""
                    }
                    isPreparingMedia = false
                    onSubmit(
                        preparedMedia,
                        caption.ifBlank { "قصة جديدة" }
                    )
                }
            },
            enabled = !isPreparingMedia && (caption.isNotBlank() || selectedMediaUrl.isNotBlank()),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            colors = ButtonDefaults.buttonColors(containerColor = EphemeralTimerColor),
            shape = RoundedCornerShape(24.dp)
        ) {
            if (isPreparingMedia) {
                CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("جاري تجهيز القصة...", fontWeight = FontWeight.Bold)
            } else {
                Icon(Icons.Default.AutoStories, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("نشر القصة", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun VoicePostForm(
    onBack: () -> Unit,
    onSubmit: (content: String, durationSec: Int, wilaya: String) -> Unit
) {
    var caption by remember { mutableStateOf("") }
    var wilaya by remember { mutableStateOf("الجزائر (16)") }
    var isRecording by remember { mutableStateOf(false) }
    var recordedSeconds by remember { mutableIntStateOf(0) }
    var hasRecorded by remember { mutableStateOf(false) }

    LaunchedEffect(isRecording) {
        if (isRecording) {
            recordedSeconds = 0
            while (isRecording && recordedSeconds < 60) {
                delay(1000)
                recordedSeconds += 1
            }
            if (recordedSeconds >= 60) {
                isRecording = false
                hasRecorded = true
            }
        }
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        FormHeader(title = "منشور صوتي", onBack = onBack)

        OutlinedTextField(
            value = caption,
            onValueChange = { caption = it },
            label = { Text("عنوان أو وصف قصير للمقطع...") },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp)
        )

        OutlinedTextField(
            value = wilaya,
            onValueChange = { wilaya = it },
            label = { Text("الموقع / الولاية") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp)
        )

        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(18) { index ->
                        val barHeight = if (isRecording) {
                            (12 + (index * 7) % 36).dp
                        } else if (hasRecorded) {
                            (8 + (index * 5) % 24).dp
                        } else {
                            6.dp
                        }
                        Box(
                            modifier = Modifier
                                .width(4.dp)
                                .height(barHeight)
                                .clip(CircleShape)
                                .background(
                                    if (isRecording) EmeraldPrimary
                                    else if (hasRecorded) ForestTeal
                                    else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                                )
                        )
                    }
                }

                Text(
                    text = if (isRecording) "جاري التسجيل... 00:${recordedSeconds.toString().padStart(2, '0')}"
                    else if (hasRecorded) "تم التسجيل ($recordedSeconds ثانية)"
                    else "اضغط على الميكروفون للتسجيل",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isRecording) AmberGold else MaterialTheme.colorScheme.onSurface
                )

                IconButton(
                    onClick = {
                        if (isRecording) {
                            isRecording = false
                            hasRecorded = true
                        } else {
                            isRecording = true
                            hasRecorded = false
                        }
                    },
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(if (isRecording) Color(0xFFEF4444) else EmeraldPrimary)
                ) {
                    Icon(
                        imageVector = if (isRecording) Icons.Default.Stop else Icons.Default.Mic,
                        contentDescription = "تسجيل صوتي",
                        tint = Color.White,
                        modifier = Modifier.size(32.dp)
                    )
                }
            }
        }

        Button(
            onClick = {
                val sec = if (recordedSeconds > 0) recordedSeconds else 15
                onSubmit(
                    caption.ifBlank { "ملاحظة صوتية على izexs" },
                    sec,
                    wilaya
                )
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
            shape = RoundedCornerShape(24.dp)
        ) {
            Text("نشر المقطع الصوتي", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun FormHeader(title: String, onBack: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            fontSize = 17.sp,
            fontWeight = FontWeight.Black,
            color = MaterialTheme.colorScheme.onSurface
        )
        IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Default.Close, contentDescription = "رجوع")
        }
    }
}
