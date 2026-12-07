package com.example.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import coil.compose.SubcomposeAsyncImage
import com.example.data.local.entities.SocialPostEntity
import com.example.data.local.entities.StoryEntity
import com.example.data.local.entities.UserProfileEntity
import com.example.data.local.entities.VoiceRoomEntity
import com.example.data.model.FriendSuggestion
import com.example.data.model.JobListing
import com.example.data.model.NearbyCraftsman
import com.example.data.model.ProfileMode
import com.example.data.model.ProjectListing
import com.example.data.repository.AppRepository
import com.example.ui.components.*
import com.example.ui.theme.*
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import com.example.util.PostMediaHelper
import androidx.compose.ui.platform.testTag

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedScreen(
    posts: List<SocialPostEntity>,
    stories: List<StoryEntity>,
    craftsmen: List<NearbyCraftsman>,
    projects: List<ProjectListing>,
    jobs: List<JobListing>,
    allUsers: List<UserProfileEntity>,
    followingUserIds: Set<String>,
    voiceRooms: List<VoiceRoomEntity> = emptyList(),
    onJoinPitchRoom: ((VoiceRoomEntity) -> Unit)? = null,
    friendSuggestions: List<FriendSuggestion> = emptyList(),
    onAddFriend: (String) -> Unit = {},
    onDismissFriendSuggestion: (String) -> Unit = {},
    onToggleLike: (postId: String, currentIsLiked: Boolean) -> Unit,
    onOpenChatWithUser: (UserProfileEntity) -> Unit,
    onSendVoiceToWorker: (NearbyCraftsman) -> Unit,
    onToggleFollowUser: (String) -> Unit,
    onBlockUser: (String) -> Unit,
    onToggleWorkerAvailability: (String) -> Unit,
    onSubmitProposal: (String) -> Unit,
    onApplyToJob: (String) -> Unit,
    onToggleSaveJob: (String) -> Unit,
    onCreatePost: (content: String, isBusiness: Boolean, valuation: String, wilaya: String) -> Unit,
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
    ) -> Unit,
    onDeleteStory: (storyId: String) -> Unit,
    onRepostReel: ((ReelItem, String?) -> Unit)? = null,
    currentUserAvatar: String = "",
    activeProfileMode: ProfileMode = ProfileMode.SOCIAL,
    isModeFilterActive: Boolean = true,
    onToggleModeFilter: (Boolean) -> Unit = {},
    onSwitchProfileMode: (ProfileMode) -> Unit = {},
    reels: List<SocialPostEntity> = emptyList(),
    commentsMap: Map<String, List<AppRepository.StoredPostComment>> = emptyMap(),
    onAddPostComment: (postId: String, content: String) -> Unit = { _, _ -> },
    onToggleCommentLike: (postId: String, commentId: String) -> Unit = { _, _ -> },
    onCreateReelClick: () -> Unit = {},
    savedPostIds: Set<String> = emptySet(),
    onToggleSavePost: (String) -> Unit = {},
    onOpenPeerProfile: (UserProfileEntity) -> Unit = {},
    onSubmitModerationReport: (targetType: String, targetId: String, targetAuthorId: String, targetTitle: String, reason: String) -> Unit = { _, _, _, _, _ -> },
    pagedPosts: LazyPagingItems<SocialPostEntity>? = null,
    onRefreshFeed: (() -> Unit)? = null,
    onOpenCommentsForPost: ((String) -> Unit)? = null,
    pagedPostComments: LazyPagingItems<PostComment>? = null,
    modifier: Modifier = Modifier
) {
    var selectedSubTab by remember { mutableStateOf("ALL") } // "ALL", "NEARBY", "VOICE", "PROJECTS", "JOBS"
    var showCreateStoryDialog by remember { mutableStateOf(false) }
    var selectedStoryIndex by remember { mutableStateOf<Int?>(null) }
    var viewedStoryIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedPostForComments by remember { mutableStateOf<String?>(null) }
    var postToReportOrBlock by remember { mutableStateOf<SocialPostEntity?>(null) }
    val context = LocalContext.current

    // Scroll-aware state for 24h stories tray (collapses on scroll down, reveals on scroll up)
    val feedLazyListState = rememberLazyListState()
    var isStoriesTrayVisible by remember { mutableStateOf(true) }

    val nestedScrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val delta = available.y
                if (delta < -8f) {
                    // Scrolling down into feed: smoothly hide the stories bar
                    isStoriesTrayVisible = false
                } else if (delta > 8f) {
                    // Scrolling up towards top: smoothly restore the stories bar
                    isStoriesTrayVisible = true
                }
                return Offset.Zero
            }
        }
    }

    // Ensure stories tray is always visible when scrolled to the top of feed
    LaunchedEffect(feedLazyListState) {
        snapshotFlow {
            feedLazyListState.firstVisibleItemIndex to feedLazyListState.firstVisibleItemScrollOffset
        }.collect { (index, offset) ->
            if (index == 0 && offset <= 25) {
                isStoriesTrayVisible = true
            }
        }
    }

    FrostedGlassBackground {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = modifier
                    .fillMaxSize()
                    .nestedScroll(nestedScrollConnection)
            ) {
                if (selectedSubTab == "REELS") {
                    // Fullscreen Reels view with top bar to switch back or see title
                    Box(modifier = Modifier.fillMaxSize()) {
                        ReelsFeedView(
                            onOpenChatWithUser = onOpenChatWithUser,
                            onToggleFollowUser = onToggleFollowUser,
                            followingUserIds = followingUserIds,
                            reels = reels,
                            allUsers = allUsers,
                            onCreateReelClick = onCreateReelClick,
                            onToggleLike = onToggleLike,
                            onOpenComments = { postId ->
                                selectedPostForComments = postId
                                onOpenCommentsForPost?.invoke(postId)
                            },
                            onRepostReel = onRepostReel,
                            savedPostIds = savedPostIds,
                            onToggleSavePost = onToggleSavePost,
                            modifier = Modifier.fillMaxSize()
                        )

                        // Top bar inside Reels for easy navigation back to regular feed
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = Color.Black.copy(alpha = 0.5f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .statusBarsPadding()
                                .padding(start = 14.dp, top = 10.dp)
                                .clickable { selectedSubTab = "ALL" }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    Icons.Default.ArrowBack,
                                    contentDescription = "الرجوع للتصفح",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text("الرئيسية", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                } else {
                    // Section 1: 24-Hour Stories Tray (Collapsible on Scroll)
                    AnimatedVisibility(
                        visible = isStoriesTrayVisible,
                        enter = expandVertically(
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioLowBouncy,
                                stiffness = Spring.StiffnessMediumLow
                            )
                        ) + fadeIn(animationSpec = tween(220)),
                        exit = shrinkVertically(
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMediumLow
                            )
                        ) + fadeOut(animationSpec = tween(180))
                    ) {
                        StoriesTray(
                            stories = stories,
                            onStoryClick = { index ->
                                stories.getOrNull(index)?.let { story ->
                                    viewedStoryIds = viewedStoryIds + story.id
                                }
                                selectedStoryIndex = index
                            },
                            onStoryGroupClick = { group ->
                                val target = group.stories.firstOrNull { !viewedStoryIds.contains(it.id) }
                                    ?: group.stories.first()
                                viewedStoryIds = viewedStoryIds + target.id
                                val idx = stories.indexOfFirst { it.id == target.id }.takeIf { it >= 0 } ?: 0
                                selectedStoryIndex = idx
                            },
                            onAddStoryClick = { showCreateStoryDialog = true },
                            currentUserAvatar = currentUserAvatar,
                            viewedStoryIds = viewedStoryIds,
                            allUsers = allUsers
                        )
                    }

                    // Main Feed Column (Clean responsive feed)
                    val isBusinessMode = activeProfileMode.isBusinessOrInvestor
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        val roomPostsMap = remember(posts) { posts.associateBy { it.id } }
                        val pagedSnapshot = pagedPosts?.itemSnapshotList?.items.orEmpty()
                        val usePagedSource = pagedPosts != null && pagedPosts.itemCount > 0
                        val pagedIds = remember(pagedSnapshot) { pagedSnapshot.map { it.id }.toSet() }
                        val localPrependPosts = remember(posts, pagedIds, usePagedSource, isModeFilterActive, isBusinessMode) {
                            if (!usePagedSource) emptyList()
                            else posts.filter { post ->
                                !pagedIds.contains(post.id) &&
                                    (!isModeFilterActive || post.isBusinessPost == isBusinessMode)
                            }
                        }

                        LazyColumn(
                            state = feedLazyListState,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth()
                                .widthIn(max = 600.dp)
                        ) {
                            if (!usePagedSource && posts.isEmpty()) {
                                val isRefreshingFeed = pagedPosts?.loadState?.refresh is LoadState.Loading
                                item(key = "feed_empty_mode_context") {
                                    Surface(
                                        shape = RoundedCornerShape(18.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(24.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            if (isRefreshingFeed) {
                                                CircularProgressIndicator(
                                                    color = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(30.dp)
                                                )
                                                Text(
                                                    text = "جاري تحميل المنشورات...",
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 14.sp,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                            } else {
                                                Icon(
                                                    imageVector = Icons.Outlined.PhotoLibrary,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(36.dp)
                                                )
                                                Text(
                                                    text = "لا توجد منشورات حالياً",
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 15.sp,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                                Text(
                                                    text = "شارك أول صورة أو منشور مع أصدقائك على litpro",
                                                    fontSize = 12.5.sp,
                                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.68f)
                                                )
                                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    if (onRefreshFeed != null) {
                                                        OutlinedButton(
                                                            onClick = {
                                                                onRefreshFeed()
                                                                pagedPosts?.refresh()
                                                            },
                                                            shape = RoundedCornerShape(20.dp)
                                                        ) {
                                                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                                            Spacer(modifier = Modifier.width(4.dp))
                                                            Text("تحديث", fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                                        }
                                                    }
                                                    if (isModeFilterActive) {
                                                        Button(
                                                            onClick = { onToggleModeFilter(false) },
                                                            shape = RoundedCornerShape(20.dp)
                                                        ) {
                                                            Text("عرض جميع المنشورات", fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            if (usePagedSource && pagedPosts != null) {
                                if (localPrependPosts.isNotEmpty()) {
                                    items(localPrependPosts, key = { "local_${it.id}" }) { localPost ->
                                        FeedPostItemRow(
                                            post = localPost,
                                            roomPostsMap = roomPostsMap,
                                            allUsers = allUsers,
                                            followingUserIds = followingUserIds,
                                            savedPostIds = savedPostIds,
                                            commentsMap = commentsMap,
                                            isBusinessMode = isBusinessMode,
                                            onToggleLike = onToggleLike,
                                            onToggleSavePost = onToggleSavePost,
                                            onToggleFollowUser = onToggleFollowUser,
                                            onOpenComments = { pid ->
                                                selectedPostForComments = pid
                                                onOpenCommentsForPost?.invoke(pid)
                                            },
                                            onOpenChatWithUser = onOpenChatWithUser,
                                            onOpenPeerProfile = onOpenPeerProfile,
                                            onReportOrBlock = { postToReportOrBlock = it }
                                        )
                                    }
                                }
                                items(
                                    count = pagedPosts.itemCount,
                                    key = { index -> pagedPosts.peek(index)?.id ?: "paged_$index" }
                                ) { index ->
                                    val pagedItem = pagedPosts[index]
                                    if (pagedItem != null && (!isModeFilterActive || pagedItem.isBusinessPost == isBusinessMode)) {
                                        FeedPostItemRow(
                                            post = pagedItem,
                                            roomPostsMap = roomPostsMap,
                                            allUsers = allUsers,
                                            followingUserIds = followingUserIds,
                                            savedPostIds = savedPostIds,
                                            commentsMap = commentsMap,
                                            isBusinessMode = isBusinessMode,
                                            onToggleLike = onToggleLike,
                                            onToggleSavePost = onToggleSavePost,
                                            onToggleFollowUser = onToggleFollowUser,
                                            onOpenComments = { pid ->
                                                selectedPostForComments = pid
                                                onOpenCommentsForPost?.invoke(pid)
                                            },
                                            onOpenChatWithUser = onOpenChatWithUser,
                                            onOpenPeerProfile = onOpenPeerProfile,
                                            onReportOrBlock = { postToReportOrBlock = it }
                                        )
                                    }
                                }

                                when (val appendState = pagedPosts.loadState.append) {
                                    is LoadState.Loading -> {
                                        item(key = "feed_paging_loading") {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = 12.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(24.dp),
                                                    strokeWidth = 2.dp
                                                )
                                            }
                                        }
                                    }
                                    is LoadState.Error -> {
                                        item(key = "feed_paging_error_${appendState.error.message.hashCode()}") {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = 8.dp),
                                                horizontalArrangement = Arrangement.Center,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                TextButton(onClick = { pagedPosts.retry() }) {
                                                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text("إعادة تحميل المزيد", fontWeight = FontWeight.Bold)
                                                }
                                            }
                                        }
                                    }
                                    else -> Unit
                                }
                            } else {
                                items(posts, key = { it.id }) { post ->
                                    FeedPostItemRow(
                                        post = post,
                                        roomPostsMap = roomPostsMap,
                                        allUsers = allUsers,
                                        followingUserIds = followingUserIds,
                                        savedPostIds = savedPostIds,
                                        commentsMap = commentsMap,
                                        isBusinessMode = isBusinessMode,
                                        onToggleLike = onToggleLike,
                                        onToggleSavePost = onToggleSavePost,
                                        onToggleFollowUser = onToggleFollowUser,
                                        onOpenComments = { pid ->
                                            selectedPostForComments = pid
                                            onOpenCommentsForPost?.invoke(pid)
                                        },
                                        onOpenChatWithUser = onOpenChatWithUser,
                                        onOpenPeerProfile = onOpenPeerProfile,
                                        onReportOrBlock = { postToReportOrBlock = it }
                                    )
                                }
                            }

                            if (friendSuggestions.isNotEmpty()) {
                                item(key = "friend_suggestions_feed") {
                                    FriendSuggestionsSection(
                                        suggestions = friendSuggestions,
                                        onAddFriend = onAddFriend,
                                        onDismissSuggestion = onDismissFriendSuggestion,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Fullscreen story viewer overlay
            selectedStoryIndex?.let { index ->
                FullScreenStoryViewer(
                    stories = stories,
                    initialIndex = index,
                    onDismiss = { selectedStoryIndex = null },
                    onDeleteStory = { storyId ->
                        onDeleteStory(storyId)
                        selectedStoryIndex = null
                    },
                    onStoryViewed = { storyId ->
                        viewedStoryIds = viewedStoryIds + storyId
                    }
                )
            }

            // Text Comments Modal
            if (selectedPostForComments != null) {
                val targetPostId = selectedPostForComments!!
                val postCommentsList = commentsMap[targetPostId].orEmpty().map { stored ->
                    PostComment(
                        id = stored.id,
                        authorName = stored.authorName,
                        authorAvatar = stored.authorAvatar,
                        content = stored.content,
                        timeAgo = formatStoryTimeAgo(stored.timestamp),
                        likesCount = stored.likesCount,
                        isLiked = stored.isLiked
                    )
                }
                PostCommentsModal(
                    postId = targetPostId,
                    comments = postCommentsList,
                    pagedComments = pagedPostComments,
                    onAddComment = { text -> onAddPostComment(targetPostId, text) },
                    onToggleCommentLike = { commentId -> onToggleCommentLike(targetPostId, commentId) },
                    onDismiss = {
                        selectedPostForComments = null
                        onOpenCommentsForPost?.invoke("")
                    }
                )
            }

            // Create Story Dialog
            if (showCreateStoryDialog) {
                CreateStoryDialog(
                    defaultIsBusiness = activeProfileMode.isBusinessOrInvestor,
                    onDismiss = { showCreateStoryDialog = false },
                    onPostStory = { caption, mediaUrl, isBusiness, ttlHours, filterId, musicTitle, musicArtist, musicUri, musicStartMs, showMusicSticker, showMusicLyrics, musicLyrics, musicPosX, musicPosY, fontStyleId ->
                        onPostStory(
                            caption,
                            mediaUrl,
                            isBusiness,
                            ttlHours,
                            filterId,
                            musicTitle,
                            musicArtist,
                            musicUri,
                            musicStartMs,
                            showMusicSticker,
                            showMusicLyrics,
                            musicLyrics,
                            musicPosX,
                            musicPosY,
                            fontStyleId
                        )
                        showCreateStoryDialog = false
                    }
                )
            }

            // Report & Block Dialog (wired to Firestore moderation_reports)
            postToReportOrBlock?.let { targetPost ->
                ReportAndBlockDialog(
                    userName = targetPost.authorName,
                    onDismiss = { postToReportOrBlock = null },
                    onBlock = {
                        onBlockUser(targetPost.authorId.ifBlank { targetPost.authorName })
                        postToReportOrBlock = null
                        Toast.makeText(context, "تم حظر الحساب بنجاح", Toast.LENGTH_SHORT).show()
                    },
                    onReport = { reason ->
                        onSubmitModerationReport(
                            "POST",
                            targetPost.id,
                            targetPost.authorId,
                            targetPost.content.take(60).ifBlank { targetPost.authorName },
                            reason
                        )
                        postToReportOrBlock = null
                        Toast.makeText(context, "تم إرسال بلاغك للإدارة: $reason", Toast.LENGTH_SHORT).show()
                    }
                )
            }
        }
    }
}

@Composable
private fun FeedPostItemRow(
    post: SocialPostEntity,
    roomPostsMap: Map<String, SocialPostEntity>,
    allUsers: List<UserProfileEntity>,
    followingUserIds: Set<String>,
    savedPostIds: Set<String>,
    commentsMap: Map<String, List<AppRepository.StoredPostComment>>,
    isBusinessMode: Boolean,
    onToggleLike: (String, Boolean) -> Unit,
    onToggleSavePost: (String) -> Unit,
    onToggleFollowUser: (String) -> Unit,
    onOpenComments: (String) -> Unit,
    onOpenChatWithUser: (UserProfileEntity) -> Unit,
    onOpenPeerProfile: (UserProfileEntity) -> Unit,
    onReportOrBlock: (SocialPostEntity) -> Unit
) {
    val context = LocalContext.current
    val mergedPost = roomPostsMap[post.id]?.let { roomPost ->
        post.copy(
            isLiked = roomPost.isLiked,
            likesCount = maxOf(post.likesCount, roomPost.likesCount),
            commentsCount = maxOf(post.commentsCount, roomPost.commentsCount)
        )
    } ?: post

    if (mergedPost.isVoicePost) {
        VoicePostCard(
            post = mergedPost,
            onLike = { onToggleLike(mergedPost.id, mergedPost.isLiked) },
            onOpenVoiceComments = { onOpenComments(mergedPost.id) },
            onShare = { Toast.makeText(context, "تم نسخ رابط المنشور الصوتي", Toast.LENGTH_SHORT).show() }
        )
    } else {
        val isFollowing = followingUserIds.contains(mergedPost.authorId)
        val liveAuthor = remember(allUsers, mergedPost.authorId) {
            allUsers.firstOrNull { it.id == mergedPost.authorId }
        }
        val authorAvatarUrl = liveAuthor?.avatarUrl.orEmpty()
        val livePost = remember(mergedPost, liveAuthor, commentsMap) {
            val syncedCommentsCount = maxOf(mergedPost.commentsCount, commentsMap[mergedPost.id]?.size ?: 0)
            mergedPost.copy(
                authorName = liveAuthor?.name?.takeIf { it.isNotBlank() } ?: mergedPost.authorName,
                authorHandle = liveAuthor?.handle?.takeIf { it.isNotBlank() } ?: mergedPost.authorHandle,
                wilaya = liveAuthor?.wilaya?.takeIf { it.isNotBlank() } ?: mergedPost.wilaya,
                commentsCount = syncedCommentsCount
            )
        }
        val resolvedAuthor = liveAuthor ?: UserProfileEntity(
            id = mergedPost.authorId,
            name = livePost.authorName,
            handle = livePost.authorHandle,
            accountType = mergedPost.authorType,
            verificationStatus = mergedPost.authorVerification,
            wilaya = livePost.wilaya,
            bio = "مستخدم على منصة litpro"
        )
        SocialPostFeedCard(
            post = livePost,
            authorAvatarUrl = authorAvatarUrl,
            showBusinessDetails = isBusinessMode,
            isFollowing = isFollowing,
            isSaved = savedPostIds.contains(mergedPost.id),
            onToggleSave = { onToggleSavePost(mergedPost.id) },
            onToggleFollow = { onToggleFollowUser(mergedPost.authorId) },
            onLike = { onToggleLike(mergedPost.id, mergedPost.isLiked) },
            onOpenComments = { onOpenComments(mergedPost.id) },
            onMessageAuthor = { onOpenChatWithUser(resolvedAuthor) },
            onAuthorClick = { onOpenPeerProfile(resolvedAuthor) },
            onReportOrBlock = { onReportOrBlock(livePost) }
        )
    }
}

@Composable
fun SocialPostFeedCard(
    post: SocialPostEntity,
    isFollowing: Boolean,
    onToggleFollow: () -> Unit,
    onLike: () -> Unit,
    onOpenComments: () -> Unit,
    onMessageAuthor: () -> Unit,
    onReportOrBlock: () -> Unit,
    onOpenReels: () -> Unit = {},
    authorAvatarUrl: String = "",
    showBusinessDetails: Boolean = false,
    isSaved: Boolean = false,
    onToggleSave: () -> Unit = {},
    onAuthorClick: () -> Unit = {}
) {
    val context = LocalContext.current
    var isCaptionExpanded by remember { mutableStateOf(false) }
    val isDark = LocalIsDarkTheme.current

    val cardBgColor = MaterialTheme.colorScheme.surface
    val cardBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = if (isDark) 0.25f else 0.45f)
    val cardTextColor = MaterialTheme.colorScheme.onSurface
    val cardSecondaryTextColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f)
    val cardMutedTextColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f)
    val cardSubtleColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.48f)

    val avatarGradient = remember {
        Brush.linearGradient(
            colors = listOf(
                Color(0xFFF58529),
                Color(0xFFDD2A7B),
                Color(0xFF8134AF)
            )
        )
    }

    val relativeTime = remember(post.timestamp) {
        formatStoryTimeAgo(post.timestamp)
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = cardBgColor,
        border = BorderStroke(1.dp, cardBorderColor),
        shadowElevation = if (isDark) 0.dp else 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            // Header: Avatar, Name, Location/Time, Follow, Menu
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onAuthorClick() }
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(avatarGradient)
                            .padding(2.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = cardBgColor,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            if (authorAvatarUrl.isNotBlank()) {
                                AsyncImage(
                                    model = authorAvatarUrl,
                                    contentDescription = post.authorName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = post.authorName.take(1).uppercase(),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                        color = cardTextColor
                                    )
                                }
                            }
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = post.authorName,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = cardTextColor
                            )
                            if (post.authorVerification.contains("VERIFIED")) {
                                Icon(
                                    imageVector = Icons.Default.Verified,
                                    contentDescription = "حساب موثق",
                                    tint = Color(0xFF0095F6),
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                        if (post.wilaya.isNotBlank()) {
                            Text(
                                text = "${post.wilaya} • $relativeTime",
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = cardMutedTextColor
                            )
                        } else {
                            Text(
                                text = relativeTime,
                                fontSize = 11.sp,
                                color = cardMutedTextColor
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (!isFollowing) {
                        TextButton(
                            onClick = onToggleFollow,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.heightIn(min = 36.dp)
                        ) {
                            Text(
                                text = "متابعة",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF0095F6)
                            )
                        }
                    } else {
                        TextButton(
                            onClick = onToggleFollow,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier.heightIn(min = 36.dp)
                        ) {
                            Text(
                                text = "مُتابَع",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = cardMutedTextColor
                            )
                        }
                    }

                    IconButton(
                        onClick = onReportOrBlock,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = "خيارات",
                            tint = cardMutedTextColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // Show business tag/budget ONLY when Business mode is enabled in Settings
            if (showBusinessDetails && post.isBusinessPost) {
                if (post.professionTag.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.padding(top = 8.dp)
                    ) {
                        Text(
                            text = post.professionTag,
                            color = cardTextColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                if (post.priceOrBudget.isNotBlank() || post.investmentTarget.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("الميزانية:", fontSize = 12.sp, color = cardSecondaryTextColor)
                            Text(
                                text = post.priceOrBudget.ifBlank { post.investmentTarget },
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = EmeraldPrimary
                            )
                        }
                    }
                }
            }

            // Post Media (Photo or Video with Thumbnail & Inline Playback)
            val hasVideo = post.videoUrl.isNotBlank() ||
                PostMediaHelper.isVideoSource(post.imageUrl, post.videoUrl, post.postType)
            val playableVideoUrl = post.videoUrl.ifBlank { if (hasVideo) post.imageUrl else "" }
            val baseThumb = when {
                post.thumbnailUrl.isNotBlank() &&
                    post.thumbnailUrl != playableVideoUrl &&
                    (!hasVideo || !PostMediaHelper.isVideoPathString(post.thumbnailUrl)) -> post.thumbnailUrl
                !hasVideo -> post.imageUrl
                post.imageUrl.isNotBlank() &&
                    post.imageUrl != playableVideoUrl &&
                    !PostMediaHelper.isVideoPathString(post.imageUrl) -> post.imageUrl
                else -> ""
            }
            var extractedThumb by remember(playableVideoUrl) { mutableStateOf("") }
            LaunchedEffect(playableVideoUrl, baseThumb) {
                if (hasVideo && baseThumb.isBlank() && playableVideoUrl.isNotBlank()) {
                    val resolvedForThumb = if (playableVideoUrl.startsWith(PostMediaHelper.FBMEDIA_SCHEME_PREFIX, ignoreCase = true)) {
                        PostMediaHelper.resolvePlayableVideoUri(context, playableVideoUrl)
                    } else {
                        playableVideoUrl
                    }
                    if (resolvedForThumb.isNotBlank()) {
                        extractedThumb = PostMediaHelper.extractVideoThumbnailDataUri(context, resolvedForThumb)
                    }
                }
            }
            val displayMedia = baseThumb.ifBlank { extractedThumb }
            var isPlayingVideo by remember(post.id) { mutableStateOf(false) }
            var resolvedPlayableVideoUri by remember(playableVideoUrl) {
                mutableStateOf(
                    if (!playableVideoUrl.startsWith(PostMediaHelper.FBMEDIA_SCHEME_PREFIX, ignoreCase = true)) {
                        playableVideoUrl
                    } else ""
                )
            }
            var isResolvingPostVideo by remember(post.id) { mutableStateOf(false) }
            LaunchedEffect(isPlayingVideo, playableVideoUrl) {
                if (isPlayingVideo && resolvedPlayableVideoUri.isBlank() && playableVideoUrl.isNotBlank()) {
                    isResolvingPostVideo = true
                    resolvedPlayableVideoUri = PostMediaHelper.resolvePlayableVideoUri(context, playableVideoUrl)
                    isResolvingPostVideo = false
                    if (resolvedPlayableVideoUri.isBlank()) {
                        isPlayingVideo = false
                    }
                }
            }

            if (displayMedia.isNotBlank() || playableVideoUrl.isNotBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(4f / 3f)
                        .heightIn(min = 180.dp, max = 360.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    if (isPlayingVideo && resolvedPlayableVideoUri.isNotBlank()) {
                        Media3VideoPlayer(
                            videoUri = resolvedPlayableVideoUri,
                            isPlaying = true,
                            useController = true,
                            cropToFill = false,
                            onPlaybackError = { isPlayingVideo = false },
                            modifier = Modifier.fillMaxSize()
                        )
                        IconButton(
                            onClick = { isPlayingVideo = false },
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(8.dp)
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.6f))
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "إيقاف الفيديو", tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                    } else if (isResolvingPostVideo) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.primary,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(30.dp)
                        )
                    } else {
                        SubcomposeAsyncImage(
                            model = displayMedia,
                            contentDescription = post.content.take(40),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .then(
                                    if (hasVideo && playableVideoUrl.isNotBlank()) {
                                        Modifier.clickable { isPlayingVideo = true }
                                    } else {
                                        Modifier
                                    }
                                ),
                            loading = {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(MaterialTheme.colorScheme.surfaceVariant),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(
                                        color = MaterialTheme.colorScheme.primary,
                                        strokeWidth = 2.5.dp,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                            },
                            error = {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(MaterialTheme.colorScheme.surfaceVariant),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (hasVideo) Icons.Default.Videocam else Icons.Outlined.Image,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(36.dp)
                                        )
                                        if (hasVideo) {
                                            Text(
                                                text = "اضغط لتشغيل الفيديو",
                                                fontSize = 12.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        )

                        if (hasVideo && playableVideoUrl.isNotBlank()) {
                            Surface(
                                shape = CircleShape,
                                color = Color.Black.copy(alpha = 0.65f),
                                modifier = Modifier
                                    .size(56.dp)
                                    .clickable { isPlayingVideo = true }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.PlayArrow,
                                        contentDescription = "تشغيل الفيديو",
                                        tint = Color.White,
                                        modifier = Modifier.size(34.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Action Row: Like | Comments | Share | DM | Bookmark
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(
                        onClick = onLike,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            imageVector = if (post.isLiked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = "إعجاب",
                            tint = if (post.isLiked) Color(0xFFED4956) else cardTextColor,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    IconButton(
                        onClick = onOpenComments,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ChatBubbleOutline,
                            contentDescription = "التعليقات",
                            tint = cardTextColor,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    IconButton(
                        onClick = onMessageAuthor,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.Send,
                            contentDescription = "مراسلة",
                            tint = cardTextColor,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    IconButton(
                        onClick = {
                            Toast.makeText(context, "تم نسخ رابط المنشور", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Share,
                            contentDescription = "مشاركة",
                            tint = cardTextColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                IconButton(
                    onClick = {
                        onToggleSave()
                        Toast.makeText(
                            context,
                            if (!isSaved) "تم حفظ المنشور في حسابك" else "تم إلغاء الحفظ",
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("save_post_button_${post.id}")
                ) {
                    Icon(
                        imageVector = if (isSaved) Icons.Default.Bookmark else Icons.Outlined.BookmarkBorder,
                        contentDescription = "حفظ",
                        tint = if (isSaved) Color(0xFF0095F6) else cardTextColor,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            if (post.likesCount > 0) {
                Text(
                    text = "${post.likesCount} إعجاب",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = cardTextColor,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }

            if (post.content.isNotBlank()) {
                Column(
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .clickable { isCaptionExpanded = !isCaptionExpanded }
                ) {
                    Text(
                        text = "${post.authorName}  ${post.content}",
                        fontSize = 13.5.sp,
                        color = cardSecondaryTextColor,
                        lineHeight = 19.sp,
                        maxLines = if (isCaptionExpanded) 12 else 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (post.commentsCount > 0) {
                Text(
                    text = "عرض التعليقات (${post.commentsCount})",
                    fontSize = 12.sp,
                    color = cardMutedTextColor,
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .clickable { onOpenComments() }
                )
            }

            Text(
                text = relativeTime,
                fontSize = 10.5.sp,
                color = cardSubtleColor,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
}

@Composable
fun ReportAndBlockDialog(
    userName: String,
    onDismiss: () -> Unit,
    onBlock: () -> Unit,
    onReport: (String) -> Unit
) {
    var reportReason by remember { mutableStateOf("محتوى غير لائق أو احتيالي") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("خيارات الحساب: $userName", fontSize = 16.sp, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("اختر الإجراء الذي ترغب في اتخاذه لحماية تجربتك على المنصة:")

                OutlinedTextField(
                    value = reportReason,
                    onValueChange = { reportReason = it },
                    label = { Text("سبب الإبلاغ") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                )

                Button(
                    onClick = { onReport(reportReason) },
                    colors = ButtonDefaults.buttonColors(containerColor = AmberGold),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("إرسال بلاغ للإدارة", color = Color.Black, fontWeight = FontWeight.Bold)
                }

                Button(
                    onClick = onBlock,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444)),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("حظر هذا المستخدم نهائياً", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("إلغاء") }
        }
    )
}

/**
 * LivePitchRoomsFeedCarousel
 *
 * Horizontal feed tray presenting active Agora RTC pitch voice rooms.
 * Tapping any room directly presents the PitchVoiceRoomBottomSheet.
 */
@Composable
fun LivePitchRoomsFeedCarousel(
    rooms: List<VoiceRoomEntity>,
    onJoinRoom: (VoiceRoomEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color(0xFFDC2626),
                    modifier = Modifier.size(8.dp)
                ) {}
                Text(
                    text = "غرف العرض والنقاش المباشرة (Live Pitch)",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Black,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = "${rooms.size} غرف نشطة",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(horizontal = 2.dp, vertical = 4.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(rooms, key = { it.id }) { room ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                    shadowElevation = 2.dp,
                    modifier = Modifier
                        .width(260.dp)
                        .clickable { onJoinRoom(room) }
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f))
                            ) {
                                Text(
                                    text = room.region,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.GraphicEq,
                                    contentDescription = null,
                                    tint = EmeraldPrimary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "${room.listenersCount + room.speakersCount} مشارك",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = EmeraldPrimary
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Text(
                            text = room.title,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        Text(
                            text = "المؤسس: ${room.hostName.ifBlank { "كريم بن علي" }}",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = room.pitchGoal.ifBlank { "نقاش استثماري مفتوح" },
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = AmberGold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )

                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.primary
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Headphones,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = "استمع",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimary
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
