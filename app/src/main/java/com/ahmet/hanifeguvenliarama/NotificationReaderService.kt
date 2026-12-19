package com.ahmet.hanifeguvenliarama

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log

/**
 * Reads notification text explicitly made available by Android's notification listener.
 * Each notification key is announced at most once while it remains active.
 */
class NotificationReaderService : NotificationListenerService() {
    override fun onListenerConnected() {
        super.onListenerConnected()
        instance = this
    }

    override fun onListenerDisconnected() {
        if (instance === this) instance = null
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val text = notificationText(this, sbn) ?: return
        if (!markAsRead(sbn.key)) return
        SpeechAnnouncer.enqueueNotifications(this, listOf(text))
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        synchronized(recentKeys) {
            recentKeys.remove(sbn.key)
        }
        super.onNotificationRemoved(sbn)
    }

    private fun notificationText(context: Context, sbn: StatusBarNotification): String? {
        val n = sbn.notification ?: return null
        val extras = n.extras ?: return null
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val big = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        val lines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
            ?.map { it.toString().trim() }?.filter { it.isNotBlank() }.orEmpty()
        val body = when {
            big.isNotBlank() -> big
            lines.isNotEmpty() -> lines.joinToString(". ")
            text.isNotBlank() -> text
            else -> ""
        }
        val appName = try {
            val appInfo = context.packageManager.getApplicationInfo(sbn.packageName, 0)
            context.packageManager.getApplicationLabel(appInfo).toString()
        } catch (_: Exception) {
            sbn.packageName.substringAfterLast('.')
        }
        if (title.isBlank() && body.isBlank()) return null
        return when {
            title.isNotBlank() && body.isNotBlank() -> "$appName bildirimi. $title: $body"
            title.isNotBlank() -> "$appName bildirimi. $title"
            else -> "$appName bildirimi. $body"
        }.take(1200)
    }

    companion object {
        @Volatile private var instance: NotificationReaderService? = null
        private val recentKeys = linkedSetOf<String>()
        private const val MAX_REMEMBERED_KEYS = 300

        private fun markAsRead(key: String): Boolean = synchronized(recentKeys) {
            if (!recentKeys.add(key)) return@synchronized false
            // Keep a bounded history without clearing all keys at once (which caused repeats).
            while (recentKeys.size > MAX_REMEMBERED_KEYS) {
                val oldest = recentKeys.iterator()
                if (oldest.hasNext()) {
                    val keyToRemove = oldest.next()
                    oldest.remove()
                } else break
            }
            true
        }

        fun isEnabled(context: Context): Boolean {
            val enabled = android.provider.Settings.Secure.getString(
                context.contentResolver, "enabled_notification_listeners"
            ) ?: return false
            return enabled.split(':').any {
                ComponentName.unflattenFromString(it)?.packageName == context.packageName
            }
        }

        fun readCurrent(context: Context, onFinished: () -> Unit): Boolean {
            val service = instance ?: return false
            val messages = try {
                service.activeNotifications?.mapNotNull { sbn ->
                    val text = service.notificationText(context, sbn) ?: return@mapNotNull null
                    // Mark snapshot notifications as handled before speaking. If Android posts
                    // an update while this one-shot batch is being read, it won't be queued again.
                    if (markAsRead(sbn.key)) text else null
                }?.distinct().orEmpty()
            } catch (e: Exception) {
                Log.w("HanifeNotifications", "Bildirimler okunamadı", e)
                emptyList()
            }

            if (messages.isEmpty()) {
                onFinished()
                return true
            }

            // This is a finite snapshot: the speech queue drains once, then invokes onFinished.
            SpeechAnnouncer.enqueueNotifications(context, messages, onFinished)
            return true
        }
    }
}
