package com.example.ui.components

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import coil.compose.AsyncImage
import kotlinx.coroutines.launch

data class PostComment(
    val id: String,
    val authorName: String,
    val authorRole: String = "",
    val authorAvatar: String = "",
    val content: String,
    val timeAgo: String = "الآن",
    val likesCount: Int = 0,
    val isLiked: Boolean = false,
    val isCraftsman: Boolean = false
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PostCommentsModal(
    postId: String,
    comments: List<PostComment> = emptyList(),
    pagedComments: LazyPagingItems<PostComment>? = null,
    onAddComment: ((String) -> Unit)? = null,
    onToggleCommentLike: ((String) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var newCommentText by remember { mutableStateOf("") }

    // Fallback session list only when caller doesn't pass persistent onAddComment callback
    val localFallbackComments = remember(postId) { mutableStateListOf<PostComment>() }
    val remotePagedItems = pagedComments?.itemSnapshotList?.items.orEmpty()
    val displayedComments = remember(comments, remotePagedItems, localFallbackComments.size, onAddComment) {
        if (onAddComment == null) {
            localFallbackComments.toList()
        } else {
            val localMap = comments.associateBy { it.id }
            val mergedRemote = remotePagedItems.map { remote ->
                localMap[remote.id]?.let { local ->
                    remote.copy(
                        likesCount = maxOf(remote.likesCount, local.likesCount),
                        isLiked = local.isLiked
                    )
                } ?: remote
            }
            val remoteIds = mergedRemote.map { it.id }.toSet()
            val extraLocal = comments.filterNot { remoteIds.contains(it.id) }
            (extraLocal + mergedRemote).distinctBy { it.id }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        contentWindowInsets = { WindowInsets(0) },
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.78f)
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 16.dp)
                .testTag("post_comments_modal")
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ChatBubbleOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = "التعليقات (${displayedComments.size})",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Default.Close, contentDescription = "إغلاق")
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.16f))

            // Scrollable Comments List (fills remaining vertical space cleanly)
            LazyColumn(
                state = listState,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(top = 10.dp, bottom = 24.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .testTag("comments_lazy_column")
            ) {
                if (displayedComments.isEmpty()) {
                    item(key = "comments_empty_state") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 36.dp)
                                .testTag("comments_empty_state"),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ChatBubbleOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f),
                                modifier = Modifier.size(36.dp)
                            )
                            Text(
                                text = "لا توجد تعليقات بعد",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "كن أول من يضيف تعليقاً على هذا المنشور",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                            )
                        }
                    }
                } else {
                    items(displayedComments, key = { it.id }) { comment ->
                        PostCommentRow(
                            comment = comment,
                            onToggleLike = {
                                if (onToggleCommentLike != null) {
                                    onToggleCommentLike(comment.id)
                                } else {
                                    val idx = localFallbackComments.indexOfFirst { it.id == comment.id }
                                    if (idx != -1) {
                                        val current = localFallbackComments[idx]
                                        val newLiked = !current.isLiked
                                        val newCount = if (newLiked) current.likesCount + 1 else maxOf(0, current.likesCount - 1)
                                        localFallbackComments[idx] = current.copy(isLiked = newLiked, likesCount = newCount)
                                    }
                                }
                            }
                        )
                    }
                    when (val appendState = pagedComments?.loadState?.append) {
                        is LoadState.Loading -> {
                            item(key = "comments_paging_loading") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp
                                    )
                                }
                            }
                        }
                        is LoadState.Error -> {
                            item(key = "comments_paging_error_${appendState.error.message.hashCode()}") {
                                Box(
                                    modifier = Modifier.fillMaxWidth(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    TextButton(onClick = { pagedComments?.retry() }) {
                                        Text("إعادة تحميل التعليقات", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                        else -> Unit
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.14f))
            Spacer(modifier = Modifier.height(8.dp))

            // Bottom Written Text Input Bar
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TextField(
                        value = newCommentText,
                        onValueChange = { newCommentText = it },
                        placeholder = {
                            Text(
                                text = "اكتب تعليقك هنا...",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                            )
                        },
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            disabledContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("comment_input_field"),
                        singleLine = false,
                        maxLines = 3
                    )

                    IconButton(
                        onClick = {
                            val trimmed = newCommentText.trim()
                            if (trimmed.isNotBlank()) {
                                if (onAddComment != null) {
                                    onAddComment(trimmed)
                                } else {
                                    localFallbackComments.add(
                                        0,
                                        PostComment(
                                            id = System.currentTimeMillis().toString(),
                                            authorName = "أنت",
                                            content = trimmed,
                                            timeAgo = "الآن"
                                        )
                                    )
                                }
                                newCommentText = ""
                                scope.launch {
                                    listState.animateScrollToItem(0)
                                }
                                Toast.makeText(context, "تم نشر تعليقك بنجاح", Toast.LENGTH_SHORT).show()
                            }
                        },
                        enabled = newCommentText.isNotBlank(),
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(
                                if (newCommentText.isNotBlank()) Color(0xFF0095F6)
                                else Color.Transparent
                            )
                            .testTag("send_comment_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "إرسال التعليق",
                            tint = if (newCommentText.isNotBlank()) Color.White else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

// Backward-compatible alias
@Composable
fun VoiceCommentsModal(
    postId: String,
    onDismiss: () -> Unit
) {
    PostCommentsModal(postId = postId, onDismiss = onDismiss)
}

@Composable
private fun PostCommentRow(
    comment: PostComment,
    onToggleLike: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.14f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                val hasAvatar = comment.authorAvatar.isNotBlank() &&
                    (comment.authorAvatar.startsWith("http") ||
                        comment.authorAvatar.startsWith("file") ||
                        comment.authorAvatar.startsWith("content") ||
                        comment.authorAvatar.startsWith("data:"))
                if (hasAvatar) {
                    AsyncImage(
                        model = comment.authorAvatar,
                        contentDescription = comment.authorName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.Person,
                        contentDescription = comment.authorName,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = comment.authorName,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "• ${comment.timeAgo}",
                        fontSize = 10.5.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                    )
                }

                Text(
                    text = comment.content,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onToggleLike() }
                    .padding(4.dp)
            ) {
                Icon(
                    imageVector = if (comment.isLiked) Icons.Default.Favorite else Icons.Outlined.FavoriteBorder,
                    contentDescription = "إعجاب بالتعليق",
                    tint = if (comment.isLiked) Color(0xFFEF4444) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                    modifier = Modifier.size(18.dp)
                )
                if (comment.likesCount > 0) {
                    Text(
                        text = "${comment.likesCount}",
                        fontSize = 10.5.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                    )
                }
            }
        }
    }
}
