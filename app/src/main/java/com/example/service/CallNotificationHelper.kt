package com.example.service

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.content.ContextCompat
import com.example.MainActivity
import kotlin.math.abs

object CallNotificationHelper {
    private const val TAG = "CallNotificationHelper"
    const val CHANNEL_INCOMING_CALLS = "litpro_incoming_calls"
    const val CHANNEL_MESSAGES = "litpro_messages"
    const val CHANNEL_FRIEND_REQUESTS = "litpro_friend_requests"
    const val CHANNEL_BACKGROUND_SERVICE = "litpro_background_sync"

    const val ACTION_OPEN_CALL = "com.example.action.OPEN_CALL"
    const val ACTION_ANSWER_CALL = "com.example.action.ANSWER_CALL"
    const val ACTION_OPEN_CHAT = "com.example.action.OPEN_CHAT"
    const val ACTION_OPEN_NOTIFICATIONS = "com.example.action.OPEN_NOTIFICATIONS"

    const val EXTRA_NOTIFICATION_ACTION = "extra_notification_action"
    const val EXTRA_CALL_ID = "extra_call_id"
    const val EXTRA_CHANNEL_ID = "extra_channel_id"
    const val EXTRA_CALLER_ID = "extra_caller_id"
    const val EXTRA_CALLER_NAME = "extra_caller_name"
    const val EXTRA_CALLER_AVATAR = "extra_caller_avatar"
    const val EXTRA_SENDER_ID = "extra_sender_id"
    const val EXTRA_SENDER_NAME = "extra_sender_name"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return

        val ringtoneUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val callChannel = NotificationChannel(
            CHANNEL_INCOMING_CALLS,
            "مكالمات الفيديو الواردة",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "إشعارات رنين مكالمات الفيديو الواردة بملء الشاشة"
            lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
            enableVibration(true)
            setSound(ringtoneUri, audioAttributes)
        }

        val messageChannel = NotificationChannel(
            CHANNEL_MESSAGES,
            "الرسائل الفورية",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "تنبيهات الرسائل النصية والصوتية الجديدة"
            enableVibration(true)
        }

        val friendChannel = NotificationChannel(
            CHANNEL_FRIEND_REQUESTS,
            "طلبات الصداقة والتفاعل",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "إشعارات طلبات الصداقة والنشاط الاجتماعي"
        }

        val backgroundChannel = NotificationChannel(
            CHANNEL_BACKGROUND_SERVICE,
            "خدمة المزامنة والإشعارات في الخلفية",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "إبقاء اتصال litpro جاهزاً لاستقبال الرسائل والمكالمات في الخلفية"
            setShowBadge(false)
            enableVibration(false)
        }

        manager.createNotificationChannel(callChannel)
        manager.createNotificationChannel(messageChannel)
        manager.createNotificationChannel(friendChannel)
        manager.createNotificationChannel(backgroundChannel)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    private const val PREFS_NOTIFIED_EVENTS = "litpro_notified_events"
    private const val KEY_NOTIFIED_EVENT_LIST = "notified_event_keys"
    private const val MAX_NOTIFIED_HISTORY = 250
    private val notifiedLock = Any()

    /**
     * Thread-safe cross-component deduplication guard shared by IzexsFirebaseMessagingService,
     * BackgroundNotificationWorker, and LitproBackgroundSyncService.
     * Returns true if this [eventKey] has not been notified yet and records it; false otherwise.
     */
    fun markEventNotifiedIfNew(context: Context, eventKey: String): Boolean {
        val cleanKey = eventKey.trim()
        if (cleanKey.isBlank()) return true
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NOTIFIED_EVENTS, Context.MODE_PRIVATE)
        synchronized(notifiedLock) {
            val raw = prefs.getString(KEY_NOTIFIED_EVENT_LIST, "").orEmpty()
            val list = if (raw.isBlank()) mutableListOf() else raw.split("\n").filter { it.isNotBlank() }.toMutableList()
            if (list.contains(cleanKey)) {
                return false
            }
            list.add(cleanKey)
            val trimmed = if (list.size > MAX_NOTIFIED_HISTORY) {
                list.takeLast(MAX_NOTIFIED_HISTORY)
            } else {
                list
            }
            prefs.edit().putString(KEY_NOTIFIED_EVENT_LIST, trimmed.joinToString("\n")).apply()
            return true
        }
    }

    fun clearNotifiedHistoryForTests(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NOTIFIED_EVENTS, Context.MODE_PRIVATE)
        synchronized(notifiedLock) {
            prefs.edit().remove(KEY_NOTIFIED_EVENT_LIST).apply()
        }
    }

    private fun callNotificationId(callId: String): Int =
        20_000 + (abs(callId.hashCode()) % 10_000)

    private fun messageNotificationId(senderId: String): Int =
        40_000 + (abs(senderId.hashCode()) % 10_000)

    fun showIncomingCallNotification(
        context: Context,
        callId: String,
        channelId: String,
        callerId: String,
        callerName: String,
        callerAvatar: String = ""
    ) {
        if (callId.isBlank()) return
        ensureChannels(context)
        if (!hasNotificationPermission(context)) {
            Log.w(TAG, "POST_NOTIFICATIONS permission not granted; skipping incoming call notification")
            return
        }

        val notifId = callNotificationId(callId)
        val displayCaller = callerName.ifBlank { "مستخدم litpro" }

        val fullScreenIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_NOTIFICATION_ACTION, ACTION_OPEN_CALL)
            putExtra(EXTRA_CALL_ID, callId)
            putExtra(EXTRA_CHANNEL_ID, channelId)
            putExtra(EXTRA_CALLER_ID, callerId)
            putExtra(EXTRA_CALLER_NAME, displayCaller)
            putExtra(EXTRA_CALLER_AVATAR, callerAvatar)
        }
        val fullScreenPi = PendingIntent.getActivity(
            context,
            notifId + 1,
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val answerIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_NOTIFICATION_ACTION, ACTION_ANSWER_CALL)
            putExtra(EXTRA_CALL_ID, callId)
            putExtra(EXTRA_CHANNEL_ID, channelId)
            putExtra(EXTRA_CALLER_ID, callerId)
            putExtra(EXTRA_CALLER_NAME, displayCaller)
            putExtra(EXTRA_CALLER_AVATAR, callerAvatar)
        }
        val answerPi = PendingIntent.getActivity(
            context,
            notifId + 2,
            answerIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val declineIntent = Intent(context, CallActionReceiver::class.java).apply {
            action = CallActionReceiver.ACTION_DECLINE_CALL
            putExtra(EXTRA_CALL_ID, callId)
        }
        val declinePi = PendingIntent.getBroadcast(
            context,
            notifId + 3,
            declineIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val callerPerson = Person.Builder()
            .setName(displayCaller)
            .setImportant(true)
            .build()

        val notification = NotificationCompat.Builder(context, CHANNEL_INCOMING_CALLS)
            .setSmallIcon(android.R.drawable.sym_call_incoming)
            .setContentTitle(displayCaller)
            .setContentText("مكالمة فيديو واردة • litpro")
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setTimeoutAfter(32_000L)
            .setFullScreenIntent(fullScreenPi, true)
            .setStyle(NotificationCompat.CallStyle.forIncomingCall(callerPerson, declinePi, answerPi))
            .build()

        try {
            NotificationManagerCompat.from(context).notify(notifId, notification)
        } catch (se: SecurityException) {
            Log.w(TAG, "SecurityException posting CallStyle notification", se)
        }
    }

    fun dismissIncomingCallNotification(context: Context, callId: String) {
        if (callId.isBlank()) return
        try {
            NotificationManagerCompat.from(context).cancel(callNotificationId(callId))
        } catch (e: Exception) {
            Log.w(TAG, "Failed dismissing call notification for $callId", e)
        }
    }

    fun showMessageNotification(
        context: Context,
        messageId: String,
        senderId: String,
        senderName: String,
        preview: String
    ) {
        if (senderId.isBlank()) return
        ensureChannels(context)
        if (!hasNotificationPermission(context)) return

        val notifId = messageNotificationId(senderId)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_NOTIFICATION_ACTION, ACTION_OPEN_CHAT)
            putExtra(EXTRA_SENDER_ID, senderId)
            putExtra(EXTRA_SENDER_NAME, senderName)
        }
        val openPi = PendingIntent.getActivity(
            context,
            notifId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_MESSAGES)
            .setSmallIcon(android.R.drawable.stat_notify_chat)
            .setContentTitle(senderName.ifBlank { "رسالة جديدة • litpro" })
            .setContentText(preview.ifBlank { "لديك رسالة جديدة" })
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setAutoCancel(true)
            .setContentIntent(openPi)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(notifId, notification)
        } catch (se: SecurityException) {
            Log.w(TAG, "SecurityException posting message notification", se)
        }
    }

    fun showFriendRequestNotification(
        context: Context,
        requestId: String,
        senderId: String,
        senderName: String,
        preview: String = "أرسل لك طلب صداقة جديد على litpro"
    ) {
        if (requestId.isBlank()) return
        ensureChannels(context)
        if (!hasNotificationPermission(context)) return

        val notifId = 50_000 + (abs(requestId.hashCode()) % 10_000)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_NOTIFICATION_ACTION, ACTION_OPEN_NOTIFICATIONS)
            putExtra(EXTRA_SENDER_ID, senderId)
            putExtra(EXTRA_SENDER_NAME, senderName)
        }
        val openPi = PendingIntent.getActivity(
            context,
            notifId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_FRIEND_REQUESTS)
            .setSmallIcon(android.R.drawable.ic_menu_myplaces)
            .setContentTitle(senderName.ifBlank { "طلب صداقة جديد • litpro" })
            .setContentText(preview)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_SOCIAL)
            .setAutoCancel(true)
            .setContentIntent(openPi)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(notifId, notification)
        } catch (se: SecurityException) {
            Log.w(TAG, "SecurityException posting friend request notification", se)
        }
    }

    fun showGenericNotification(
        context: Context,
        eventId: String,
        title: String,
        body: String
    ) {
        if (title.isBlank() && body.isBlank()) return
        ensureChannels(context)
        if (!hasNotificationPermission(context)) return

        val stableKey = eventId.ifBlank { "${title}_$body" }
        val notifId = 60_000 + (abs(stableKey.hashCode()) % 10_000)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_NOTIFICATION_ACTION, ACTION_OPEN_NOTIFICATIONS)
        }
        val openPi = PendingIntent.getActivity(
            context,
            notifId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_MESSAGES)
            .setSmallIcon(android.R.drawable.stat_notify_chat)
            .setContentTitle(title.ifBlank { "litpro" })
            .setContentText(body.ifBlank { "لديك إشعار جديد" })
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openPi)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(notifId, notification)
        } catch (se: SecurityException) {
            Log.w(TAG, "SecurityException posting generic notification", se)
        }
    }

    fun buildBackgroundSyncNotification(context: Context): android.app.Notification {
        ensureChannels(context)
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val launchPi = PendingIntent.getActivity(
            context,
            90_001,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(context, CHANNEL_BACKGROUND_SERVICE)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle("litpro متصل في الخلفية")
            .setContentText("جاهز لاستقبال الرسائل والمكالمات والإشعارات الفورية")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(launchPi)
            .build()
    }
}
