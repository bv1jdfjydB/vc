package com.example.ui.components

import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.entities.SocialPostEntity
import com.example.ui.theme.*
import kotlinx.coroutines.delay

@Composable
fun VoicePostCard(
    post: SocialPostEntity,
    onLike: () -> Unit,
    onOpenVoiceComments: () -> Unit,
    onShare: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isPlaying by remember { mutableStateOf(false) }
    var currentProgressSeconds by remember { mutableStateOf(0) }
    val durationSec = if (post.voiceDurationSeconds > 0) post.voiceDurationSeconds else 24

    val isDark = LocalIsDarkTheme.current
    val cardBgColor = if (isDark) Color(0xFF18181B) else Color.White
    val cardBorderColor = if (isDark) Color(0xFF2E2E32) else Color(0xFFE4E4E7)
    val cardTextColor = if (isDark) Color.White else Color(0xFF09090B)
    val cardSecondaryTextColor = if (isDark) Color(0xFFE4E4E7) else Color(0xFF27272A)
    val cardMutedTextColor = if (isDark) Color(0xFFA1A1AA) else Color(0xFF71717A)

    LaunchedEffect(isPlaying) {
        if (isPlaying) {
            while (isPlaying && currentProgressSeconds < durationSec) {
                delay(1000)
                currentProgressSeconds += 1
            }
            if (currentProgressSeconds >= durationSec) {
                isPlaying = false
                currentProgressSeconds = 0
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = cardBgColor,
        border = BorderStroke(1.dp, cardBorderColor),
        shadowElevation = if (isDark) 0.dp else 2.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Header: Author & Voice Post Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.12f),
                        modifier = Modifier.size(42.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Mic,
                                contentDescription = "Voice Post",
                                tint = cardTextColor,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(post.authorName, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = cardTextColor)
                            Icon(Icons.Default.Verified, contentDescription = null, tint = Color(0xFF0095F6), modifier = Modifier.size(15.dp))
                        }
                        Text(post.wilaya, fontSize = 11.sp, color = cardMutedTextColor)
                    }
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color.White.copy(alpha = 0.12f)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.Default.GraphicEq, contentDescription = null, tint = cardTextColor, modifier = Modifier.size(14.dp))
                        Text(
                            text = "منشور صوتي",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = cardTextColor
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Caption
            Text(
                text = post.content,
                fontSize = 14.sp,
                color = cardSecondaryTextColor,
                lineHeight = 20.sp
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Voice Playback Waveform Card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color.White.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.1f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Play/Pause FAB
                    IconButton(
                        onClick = { isPlaying = !isPlaying },
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = "Play Voice Note",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    // Interactive Sound Wave
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            repeat(24) { index ->
                                val isActive = (index.toFloat() / 24f) <= (currentProgressSeconds.toFloat() / durationSec)
                                val barHeight = if (isPlaying) {
                                    (6 + (index * 7) % 22).dp
                                } else {
                                    (6 + (index * 4) % 16).dp
                                }
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .height(barHeight)
                                        .clip(CircleShape)
                                        .background(if (isActive) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.3f))
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "00:${currentProgressSeconds.toString().padStart(2, '0')}",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "00:${durationSec.toString().padStart(2, '0')}",
                                fontSize = 10.sp,
                                color = cardMutedTextColor
                            )
                        }
                    }
                }
            }

            // Post Stats & Actions
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Like Button
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { onLike() }
                ) {
                    Icon(
                        imageVector = if (post.isLiked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = "Like",
                        tint = if (post.isLiked) Color(0xFFEF4444) else cardTextColor,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("${post.likesCount}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = cardTextColor)
                }

                // Text Comments Button (كتابة فقط)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { onOpenVoiceComments() }
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ChatBubbleOutline,
                        contentDescription = "Comments",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "التعليقات (${post.commentsCount + 3})",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                // Share Button
                IconButton(onClick = onShare, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = "Share",
                        tint = cardTextColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
