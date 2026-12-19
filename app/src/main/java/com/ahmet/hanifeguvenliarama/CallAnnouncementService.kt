package com.ahmet.hanifeguvenliarama

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper

/**
 * Keeps the app process alive while the two incoming-call announcements are pending.
 * This is a short-lived foreground service; it does not answer or reject calls.
 */
class CallAnnouncementService : Service() {
    private val handler = Handler(Looper.getMainLooper())

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        val notification = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }.setSmallIcon(android.R.drawable.ic_lock_silent_mode_off)
            .setContentTitle("Hanife Teyze Güvenli Arama")
            .setContentText("Gelen arama duyurusu hazırlanıyor")
            .setOngoing(true)
            .build()
        startForeground(NOTIFICATION_ID, notification)
        SpeechAnnouncer.initialize(applicationContext)
    }

    private val callStateMonitor = object : Runnable {
        override fun run() {
            if (SpeechAnnouncer.isCallRinging(applicationContext)) {
                handler.postDelayed(this, 1_000L)
            } else {
                stopSelf()
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val message = intent?.getStringExtra(EXTRA_MESSAGE)
        if (!message.isNullOrBlank()) {
            SpeechAnnouncer.announceIncomingCall(applicationContext, message)
        }
        handler.removeCallbacks(callStateMonitor)
        handler.post(callStateMonitor)
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Gelen arama duyuruları", NotificationManager.IMPORTANCE_LOW)
            )
        }
    }

    companion object {
        const val EXTRA_MESSAGE = "announcement_message"
        private const val CHANNEL_ID = "hanife_call_announcements"
        private const val NOTIFICATION_ID = 7412
    }
}
