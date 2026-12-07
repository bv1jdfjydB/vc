package com.example.ui.components

import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import coil.compose.AsyncImage
import coil.compose.SubcomposeAsyncImage
import com.example.data.local.entities.SocialPostEntity
import com.example.data.local.entities.UserProfileEntity
import com.example.util.Media3VideoCacheManager
import com.example.util.PostMediaHelper
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

data class ReelItem(
    val id: String,
    val authorId: String,
    val authorName: String,
    val authorHandle: String,
    val authorAvatar: String,
    val authorProfession: String,
    val wilaya: String,
    val videoCoverUrl: String,
    val description: String,
    val audioTitle: String,
    val priceOrBudget: String = "",
    val initialLikes: Int = 0,
    val isLiked: Boolean = false,
    val commentsCount: Int = 0,
    val sharesCount: Int = 0,
    val isVerified: Boolean = false,
    val videoPlayUrl: String = ""
)

val defaultAlgerianReels: List<ReelItem> = emptyList()

@Composable
fun ReelsFeedView(
    onOpenChatWithUser: (UserProfileEntity) -> Unit,
    onToggleFollowUser: (String) -> Unit,
    followingUserIds: Set<String>,
    reels: List<SocialPostEntity> = emptyList(),
    allUsers: List<UserProfileEntity> = emptyList(),
    onCreateReelClick: () -> Unit = {},
    onToggleLike: (String, Boolean) -> Unit = { _, _ -> },
    onOpenComments: ((String) -> Unit)? = null,
    onRepostReel: ((ReelItem, String?) -> Unit)? = null,
    savedPostIds: Set<String> = emptySet(),
    onToggleSavePost: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val mappedReels = remember(reels, allUsers) {
        reels.map { post ->
            val liveUser = allUsers.firstOrNull { it.id == post.authorId }
            val resolvedName = liveUser?.name?.takeIf { it.isNotBlank() } ?: post.authorName.ifBlank { "مستخدم litpro" }
            val resolvedHandle = liveUser?.handle?.takeIf { it.isNotBlank() } ?: post.authorHandle
            val resolvedAvatar = liveUser?.avatarUrl.orEmpty()
            val resolvedWilaya = liveUser?.wilaya?.takeIf { it.isNotBlank() } ?: post.wilaya
            val resolvedPlayUrl = post.videoUrl.ifBlank {
                if (PostMediaHelper.isVideoSource(post.imageUrl, post.videoUrl, post.postType)) post.imageUrl else ""
            }
            val resolvedCover = post.thumbnailUrl.ifBlank {
                if (resolvedPlayUrl != post.imageUrl) post.imageUrl else ""
            }.ifBlank { resolvedPlayUrl }

            ReelItem(
                id = post.id,
                authorId = post.authorId,
                authorName = resolvedName,
                authorHandle = resolvedHandle,
                authorAvatar = resolvedAvatar,
                authorProfession = liveUser?.bio.orEmpty(),
                wilaya = resolvedWilaya,
                videoCoverUrl = resolvedCover,
                description = post.content,
                audioTitle = post.professionTag.ifBlank { "الصوت الأصلي • $resolvedName" },
                priceOrBudget = "",
                initialLikes = post.likesCount,
                isLiked = post.isLiked,
                commentsCount = post.commentsCount,
                sharesCount = post.sharesCount,
                isVerified = (liveUser?.verificationStatus ?: post.authorVerification).contains("VERIFIED"),
                videoPlayUrl = resolvedPlayUrl
            )
        }
    }

    if (mappedReels.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(Color.Black)
                .statusBarsPadding()
                .navigationBarsPadding()
                .testTag("reels_empty_state")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "ريلز",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Black,
                    color = Color.White
                )
                IconButton(
                    onClick = onCreateReelClick,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Videocam,
                        contentDescription = "إنشاء ريلز",
                        tint = Color.White,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }

            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
                    modifier = Modifier.size(76.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.Movie,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(36.dp)
                        )
                    }
                }
                Text(
                    text = "لا توجد مقاطع ريلز حالياً",
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Black
                )
                Text(
                    text = "أنشئ أول ريلز خاص بك وشاركه مع متابعيك على litpro",
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = 13.sp
                )
                Button(
                    onClick = onCreateReelClick,
                    shape = RoundedCornerShape(24.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFE11D48),
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("create_first_reel_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("إنشاء ريلز", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }
        }
        return
    }

    val pagerState = rememberPagerState(pageCount = { mappedReels.size })
    val pagerContext = LocalContext.current

    // Prefetch the next 1-2 upcoming Reels into Media3 SimpleCache for instant swipe playback
    LaunchedEffect(pagerState.currentPage, mappedReels) {
        val nextUrl = mappedReels.getOrNull(pagerState.currentPage + 1)?.videoPlayUrl.orEmpty()
        if (nextUrl.isNotBlank()) {
            Media3VideoCacheManager.prefetchVideo(pagerContext, nextUrl)
        }
        val afterNextUrl = mappedReels.getOrNull(pagerState.currentPage + 2)?.videoPlayUrl.orEmpty()
        if (afterNextUrl.isNotBlank()) {
            Media3VideoCacheManager.prefetchVideo(pagerContext, afterNextUrl)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("reels_vertical_pager_container")
    ) {
        VerticalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
            key = { index -> mappedReels[index].id }
        ) { pageIndex ->
            val reel = mappedReels[pageIndex]
            val isCurrentPage = pagerState.currentPage == pageIndex
            ReelCard(
                reel = reel,
                isActive = isCurrentPage,
                isFollowing = followingUserIds.contains(reel.authorId),
                isSaved = savedPostIds.contains(reel.id),
                onToggleSave = { onToggleSavePost(reel.id) },
                onToggleFollow = { onToggleFollowUser(reel.authorId) },
                onToggleLike = { onToggleLike(reel.id, reel.isLiked) },
                onOpenComments = onOpenComments?.let { cb -> { cb(reel.id) } },
                onCreateReelClick = onCreateReelClick,
                onRepost = { quote -> onRepostReel?.invoke(reel, quote) },
                onChat = {
                    val user = allUsers.firstOrNull { it.id == reel.authorId } ?: UserProfileEntity(
                        id = reel.authorId,
                        name = reel.authorName,
                        handle = reel.authorHandle,
                        verificationStatus = if (reel.isVerified) "VERIFIED_BUSINESS" else "UNVERIFIED",
                        wilaya = reel.wilaya,
                        bio = reel.authorProfession,
                        avatarUrl = reel.authorAvatar
                    )
                    onOpenChatWithUser(user)
                }
            )
        }
    }
}

@Composable
fun ReelCard(
    reel: ReelItem,
    isActive: Boolean,
    isFollowing: Boolean,
    onToggleFollow: () -> Unit,
    onToggleLike: () -> Unit = {},
    onOpenComments: (() -> Unit)? = null,
    onCreateReelClick: () -> Unit = {},
    onRepost: (String?) -> Unit = {},
    onChat: () -> Unit,
    isSaved: Boolean = false,
    onToggleSave: () -> Unit = {}
) {
    val context = LocalContext.current
    var isLiked by remember(reel.id, reel.isLiked) { mutableStateOf(reel.isLiked) }
    var likesCount by remember(reel.id, reel.initialLikes) { mutableIntStateOf(reel.initialLikes) }
    var isPlaying by remember { mutableStateOf(true) }
    var showHeartAnimation by remember { mutableStateOf(false) }
    var showCommentsSheet by remember { mutableStateOf(false) }
    var isReposted by remember { mutableStateOf(false) }
    var repostsCount by remember { mutableIntStateOf(reel.sharesCount) }
    var showRepostSheet by remember { mutableStateOf(false) }
    var userQuoteComment by remember { mutableStateOf("") }

    // Heart pop-up animation on double tap
    val heartScale by animateFloatAsState(
        targetValue = if (showHeartAnimation) 1.4f else 0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
        label = "heartScale"
    )

    // Simulating reel playback progress bar
    var progress by remember(isActive) { mutableFloatStateOf(0f) }

    LaunchedEffect(isActive, isPlaying) {
        if (isActive && isPlaying) {
            progress = 0f
            while (isActive && isPlaying) {
                delay(100)
                progress += 0.01f
                if (progress >= 1f) {
                    progress = 0f // loop
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = {
                        if (!isLiked) {
                            isLiked = true
                            likesCount += 1
                        }
                        showHeartAnimation = true
                    },
                    onTap = {
                        isPlaying = !isPlaying
                    }
                )
            }
    ) {
        // 1. Full-screen Video Playback + Thumbnail Cover
        val hasPlayableVideo = reel.videoPlayUrl.isNotBlank() && PostMediaHelper.isVideoSource(reel.videoPlayUrl, reel.videoPlayUrl, "REEL")
        val initialCover = if (reel.videoCoverUrl.isNotBlank() &&
            reel.videoCoverUrl != reel.videoPlayUrl &&
            (!hasPlayableVideo || !PostMediaHelper.isVideoPathString(reel.videoCoverUrl))
        ) reel.videoCoverUrl else ""
        var extractedCover by remember(reel.videoPlayUrl) { mutableStateOf("") }
        LaunchedEffect(reel.videoPlayUrl, initialCover) {
            if (hasPlayableVideo && initialCover.isBlank()) {
                val resolvedForThumb = if (reel.videoPlayUrl.startsWith(PostMediaHelper.FBMEDIA_SCHEME_PREFIX, ignoreCase = true)) {
                    PostMediaHelper.resolvePlayableVideoUri(context, reel.videoPlayUrl)
                } else {
                    reel.videoPlayUrl
                }
                if (resolvedForThumb.isNotBlank()) {
                    extractedCover = PostMediaHelper.extractVideoThumbnailDataUri(context, resolvedForThumb)
                }
            }
        }
        val effectiveCover = extractedCover.ifBlank { initialCover }

        if (effectiveCover.isNotBlank()) {
            SubcomposeAsyncImage(
                model = effectiveCover,
                contentDescription = reel.description,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                loading = {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Brush.verticalGradient(listOf(Color(0xFF1E293B), Color(0xFF0F172A)))),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp)
                    }
                },
                error = {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Brush.verticalGradient(listOf(Color(0xFF1E293B), Color(0xFF0F172A), Color.Black))),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Movie,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.25f),
                            modifier = Modifier.size(64.dp)
                        )
                    }
                }
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color(0xFF1E293B), Color(0xFF0F172A), Color.Black)
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Movie,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.25f),
                    modifier = Modifier.size(64.dp)
                )
            }
        }

        var resolvedVideoUri by remember(reel.id, reel.videoPlayUrl) {
            mutableStateOf(
                if (hasPlayableVideo && !reel.videoPlayUrl.startsWith(PostMediaHelper.FBMEDIA_SCHEME_PREFIX, ignoreCase = true)) {
                    reel.videoPlayUrl
                } else ""
            )
        }
        var isResolvingVideo by remember(reel.id, reel.videoPlayUrl) { mutableStateOf(false) }

        LaunchedEffect(hasPlayableVideo, isActive, reel.videoPlayUrl) {
            if (hasPlayableVideo && isActive && resolvedVideoUri.isBlank() && reel.videoPlayUrl.isNotBlank()) {
                isResolvingVideo = true
                resolvedVideoUri = PostMediaHelper.resolvePlayableVideoUri(context, reel.videoPlayUrl)
                isResolvingVideo = false
            }
        }

        if (hasPlayableVideo && isActive && resolvedVideoUri.isNotBlank()) {
            Media3VideoPlayer(
                videoUri = resolvedVideoUri,
                isPlaying = isPlaying && isActive,
                useController = false,
                cropToFill = true,
                loop = true,
                modifier = Modifier.fillMaxSize()
            )
        } else if (isResolvingVideo) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp, modifier = Modifier.size(34.dp))
            }
        }

        // Gradient overlay (dark at bottom for legible captions and actions, subtle at top)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.35f),
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.5f),
                            Color.Black.copy(alpha = 0.92f)
                        ),
                        startY = 0f,
                        endY = Float.POSITIVE_INFINITY
                    )
                )
        )

        // Play/Pause subtle icon indicator in center if paused
        AnimatedVisibility(
            visible = !isPlaying,
            enter = fadeIn() + scaleIn(),
            exit = fadeOut() + scaleOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.6f),
                modifier = Modifier.size(68.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = "تشغيل",
                        tint = Color.White,
                        modifier = Modifier.size(44.dp)
                    )
                }
            }
        }

        // Double-tap Big Red Heart Animation
        if (heartScale > 0.05f) {
            LaunchedEffect(showHeartAnimation) {
                if (showHeartAnimation) {
                    delay(700)
                    showHeartAnimation = false
                }
            }
            Box(
                modifier = Modifier.align(Alignment.Center),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Favorite,
                    contentDescription = null,
                    tint = Color(0xFFFF2D55),
                    modifier = Modifier
                        .size(100.dp * heartScale)
                )
            }
        }

        // Top Header: Reels Title & Create Reel Icon
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "ريلز",
                fontSize = 20.sp,
                fontWeight = FontWeight.Black,
                color = Color.White
            )

            IconButton(
                onClick = onCreateReelClick,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Videocam,
                    contentDescription = "إنشاء ريلز",
                    tint = Color.White,
                    modifier = Modifier.size(26.dp)
                )
            }
        }

        // Right-side Action Sidebar (Like, Comment, Share, Chat, Save) - Instagram Style
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 12.dp, bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Author Avatar with quick follow '+'
            Box(
                contentAlignment = Alignment.BottomCenter,
                modifier = Modifier.padding(bottom = 6.dp)
            ) {
                AsyncImage(
                    model = reel.authorAvatar,
                    contentDescription = reel.authorName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .clickable { onChat() }
                )
                if (!isFollowing) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFFEF4444),
                        modifier = Modifier
                            .offset(y = 8.dp)
                            .size(20.dp)
                            .clickable { onToggleFollow() }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = "متابعة",
                                tint = Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }

            // 2. Like Button
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(
                    onClick = {
                        isLiked = !isLiked
                        likesCount += if (isLiked) 1 else -1
                        onToggleLike()
                    },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = if (isLiked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = "إعجاب",
                        tint = if (isLiked) Color(0xFFFF2D55) else Color.White,
                        modifier = Modifier.size(32.dp)
                    )
                }
                Text(
                    text = "$likesCount",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            // 3. Comments Button
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(
                    onClick = {
                        if (onOpenComments != null) {
                            onOpenComments()
                        } else {
                            showCommentsSheet = true
                        }
                    },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ChatBubbleOutline,
                        contentDescription = "التعليقات",
                        tint = Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                }
                Text(
                    text = "${reel.commentsCount}",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            // 4. Repost Button (إعادة نشر الريل)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(
                    onClick = { showRepostSheet = true },
                    modifier = Modifier.size(44.dp).testTag("reel_repost_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Repeat,
                        contentDescription = "إعادة نشر",
                        tint = if (isReposted) Color(0xFF10B981) else Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                }
                Text(
                    text = if (isReposted) "أعدت النشر" else "$repostsCount",
                    color = if (isReposted) Color(0xFF10B981) else Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            // 5. Direct Message / Chat
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(
                    onClick = onChat,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "محادثة خاصة",
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                }
                Text(
                    text = "رسالة",
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            // 6. Bookmark / Save
            IconButton(
                onClick = {
                    onToggleSave()
                    Toast.makeText(
                        context,
                        if (!isSaved) "تم حفظ الريلز في حسابك" else "تمت إزالة الحفظ",
                        Toast.LENGTH_SHORT
                    ).show()
                },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("save_reel_button_${reel.id}")
            ) {
                Icon(
                    imageVector = if (isSaved) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                    contentDescription = "حفظ",
                    tint = if (isSaved) Color(0xFFFBBF24) else Color.White,
                    modifier = Modifier.size(30.dp)
                )
            }

            // 6. Rotating Audio Vinyl Disc (Instagram signature effect)
            val infiniteTransition = rememberInfiniteTransition(label = "disc")
            val rotation by infiniteTransition.animateFloat(
                initialValue = 0f,
                targetValue = 360f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 4000, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart
                ),
                label = "rotation"
            )

            Surface(
                shape = CircleShape,
                color = Color.DarkGray,
                border = BorderStroke(2.dp, Color.White.copy(alpha = 0.6f)),
                modifier = Modifier.size(32.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.GraphicEq,
                        contentDescription = "صوت",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // Bottom Left Info: Author, Profession, Description, Audio Track, Price
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth(0.78f)
                .padding(start = 16.dp, bottom = 26.dp, end = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Author row + Follow button
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = reel.authorName,
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Black
                )
                if (reel.isVerified) {
                    Icon(
                        imageVector = Icons.Default.Verified,
                        contentDescription = "موثق",
                        tint = Color(0xFF38BDF8),
                        modifier = Modifier.size(16.dp)
                    )
                }

                // Follow Button (if not following)
                if (!isFollowing) {
                    Button(
                        onClick = onToggleFollow,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = Color.Black
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                        modifier = Modifier.height(28.dp)
                    ) {
                        Text("متابعة +", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Profession and Wilaya badge
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color.White.copy(alpha = 0.2f)
                ) {
                    Text(
                        text = reel.authorProfession,
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color.Black.copy(alpha = 0.4f)
                ) {
                    Text(
                        text = reel.wilaya,
                        color = Color.White.copy(alpha = 0.9f),
                        fontSize = 11.sp,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            // Caption / Description
            Text(
                text = reel.description,
                color = Color.White,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )

            // Price / Budget Tag if present
            if (reel.priceOrBudget.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFF10B981).copy(alpha = 0.9f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AttachMoney,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = reel.priceOrBudget,
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black
                        )
                    }
                }
            }

            // Audio Track Line (Marquee-like style)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.MusicNote,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.8f),
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = reel.audioTitle,
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Bottom Progress Bar (Reels Video Scrub / Progress)
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(2.5.dp),
            color = Color.White,
            trackColor = Color.White.copy(alpha = 0.2f)
        )
    }

    // Comments Sheet
    if (showCommentsSheet) {
        ReelsCommentsBottomSheet(
            reel = reel,
            onDismiss = { showCommentsSheet = false }
        )
    }

    // Repost Sheet (إعادة نشر)
    if (showRepostSheet) {
        ReelsRepostBottomSheet(
            reel = reel,
            isAlreadyReposted = isReposted,
            onInstantRepost = {
                isReposted = true
                repostsCount += 1
                showRepostSheet = false
                onRepost(null)
                android.widget.Toast.makeText(context, "تمت إعادة نشر الريل في حسابك بنجاح", android.widget.Toast.LENGTH_SHORT).show()
            },
            onQuoteRepost = { quote ->
                isReposted = true
                repostsCount += 1
                userQuoteComment = quote
                showRepostSheet = false
                onRepost(quote)
                android.widget.Toast.makeText(context, "تمت إعادة نشر الريل مع ملاحظتك", android.widget.Toast.LENGTH_SHORT).show()
            },
            onUndoRepost = {
                isReposted = false
                if (repostsCount > 0) repostsCount -= 1
                showRepostSheet = false
                android.widget.Toast.makeText(context, "تم إلغاء إعادة النشر", android.widget.Toast.LENGTH_SHORT).show()
            },
            onDismiss = { showRepostSheet = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReelsCommentsBottomSheet(
    reel: ReelItem,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var newComment by remember { mutableStateOf("") }
    val comments = remember(reel.id) { mutableStateListOf<Pair<String, String>>() }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        contentWindowInsets = { WindowInsets(0) },
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.76f)
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "التعليقات (${comments.size})",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "إغلاق")
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(top = 6.dp, bottom = 24.dp)
            ) {
                if (comments.isEmpty()) {
                    item(key = "reel_comments_empty") {
                        Text(
                            text = "لا توجد تعليقات بعد",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                            modifier = Modifier.padding(vertical = 24.dp)
                        )
                    }
                } else {
                    items(comments) { (commentText, timeAgo) ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(34.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Default.Person,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = commentText,
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = timeAgo,
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                                )
                            }
                        }
                    }
                }
            }

            // Input field
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = newComment,
                    onValueChange = { newComment = it },
                    placeholder = { Text("أضف تعليقاً على هذا الريلز...", fontSize = 12.sp) },
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.weight(1f),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                    )
                )

                IconButton(
                    onClick = {
                        if (newComment.isNotBlank()) {
                            comments.add(0, newComment.trim() to "الآن")
                            newComment = ""
                        }
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .background(MaterialTheme.colorScheme.primary, CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "إرسال",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReelsRepostBottomSheet(
    reel: ReelItem,
    isAlreadyReposted: Boolean,
    onInstantRepost: () -> Unit,
    onQuoteRepost: (String) -> Unit,
    onUndoRepost: () -> Unit,
    onDismiss: () -> Unit
) {
    var quoteText by remember { mutableStateOf("") }
    var showQuoteInput by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Repeat,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Text(
                        text = "إعادة نشر الريل",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "إغلاق")
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))

            // Original Reel Preview info
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AsyncImage(
                        model = reel.videoCoverUrl,
                        contentDescription = reel.description,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(54.dp)
                            .clip(RoundedCornerShape(8.dp))
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = reel.authorName,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = reel.description,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (!showQuoteInput) {
                // Option 1: Instant Repost
                Button(
                    onClick = onInstantRepost,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("instant_repost_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Repeat, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isAlreadyReposted) "إعادة النشر مرة أخرى" else "إعادة نشر فورية",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                // Option 2: Repost with Note/Quote
                OutlinedButton(
                    onClick = { showQuoteInput = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("quote_repost_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.onSurface
                    )
                ) {
                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "إعادة نشر مع إضافة تعليق",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                // Option 3: Undo Repost if already reposted
                if (isAlreadyReposted) {
                    TextButton(
                        onClick = onUndoRepost,
                        modifier = Modifier.fillMaxWidth().testTag("undo_repost_button"),
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        )
                    ) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "إلغاء إعادة النشر",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            } else {
                // Quote Input View
                OutlinedTextField(
                    value = quoteText,
                    onValueChange = { quoteText = it },
                    label = { Text("أضف رأيك أو تعليقك على هذا الريل...") },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { showQuoteInput = false },
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("إلغاء")
                    }

                    Button(
                        onClick = {
                            if (quoteText.isNotBlank()) {
                                onQuoteRepost(quoteText)
                            }
                        },
                        enabled = quoteText.isNotBlank(),
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("نشر مع التعليق", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
