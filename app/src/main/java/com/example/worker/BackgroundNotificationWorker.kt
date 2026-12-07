package com.example.worker

import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.example.data.local.AppDatabase
import com.example.service.CallNotificationHelper
import com.example.service.FirestoreService
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.tasks.await

/**
 * WorkManager worker responsible for processing incoming FCM background payloads and
 * running periodic background notification synchronization so messages, friend requests,
 * and call state updates are delivered reliably even when the app process is backgrounded or stopped.
 */
class BackgroundNotificationWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun getForegroundInfo(): ForegroundInfo {
        val notification = CallNotificationHelper.buildBackgroundSyncNotification(applicationContext)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ForegroundInfo(
                NOTIFICATION_ID_FG,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING
            )
        } else {
            ForegroundInfo(NOTIFICATION_ID_FG, notification)
        }
    }

    override suspend fun doWork(): Result {
        CallNotificationHelper.ensureChannels(applicationContext)
        val mode = inputData.getString(KEY_MODE) ?: MODE_PERIODIC_SYNC
        return try {
            val handledCount = when (mode) {
                MODE_FCM_PUSH -> processFcmPushPayload()
                else -> performPeriodicBackgroundSync()
            }
            Result.success(
                Data.Builder()
                    .putInt(KEY_PROCESSED_COUNT, handledCount)
                    .putString(KEY_MODE, mode)
                    .build()
            )
        } catch (e: Exception) {
            Log.w(TAG, "BackgroundNotificationWorker failed in mode=$mode", e)
            if (runAttemptCount < MAX_RETRIES) Result.retry() else Result.failure()
        }
    }

    private fun resolveVerifiedSignedInUid(): String? {
        val user = try {
            Firebase.auth.currentUser
        } catch (e: Exception) {
            Log.d(TAG, "FirebaseAuth not available in test/background context: ${e.message}")
            null
        } ?: return null

        val providers = user.providerData.map { it.providerId }
        val usesGoogle = providers.contains("google.com")
        val requiresEmailVerify = !usesGoogle && !user.email.isNullOrBlank() && !user.isEmailVerified
        return if (requiresEmailVerify) null else user.uid
    }

    private suspend fun processFcmPushPayload(): Int {
        val type = inputData.getString(KEY_TYPE).orEmpty()
        var processed = 0
        val uid = resolveVerifiedSignedInUid()
        val db = AppDatabase.getDatabase(applicationContext)
        val firestore = FirestoreService.getInstance(applicationContext)

        when (type) {
            "MESSAGE" -> {
                val messageId = inputData.getString(KEY_MESSAGE_ID).orEmpty()
                val senderId = inputData.getString(KEY_SENDER_ID).orEmpty()
                val senderName = inputData.getString(KEY_SENDER_NAME).orEmpty().ifBlank { "مستخدم litpro" }
                val preview = inputData.getString(KEY_PREVIEW).orEmpty().ifBlank { "لديك رسالة جديدة" }

                if (!uid.isNullOrBlank()) {
                    try {
                        val unread = firestore.fetchUnreadIncomingMessagesOnce(uid)
                        if (unread.isNotEmpty()) {
                            db.messageDao().insertMessages(unread)
                        }
                    } catch (e: Exception) {
                        Log.d(TAG, "Background message prefetch skipped: ${e.message}")
                    }
                }

                val dedupKey = if (messageId.isNotBlank()) "msg_$messageId" else ""
                if (dedupKey.isBlank() || CallNotificationHelper.markEventNotifiedIfNew(applicationContext, dedupKey)) {
                    CallNotificationHelper.showMessageNotification(
                        context = applicationContext,
                        messageId = messageId,
                        senderId = senderId,
                        senderName = senderName,
                        preview = preview
                    )
                    processed += 1
                }
            }

            "FRIEND_REQUEST" -> {
                val requestId = inputData.getString(KEY_REQUEST_ID).orEmpty()
                val senderId = inputData.getString(KEY_SENDER_ID).orEmpty()
                val senderName = inputData.getString(KEY_SENDER_NAME).orEmpty().ifBlank { "مستخدم litpro" }
                val preview = inputData.getString(KEY_PREVIEW).orEmpty()
                    .ifBlank { "أرسل لك طلب صداقة جديد على litpro" }

                val dedupKey = if (requestId.isNotBlank()) "freq_$requestId" else ""
                if (dedupKey.isBlank() || CallNotificationHelper.markEventNotifiedIfNew(applicationContext, dedupKey)) {
                    CallNotificationHelper.showFriendRequestNotification(
                        context = applicationContext,
                        requestId = requestId.ifBlank { "req_${senderId}" },
                        senderId = senderId,
                        senderName = senderName,
                        preview = preview
                    )
                    processed += 1
                }
            }

            "INCOMING_CALL" -> {
                val callId = inputData.getString(KEY_CALL_ID).orEmpty()
                val channelId = inputData.getString(KEY_CHANNEL_ID).orEmpty()
                val callerId = inputData.getString(KEY_CALLER_ID).orEmpty()
                val callerName = inputData.getString(KEY_CALLER_NAME).orEmpty()
                val callerAvatar = inputData.getString(KEY_CALLER_AVATAR).orEmpty()

                val liveStatus = if (!uid.isNullOrBlank() && callId.isNotBlank()) {
                    firestore.fetchVideoCallStatusOnce(callId)
                } else {
                    null
                }
                if (liveStatus in setOf("DECLINED", "ENDED", "MISSED", "CONNECTED")) {
                    CallNotificationHelper.dismissIncomingCallNotification(applicationContext, callId)
                } else if (callId.isNotBlank() && CallNotificationHelper.markEventNotifiedIfNew(applicationContext, "call_$callId")) {
                    CallNotificationHelper.showIncomingCallNotification(
                        context = applicationContext,
                        callId = callId,
                        channelId = channelId,
                        callerId = callerId,
                        callerName = callerName,
                        callerAvatar = callerAvatar
                    )
                    processed += 1
                }
            }

            "CALL_ENDED" -> {
                val callId = inputData.getString(KEY_CALL_ID).orEmpty()
                CallNotificationHelper.dismissIncomingCallNotification(applicationContext, callId)
                processed += 1
            }

            else -> {
                val title = inputData.getString(KEY_TITLE).orEmpty()
                val body = inputData.getString(KEY_BODY).orEmpty()
                val eventId = inputData.getString(KEY_EVENT_ID).orEmpty()
                if (title.isNotBlank() || body.isNotBlank()) {
                    val dedupKey = if (eventId.isNotBlank()) "notif_$eventId" else "notif_${title}_$body"
                    if (CallNotificationHelper.markEventNotifiedIfNew(applicationContext, dedupKey)) {
                        CallNotificationHelper.showGenericNotification(
                            context = applicationContext,
                            eventId = eventId,
                            title = title,
                            body = body
                        )
                        processed += 1
                    }
                }
            }
        }

        if (!uid.isNullOrBlank()) {
            try {
                if (db.pendingOperationDao().getAllPending().isNotEmpty()) {
                    PendingSyncScheduler.enqueue(applicationContext)
                }
            } catch (e: Exception) {
                Log.d(TAG, "Pending queue check skipped: ${e.message}")
            }
        }
        return processed
    }

    private suspend fun performPeriodicBackgroundSync(): Int {
        val uid = resolveVerifiedSignedInUid() ?: return 0
        val db = AppDatabase.getDatabase(applicationContext)
        val firestore = FirestoreService.getInstance(applicationContext)
        var processed = 0

        try {
            val token = FirebaseMessaging.getInstance().token.await()
            if (!token.isNullOrBlank()) {
                firestore.updateFcmToken(token)
            }
        } catch (e: Exception) {
            Log.d(TAG, "Periodic FCM token sync skipped: ${e.message}")
        }

        val unreadMessages = firestore.fetchUnreadIncomingMessagesOnce(uid)
        if (unreadMessages.isNotEmpty()) {
            db.messageDao().insertMessages(unreadMessages)
            unreadMessages.forEach { msg ->
                if (CallNotificationHelper.markEventNotifiedIfNew(applicationContext, "msg_${msg.id}")) {
                    val preview = when (msg.mediaType) {
                        "VOICE" -> "رسالة صوتية جديدة"
                        "IMAGE" -> "أرسل لك صورة"
                        "VIDEO" -> "أرسل لك فيديو"
                        "BURN_ON_READ" -> "رسالة سريعة مؤقتة"
                        else -> "لديك رسالة جديدة مشفرة"
                    }
                    CallNotificationHelper.showMessageNotification(
                        context = applicationContext,
                        messageId = msg.id,
                        senderId = msg.senderId,
                        senderName = msg.senderName.ifBlank { "مستخدم litpro" },
                        preview = preview
                    )
                    processed += 1
                }
            }
        }

        val pendingRequests = firestore.fetchPendingFriendRequestsOnce(uid)
        pendingRequests.forEach { req ->
            if (CallNotificationHelper.markEventNotifiedIfNew(applicationContext, "freq_${req.id}")) {
                CallNotificationHelper.showFriendRequestNotification(
                    context = applicationContext,
                    requestId = req.id,
                    senderId = req.senderId,
                    senderName = req.senderName.ifBlank { "مستخدم litpro" }
                )
                processed += 1
            }
        }

        val ringingCalls = firestore.fetchRingingVideoCallsOnce(uid)
        ringingCalls.forEach { call ->
            if (CallNotificationHelper.markEventNotifiedIfNew(applicationContext, "call_${call.callId}")) {
                CallNotificationHelper.showIncomingCallNotification(
                    context = applicationContext,
                    callId = call.callId,
                    channelId = call.channelId,
                    callerId = call.callerId,
                    callerName = call.callerName,
                    callerAvatar = call.callerAvatar
                )
                processed += 1
            }
        }

        try {
            if (db.pendingOperationDao().getAllPending().isNotEmpty()) {
                PendingSyncScheduler.enqueue(applicationContext)
            }
        } catch (e: Exception) {
            Log.d(TAG, "Periodic pending queue check skipped: ${e.message}")
        }

        return processed
    }

    companion object {
        const val TAG = "LitproBgNotifWorker"
        const val WORK_NAME_PERIODIC = "litpro_bg_notification_periodic_sync"
        const val WORK_NAME_IMMEDIATE = "litpro_bg_notification_immediate_sync"

        const val KEY_MODE = "worker_mode"
        const val MODE_FCM_PUSH = "FCM_PUSH"
        const val MODE_PERIODIC_SYNC = "PERIODIC_SYNC"
        const val KEY_PROCESSED_COUNT = "processed_count"

        const val KEY_TYPE = "type"
        const val KEY_MESSAGE_ID = "messageId"
        const val KEY_SENDER_ID = "senderId"
        const val KEY_SENDER_NAME = "senderName"
        const val KEY_PREVIEW = "preview"
        const val KEY_REQUEST_ID = "requestId"
        const val KEY_CALL_ID = "callId"
        const val KEY_CHANNEL_ID = "channelId"
        const val KEY_CALLER_ID = "callerId"
        const val KEY_CALLER_NAME = "callerName"
        const val KEY_CALLER_AVATAR = "callerAvatar"
        const val KEY_TITLE = "title"
        const val KEY_BODY = "body"
        const val KEY_EVENT_ID = "eventId"

        private const val NOTIFICATION_ID_FG = 77_102
        private const val MAX_RETRIES = 3
    }
}
