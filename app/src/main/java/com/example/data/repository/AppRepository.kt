package com.example.data.repository

import android.content.Context
import com.example.data.local.dao.*
import com.example.data.local.entities.*
import com.example.data.model.*
import com.example.data.model.TransportAccount
import com.example.data.model.TransportRide
import com.example.service.FirestoreService
import com.example.ui.components.PostComment
import com.example.worker.PendingSyncScheduler
import com.example.worker.PendingSyncWorker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import com.example.util.CryptoEncryptionManager
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

class AppRepository(
    val userDao: UserDao,
    val messageDao: MessageDao,
    val voiceRoomDao: VoiceRoomDao,
    val socialFeedDao: SocialFeedDao,
    val kycDao: KycDao,
    val wholesaleProductDao: WholesaleProductDao,
    val firestoreService: FirestoreService,
    val savedPostDao: SavedPostDao,
    val pendingOperationDao: PendingOperationDao? = null,
    private val appContext: Context? = null
) {
    fun getUser(userId: String): Flow<UserProfileEntity?> = userDao.getUserById(userId)
    fun getAllUsers(): Flow<List<UserProfileEntity>> = userDao.getAllUsers()
    fun searchCachedUsers(query: String): Flow<List<UserProfileEntity>> = userDao.searchCachedUsers(query)

    suspend fun saveUser(user: UserProfileEntity): Result<Unit> = withContext(NonCancellable) {
        val existing = userDao.getUserByIdOnce(user.id)
        val wholesaleRank: (String) -> Int = { status ->
            when (status.uppercase()) {
                "ACTIVATED" -> 2
                "PENDING_REVIEW" -> 1
                else -> 0
            }
        }
        val useExistingWholesale = existing != null &&
            wholesaleRank(existing.wholesaleStatus) > wholesaleRank(user.wholesaleStatus)

        val resolved = if (existing == null) {
            user.copy(lastSyncedAt = System.currentTimeMillis())
        } else {
            user.copy(
                email = user.email.ifBlank { existing.email },
                phone = user.phone.ifBlank { existing.phone },
                firstName = user.firstName.ifBlank { existing.firstName },
                lastName = user.lastName.ifBlank { existing.lastName },
                avatarUrl = user.avatarUrl.ifBlank { existing.avatarUrl },
                isProfileCompleted = user.isProfileCompleted || existing.isProfileCompleted,
                wholesaleStatus = if (useExistingWholesale) existing.wholesaleStatus else user.wholesaleStatus,
                wholesaleRequestedAt = if (useExistingWholesale) existing.wholesaleRequestedAt else user.wholesaleRequestedAt,
                wholesaleActivationAt = if (useExistingWholesale) existing.wholesaleActivationAt else user.wholesaleActivationAt,
                wholesaleStoreName = user.wholesaleStoreName.ifBlank { existing.wholesaleStoreName },
                wholesaleLicenseNumber = user.wholesaleLicenseNumber.ifBlank { existing.wholesaleLicenseNumber },
                premiumTier = if (user.premiumTier != "FREE") user.premiumTier else existing.premiumTier,
                lastSyncedAt = System.currentTimeMillis()
            )
        }
        userDao.insertUser(resolved)
        try {
            firestoreService.saveUserProfile(resolved)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun toggleAccountType(userId: String, currentType: String): Result<Unit> {
        val newType = if (currentType == "BUSINESS" || currentType == "INVESTOR") "STANDARD" else "BUSINESS"
        userDao.updateAccountType(userId, newType)
        return try {
            val updated = userDao.getUserById(userId).firstOrNull()?.copy(accountType = newType)
            if (updated != null) {
                firestoreService.saveUserProfile(updated)
            } else {
                Result.success(Unit)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateVerificationStatus(userId: String, status: String): Result<Unit> {
        userDao.updateVerificationStatus(userId, status)
        return try {
            val updated = userDao.getUserById(userId).firstOrNull()?.copy(verificationStatus = status)
            if (updated != null) {
                firestoreService.saveUserProfile(updated)
            } else {
                Result.success(Unit)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Ephemeral Messages (24h TTL & Burn-On-Read View Once) with AES-256 GCM Local Keystore Encryption
    private fun decodeMessageContentSafely(msg: EphemeralMessageEntity): EphemeralMessageEntity {
        if (!CryptoEncryptionManager.isEncrypted(msg.content)) return msg
        return CryptoEncryptionManager.decryptResult(msg.content).fold(
            onSuccess = { plain -> msg.copy(content = plain) },
            onFailure = { err ->
                CryptoEncryptionManager.reportError(
                    err.localizedMessage ?: "تعذر فك التشفير المحلي للرسالة"
                )
                msg.copy(content = "[رسالة مشفرة — تعذر فك التشفير محلياً]")
            }
        )
    }

    fun getMessages(userId: String, peerId: String): Flow<List<EphemeralMessageEntity>> =
        messageDao.getConversation(userId, peerId).map { list ->
            list.map(::decodeMessageContentSafely)
        }

    fun getUserMessageHistory(userId: String): Flow<List<EphemeralMessageEntity>> =
        messageDao.getUserMessageHistory(userId).map { list ->
            list.map(::decodeMessageContentSafely)
        }

    fun getUnreadMessageCount(userId: String): Flow<Int> =
        messageDao.getUnreadMessageCount(userId)

    fun searchCachedMessages(userId: String, query: String): Flow<List<EphemeralMessageEntity>> =
        messageDao.searchCachedMessages(userId, query).map { list ->
            list.map(::decodeMessageContentSafely)
        }

    fun getAllActiveMessages(): Flow<List<EphemeralMessageEntity>> =
        messageDao.getAllActiveMessages().map { list ->
            list.map(::decodeMessageContentSafely)
        }

    val realtimeReadReceiptUpdates = firestoreService.realtimeStatusUpdates

    suspend fun sendMessage(
        senderId: String,
        senderName: String,
        receiverId: String,
        content: String,
        mediaType: String = "TEXT",
        ttlHours: Int = 24,
        isBurnOnRead: Boolean = false,
        burnCountdownSeconds: Int = 5,
        audioUrl: String = "",
        durationMs: Long = 0L,
        waveform: List<Int> = emptyList(),
        messageId: String = UUID.randomUUID().toString()
    ): EphemeralMessageEntity {
        val now = System.currentTimeMillis()
        val expires = now + (ttlHours * 3600 * 1000L)
        val isMediaPayload = content.startsWith("http") ||
            content.startsWith("file") ||
            content.startsWith("content") ||
            content.startsWith("data:") ||
            content.startsWith("fbmedia://") ||
            audioUrl.isNotBlank()
        val encryptedContent = if (isMediaPayload) {
            content
        } else {
            CryptoEncryptionManager.encrypt(content)
        }
        val msg = EphemeralMessageEntity(
            id = messageId,
            senderId = senderId,
            senderName = senderName,
            receiverId = receiverId,
            content = encryptedContent,
            mediaType = if (isBurnOnRead && mediaType != "VOICE") "BURN_ON_READ" else mediaType,
            createdAt = now,
            expiresAt = expires,
            isRead = false,
            isSelfDestructed = false,
            isBurnOnRead = isBurnOnRead,
            burnCountdownSeconds = burnCountdownSeconds,
            isEncrypted = !isMediaPayload,
            encryptionAlgorithm = "AES-GCM-256-KEYSTORE",
            isSaved = false,
            audioUrl = audioUrl,
            durationMs = durationMs,
            waveform = EphemeralMessageEntity.serializeWaveformJson(waveform)
        )
        messageDao.insertMessage(msg)
        val syncResult = try {
            firestoreService.sendMessage(msg)
        } catch (e: Exception) {
            Result.failure(e)
        }
        if (syncResult.isFailure) {
            queuePendingOperation(
                id = "op_msg_${msg.id}",
                operationType = PendingSyncWorker.OP_CHAT_TEXT,
                payload = JSONObject().put("messageId", msg.id)
            )
        }
        return msg.copy(content = content)
    }

    fun observePendingOperationsCount(): Flow<Int> =
        pendingOperationDao?.observePendingCount() ?: flowOf(0)

    suspend fun queuePendingOperation(
        id: String,
        operationType: String,
        payload: JSONObject
    ) {
        val dao = pendingOperationDao ?: return
        dao.upsert(
            PendingOperationEntity(
                id = id,
                operationType = operationType,
                payloadJson = payload.toString(),
                createdAt = System.currentTimeMillis()
            )
        )
        appContext?.let { PendingSyncScheduler.enqueue(it) }
    }

    suspend fun queueOfflineVoiceMessage(
        messageId: String,
        senderId: String,
        senderName: String,
        receiverId: String,
        filePath: String,
        durationMs: Long,
        waveform: List<Int>,
        ttlHours: Int,
        isBurnOnRead: Boolean,
        countdownSeconds: Int
    ) {
        val now = System.currentTimeMillis()
        val localMsg = EphemeralMessageEntity(
            id = messageId,
            senderId = senderId,
            senderName = senderName,
            receiverId = receiverId,
            content = "file://$filePath",
            mediaType = "VOICE",
            createdAt = now,
            expiresAt = now + ttlHours * 3_600_000L,
            isBurnOnRead = isBurnOnRead,
            burnCountdownSeconds = countdownSeconds,
            isEncrypted = false,
            encryptionAlgorithm = "AES-GCM-256-KEYSTORE",
            audioUrl = "file://$filePath",
            durationMs = durationMs,
            waveform = EphemeralMessageEntity.serializeWaveformJson(waveform)
        )
        messageDao.insertMessage(localMsg)
        val wfArray = JSONArray().apply { waveform.forEach { put(it) } }
        queuePendingOperation(
            id = "op_voice_$messageId",
            operationType = PendingSyncWorker.OP_CHAT_VOICE,
            payload = JSONObject()
                .put("messageId", messageId)
                .put("receiverId", receiverId)
                .put("senderName", senderName)
                .put("filePath", filePath)
                .put("durationMs", durationMs)
                .put("waveform", wfArray)
                .put("ttlHours", ttlHours)
                .put("isBurnOnRead", isBurnOnRead)
                .put("countdownSeconds", countdownSeconds)
                .put("createdAt", now)
        )
    }

    suspend fun queueOfflineChatMedia(
        messageId: String,
        senderId: String,
        senderName: String,
        receiverId: String,
        rawUri: String,
        mediaType: String,
        ttlHours: Int,
        isBurnOnRead: Boolean,
        countdownSeconds: Int
    ) {
        val now = System.currentTimeMillis()
        val localMsg = EphemeralMessageEntity(
            id = messageId,
            senderId = senderId,
            senderName = senderName,
            receiverId = receiverId,
            content = rawUri,
            mediaType = if (isBurnOnRead) "BURN_ON_READ" else mediaType,
            createdAt = now,
            expiresAt = now + ttlHours * 3_600_000L,
            isBurnOnRead = isBurnOnRead,
            burnCountdownSeconds = countdownSeconds,
            isEncrypted = false,
            encryptionAlgorithm = "AES-GCM-256-KEYSTORE"
        )
        messageDao.insertMessage(localMsg)
        queuePendingOperation(
            id = "op_media_$messageId",
            operationType = PendingSyncWorker.OP_CHAT_MEDIA,
            payload = JSONObject()
                .put("messageId", messageId)
                .put("receiverId", receiverId)
                .put("senderName", senderName)
                .put("rawUri", rawUri)
                .put("mediaType", mediaType)
                .put("ttlHours", ttlHours)
                .put("isBurnOnRead", isBurnOnRead)
                .put("countdownSeconds", countdownSeconds)
                .put("createdAt", now)
        )
    }

    suspend fun toggleSaveMessage(messageId: String, currentSaved: Boolean): Boolean {
        val nextSaved = !currentSaved
        messageDao.updateSavedStatus(messageId, nextSaved)
        try {
            firestoreService.updateMessageSavedStatus(messageId, nextSaved)
        } catch (_: Exception) {}
        return nextSaved
    }

    suspend fun toggleMessageReaction(messageId: String, userId: String, emoji: String): Map<String, String> {
        val cleanEmoji = emoji.trim().take(16)
        val existing = messageDao.getMessageById(messageId)
        val updatedMap = existing?.parsedReactions().orEmpty().toMutableMap()
        val nextEmojiForUser: String? = if (updatedMap[userId] == cleanEmoji) {
            updatedMap.remove(userId)
            null
        } else {
            updatedMap[userId] = cleanEmoji
            cleanEmoji
        }
        messageDao.updateReactionsJson(messageId, EphemeralMessageEntity.serializeReactionsJson(updatedMap))
        try {
            firestoreService.updateMessageReaction(messageId, nextEmojiForUser)
        } catch (_: Exception) {}
        return updatedMap
    }

    suspend fun markMessageAsRead(messageId: String) {
        val now = System.currentTimeMillis()
        messageDao.markAsRead(messageId, now)
        try {
            firestoreService.updateMessageReadStatus(messageId, now)
        } catch (_: Exception) {}
    }

    suspend fun markSelfDestructed(messageId: String) {
        messageDao.markSelfDestructed(messageId)
        try {
            firestoreService.markMessageSelfDestructed(messageId)
        } catch (_: Exception) {}
    }

    suspend fun deleteMessage(messageId: String) {
        messageDao.deleteMessageById(messageId)
    }

    suspend fun purgeExpiredMessages(userId: String = ""): Int {
        val now = System.currentTimeMillis()
        val cutoff24h = now - 86_400_000L
        val localPurged = messageDao.purgeExpiredMessages(now) + messageDao.deleteMessagesOlderThan(cutoff24h)
        val firestorePurged = if (userId.isNotBlank()) {
            try {
                firestoreService.purgeExpiredFirestoreMessages(userId, now).getOrDefault(0)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                0
            }
        } else {
            0
        }
        return localPurged + firestorePurged
    }

    suspend fun countExpiredMessages(): Int {
        return messageDao.countExpiredMessages(System.currentTimeMillis())
    }

    suspend fun clearLocalMessagesOnSignOut() {
        messageDao.clearAllMessages()
    }

    suspend fun isolateMessagesForUser(userId: String) {
        if (userId.isBlank()) {
            messageDao.clearAllMessages()
        } else {
            messageDao.deleteMessagesNotBelongingToUser(userId)
        }
    }

    // Voice Pitch Rooms
    val voiceRooms: Flow<List<VoiceRoomEntity>> = voiceRoomDao.getAllVoiceRooms()

    suspend fun joinVoiceRoom(roomId: String) {
        voiceRoomDao.joinRoom(roomId)
        try {
            voiceRoomDao.getRoomById(roomId)?.let { updated ->
                firestoreService.updateVoiceRoomCounts(roomId, updated.speakersCount, updated.listenersCount)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {}
    }

    suspend fun leaveVoiceRoom(roomId: String) {
        voiceRoomDao.leaveRoom(roomId)
        try {
            voiceRoomDao.getRoomById(roomId)?.let { updated ->
                firestoreService.updateVoiceRoomCounts(roomId, updated.speakersCount, updated.listenersCount)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {}
    }

    suspend fun createVoiceRoom(
        title: String,
        topic: String,
        hostId: String,
        hostName: String,
        hostAvatar: String = "",
        pitchGoal: String,
        region: String
    ): Result<Unit> {
        val room = VoiceRoomEntity(
            id = UUID.randomUUID().toString(),
            title = title,
            topic = topic,
            hostId = hostId,
            hostName = hostName,
            hostAvatar = hostAvatar,
            hostBadge = "BUSINESS",
            speakersCount = 1,
            listenersCount = 1,
            isLive = true,
            region = region,
            pitchGoal = pitchGoal
        )
        voiceRoomDao.insertRoom(room)
        return try {
            firestoreService.saveVoiceRoom(room)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Social & Business Feed
    val allPosts: Flow<List<SocialPostEntity>> = socialFeedDao.getAllPosts()
    val businessPosts: Flow<List<SocialPostEntity>> = socialFeedDao.getBusinessPosts()
    fun activeStories(currentTime: Long = System.currentTimeMillis()): Flow<List<StoryEntity>> =
        socialFeedDao.getActiveStories(currentTime)

    suspend fun createStory(
        authorId: String,
        authorName: String,
        authorAvatar: String,
        caption: String,
        mediaUrl: String = "",
        isBusiness: Boolean = true,
        ttlHours: Int = 24,
        filterId: String = "NONE",
        musicTitle: String = "",
        musicArtist: String = "",
        musicUri: String = "",
        musicStartMs: Long = 0L,
        showMusicSticker: Boolean = true,
        showMusicLyrics: Boolean = false,
        musicLyrics: String = "",
        musicPosX: Float = 0.5f,
        musicPosY: Float = 0.78f,
        fontStyleId: String = "CLASSIC"
    ) {
        val now = System.currentTimeMillis()
        val story = StoryEntity(
            id = UUID.randomUUID().toString(),
            authorId = authorId,
            authorName = authorName,
            authorAvatar = authorAvatar,
            mediaUrl = mediaUrl,
            caption = caption,
            isBusiness = isBusiness,
            createdAt = now,
            expiresAt = now + (ttlHours * 3600 * 1000L),
            filterId = filterId.ifBlank { "NONE" },
            musicTitle = musicTitle.trim(),
            musicArtist = musicArtist.trim(),
            musicUri = musicUri,
            musicStartMs = musicStartMs.coerceAtLeast(0L),
            showMusicSticker = showMusicSticker,
            showMusicLyrics = showMusicLyrics,
            musicLyrics = musicLyrics.trim(),
            musicPosX = musicPosX.coerceIn(0.1f, 0.9f),
            musicPosY = musicPosY.coerceIn(0.12f, 0.88f),
            fontStyleId = fontStyleId.ifBlank { "CLASSIC" }
        )
        socialFeedDao.insertStory(story)
        val isLocalMedia = isLocalOnlyUri(story.mediaUrl)
        val storyRes = if (isLocalMedia) {
            Result.failure(IllegalStateException("Offline local story media queued for upload"))
        } else {
            try {
                firestoreService.saveStory(story)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
        if (storyRes.isFailure) {
            queuePendingOperation(
                id = "op_story_${story.id}",
                operationType = PendingSyncWorker.OP_STORY,
                payload = JSONObject()
                    .put("storyId", story.id)
                    .put("rawMediaUri", story.mediaUrl)
                    .put("authorName", story.authorName)
                    .put("authorAvatar", story.authorAvatar)
                    .put("caption", story.caption)
                    .put("isBusiness", story.isBusiness)
                    .put("createdAt", story.createdAt)
                    .put("expiresAt", story.expiresAt)
                    .put("filterId", story.filterId)
                    .put("musicTitle", story.musicTitle)
                    .put("musicArtist", story.musicArtist)
                    .put("musicUri", story.musicUri)
                    .put("musicStartMs", story.musicStartMs)
                    .put("showMusicSticker", story.showMusicSticker)
                    .put("showMusicLyrics", story.showMusicLyrics)
                    .put("musicLyrics", story.musicLyrics)
                    .put("musicPosX", story.musicPosX.toDouble())
                    .put("musicPosY", story.musicPosY.toDouble())
                    .put("fontStyleId", story.fontStyleId)
            )
        }
    }

    private fun isLocalOnlyUri(uri: String): Boolean {
        val trimmed = uri.trim()
        return trimmed.startsWith("file://", ignoreCase = true) ||
            trimmed.startsWith("content://", ignoreCase = true) ||
            trimmed.startsWith("/")
    }

    suspend fun deleteStory(storyId: String) {
        socialFeedDao.deleteStoryById(storyId)
        try {
            firestoreService.deleteStory(storyId)
        } catch (_: Exception) {}
    }

    suspend fun purgeExpiredStories(): Int {
        return socialFeedDao.purgeExpiredStories(System.currentTimeMillis())
    }

    suspend fun createReel(
        authorId: String,
        authorName: String,
        authorHandle: String,
        caption: String,
        mediaUrl: String,
        audioTitle: String = "",
        wilaya: String = "الجزائر (16)",
        thumbnailUrl: String = ""
    ) {
        val cleanMedia = mediaUrl.trim()
        val cleanThumb = thumbnailUrl.trim().ifBlank {
            if (cleanMedia.startsWith("data:image/", ignoreCase = true)) cleanMedia else ""
        }
        val reelPost = SocialPostEntity(
            id = UUID.randomUUID().toString(),
            authorId = authorId,
            authorName = authorName.ifBlank { "مستخدم litpro" },
            authorHandle = authorHandle.ifBlank { "@litpro_user" },
            authorType = "STANDARD",
            authorVerification = "UNVERIFIED",
            content = caption.trim().ifBlank { "ريلز جديد على litpro" },
            imageUrl = cleanThumb.ifBlank { cleanMedia },
            videoUrl = cleanMedia,
            thumbnailUrl = cleanThumb,
            isReel = true,
            isBusinessPost = false,
            investmentTarget = "",
            wilaya = wilaya.ifBlank { "الجزائر (16)" },
            likesCount = 0,
            commentsCount = 0,
            sharesCount = 0,
            isLiked = false,
            timestamp = System.currentTimeMillis(),
            postType = "REEL",
            isVoicePost = false,
            voiceDurationSeconds = 0,
            priceOrBudget = "",
            professionTag = audioTitle.trim().ifBlank { "الصوت الأصلي • $authorName" },
            isWorkerAvailable = true,
            rating = 5.0f,
            reviewsCount = 0
        )
        socialFeedDao.insertPost(reelPost)
        val hasLocalMedia = isLocalOnlyUri(cleanMedia) || isLocalOnlyUri(cleanThumb)
        val saveRes = if (hasLocalMedia) {
            Result.failure(IllegalStateException("Offline local reel media queued for upload"))
        } else {
            try {
                firestoreService.savePost(reelPost)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
        if (saveRes.isFailure) {
            queuePendingOperation(
                id = "op_reel_${reelPost.id}",
                operationType = PendingSyncWorker.OP_REEL,
                payload = JSONObject()
                    .put("postId", reelPost.id)
                    .put("rawMediaUri", cleanMedia)
            )
        }
    }

    suspend fun createPost(
        authorId: String,
        authorName: String,
        authorHandle: String,
        content: String,
        isBusiness: Boolean,
        targetValuation: String,
        wilaya: String,
        postType: String = "GENERAL",
        isVoicePost: Boolean = false,
        voiceDurationSeconds: Int = 0,
        priceOrBudget: String = "",
        professionTag: String = "",
        isWorkerAvailable: Boolean = true,
        imageUrl: String = "",
        videoUrl: String = "",
        thumbnailUrl: String = ""
    ) {
        val isReelFlag = postType == "REEL"
        val resolvedVideo = videoUrl.trim().ifBlank { if (isReelFlag) imageUrl.trim() else "" }
        val resolvedThumb = thumbnailUrl.trim().ifBlank {
            if (resolvedVideo.isBlank() || imageUrl.startsWith("data:image/", ignoreCase = true)) imageUrl.trim() else ""
        }
        val resolvedImage = imageUrl.trim().ifBlank { resolvedThumb }
        val post = SocialPostEntity(
            id = UUID.randomUUID().toString(),
            authorId = authorId,
            authorName = authorName,
            authorHandle = authorHandle,
            authorType = if (isBusiness) "BUSINESS" else "STANDARD",
            authorVerification = if (isBusiness) "VERIFIED_BUSINESS" else "UNVERIFIED",
            content = content,
            imageUrl = resolvedImage,
            videoUrl = resolvedVideo,
            thumbnailUrl = resolvedThumb,
            isReel = isReelFlag,
            isBusinessPost = isBusiness,
            investmentTarget = targetValuation,
            wilaya = wilaya,
            likesCount = 0,
            commentsCount = 0,
            sharesCount = 0,
            isLiked = false,
            timestamp = System.currentTimeMillis(),
            postType = postType,
            isVoicePost = isVoicePost,
            voiceDurationSeconds = voiceDurationSeconds,
            priceOrBudget = priceOrBudget,
            professionTag = professionTag,
            isWorkerAvailable = isWorkerAvailable,
            rating = 5.0f,
            reviewsCount = 0
        )
        socialFeedDao.insertPost(post)
        val hasLocalMedia = isLocalOnlyUri(resolvedVideo) || isLocalOnlyUri(resolvedImage) || isLocalOnlyUri(resolvedThumb)
        val saveRes = if (hasLocalMedia) {
            Result.failure(IllegalStateException("Offline local post media queued for upload"))
        } else {
            try {
                firestoreService.savePost(post)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
        if (saveRes.isFailure) {
            val rawMedia = resolvedVideo.ifBlank { resolvedImage }
            queuePendingOperation(
                id = "op_post_${post.id}",
                operationType = PendingSyncWorker.OP_POST,
                payload = JSONObject()
                    .put("postId", post.id)
                    .put("rawMediaUri", rawMedia)
            )
        }
    }

    fun observeSavedPostIds(userId: String): Flow<Set<String>> {
        if (userId.isBlank()) return kotlinx.coroutines.flow.flowOf(emptySet())
        return savedPostDao.observeSavedPostIds(userId).map { it.toSet() }
    }

    suspend fun syncSavedPostIds(userId: String, remoteIds: Set<String>) {
        if (userId.isBlank()) return
        val localIds = savedPostDao.getSavedPostIdsOnce(userId).toSet()
        val toInsert = (remoteIds - localIds).map { postId ->
            SavedPostEntity(userId = userId, postId = postId, savedAt = System.currentTimeMillis())
        }
        if (toInsert.isNotEmpty()) {
            savedPostDao.insertAll(toInsert)
        }
        (localIds - remoteIds).forEach { removedId ->
            savedPostDao.removeSavedPost(userId, removedId)
        }
    }

    suspend fun toggleSavedPost(userId: String, postId: String): Boolean {
        if (userId.isBlank() || postId.isBlank()) return false
        val currentlySaved = savedPostDao.isPostSaved(userId, postId)
        return if (currentlySaved) {
            savedPostDao.removeSavedPost(userId, postId)
            try {
                firestoreService.removePostBookmark(postId)
            } catch (_: Exception) {}
            false
        } else {
            val now = System.currentTimeMillis()
            savedPostDao.savePost(SavedPostEntity(userId = userId, postId = postId, savedAt = now))
            try {
                firestoreService.savePostBookmark(postId, now)
            } catch (_: Exception) {}
            true
        }
    }

    /**
     * Refreshes public profiles, own profile, and active messages from Firestore.
     * Invoked every 10 seconds so profile updates and incoming messages sync promptly.
     */
    suspend fun refreshPublicUsersAndMessages(uid: String) {
        if (uid.isBlank()) return
        try {
            val ownProfile = firestoreService.getPrivateUserProfile(uid)
            if (ownProfile != null) {
                val localOwn = userDao.getUserByIdOnce(uid)
                val mergedOwn = mergeAccountsPreservingData(
                    local = localOwn,
                    remote = ownProfile,
                    isRemotePublicOnly = false
                )
                userDao.insertUser(mergedOwn)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {}

        try {
            val remoteUsers = firestoreService.fetchDiscoverablePublicUsers()
            remoteUsers.forEach { remote ->
                if (remote.id != uid) {
                    val localExisting = userDao.getUserByIdOnce(remote.id)
                    val merged = mergeAccountsPreservingData(
                        local = localExisting,
                        remote = remote,
                        isRemotePublicOnly = true
                    )
                    userDao.insertUser(merged)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {}

        try {
            val remoteMessages = firestoreService.fetchAllUserMessagesOnce(uid)
            if (remoteMessages.isNotEmpty()) {
                messageDao.insertMessages(remoteMessages)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {}

        refreshPublicPosts()
    }

    suspend fun refreshPublicPosts(): Int {
        return try {
            val remotePosts = firestoreService.fetchPublicPostsOnce(40L)
            if (remotePosts.isNotEmpty()) {
                val merged = remotePosts.map { remote ->
                    val existing = socialFeedDao.getPostById(remote.id)
                    if (existing != null) {
                        remote.copy(
                            isLiked = existing.isLiked,
                            videoUrl = remote.videoUrl.ifBlank { existing.videoUrl },
                            imageUrl = remote.imageUrl.ifBlank { existing.imageUrl },
                            thumbnailUrl = remote.thumbnailUrl.ifBlank { existing.thumbnailUrl }
                        )
                    } else remote
                }
                socialFeedDao.insertPosts(merged)
            }
            remotePosts.size
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            0
        }
    }

    suspend fun toggleLike(postId: String, currentIsLiked: Boolean): Result<Unit> {
        socialFeedDao.toggleLike(postId, !currentIsLiked)
        return try {
            val updatedPost = socialFeedDao.getPostById(postId)
            if (updatedPost != null) {
                firestoreService.updatePostLikes(postId, updatedPost.likesCount)
            } else {
                Result.success(Unit)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // KYC
    fun getLatestKyc(userId: String): Flow<KycSubmissionEntity?> = kycDao.getLatestKyc(userId)
    suspend fun submitKyc(submission: KycSubmissionEntity) {
        kycDao.insertKyc(submission)
        userDao.updateVerificationStatus(submission.userId, "PENDING_KYC")
    }

    // Wholesale Marketplace (Verified Sellers Only — 48h Activation Delay)
    val wholesaleProducts: Flow<List<WholesaleProductEntity>> = wholesaleProductDao.observeAllProducts()

    suspend fun requestWholesaleActivation(
        user: UserProfileEntity,
        storeName: String,
        licenseNumber: String,
        phone: String,
        wilaya: String
    ): Result<UserProfileEntity> {
        val now = System.currentTimeMillis()
        val activationAt = now + WHOLESALE_ACTIVATION_DELAY_MS
        val updated = user.copy(
            wholesaleStatus = "PENDING_REVIEW",
            wholesaleRequestedAt = now,
            wholesaleActivationAt = activationAt,
            wholesaleStoreName = storeName.trim(),
            wholesaleLicenseNumber = licenseNumber.trim(),
            companyName = storeName.trim().ifBlank { user.companyName },
            phone = phone.trim().ifBlank { user.phone },
            wilaya = wilaya.trim().ifBlank { user.wilaya },
            accountType = if (user.accountType == "STANDARD") "BUSINESS" else user.accountType,
            lastSyncedAt = now
        )
        return try {
            val remoteResult = firestoreService.saveUserProfile(updated)
            if (remoteResult.isSuccess) {
                userDao.insertUser(updated)
                Result.success(updated)
            } else {
                Result.failure(remoteResult.exceptionOrNull() ?: IllegalStateException("تعذر إرسال طلب التفعيل للخادم."))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun finalizeWholesaleActivationIfReady(user: UserProfileEntity): Result<Boolean> {
        if (user.wholesaleStatus != "PENDING_REVIEW" || user.wholesaleActivationAt <= 0L) {
            return Result.success(false)
        }
        val now = System.currentTimeMillis()
        if (now < user.wholesaleActivationAt) {
            return Result.success(false)
        }
        val activated = user.copy(
            wholesaleStatus = "ACTIVATED",
            lastSyncedAt = now
        )
        return try {
            val remoteResult = firestoreService.saveUserProfile(activated)
            if (remoteResult.isSuccess) {
                userDao.insertUser(activated)
                Result.success(true)
            } else {
                Result.success(false)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun publishWholesaleProduct(product: WholesaleProductEntity): Result<Unit> {
        return try {
            val remoteResult = firestoreService.saveWholesaleProduct(product)
            if (remoteResult.isSuccess) {
                wholesaleProductDao.insertProduct(product)
                Result.success(Unit)
            } else {
                Result.failure(remoteResult.exceptionOrNull() ?: IllegalStateException("حسابك غير مفعل لنشر المنتجات بعد."))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteWholesaleProduct(productId: String): Result<Unit> {
        return try {
            val remoteResult = firestoreService.deleteWholesaleProduct(productId)
            if (remoteResult.isSuccess) {
                wholesaleProductDao.deleteProductById(productId)
                Result.success(Unit)
            } else {
                Result.failure(remoteResult.exceptionOrNull() ?: IllegalStateException("تعذر حذف المنتج."))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun toggleWholesaleProductSaved(productId: String, currentSaved: Boolean) {
        wholesaleProductDao.updateSaved(productId, !currentSaved)
    }

    companion object {
        const val WHOLESALE_ACTIVATION_DELAY_MS = 48L * 60L * 60L * 1000L // 2 days (172,800,000 ms)

        private fun wholesaleStatusRank(status: String): Int = when (status.uppercase()) {
            "ACTIVATED" -> 2
            "PENDING_REVIEW" -> 1
            else -> 0
        }

        /**
         * Merges an existing local Room user profile with a remote Firestore user profile
         * without ever resetting isProfileCompleted back to false or wiping PII / wholesale fields.
         */
        fun mergeAccountsPreservingData(
            local: UserProfileEntity?,
            remote: UserProfileEntity,
            isRemotePublicOnly: Boolean = false
        ): UserProfileEntity {
            if (local == null) return remote.copy(lastSyncedAt = System.currentTimeMillis())

            val keepLocalWholesale = wholesaleStatusRank(local.wholesaleStatus) > wholesaleStatusRank(remote.wholesaleStatus)
            val preferLocalCompleted = local.isProfileCompleted && !remote.isProfileCompleted

            return if (isRemotePublicOnly) {
                remote.copy(
                    name = remote.name.ifBlank { local.name },
                    handle = remote.handle.ifBlank { local.handle },
                    wilaya = remote.wilaya.ifBlank { local.wilaya },
                    companyName = remote.companyName.ifBlank { local.companyName },
                    bio = remote.bio.ifBlank { local.bio },
                    portfolioValuation = remote.portfolioValuation.ifBlank { local.portfolioValuation },
                    avatarUrl = remote.avatarUrl.ifBlank { local.avatarUrl },
                    phone = local.phone.ifBlank { remote.phone },
                    email = local.email.ifBlank { remote.email },
                    firstName = local.firstName.ifBlank { remote.firstName },
                    lastName = local.lastName.ifBlank { remote.lastName },
                    isProfileCompleted = local.isProfileCompleted || remote.isProfileCompleted,
                    wholesaleStatus = if (keepLocalWholesale) local.wholesaleStatus else remote.wholesaleStatus,
                    wholesaleRequestedAt = if (keepLocalWholesale) local.wholesaleRequestedAt else maxOf(local.wholesaleRequestedAt, remote.wholesaleRequestedAt),
                    wholesaleActivationAt = if (keepLocalWholesale) local.wholesaleActivationAt else maxOf(local.wholesaleActivationAt, remote.wholesaleActivationAt),
                    wholesaleStoreName = remote.wholesaleStoreName.ifBlank { local.wholesaleStoreName },
                    wholesaleLicenseNumber = local.wholesaleLicenseNumber.ifBlank { remote.wholesaleLicenseNumber },
                    premiumTier = if (remote.premiumTier != "FREE") remote.premiumTier else local.premiumTier,
                    lastSyncedAt = System.currentTimeMillis()
                )
            } else {
                val primary = if (preferLocalCompleted) local else remote
                val secondary = if (preferLocalCompleted) remote else local
                primary.copy(
                    name = primary.name.ifBlank { secondary.name },
                    handle = primary.handle.ifBlank { secondary.handle },
                    firstName = primary.firstName.ifBlank { secondary.firstName },
                    lastName = primary.lastName.ifBlank { secondary.lastName },
                    wilaya = primary.wilaya.ifBlank { secondary.wilaya },
                    companyName = primary.companyName.ifBlank { secondary.companyName },
                    bio = primary.bio.ifBlank { secondary.bio },
                    portfolioValuation = primary.portfolioValuation.ifBlank { secondary.portfolioValuation },
                    avatarUrl = primary.avatarUrl.ifBlank { secondary.avatarUrl },
                    phone = primary.phone.ifBlank { secondary.phone },
                    email = primary.email.ifBlank { secondary.email },
                    isProfileCompleted = local.isProfileCompleted || remote.isProfileCompleted,
                    wholesaleStatus = if (keepLocalWholesale) local.wholesaleStatus else remote.wholesaleStatus,
                    wholesaleRequestedAt = if (keepLocalWholesale) local.wholesaleRequestedAt else maxOf(local.wholesaleRequestedAt, remote.wholesaleRequestedAt),
                    wholesaleActivationAt = if (keepLocalWholesale) local.wholesaleActivationAt else maxOf(local.wholesaleActivationAt, remote.wholesaleActivationAt),
                    wholesaleStoreName = primary.wholesaleStoreName.ifBlank { secondary.wholesaleStoreName },
                    wholesaleLicenseNumber = primary.wholesaleLicenseNumber.ifBlank { secondary.wholesaleLicenseNumber },
                    premiumTier = if (remote.premiumTier != "FREE") remote.premiumTier else local.premiumTier,
                    lastSyncedAt = System.currentTimeMillis()
                )
            }
        }
    }

    // ==========================================
    // IN-MEMORY REACTIVE REPOSITORIES FOR NEW MODULES
    // ==========================================

    // 1. "خدامين قريبين مني" (Nearby Workers & Craftsmen)
    private val _craftsmen = MutableStateFlow<List<NearbyCraftsman>>(emptyList())
    val craftsmen: Flow<List<NearbyCraftsman>> = _craftsmen.asStateFlow()

    fun toggleWorkerAvailability(workerId: String) {
        _craftsmen.value = _craftsmen.value.map { worker ->
            if (worker.id == workerId) worker.copy(isAvailableNow = !worker.isAvailableNow) else worker
        }
    }

    // 2. "قسم المشاريع" (Projects Section)
    private val _projects = MutableStateFlow<List<ProjectListing>>(emptyList())
    val projects: Flow<List<ProjectListing>> = _projects.asStateFlow()

    fun addProject(project: ProjectListing) {
        _projects.value = listOf(project) + _projects.value
    }

    fun submitProposal(projectId: String) {
        _projects.value = _projects.value.map { p ->
            if (p.id == projectId) p.copy(proposalsCount = p.proposalsCount + 1) else p
        }
    }

    // 3. "قسم فرص العمل" (Jobs Section)
    private val _jobs = MutableStateFlow<List<JobListing>>(emptyList())
    val jobs: Flow<List<JobListing>> = _jobs.asStateFlow()

    fun addJob(job: JobListing) {
        _jobs.value = listOf(job) + _jobs.value
    }

    fun applyToJob(jobId: String) {
        _jobs.value = _jobs.value.map { j ->
            if (j.id == jobId) j.copy(applicantsCount = j.applicantsCount + 1) else j
        }
    }

    fun toggleSaveJob(jobId: String) {
        _jobs.value = _jobs.value.map { j ->
            if (j.id == jobId) j.copy(isSaved = !j.isSaved) else j
        }
    }

    // 4. "نظام التقييمات ⭐" (Reviews & Ratings)
    private val _reviews = MutableStateFlow<List<WorkerReview>>(emptyList())
    val reviews: Flow<List<WorkerReview>> = _reviews.asStateFlow()

    fun addReview(review: WorkerReview) {
        _reviews.value = listOf(review) + _reviews.value
    }

    // 5. "معرض الأعمال" (Portfolio)
    private val _portfolioItems = MutableStateFlow<List<PortfolioItem>>(emptyList())
    val portfolioItems: Flow<List<PortfolioItem>> = _portfolioItems.asStateFlow()

    fun addPortfolioItem(item: PortfolioItem) {
        _portfolioItems.value = listOf(item) + _portfolioItems.value
    }

    // 5b. Real Post & Reel Comments
    data class StoredPostComment(
        val id: String,
        val authorName: String,
        val authorAvatar: String = "",
        val content: String,
        val timestamp: Long = System.currentTimeMillis(),
        val likesCount: Int = 0,
        val isLiked: Boolean = false
    )

    private val _postComments = MutableStateFlow<Map<String, List<StoredPostComment>>>(emptyMap())
    val postComments: Flow<Map<String, List<StoredPostComment>>> = _postComments.asStateFlow()

    suspend fun addCommentToPost(postId: String, authorName: String, authorAvatar: String, content: String) {
        val clean = content.trim()
        if (clean.isBlank()) return
        val resolvedName = authorName.ifBlank { "مستخدم litpro" }
        val commentId = UUID.randomUUID().toString()
        val comment = StoredPostComment(
            id = commentId,
            authorName = resolvedName,
            authorAvatar = authorAvatar,
            content = clean,
            timestamp = System.currentTimeMillis()
        )
        val currentMap = _postComments.value.toMutableMap()
        val existing = currentMap[postId].orEmpty()
        currentMap[postId] = listOf(comment) + existing
        _postComments.value = currentMap
        try {
            socialFeedDao.incrementCommentsCount(postId)
        } catch (_: Exception) {}
        try {
            firestoreService.savePostComment(
                postId = postId,
                comment = PostComment(
                    id = commentId,
                    authorName = resolvedName,
                    authorAvatar = authorAvatar,
                    content = clean
                )
            )
        } catch (_: Exception) {}
    }

    fun toggleCommentLike(postId: String, commentId: String): Boolean? {
        val currentMap = _postComments.value.toMutableMap()
        val list = currentMap[postId] ?: return null
        var previousLiked: Boolean? = null
        currentMap[postId] = list.map { c ->
            if (c.id == commentId) {
                previousLiked = c.isLiked
                val nextLiked = !c.isLiked
                c.copy(
                    isLiked = nextLiked,
                    likesCount = if (nextLiked) c.likesCount + 1 else maxOf(0, c.likesCount - 1)
                )
            } else c
        }
        _postComments.value = currentMap
        return previousLiked
    }

    // 6. "مركز الإشعارات" (Real-time Activity & Message Notifications)
    private val _notifications = MutableStateFlow<List<AppNotification>>(emptyList())
    val notifications: Flow<List<AppNotification>> = _notifications.asStateFlow()

    private val readMessageNotificationIds = mutableSetOf<String>()

    fun markNotificationRead(id: String) {
        if (id.startsWith("msg_notif_")) {
            readMessageNotificationIds.add(id)
        }
        _notifications.value = _notifications.value.map { n ->
            if (n.id == id) n.copy(isRead = true) else n
        }
    }

    fun markAllNotificationsRead() {
        _notifications.value.forEach { n ->
            if (n.id.startsWith("msg_notif_")) {
                readMessageNotificationIds.add(n.id)
            }
        }
        _notifications.value = _notifications.value.map { it.copy(isRead = true) }
    }

    fun addActivityNotification(notification: AppNotification) {
        val existing = _notifications.value.filterNot { it.id == notification.id }
        _notifications.value = (listOf(notification) + existing).sortedByDescending { it.timestamp }
    }

    fun syncMessageNotifications(
        currentUserId: String,
        messages: List<EphemeralMessageEntity>,
        users: List<UserProfileEntity>
    ) {
        if (currentUserId.isBlank()) return
        val incoming = messages.filter { msg ->
            msg.receiverId == currentUserId && msg.senderId.isNotBlank() && msg.senderId != currentUserId && !msg.isSelfDestructed
        }
        val msgNotifs = incoming.map { msg ->
            val senderProfile = users.firstOrNull { it.id == msg.senderId }
            val senderName = senderProfile?.name?.takeIf { it.isNotBlank() }
                ?: msg.senderName.takeIf { it.isNotBlank() }
                ?: "مستخدم litpro"
            val senderAvatar = senderProfile?.avatarUrl.orEmpty()
            val preview = when (msg.mediaType) {
                "IMAGE" -> "أرسل لك صورة 📷"
                "VIDEO" -> "أرسل لك فيديو 🎥"
                "VOICE" -> "أرسل لك رسالة صوتية 🎙️"
                "BURN_ON_READ" -> "أرسل لك رسالة سرية 🔥"
                else -> "أرسل لك رسالة: ${msg.content.take(70)}"
            }
            val notifId = "msg_notif_${msg.id}"
            val alreadyMarkedRead = msg.isRead || readMessageNotificationIds.contains(notifId)
            AppNotification(
                id = notifId,
                title = senderName,
                message = preview,
                type = NotificationType.NEW_MESSAGE,
                timeAgo = formatRelativeTimeAr(msg.createdAt),
                isRead = alreadyMarkedRead,
                senderAvatar = senderAvatar,
                relatedUserId = msg.senderId,
                timestamp = msg.createdAt
            )
        }
        val nonMsgNotifs = _notifications.value.filterNot { it.id.startsWith("msg_notif_") }
        _notifications.value = (msgNotifs + nonMsgNotifs)
            .distinctBy { it.id }
            .sortedByDescending { it.timestamp }
    }

    private fun formatRelativeTimeAr(timestampMs: Long): String {
        val diff = (System.currentTimeMillis() - timestampMs).coerceAtLeast(0L)
        val minutes = diff / 60_000L
        val hours = diff / 3_600_000L
        return when {
            minutes < 1L -> "الآن"
            minutes < 60L -> "منذ ${minutes}د"
            hours < 24L -> "منذ ${hours}س"
            else -> "منذ ${hours / 24L}ي"
        }
    }

    // 7. Firestore-Backed Following & Followers + Friend Requests
    private val _followingUserIds = MutableStateFlow<Set<String>>(emptySet())
    val followingUserIds: Flow<Set<String>> = _followingUserIds.asStateFlow()

    private val _followersUserIds = MutableStateFlow<Set<String>>(emptySet())
    val followersUserIds: Flow<Set<String>> = _followersUserIds.asStateFlow()

    private val _incomingFriendRequests = MutableStateFlow<List<FriendRequestItem>>(emptyList())
    val incomingFriendRequests: Flow<List<FriendRequestItem>> = _incomingFriendRequests.asStateFlow()

    private val _sentFriendRequests = MutableStateFlow<List<FriendRequestItem>>(emptyList())
    val sentFriendRequests: Flow<List<FriendRequestItem>> = _sentFriendRequests.asStateFlow()

    private val _dismissedSuggestionIds = MutableStateFlow<Set<String>>(emptySet())
    val dismissedSuggestionIds: Flow<Set<String>> = _dismissedSuggestionIds.asStateFlow()

    fun syncFollowingIds(ids: Set<String>) {
        _followingUserIds.value = ids
    }

    fun syncFollowersIds(ids: Set<String>) {
        _followersUserIds.value = ids
    }

    fun syncIncomingFriendRequests(requests: List<FriendRequestItem>) {
        _incomingFriendRequests.value = requests
    }

    fun syncSentFriendRequests(requests: List<FriendRequestItem>) {
        _sentFriendRequests.value = requests
    }

    suspend fun toggleFollowUser(userId: String): Result<Boolean> {
        if (userId.isBlank()) return Result.success(false)
        val currentlyFollowing = _followingUserIds.value.contains(userId)
        _followingUserIds.value = if (currentlyFollowing) {
            _followingUserIds.value - userId
        } else {
            _followingUserIds.value + userId
        }
        val remoteResult = if (currentlyFollowing) {
            firestoreService.unfollowUser(userId)
        } else {
            firestoreService.followUser(userId)
        }
        if (remoteResult.isFailure) {
            // Rollback optimistic change on failure
            _followingUserIds.value = if (currentlyFollowing) {
                _followingUserIds.value + userId
            } else {
                _followingUserIds.value - userId
            }
            return Result.failure(remoteResult.exceptionOrNull() ?: IllegalStateException("تعذر تحديث المتابعة"))
        }
        return Result.success(!currentlyFollowing)
    }

    suspend fun sendFriendRequest(sender: UserProfileEntity, receiver: UserProfileEntity): Result<Unit> {
        return firestoreService.sendFriendRequest(sender, receiver)
    }

    suspend fun respondToFriendRequest(request: FriendRequestItem, accept: Boolean): Result<Unit> {
        val result = firestoreService.respondToFriendRequest(request.id, accept)
        if (result.isSuccess && accept && request.senderId.isNotBlank()) {
            firestoreService.followUser(request.senderId)
        }
        return result
    }

    suspend fun cancelFriendRequest(requestId: String): Result<Unit> {
        return firestoreService.cancelFriendRequest(requestId)
    }

    // Block & Report
    private val _blockedUserIds = MutableStateFlow<Set<String>>(emptySet())
    val blockedUserIds: Flow<Set<String>> = _blockedUserIds.asStateFlow()

    fun blockUser(userId: String) {
        _blockedUserIds.value = _blockedUserIds.value + userId
    }

    fun dismissFriendSuggestion(userId: String) {
        _dismissedSuggestionIds.value = _dismissedSuggestionIds.value + userId
    }

    // 8. In-App Store Cart, Orders, Subscriptions & Moderation
    private val _cartItems = MutableStateFlow<List<CartItem>>(emptyList())
    val cartItems: Flow<List<CartItem>> = _cartItems.asStateFlow()

    fun addToCart(product: WholesaleProductEntity, quantity: Int = 1) {
        val current = _cartItems.value.toMutableList()
        val existingIdx = current.indexOfFirst { it.product.id == product.id }
        if (existingIdx >= 0) {
            val prev = current[existingIdx]
            current[existingIdx] = prev.copy(quantity = (prev.quantity + quantity).coerceIn(1, 999))
        } else {
            current.add(CartItem(product = product, quantity = quantity.coerceIn(1, 999)))
        }
        _cartItems.value = current
    }

    fun updateCartQuantity(productId: String, quantity: Int) {
        if (quantity <= 0) {
            removeFromCart(productId)
            return
        }
        _cartItems.value = _cartItems.value.map { item ->
            if (item.product.id == productId) item.copy(quantity = quantity.coerceIn(1, 999)) else item
        }
    }

    fun removeFromCart(productId: String) {
        _cartItems.value = _cartItems.value.filterNot { it.product.id == productId }
    }

    fun clearCart() {
        _cartItems.value = emptyList()
    }

    suspend fun placeStoreOrder(order: StoreOrder): Result<StoreOrder> =
        firestoreService.placeStoreOrder(order)

    suspend fun updateStoreOrderStatus(orderId: String, newStatus: String, minCreatedAt: Long): Result<Unit> =
        firestoreService.updateStoreOrderStatus(orderId, newStatus, minCreatedAt)

    suspend fun subscribeToPlan(userId: String, tier: PremiumTier): Result<UserSubscription> {
        val result = firestoreService.saveSubscription(tier)
        if (result.isSuccess) {
            userDao.getUserByIdOnce(userId)?.let { local ->
                userDao.insertUser(local.copy(premiumTier = tier.id, lastSyncedAt = System.currentTimeMillis()))
            }
        }
        return result
    }

    suspend fun cancelSubscription(userId: String): Result<Unit> {
        val result = firestoreService.cancelSubscription()
        if (result.isSuccess) {
            userDao.getUserByIdOnce(userId)?.let { local ->
                userDao.insertUser(local.copy(premiumTier = "FREE", lastSyncedAt = System.currentTimeMillis()))
            }
        }
        return result
    }

    suspend fun submitModerationReport(
        reporterName: String,
        targetType: String,
        targetId: String,
        targetAuthorId: String,
        targetTitle: String,
        reason: String
    ): Result<Unit> = firestoreService.submitModerationReport(
        reporterName = reporterName,
        targetType = targetType,
        targetId = targetId,
        targetAuthorId = targetAuthorId,
        targetTitle = targetTitle,
        reason = reason
    )

    suspend fun updateModerationReport(
        reportId: String,
        status: String,
        adminNotes: String,
        minCreatedAt: Long
    ): Result<Unit> = firestoreService.updateModerationReport(reportId, status, adminNotes, minCreatedAt)

    suspend fun deletePostAsAdmin(postId: String): Result<Unit> {
        val res = firestoreService.deletePostAsAdmin(postId)
        if (res.isSuccess) {
            socialFeedDao.deletePostById(postId)
        }
        return res
    }

    suspend fun saveTransportAccount(account: TransportAccount): Result<TransportAccount> =
        firestoreService.saveTransportAccount(account)

    suspend fun setDriverOnlineStatus(isOnline: Boolean, minCreatedAt: Long = 1L): Result<Unit> =
        firestoreService.setDriverOnlineStatus(isOnline, minCreatedAt)

    suspend fun requestTransportRide(ride: TransportRide): Result<TransportRide> =
        firestoreService.requestTransportRide(ride)

    suspend fun acceptTransportRide(rideId: String, driverAccount: TransportAccount, minCreatedAt: Long = 1L): Result<Unit> =
        firestoreService.acceptTransportRide(rideId, driverAccount, minCreatedAt)

    suspend fun updateTransportRideStatus(rideId: String, newStatus: String, minCreatedAt: Long = 1L): Result<Unit> =
        firestoreService.updateTransportRideStatus(rideId, newStatus, minCreatedAt)

    // Community Groups (Leader-Only Admission + Admin & Deputy Admin Roles)
    fun observeGroups(userId: String): Flow<List<GroupChat>> =
        firestoreService.observeGroups(userId)

    suspend fun createGroup(
        name: String,
        description: String,
        leaderName: String,
        isDiscoverable: Boolean = true,
        ephemeral24hEnabled: Boolean = true
    ): Result<GroupChat> = firestoreService.createGroup(
        name = name,
        description = description,
        leaderName = leaderName,
        isDiscoverable = isDiscoverable,
        ephemeral24hEnabled = ephemeral24hEnabled
    )

    suspend fun requestJoinGroup(group: GroupChat, applicantName: String): Result<Unit> =
        firestoreService.requestJoinGroup(group, applicantName)

    suspend fun cancelJoinGroupRequest(group: GroupChat): Result<Unit> =
        firestoreService.cancelJoinGroupRequest(group)

    suspend fun admitGroupMember(
        group: GroupChat,
        targetUserId: String,
        targetUserName: String
    ): Result<Unit> = firestoreService.admitGroupMember(group, targetUserId, targetUserName)

    suspend fun rejectGroupJoinRequest(group: GroupChat, targetUserId: String): Result<Unit> =
        firestoreService.rejectGroupJoinRequest(group, targetUserId)

    suspend fun updateGroupMemberRole(
        group: GroupChat,
        targetUserId: String,
        role: GroupRole
    ): Result<Unit> = firestoreService.updateGroupMemberRole(group, targetUserId, role)

    suspend fun removeOrLeaveGroupMember(group: GroupChat, targetUserId: String): Result<Unit> =
        firestoreService.removeOrLeaveGroupMember(group, targetUserId)

    fun observeGroupMessages(groupId: String): Flow<List<GroupMessage>> =
        firestoreService.observeGroupMessages(groupId)

    suspend fun sendGroupMessage(
        group: GroupChat,
        senderName: String,
        content: String,
        ttlHours: Int = 24
    ): Result<Unit> = firestoreService.sendGroupMessage(group, senderName, content, ttlHours)

    suspend fun deleteGroupMessage(groupId: String, messageId: String): Result<Unit> =
        firestoreService.deleteGroupMessage(groupId, messageId)

    fun clearSessionStateOnSignOut() {
        _followingUserIds.value = emptySet()
        _followersUserIds.value = emptySet()
        _incomingFriendRequests.value = emptyList()
        _sentFriendRequests.value = emptyList()
        _dismissedSuggestionIds.value = emptySet()
        _cartItems.value = emptyList()
        _notifications.value = emptyList()
        readMessageNotificationIds.clear()
        _blockedUserIds.value = emptySet()
    }

    suspend fun updateAvatarUrl(userId: String, avatarUrl: String): Result<Unit> {
        userDao.updateAvatarUrl(userId, avatarUrl)
        return try {
            val updated = userDao.getUserById(userId).firstOrNull()?.copy(avatarUrl = avatarUrl)
            if (updated != null) {
                firestoreService.saveUserProfile(updated)
            } else {
                Result.success(Unit)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Populates only local Algerian marketplace/catalog helper data (craftsmen, projects, jobs, reviews)
     * if empty, without inserting any fake user_me or overwriting online Cloud Firestore data.
     */
    suspend fun seedDatabaseIfEmpty() {
        if (_craftsmen.value.isNotEmpty()) return

        // Seed Nearby Craftsmen (خدامين قريبين مني)
        _craftsmen.value = listOf(
            NearbyCraftsman(
                id = "worker_1",
                name = "سليم براهيمي",
                profession = "كهربائي عام وصناعي",
                professionCategory = "BTP_CRAFTS",
                wilaya = "الجزائر (16)",
                municipality = "باب الزوار",
                distanceKm = 0.8,
                rating = 4.9f,
                reviewsCount = 42,
                approxPrice = "1,500 - 3,000 دج",
                isAvailableNow = true, // متوفر الآن 🟢
                avatarUrl = "https://images.unsplash.com/photo-1500648767791-00dcc994a43e",
                phone = "+213 550 12 34 56",
                experienceYears = 12,
                bio = "متخصص في تمديدات الكهرباء، فحص العدادات، وتركيب الحمايات الكهربائية للمنازل والمحلات.",
                hasVoicePitch = true,
                voicePitchDurationSec = 20,
                completedJobsCount = 118
            ),
            NearbyCraftsman(
                id = "worker_2",
                name = "ياسين قادري",
                profession = "بلومبي / سباك وتدفئة مركزية",
                professionCategory = "BTP_CRAFTS",
                wilaya = "الجزائر (16)",
                municipality = "القبة",
                distanceKm = 1.4,
                rating = 4.8f,
                reviewsCount = 31,
                approxPrice = "2,000 - 4,500 دج",
                isAvailableNow = true, // متوفر الآن 🟢
                avatarUrl = "https://images.unsplash.com/photo-1507003211169-0a1dd7228f2d",
                phone = "+213 661 98 76 54",
                experienceYears = 9,
                bio = "تركيب وصيانة سخانات الماء، الشوفاج، تسليك المجاري وتركيب شبكات PPR و Multicouche.",
                hasVoicePitch = true,
                voicePitchDurationSec = 16,
                completedJobsCount = 76
            ),
            NearbyCraftsman(
                id = "worker_3",
                name = "حمزة عيساني",
                profession = "تقني تبريد وتكييف (Climatisation)",
                professionCategory = "MAINTENANCE",
                wilaya = "الجزائر (16)",
                municipality = "حيدرة",
                distanceKm = 2.1,
                rating = 5.0f,
                reviewsCount = 56,
                approxPrice = "2,500 - 5,000 دج",
                isAvailableNow = true, // متوفر الآن 🟢
                avatarUrl = "https://images.unsplash.com/photo-1534528741775-53994a69daeb",
                phone = "+213 770 45 67 89",
                experienceYears = 7,
                bio = "تركيب وصيانة مكيفات الهواء، شحن الغاز R410/R32، وصيانة غرف التبريد للمحلات والمطاعم.",
                hasVoicePitch = true,
                voicePitchDurationSec = 22,
                completedJobsCount = 142
            ),
            NearbyCraftsman(
                id = "worker_4",
                name = "أمين بن عثمان",
                profession = "مطور تطبيقات ومواقع (Full Stack)",
                professionCategory = "TECH_DEV",
                wilaya = "الجزائر (16)",
                municipality = "الأبيار",
                distanceKm = 3.5,
                rating = 4.9f,
                reviewsCount = 28,
                approxPrice = "50,000 دج / مشروع",
                isAvailableNow = false, // مشغول حالياً 🟡
                avatarUrl = "https://images.unsplash.com/photo-1539571696357-5a69c17a67c6",
                phone = "+213 555 78 90 12",
                experienceYears = 5,
                bio = "بناء تطبيقات الموبايل Android & iOS ولوحات تحكم سحابية مع ربط بوابات الدفع CIB/Edahabia.",
                hasVoicePitch = true,
                voicePitchDurationSec = 30,
                completedJobsCount = 34
            ),
            NearbyCraftsman(
                id = "worker_5",
                name = "عمر لعرابي",
                profession = "نجار أثاث وديكور مطابخ (MDF / Bois)",
                professionCategory = "BTP_CRAFTS",
                wilaya = "الجزائر (16)",
                municipality = "الدار البيضاء",
                distanceKm = 4.2,
                rating = 4.7f,
                reviewsCount = 22,
                approxPrice = "حسب القياس والتصميم",
                isAvailableNow = true,
                avatarUrl = "https://images.unsplash.com/photo-1506794778202-cad84cf45f1d",
                phone = "+213 560 33 44 55",
                experienceYears = 14,
                bio = "صناعة مطابخ عصرية، خزائن حائط Dressing وتفصيل طاولات للمكاتب والمنازل.",
                hasVoicePitch = false,
                voicePitchDurationSec = 0,
                completedJobsCount = 67
            )
        )

        // Seed Projects (قسم المشاريع)
        _projects.value = listOf(
            ProjectListing(
                id = "proj_1",
                title = "تطوير تطبيق توصيل طلبات محلي مع لوحة تحكم إدارية",
                clientName = "شركة سريعة للخدمات اللوجستية",
                clientCompany = "FastDelivery DZ",
                clientAvatar = "https://images.unsplash.com/photo-1573496359142-b8d87734a5a2",
                isVerifiedClient = true,
                requiredProfession = "مطور تطبيقات Kotlin + Backend",
                description = "نحتاج مطور محترف لبناء تطبيقين: تطبيق للزبائن وتطبيق للسائقين مع تتبع حي عبر GPS ونظام دفع إلكتروني.",
                budgetRangeDzd = "180,000 - 300,000 دج",
                deadlineDays = 30,
                wilaya = "الجزائر (16)",
                proposalsCount = 9,
                tags = listOf("Kotlin", "Compose", "GPS", "API"),
                isUrgent = true,
                hasVoiceBrief = true,
                voiceBriefDurationSec = 35
            ),
            ProjectListing(
                id = "proj_2",
                title = "تجهيز وتركيب كهرباء وإنارة ذكية لعيادة طبية جديدة",
                clientName = "د. نور الدين زروقي",
                clientCompany = "Clinique El-Chifa",
                clientAvatar = "https://images.unsplash.com/photo-1507003211169-0a1dd7228f2d",
                isVerifiedClient = true,
                requiredProfession = "كهربائي معتمد + شبكات",
                description = "مشروع تجهيز عيادة بمساحة 220م² تشمل 6 قاعات فحص وقاعة انتظار، تركيب كوابل الشبكة والكهرباء الطبية.",
                budgetRangeDzd = "150,000 - 220,000 دج",
                deadlineDays = 15,
                wilaya = "البليدة (09)",
                proposalsCount = 6,
                tags = listOf("كهرباء عيادات", "شبكات LAN", "LED"),
                isUrgent = false,
                hasVoiceBrief = false
            ),
            ProjectListing(
                id = "proj_3",
                title = "تصميم هوية بصرية كاملة وتغليف منتجات غذائية تقليدية",
                clientName = "تعاونية خيرات الأوراس",
                clientCompany = "Aures Bio DZ",
                clientAvatar = "https://images.unsplash.com/photo-1580489944761-15a19d654956",
                isVerifiedClient = true,
                requiredProfession = "مصمم جرافيك وباقات هوية",
                description = "نبحث عن مصمم مبدع لتصميم شعار وهوية علامة تجارية لزيت زيتون وعسل جبلي للتصدير والتسويق المحلي.",
                budgetRangeDzd = "70,000 - 120,000 دج",
                deadlineDays = 10,
                wilaya = "باتنة (05)",
                proposalsCount = 14,
                tags = listOf("Branding", "Packaging", "Illustrator"),
                isUrgent = false
            )
        )

        // Seed Jobs (قسم فرص العمل)
        _jobs.value = listOf(
            JobListing(
                id = "job_1",
                title = "تقني صيانة ميكانيكية وكهربائية للشاحنات والمركبات",
                companyName = "مجمع النقل واللوجستيك الجزائري",
                companyAvatar = "https://images.unsplash.com/photo-1507003211169-0a1dd7228f2d",
                isVerifiedCompany = true,
                jobType = JobType.FULL_TIME,
                wilaya = "الجزائر - الرويبة (16)",
                salaryDzd = "80,000 - 110,000 دج",
                experienceRequired = "3 سنوات خبرة",
                description = "وظيفة دائمة في ورشة الصيانة المركزية بالرويبة لمتابعة وفحص أسطول الشاحنات وقراءة الأعطال بجهاز Scanner.",
                requirements = listOf("دبلوم TS ميكانيك أو كهرباء سيارات", "إتقان أجهزة الفحص", "القدرة على العمل الجماعي"),
                applicantsCount = 18
            ),
            JobListing(
                id = "job_2",
                title = "مصمم واجهات وتجربة مستخدم (UI/UX Designer)",
                companyName = "litpro Tech Solutions",
                companyAvatar = "https://images.unsplash.com/photo-1573496359142-b8d87734a5a2",
                isVerifiedCompany = true,
                jobType = JobType.FREELANCE,
                wilaya = "عن بُعد (Remote DZ)",
                salaryDzd = "60,000 - 95,000 دج / مشروع",
                experienceRequired = "سنتين خبرة مع بورتفوليو",
                description = "عمل بالقطعة / Freelance لتصميم تطبيقات الهواتف الذكية ومنصات الويب باستخدام Figma و Design System حديث.",
                requirements = listOf("إتقان Figma", "نماذج أعمال سابقة واضحة", "معرفة بأسس Material 3"),
                applicantsCount = 27
            ),
            JobListing(
                id = "job_3",
                title = "فريق بناء وتشطيبات جبسية (Placo Plâtre)",
                companyName = "مقاولة البناء والتهيئة الحديثة",
                companyAvatar = "https://images.unsplash.com/photo-1500648767791-00dcc994a43e",
                isVerifiedCompany = true,
                jobType = JobType.TEMPORARY,
                wilaya = "سطيف (19)",
                salaryDzd = "4,000 دج / اليوم",
                experienceRequired = "خبرة عملية في البلاكو والمؤتلفات",
                description = "عمل مؤقت لمدة 45 يوم لتركيب أسقف معلقة وجدران عازلة في مركز تجاري بوسط مدينة سطيف.",
                requirements = listOf("معدات العمل الخاصة", "احترام المواعيد وإتقان الفينيسيون"),
                applicantsCount = 11
            )
        )

        // Seed Reviews
        _reviews.value = listOf(
            WorkerReview(
                id = "rev_1",
                reviewerName = "محمد الأمين (صاحب فيلا)",
                rating = 5.0f,
                comment = "خدمة متقونة وسريعة، عمي سليم كهربائي ما شاء الله عليه، نظافة في العمل وثقة تامة وأنصح بالتعامل معه 👏⚡",
                projectTitle = "تجديد طبلون الكهرباء الرئيسي"
            ),
            WorkerReview(
                id = "rev_2",
                reviewerName = "عائشة م. (مديرة مكتب)",
                rating = 4.9f,
                comment = "ياسين سباك محترف، جا في الوقت وصلح تسرب الماء المعقد في ظرف ساعة وبسعر معقول جداً.",
                projectTitle = "صيانة شبكة المياه الداخلية"
            )
        )

        // Seed Portfolio Items
        _portfolioItems.value = listOf(
            PortfolioItem(
                id = "port_1",
                title = "تركيب شبكة إنارة ذكية LED لفيلا 400م²",
                category = "كهرباء عامة",
                description = "تصميم وتركيب نظام إنارة تفاعلي مع حساسات حركة ومفاتيح ذكية عن بعد مع حماية كاملة ضد تذبذب التيار.",
                imageUrl = "https://images.unsplash.com/photo-1513694203232-719a280e022f",
                completionDate = "أوت 2026",
                clientSatisfactionRating = 5.0f,
                estimatedBudget = "120,000 دج"
            ),
            PortfolioItem(
                id = "port_2",
                title = "تجهيز صالون حلاقة وتجميل فاخر بالديكور والإضاءة",
                category = "ديكور وتشطيب",
                description = "تنفيذ الجبس بورد، الإضاءة المخفية، وتركيب مرايا ليد مع توصيلات المياه للصالون.",
                imageUrl = "https://images.unsplash.com/photo-1503951914875-452162b0f3f1",
                completionDate = "جويلية 2026",
                clientSatisfactionRating = 4.9f,
                estimatedBudget = "280,000 دج"
            )
        )

        // Keep notifications clean on startup; real notifications arrive dynamically from messages & interactions
    }
}
