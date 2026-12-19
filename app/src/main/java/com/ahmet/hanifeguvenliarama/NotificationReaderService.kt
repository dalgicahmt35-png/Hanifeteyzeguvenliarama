package com.ahmet.hanifeguvenliarama

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log

/**
 * Reads notification text explicitly made available by Android's notification listener.
 * Access is granted by the phone owner in Android notification-access settings.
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
        val key = sbn.key
        synchronized(recentKeys) {
            if (!recentKeys.add(key)) return
            if (recentKeys.size > 200) recentKeys.clear()
        }
        SpeechAnnouncer.enqueueNotifications(this, listOf(text))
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
                    val extras = sbn.notification.extras
                    val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
                    val big = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim().orEmpty()
                    val body = if (big.isNotBlank()) big else extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
                    val appName = try {
                        val info = context.packageManager.getApplicationInfo(sbn.packageName, 0)
                        context.packageManager.getApplicationLabel(info).toString()
                    } catch (_: Exception) { sbn.packageName.substringAfterLast('.') }
                    if (title.isBlank() && body.isBlank()) null
                    else if (title.isNotBlank() && body.isNotBlank()) "$appName bildirimi. $title: $body"
                    else "$appName bildirimi. ${title.ifBlank { body }}"
                }?.distinct().orEmpty()
            } catch (e: Exception) {
                Log.w("HanifeNotifications", "Bildirimler okunamadı", e)
                emptyList()
            }
            if (messages.isEmpty()) {
                onFinished()
                return true
            }
            SpeechAnnouncer.enqueueNotifications(context, messages, onFinished)
            return true
        }
    }
}
