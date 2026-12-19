package com.ahmet.hanifeguvenliarama

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log

/**
 * Incoming message notifications are announced automatically once.
 * Other notifications are read only when the user presses "Ekranı Anlat".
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
        // Do not automatically narrate ordinary app notifications or promotions.
        if (isIgnoredNotification(sbn)) return
        if (!isMessageNotification(sbn)) return
        val text = notificationText(this, sbn) ?: return
        if (!markAsRead(sbn.key)) return
        // A message notification is queued once; call announcements retain priority.
        SpeechAnnouncer.enqueueNotifications(this, listOf(text))
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        synchronized(recentKeys) {
            recentKeys.remove(sbn.key)
        }
        super.onNotificationRemoved(sbn)
    }

    /**
     * Exclude routine Xiaomi Security Center security/cleaning status notifications
     * and notifications explicitly titled Cleaner/Temizleyici from both reading modes.
     */
    private fun isIgnoredNotification(sbn: StatusBarNotification): Boolean {
        if (sbn.packageName == "com.miui.securitycenter") return true

        val extras = sbn.notification?.extras ?: return false
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()
        val titleLower = title.lowercase()
        val combined = (title + " " + text + " " + bigText).lowercase()
        val appName = try {
            val appInfo = packageManager.getApplicationInfo(sbn.packageName, 0)
            packageManager.getApplicationLabel(appInfo).toString().lowercase()
        } catch (_: Exception) {
            sbn.packageName.substringAfterLast('.').lowercase()
        }

        return combined.contains("güvenlik ve temizlik") ||
            combined.contains("guvenlik ve temizlik") ||
            titleLower.contains("temizleyici") ||
            titleLower.contains("cleaner") ||
            appName.contains("temizleyici") ||
            appName.contains("cleaner")
    }

    private fun isMessageNotification(sbn: StatusBarNotification): Boolean {
        val notification = sbn.notification ?: return false
        if (notification.category == Notification.CATEGORY_MESSAGE) return true
        val extras = notification.extras ?: return false
        // MessagingStyle notifications expose message objects in EXTRA_MESSAGES.
        return try {
            !extras.getParcelableArray(Notification.EXTRA_MESSAGES).isNullOrEmpty()
        } catch (_: Exception) {
            false
        }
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
        @Volatile private var manualReadInProgress = false
        private const val MAX_REMEMBERED_KEYS = 300

        private fun markAsRead(key: String): Boolean = synchronized(recentKeys) {
            if (!recentKeys.add(key)) return@synchronized false
            // Keep a bounded history without clearing all keys at once (which caused repeats).
            while (recentKeys.size > MAX_REMEMBERED_KEYS) {
                val oldest = recentKeys.iterator()
                if (oldest.hasNext()) {
                    oldest.next()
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
            // Ignore extra taps while this finite read is in progress. They must not
            // enqueue the same active notifications a second time or replace its callback.
            synchronized(recentKeys) {
                if (manualReadInProgress) return true
                manualReadInProgress = true
            }
            val finishOnce = {
                synchronized(recentKeys) { manualReadInProgress = false }
                onFinished()
            }
            val messages = try {
                service.activeNotifications?.mapNotNull { sbn ->
                    if (service.isIgnoredNotification(sbn)) return@mapNotNull null
                    // Read only notifications currently posted in Android's notification system.
                    service.notificationText(context, sbn)
                }?.distinct().orEmpty()
            } catch (e: Exception) {
                Log.w("HanifeNotifications", "Bildirimler okunamadı", e)
                emptyList()
            }

            if (messages.isEmpty()) {
                finishOnce()
                return true
            }

            // One tap = one snapshot = one pass; completion fires once after the queue drains.
            SpeechAnnouncer.enqueueNotifications(context, messages, finishOnce)
            return true
        }
    }
}