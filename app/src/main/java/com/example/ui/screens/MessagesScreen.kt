package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.GroupAdd
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.local.entities.EphemeralMessageEntity
import com.example.data.local.entities.UserProfileEntity
import com.example.data.local.entities.VoiceRoomEntity
import com.example.data.model.GroupChat
import com.example.ui.components.ConversationReadReceiptBadge
import com.example.ui.components.formatStoryTimeAgo
import com.example.ui.localization.LocalStrings
import com.example.ui.theme.AmberGold
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.IndigoAccent

private data class MessageThreadRow(
    val peer: UserProfileEntity,
    val latestMessage: EphemeralMessageEntity?,
    val unreadCount: Int
)

@Composable
fun MessagesScreen(
    peers: List<UserProfileEntity>,
    onSelectPeer: (UserProfileEntity) -> Unit,
    allMessages: List<EphemeralMessageEntity> = emptyList(),
    currentUserId: String = "",
    typingPeerIds: Set<String> = emptySet(),
    onSimulateAllRead: (() -> Unit)? = null,
    onBack: (() -> Unit)? = null,
    onViewPeerProfile: (UserProfileEntity) -> Unit = {},
    onStartVideoCall: (UserProfileEntity) -> Unit = {},
    groups: List<GroupChat> = emptyList(),
    onCreateGroup: (name: String, description: String, discoverable: Boolean, ephemeral24h: Boolean) -> Unit = { _, _, _, _ -> },
    onOpenGroup: (GroupChat) -> Unit = {},
    onRequestJoinGroup: (GroupChat) -> Unit = {},
    onCancelJoinRequest: (GroupChat) -> Unit = {},
    onCleanExpiredNow: (() -> Unit)? = null,
    voiceRooms: List<VoiceRoomEntity> = emptyList(),
    onJoinVoiceRoom: (VoiceRoomEntity) -> Unit = {},
    onCreateVoiceRoom: (title: String, topic: String, pitchGoal: String, region: String) -> Unit = { _, _, _, _ -> },
    modifier: Modifier = Modifier
) {
    val strings = LocalStrings.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedSectionIndex by remember { mutableIntStateOf(0) } // 0 = Direct, 1 = Groups, 2 = Voice Rooms
    var showCreateGroupDialog by remember { mutableStateOf(false) }
    var showNewChatDialog by remember { mutableStateOf(false) }

    val discoverablePeers = remember(peers, currentUserId) {
        peers.filter { it.id.isNotBlank() && (currentUserId.isBlank() || it.id != currentUserId) }
    }

    val threadRows = remember(peers, allMessages, currentUserId, searchQuery) {
        val peerMap = peers
            .filter { it.id.isNotBlank() && (currentUserId.isBlank() || it.id != currentUserId) }
            .associateBy { it.id }
            .toMutableMap()

        // Strictly scope messages to the signed-in account so no cross-account chats can ever appear
        val accountMessages = if (currentUserId.isBlank()) {
            emptyList()
        } else {
            allMessages.filter { msg ->
                (msg.senderId == currentUserId && msg.receiverId.isNotBlank() && msg.receiverId != currentUserId) ||
                    (msg.receiverId == currentUserId && msg.senderId.isNotBlank() && msg.senderId != currentUserId)
            }
        }

        accountMessages.forEach { msg ->
            val otherId = if (msg.senderId == currentUserId) msg.receiverId else msg.senderId
            if (otherId.isNotBlank() && otherId != currentUserId && !peerMap.containsKey(otherId)) {
                val fallbackName = if (msg.senderId == otherId && msg.senderName.isNotBlank()) {
                    msg.senderName
                } else {
                    "مستخدم litpro"
                }
                peerMap[otherId] = UserProfileEntity(
                    id = otherId,
                    name = fallbackName,
                    handle = "@${otherId.take(6)}"
                )
            }
        }

        val rows = peerMap.values.map { peer ->
            val conversationMessages = accountMessages.filter { msg ->
                (msg.senderId == peer.id && msg.receiverId == currentUserId) ||
                    (msg.senderId == currentUserId && msg.receiverId == peer.id)
            }.sortedByDescending { it.createdAt }

            val latest = conversationMessages.firstOrNull()
            val unread = conversationMessages.count { msg ->
                msg.senderId == peer.id && !msg.isRead && !msg.isSelfDestructed
            }
            MessageThreadRow(
                peer = peer,
                latestMessage = latest,
                unreadCount = unread
            )
        }

        val query = searchQuery.trim()
        // Per-account isolation: show ONLY existing conversations by default; discoverable peers appear only during explicit search or New Chat picker.
        val filtered = if (query.isBlank()) {
            rows.filter { it.latestMessage != null }
        } else {
            rows.filter { row ->
                row.peer.name.contains(query, ignoreCase = true) ||
                    row.peer.handle.contains(query, ignoreCase = true) ||
                    row.peer.companyName.contains(query, ignoreCase = true) ||
                    row.peer.wilaya.contains(query, ignoreCase = true) ||
                    row.latestMessage?.content?.contains(query, ignoreCase = true) == true
            }
        }

        filtered.sortedWith(
            compareByDescending<MessageThreadRow> { it.unreadCount > 0 }
                .thenByDescending { it.latestMessage?.createdAt ?: 0L }
                .thenBy { it.peer.name }
        )
    }

    val filteredGroups = remember(groups, searchQuery) {
        val q = searchQuery.trim()
        if (q.isBlank()) groups
        else groups.filter { g ->
            g.name.contains(q, ignoreCase = true) ||
                g.description.contains(q, ignoreCase = true) ||
                g.leaderName.contains(q, ignoreCase = true)
        }
    }
    val myGroups = remember(filteredGroups, currentUserId) {
        filteredGroups.filter { it.isMember(currentUserId) || it.leaderId == currentUserId }
    }
    val discoverableGroups = remember(filteredGroups, currentUserId) {
        filteredGroups.filter { !it.isMember(currentUserId) && it.leaderId != currentUserId }
    }
    val leaderPendingTotal = remember(groups, currentUserId) {
        groups.filter { it.leaderId == currentUserId }.sumOf { it.pendingMemberIds.size }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("messages_screen")
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (onBack != null) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("messages_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = strings.back,
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                Column {
                    Text(
                        text = strings.messagesTitle,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = strings.messagesPrivateNotice,
                        fontSize = 10.5.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val totalUnread = remember(threadRows) { threadRows.sumOf { it.unreadCount } }
                if (totalUnread > 0) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color(0xFF0095F6).copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = String.format(strings.messagesUnreadBadge, totalUnread),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF0095F6),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
                IconButton(
                    onClick = { showNewChatDialog = true },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("messages_new_chat_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.EditNote,
                        contentDescription = "بدء محادثة جديدة",
                        tint = IndigoAccent
                    )
                }
            }
        }

        // 24h Firestore Auto-Delete Status Pill + Quick Cleanup Button
        if (onCleanExpiredNow != null) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = IndigoAccent.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, IndigoAccent.copy(alpha = 0.22f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .testTag("firestore_ttl_banner")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.firestoreTtlBadge,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = IndigoAccent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = onCleanExpiredNow,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier
                            .heightIn(min = 36.dp)
                            .testTag("firestore_ttl_clean_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteSweep,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp),
                            tint = IndigoAccent
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = strings.cleanExpiredNow,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = IndigoAccent
                        )
                    }
                }
            }
        }

        // Clean Search Field
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = {
                Text(
                    text = strings.messagesSearchHint,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                    modifier = Modifier.size(20.dp)
                )
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = strings.close,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                focusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                unfocusedBorderColor = Color.Transparent
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .testTag("messages_search_input")
        )

        // Direct Chats / Groups Tab Switcher
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val isDirect = selectedSectionIndex == 0
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (isDirect) IndigoAccent else Color.Transparent,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clickable { selectedSectionIndex = 0 }
                    .testTag("messages_direct_tab")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ChatBubbleOutline,
                        contentDescription = null,
                        tint = if (isDirect) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = strings.directChatsTab,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isDirect) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            val isGroups = selectedSectionIndex == 1
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (isGroups) IndigoAccent else Color.Transparent,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clickable { selectedSectionIndex = 1 }
                    .testTag("messages_groups_tab")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Groups,
                        contentDescription = null,
                        tint = if (isGroups) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = strings.groupsTab,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isGroups) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                    if (leaderPendingTotal > 0) {
                        Spacer(modifier = Modifier.width(5.dp))
                        Badge(containerColor = MaterialTheme.colorScheme.error) {
                            Text("$leaderPendingTotal", color = Color.White, fontSize = 10.sp)
                        }
                    }
                }
            }

            val isVoiceRooms = selectedSectionIndex == 2
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (isVoiceRooms) IndigoAccent else Color.Transparent,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clickable { selectedSectionIndex = 2 }
                    .testTag("messages_voice_rooms_tab")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.RecordVoiceOver,
                        contentDescription = null,
                        tint = if (isVoiceRooms) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "غرف صوتية",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isVoiceRooms) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.TopCenter
        ) {
            if (selectedSectionIndex == 2) {
                VoiceRoomsScreen(
                    rooms = voiceRooms,
                    onJoinRoom = onJoinVoiceRoom,
                    onCreateRoom = onCreateVoiceRoom,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("voice_rooms_tab_content")
                )
            } else if (selectedSectionIndex == 1) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 600.dp)
                        .testTag("groups_tab_content"),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 36.dp)
                ) {
                    item(key = "create_group_header") {
                        Button(
                            onClick = { showCreateGroupDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = IndigoAccent),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("create_group_button")
                        ) {
                            Icon(Icons.Outlined.GroupAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(strings.createGroupBtn, fontWeight = FontWeight.Bold)
                        }
                    }

                    if (myGroups.isEmpty() && discoverableGroups.isEmpty()) {
                        item(key = "groups_empty") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(28.dp)
                                    .testTag("groups_empty_state"),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = IndigoAccent.copy(alpha = 0.12f),
                                    modifier = Modifier.size(60.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Outlined.Groups,
                                            contentDescription = null,
                                            tint = IndigoAccent,
                                            modifier = Modifier.size(28.dp)
                                        )
                                    }
                                }
                                Text(strings.noGroupsTitle, fontSize = 15.sp, fontWeight = FontWeight.Black)
                                Text(
                                    text = strings.noGroupsDesc,
                                    fontSize = 12.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    if (myGroups.isNotEmpty()) {
                        item(key = "my_groups_title") {
                            Text(
                                text = "${strings.myGroupsTitle} (${myGroups.size})",
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                        items(myGroups, key = { "my_grp_${it.groupId}" }) { group ->
                            val role = group.roleOf(currentUserId)
                            val isLeader = group.leaderId == currentUserId
                            Surface(
                                onClick = { onOpenGroup(group) },
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.18f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("group_card_${group.groupId}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = IndigoAccent.copy(alpha = 0.14f),
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Default.Groups,
                                                contentDescription = group.name,
                                                tint = IndigoAccent
                                            )
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = group.name,
                                                fontWeight = FontWeight.Black,
                                                fontSize = 15.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            if (role != null) {
                                                GroupRoleBadge(
                                                    role = role,
                                                    label = strings.groupRoleLabel(role.id)
                                                )
                                            }
                                        }
                                        Text(
                                            text = group.lastMessagePreview.ifBlank { group.description.ifBlank { strings.groupJoinedMemberHint } },
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (isLeader && group.pendingMemberIds.isNotEmpty()) {
                                        Badge(containerColor = MaterialTheme.colorScheme.error) {
                                            Text("${group.pendingMemberIds.size}", color = Color.White)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (discoverableGroups.isNotEmpty()) {
                        item(key = "discover_groups_title") {
                            Text(
                                text = "${strings.discoverGroupsTitle} (${discoverableGroups.size})",
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Black,
                                color = IndigoAccent
                            )
                        }
                        items(discoverableGroups, key = { "disc_grp_${it.groupId}" }) { group ->
                            val isPending = group.isPending(currentUserId)
                            Surface(
                                onClick = { onOpenGroup(group) },
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, IndigoAccent.copy(alpha = 0.2f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("discover_group_card_${group.groupId}")
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(group.name, fontWeight = FontWeight.Black, fontSize = 15.sp)
                                            Text(
                                                text = "${strings.roleLeader}: ${group.leaderName} • ${group.memberIds.size}",
                                                fontSize = 11.5.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (isPending) {
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                color = AmberGold.copy(alpha = 0.16f)
                                            ) {
                                                Text(
                                                    text = strings.pendingApprovalBadge,
                                                    fontSize = 10.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = AmberGold,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                )
                                            }
                                        }
                                    }
                                    if (group.description.isNotBlank()) {
                                        Text(
                                            text = group.description,
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        if (isPending) {
                                            OutlinedButton(
                                                onClick = { onCancelJoinRequest(group) },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(min = 48.dp)
                                                    .testTag("cancel_join_${group.groupId}")
                                            ) {
                                                Text(strings.cancelJoinRequestBtn, fontWeight = FontWeight.Bold)
                                            }
                                        } else {
                                            Button(
                                                onClick = { onRequestJoinGroup(group) },
                                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(min = 48.dp)
                                                    .testTag("request_join_${group.groupId}")
                                            ) {
                                                Text(strings.requestJoinBtn, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else if (threadRows.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(32.dp)
                        .testTag("messages_empty_state"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.size(64.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.ChatBubbleOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                    Text(
                        text = strings.messagesEmptyTitle,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = strings.messagesEmptySubtitle,
                        fontSize = 12.5.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Button(
                        onClick = { showNewChatDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = IndigoAccent),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("start_new_chat_button")
                    ) {
                        Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("بدء محادثة جديدة", fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 600.dp)
                        .testTag("messages_list"),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 32.dp)
                ) {
                    items(threadRows, key = { it.peer.id }) { row ->
                        val peer = row.peer
                        val latestMessage = row.latestMessage
                        val unreadCount = row.unreadCount
                        val isLastMsgByMe = latestMessage != null &&
                            currentUserId.isNotBlank() &&
                            latestMessage.senderId == currentUserId
                        val hasUnreadIncoming = unreadCount > 0 ||
                            (latestMessage != null && !latestMessage.isRead && !isLastMsgByMe)

                        Surface(
                            onClick = { onSelectPeer(peer) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("conversation_card_${peer.id}"),
                            shape = RoundedCornerShape(14.dp),
                            color = if (hasUnreadIncoming) {
                                Color(0xFF0095F6).copy(alpha = 0.08f)
                            } else {
                                Color.Transparent
                            },
                            border = if (hasUnreadIncoming) {
                                BorderStroke(1.dp, Color(0xFF0095F6).copy(alpha = 0.22f))
                            } else null
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(CircleShape)
                                        .clickable { onViewPeerProfile(peer) }
                                        .background(MaterialTheme.colorScheme.surfaceVariant),
                                    contentAlignment = Alignment.Center
                                ) {
                                    val hasPhoto = peer.avatarUrl.isNotBlank() &&
                                        (peer.avatarUrl.startsWith("http") ||
                                            peer.avatarUrl.startsWith("file") ||
                                            peer.avatarUrl.startsWith("content") ||
                                            peer.avatarUrl.startsWith("data:"))
                                    if (hasPhoto) {
                                        AsyncImage(
                                            model = peer.avatarUrl,
                                            contentDescription = peer.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Default.Person,
                                            contentDescription = peer.name,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(28.dp)
                                        )
                                    }
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Text(
                                            text = peer.name.ifBlank { "مستخدم litpro" },
                                            fontWeight = if (hasUnreadIncoming) FontWeight.Black else FontWeight.Bold,
                                            fontSize = 15.sp,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (peer.verificationStatus.contains("VERIFIED")) {
                                            Icon(
                                                imageVector = Icons.Default.Verified,
                                                contentDescription = "Verified",
                                                tint = Color(0xFF0095F6),
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(2.dp))

                                    val isPeerTyping = typingPeerIds.contains(peer.id)
                                    if (isPeerTyping) {
                                        Text(
                                            text = strings.typingNow,
                                            fontSize = 13.sp,
                                            color = Color(0xFF10B981),
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.testTag("messages_typing_indicator_${peer.id}")
                                        )
                                    } else if (latestMessage != null) {
                                        val snippetText = remember(latestMessage, isLastMsgByMe, strings.youPrefix) {
                                            val raw = when (latestMessage.mediaType) {
                                                "IMAGE" -> {
                                                    val parts = latestMessage.content.split("|")
                                                    val cap = if (parts.size > 1 && parts[1].isNotBlank()) ": ${parts[1]}" else ""
                                                    "📷 $cap"
                                                }
                                                "VIDEO" -> {
                                                    val parts = latestMessage.content.split("|")
                                                    val cap = if (parts.size > 1 && parts[1].isNotBlank()) ": ${parts[1]}" else ""
                                                    "🎥 $cap"
                                                }
                                                "VOICE" -> "🎙️ ${latestMessage.content.ifBlank { "00:15" }}"
                                                "BURN_ON_READ" -> "🔥"
                                                else -> latestMessage.content
                                            }
                                            if (isLastMsgByMe) "${strings.youPrefix}$raw" else raw
                                        }

                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            ConversationReadReceiptBadge(
                                                isLastMessageByMe = isLastMsgByMe,
                                                isRead = latestMessage.isRead,
                                                readAt = latestMessage.readAt,
                                                unreadCount = unreadCount
                                            )
                                            Text(
                                                text = snippetText,
                                                fontSize = 13.sp,
                                                color = if (hasUnreadIncoming) {
                                                    MaterialTheme.colorScheme.onSurface
                                                } else {
                                                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                                                },
                                                fontWeight = if (hasUnreadIncoming) FontWeight.Bold else FontWeight.Normal,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                        }
                                    } else {
                                        val subtitle = listOf(peer.handle, peer.wilaya)
                                            .filter { it.isNotBlank() }
                                            .joinToString(" • ")
                                            .ifBlank { strings.tapToStartChat }
                                        Text(
                                            text = subtitle,
                                            fontSize = 12.5.sp,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.End,
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (latestMessage != null) {
                                            Text(
                                                text = formatStoryTimeAgo(latestMessage.createdAt),
                                                fontSize = 11.sp,
                                                color = if (hasUnreadIncoming) {
                                                    Color(0xFF0095F6)
                                                } else {
                                                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                                                },
                                                fontWeight = if (hasUnreadIncoming) FontWeight.Bold else FontWeight.Normal
                                            )
                                        }

                                        if (hasUnreadIncoming) {
                                            Surface(
                                                shape = CircleShape,
                                                color = Color(0xFF0095F6),
                                                modifier = Modifier
                                                    .testTag("unread_dot_${peer.id}")
                                                    .size(10.dp)
                                            ) {}
                                        }
                                    }

                                    IconButton(
                                        onClick = { onViewPeerProfile(peer) },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("messages_view_profile_${peer.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.AccountCircle,
                                            contentDescription = peer.name,
                                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                                            modifier = Modifier.size(21.dp)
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

    if (showCreateGroupDialog) {
        CreateGroupDialog(
            onDismiss = { showCreateGroupDialog = false },
            onConfirm = { name, desc, discoverable, eph24h ->
                showCreateGroupDialog = false
                onCreateGroup(name, desc, discoverable, eph24h)
            }
        )
    }

    if (showNewChatDialog) {
        NewChatPickerDialog(
            peers = discoverablePeers,
            onSelectPeer = { selected ->
                showNewChatDialog = false
                onSelectPeer(selected)
            },
            onDismiss = { showNewChatDialog = false }
        )
    }
}

@Composable
private fun NewChatPickerDialog(
    peers: List<UserProfileEntity>,
    onSelectPeer: (UserProfileEntity) -> Unit,
    onDismiss: () -> Unit
) {
    var pickerQuery by remember { mutableStateOf("") }
    val filtered = remember(peers, pickerQuery) {
        val q = pickerQuery.trim()
        if (q.isBlank()) peers
        else peers.filter { p ->
            p.name.contains(q, ignoreCase = true) ||
                p.handle.contains(q, ignoreCase = true) ||
                p.wilaya.contains(q, ignoreCase = true)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("new_chat_picker_dialog"),
        title = { Text("بدء محادثة جديدة", fontWeight = FontWeight.Black, fontSize = 17.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = pickerQuery,
                    onValueChange = { pickerQuery = it },
                    placeholder = { Text("ابحث بالاسم أو @المعرف...", fontSize = 12.5.sp) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("new_chat_picker_search")
                )
                if (filtered.isEmpty()) {
                    Text(
                        text = "لا يوجد مستخدمون متاحون حالياً لبدء محادثة.",
                        fontSize = 12.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 280.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(filtered, key = { "picker_${it.id}" }) { peer ->
                            Surface(
                                onClick = { onSelectPeer(peer) },
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("new_chat_peer_${peer.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = IndigoAccent.copy(alpha = 0.14f),
                                        modifier = Modifier.size(38.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = peer.name.take(1).ifBlank { "L" }.uppercase(),
                                                fontWeight = FontWeight.Bold,
                                                color = IndigoAccent
                                            )
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = peer.name.ifBlank { "مستخدم litpro" },
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = listOf(peer.handle, peer.wilaya)
                                                .filter { it.isNotBlank() }
                                                .joinToString(" • "),
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Default.ChatBubbleOutline,
                                        contentDescription = null,
                                        tint = IndigoAccent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("إغلاق")
            }
        }
    )
}

@Composable
private fun CreateGroupDialog(
    onDismiss: () -> Unit,
    onConfirm: (name: String, description: String, discoverable: Boolean, ephemeral24h: Boolean) -> Unit
) {
    val strings = LocalStrings.current
    var name by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var isDiscoverable by remember { mutableStateOf(true) }
    var isEphemeral24h by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("create_group_dialog"),
        title = { Text(strings.createGroupBtn, fontWeight = FontWeight.Black, fontSize = 17.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = strings.leaderAdmissionBanner,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = IndigoAccent
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(strings.groupNameLabel) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_group_name_input")
                )
                OutlinedTextField(
                    value = desc,
                    onValueChange = { desc = it },
                    label = { Text(strings.groupDescLabel) },
                    maxLines = 2,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_group_desc_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(strings.discoverableGroupToggle, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    Switch(checked = isDiscoverable, onCheckedChange = { isDiscoverable = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(strings.groupEphemeral24hLabel, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    Switch(checked = isEphemeral24h, onCheckedChange = { isEphemeral24h = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name.trim(), desc.trim(), isDiscoverable, isEphemeral24h) },
                enabled = name.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = IndigoAccent),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("create_group_confirm_button")
            ) {
                Text(strings.save, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(strings.cancel)
            }
        }
    )
}
