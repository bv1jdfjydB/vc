package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.GroupChat
import com.example.data.model.GroupMessage
import com.example.data.model.GroupRole
import com.example.ui.localization.LocalStrings
import com.example.ui.theme.AmberGold
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.IndigoAccent
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupChatScreen(
    group: GroupChat,
    messages: List<GroupMessage>,
    currentUserId: String,
    onSendMessage: (content: String, onDone: (Result<Unit>) -> Unit) -> Unit,
    onDeleteMessage: (messageId: String) -> Unit,
    onAdmitMember: (targetUserId: String, targetUserName: String, onDone: (Result<Unit>) -> Unit) -> Unit,
    onRejectJoinRequest: (targetUserId: String, onDone: (Result<Unit>) -> Unit) -> Unit,
    onAssignMemberRole: (targetUserId: String, role: GroupRole, onDone: (Result<Unit>) -> Unit) -> Unit,
    onRemoveOrLeaveMember: (targetUserId: String, onDone: (Result<Unit>) -> Unit) -> Unit,
    onRequestJoin: (onDone: (Result<Unit>) -> Unit) -> Unit,
    onCancelJoinRequest: (onDone: (Result<Unit>) -> Unit) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val strings = LocalStrings.current
    val isLeader = currentUserId.isNotBlank() && group.leaderId == currentUserId
    val isMember = group.isMember(currentUserId)
    val isPending = group.isPending(currentUserId)
    val myRole = group.roleOf(currentUserId)
    val canModerate = group.canModerateMessages(currentUserId)

    var messageInput by remember { mutableStateOf("") }
    var showManageDialog by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    BackHandler { onBack() }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("group_chat_screen"),
        topBar = {
            Column(modifier = Modifier.background(MaterialTheme.colorScheme.surface)) {
                TopAppBar(
                    title = {
                        Column {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = group.name.ifBlank { strings.groupsTab },
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Black,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (myRole != null) {
                                    GroupRoleBadge(
                                        role = myRole,
                                        label = strings.groupRoleLabel(myRole.id)
                                    )
                                }
                            }
                            Text(
                                text = "${group.memberIds.size} ${strings.membersTitle} • ${strings.roleLeader}: ${group.leaderName}",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("group_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = strings.back
                            )
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { showManageDialog = true },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("group_manage_button")
                        ) {
                            BadgedBox(
                                badge = {
                                    if (isLeader && group.pendingMemberIds.isNotEmpty()) {
                                        Badge(containerColor = MaterialTheme.colorScheme.error) {
                                            Text("${group.pendingMemberIds.size}", color = Color.White)
                                        }
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AdminPanelSettings,
                                    contentDescription = strings.manageGroupBtn,
                                    tint = if (isLeader) AmberGold else IndigoAccent
                                )
                            }
                        }
                    }
                )

                if (group.ephemeral24hEnabled) {
                    Surface(
                        color = IndigoAccent.copy(alpha = 0.09f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Schedule,
                                contentDescription = null,
                                tint = IndigoAccent,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = strings.ephem24hRuleNote,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding()
                .background(MaterialTheme.colorScheme.background)
        ) {
            if (!isMember) {
                // Strict Leader Admission Gate for non-members
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, IndigoAccent.copy(alpha = 0.3f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 520.dp)
                            .testTag("group_pending_gate_banner")
                    ) {
                        Column(
                            modifier = Modifier.padding(22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = AmberGold.copy(alpha = 0.16f),
                                modifier = Modifier.size(64.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.Security,
                                        contentDescription = null,
                                        tint = AmberGold,
                                        modifier = Modifier.size(32.dp)
                                    )
                                }
                            }

                            Text(
                                text = group.name,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Black
                            )
                            if (group.description.isNotBlank()) {
                                Text(
                                    text = group.description,
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = strings.leaderAdmissionBanner,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = IndigoAccent
                            )

                            if (isPending) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = AmberGold.copy(alpha = 0.18f)
                                ) {
                                    Text(
                                        text = strings.pendingApprovalBadge,
                                        color = AmberGold,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                                OutlinedButton(
                                    onClick = {
                                        onCancelJoinRequest { res ->
                                            if (res.isFailure) {
                                                Toast.makeText(
                                                    context,
                                                    res.exceptionOrNull()?.localizedMessage ?: strings.cancel,
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("group_gate_cancel_request_btn")
                                ) {
                                    Text(strings.cancelJoinRequestBtn, fontWeight = FontWeight.Bold)
                                }
                            } else {
                                Button(
                                    onClick = {
                                        onRequestJoin { res ->
                                            Toast.makeText(
                                                context,
                                                if (res.isSuccess) strings.groupPendingNotice else (res.exceptionOrNull()?.localizedMessage ?: strings.cancel),
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = IndigoAccent),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("group_gate_request_join_btn")
                                ) {
                                    Icon(Icons.Default.GroupAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(strings.requestJoinBtn, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag("group_messages_list"),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (messages.isEmpty()) {
                        item(key = "group_empty_messages") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 48.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = strings.emptyGroupMessages,
                                    fontSize = 13.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        items(messages, key = { it.messageId }) { msg ->
                            val isMine = msg.senderId == currentUserId
                            val senderRole = GroupRole.fromId(msg.senderRole)
                            val canDelete = isMine || canModerate
                            GroupMessageBubble(
                                message = msg,
                                isMine = isMine,
                                roleBadgeLabel = strings.groupRoleLabel(senderRole.id),
                                role = senderRole,
                                canDelete = canDelete,
                                deleteContentDesc = strings.deleteMessageBtn,
                                onDelete = { onDeleteMessage(msg.messageId) }
                            )
                        }
                    }
                }

                // Bottom Composer Bar
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = messageInput,
                            onValueChange = { messageInput = it },
                            placeholder = { Text(strings.typeGroupMessageHint, fontSize = 13.sp) },
                            singleLine = false,
                            maxLines = 3,
                            shape = RoundedCornerShape(22.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("group_message_input")
                        )

                        FilledIconButton(
                            onClick = {
                                val trimmed = messageInput.trim()
                                if (trimmed.isNotEmpty()) {
                                    messageInput = ""
                                    onSendMessage(trimmed) { res ->
                                        if (res.isFailure) {
                                            Toast.makeText(
                                                context,
                                                res.exceptionOrNull()?.localizedMessage ?: strings.cancel,
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                }
                            },
                            enabled = messageInput.isNotBlank(),
                            colors = IconButtonDefaults.filledIconButtonColors(containerColor = IndigoAccent),
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("group_send_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = strings.typeGroupMessageHint,
                                tint = Color.White
                            )
                        }
                    }
                }
            }
        }
    }

    if (showManageDialog) {
        GroupManagementDialog(
            group = group,
            currentUserId = currentUserId,
            onAdmitMember = { uid, name ->
                onAdmitMember(uid, name) { res ->
                    Toast.makeText(
                        context,
                        if (res.isSuccess) strings.memberAdmittedNotice else (res.exceptionOrNull()?.localizedMessage ?: strings.cancel),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            },
            onRejectRequest = { uid ->
                onRejectJoinRequest(uid) { res ->
                    if (res.isFailure) {
                        Toast.makeText(
                            context,
                            res.exceptionOrNull()?.localizedMessage ?: strings.cancel,
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            },
            onAssignRole = { uid, role ->
                onAssignMemberRole(uid, role) { res ->
                    if (res.isFailure) {
                        Toast.makeText(
                            context,
                            res.exceptionOrNull()?.localizedMessage ?: strings.cancel,
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            },
            onRemoveOrLeave = { uid ->
                onRemoveOrLeaveMember(uid) { res ->
                    if (res.isSuccess && uid == currentUserId) {
                        showManageDialog = false
                    } else if (res.isFailure) {
                        Toast.makeText(
                            context,
                            res.exceptionOrNull()?.localizedMessage ?: strings.cancel,
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            },
            onDismiss = { showManageDialog = false }
        )
    }
}

@Composable
private fun GroupMessageBubble(
    message: GroupMessage,
    isMine: Boolean,
    roleBadgeLabel: String,
    role: GroupRole,
    canDelete: Boolean,
    deleteContentDesc: String,
    onDelete: () -> Unit
) {
    val timeText = remember(message.createdAt) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(message.createdAt))
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("group_message_bubble_${message.messageId}"),
        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (isMine) 18.dp else 6.dp,
                bottomEnd = if (isMine) 6.dp else 18.dp
            ),
            color = if (isMine) IndigoAccent else MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.widthIn(max = 310.dp)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = message.senderName,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Black,
                        color = if (isMine) Color.White else MaterialTheme.colorScheme.onSurface
                    )
                    GroupRoleBadge(
                        role = role,
                        label = roleBadgeLabel,
                        onDarkSurface = isMine
                    )
                }

                Text(
                    text = message.content,
                    fontSize = 14.sp,
                    color = if (isMine) Color.White else MaterialTheme.colorScheme.onSurface
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = timeText,
                        fontSize = 10.sp,
                        color = if (isMine) Color.White.copy(alpha = 0.72f) else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (canDelete) {
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier
                                .size(32.dp)
                                .testTag("group_delete_msg_${message.messageId}")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Delete,
                                contentDescription = deleteContentDesc,
                                tint = if (isMine) Color.White.copy(alpha = 0.85f) else MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun GroupRoleBadge(
    role: GroupRole,
    label: String,
    onDarkSurface: Boolean = false
) {
    val badgeColor = when (role) {
        GroupRole.LEADER -> AmberGold
        GroupRole.ADMIN -> IndigoAccent
        GroupRole.DEPUTY_ADMIN -> EmeraldPrimary
        GroupRole.MEMBER -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val containerColor = if (onDarkSurface) {
        Color.White.copy(alpha = 0.22f)
    } else {
        badgeColor.copy(alpha = 0.14f)
    }
    val contentColor = if (onDarkSurface) Color.White else badgeColor

    Surface(
        shape = RoundedCornerShape(999.dp),
        color = containerColor
    ) {
        Text(
            text = label,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = contentColor,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun GroupManagementDialog(
    group: GroupChat,
    currentUserId: String,
    onAdmitMember: (userId: String, userName: String) -> Unit,
    onRejectRequest: (userId: String) -> Unit,
    onAssignRole: (userId: String, role: GroupRole) -> Unit,
    onRemoveOrLeave: (userId: String) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalStrings.current
    val isLeader = currentUserId.isNotBlank() && group.leaderId == currentUserId

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("group_management_dialog"),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(strings.manageGroupBtn, fontWeight = FontWeight.Black, fontSize = 17.sp)
                Text(
                    text = group.name,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 430.dp)
                    .testTag("group_management_lazy_list"),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item(key = "leader_banner") {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = AmberGold.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, AmberGold.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = strings.leaderAdmissionBanner,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                // STRICT LEADER-ONLY PENDING ADMISSION QUEUE
                if (isLeader) {
                    item(key = "pending_requests_header") {
                        Text(
                            text = "${strings.joinRequestsTitle} (${group.pendingMemberIds.size})",
                            fontWeight = FontWeight.Black,
                            fontSize = 13.5.sp,
                            color = IndigoAccent,
                            modifier = Modifier.testTag("leader_join_requests_section")
                        )
                    }
                    if (group.pendingMemberIds.isNotEmpty()) {
                        items(group.pendingMemberIds, key = { "pending_$it" }) { pendingUid ->
                            val pendingName = group.pendingMemberNames[pendingUid]
                                ?: group.memberNames[pendingUid]
                                ?: pendingUid.take(8)
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(pendingName, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = { onAdmitMember(pendingUid, pendingName) },
                                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("admit_member_$pendingUid")
                                        ) {
                                            Text(strings.admitMemberBtn, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                        OutlinedButton(
                                            onClick = { onRejectRequest(pendingUid) },
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("reject_member_$pendingUid")
                                        ) {
                                            Text(strings.rejectRequestBtn, fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                item(key = "members_header") {
                    Text(
                        text = "${strings.membersTitle} (${group.memberIds.size})",
                        fontWeight = FontWeight.Black,
                        fontSize = 13.5.sp
                    )
                }

                items(group.memberIds, key = { "member_$it" }) { memberUid ->
                    val memberName = group.memberNames[memberUid]
                        ?: if (memberUid == group.leaderId) group.leaderName else memberUid.take(8)
                    val memberRole = group.roleOf(memberUid) ?: GroupRole.MEMBER
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.16f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("group_member_row_$memberUid")
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = memberName,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.5.sp,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                GroupRoleBadge(
                                    role = memberRole,
                                    label = strings.groupRoleLabel(memberRole.id)
                                )
                            }

                            if (isLeader && memberUid != group.leaderId) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { onAssignRole(memberUid, GroupRole.ADMIN) },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = if (memberRole == GroupRole.ADMIN) IndigoAccent.copy(alpha = 0.14f) else Color.Transparent
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("role_admin_$memberUid")
                                    ) {
                                        Text(strings.promoteAdminBtn, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    OutlinedButton(
                                        onClick = { onAssignRole(memberUid, GroupRole.DEPUTY_ADMIN) },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = if (memberRole == GroupRole.DEPUTY_ADMIN) EmeraldPrimary.copy(alpha = 0.14f) else Color.Transparent
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("role_deputy_$memberUid")
                                    ) {
                                        Text(strings.promoteDeputyAdminBtn, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { onAssignRole(memberUid, GroupRole.MEMBER) },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("role_member_$memberUid")
                                    ) {
                                        Text(strings.demoteMemberBtn, fontSize = 10.5.sp, maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = { onRemoveOrLeave(memberUid) },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("remove_member_$memberUid")
                                    ) {
                                        Text(strings.removeMemberBtn, fontSize = 10.5.sp, color = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }

                if (!isLeader && group.isMember(currentUserId)) {
                    item(key = "leave_group") {
                        OutlinedButton(
                            onClick = { onRemoveOrLeave(currentUserId) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("leave_group_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.leaveGroupBtn, color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(strings.close, fontWeight = FontWeight.Bold)
            }
        }
    )
}
