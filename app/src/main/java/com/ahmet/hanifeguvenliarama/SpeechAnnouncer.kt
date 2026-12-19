package com.ahmet.hanifeguvenliarama

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.telephony.TelephonyManager
import java.util.ArrayDeque
import java.util.Locale

object SpeechAnnouncer {
    private val lock = Any()
    private val handler = Handler(Looper.getMainLooper())
    private val scheduledAnnouncements = mutableListOf<Runnable>()
    private val notificationQueue = ArrayDeque<String>()
    @Volatile private var engine: TextToSpeech? = null
    @Volatile private var ready = false
    @Volatile private var initializing = false
    @Volatile private var notificationSpeaking = false
    private var pendingMessage: String? = null
    private var appContext: Context? = null
    private var batchFinished: (() -> Unit)? = null
    private var currentNotificationId: String? = null
    private var notificationWatchdog: Runnable? = null

    fun initialize(context: Context) {
        synchronized(lock) {
            if (initializing || ready) return
            appContext = context.applicationContext
            initializing = true
            engine = TextToSpeech(context.applicationContext) { status ->
                var queued: String? = null
                synchronized(lock) {
                    val tts = engine
                    initializing = false
                    if (status == TextToSpeech.SUCCESS && tts != null) {
                        // Select only an installed offline Turkish voice. Never fall back
                        // to a network-dependent voice for notification/call narration.
                        val offlineTurkish = tts.voices
                            ?.filter { it.locale.language == "tr" && !it.isNetworkConnectionRequired }
                            ?.sortedByDescending { it.locale.country == "TR" }
                            ?.firstOrNull()
                        ready = offlineTurkish != null
                        if (offlineTurkish != null) tts.voice = offlineTurkish
                        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                            override fun onStart(utteranceId: String?) { saveStatus("Konuşma başladı") }
                            override fun onDone(utteranceId: String?) {
                                saveStatus("Konuşma tamamlandı")
                                completeNotificationUtterance(utteranceId)
                            }
                            override fun onStop(utteranceId: String?, interrupted: Boolean) {
                                completeNotificationUtterance(utteranceId)
                            }
                            @Deprecated("Deprecated in Java")
                            override fun onError(utteranceId: String?) {
                                saveStatus("Seslendirme hatası")
                                completeNotificationUtterance(utteranceId)
                            }
                        })
                        queued = if (ready) pendingMessage else null
                        pendingMessage = null
                        saveStatus(if (ready) "Çevrimdışı Türkçe ses hazır" else "Çevrimdışı Türkçe ses paketi yüklü değil. Android metin okuma ayarlarından Türkçe çevrimdışı ses yükleyin.")
                    } else {
                        ready = false
                        saveStatus("Metin okuma motoru başlatılamadı")
                    }
                }
                if (queued != null) speak(queued!!)
                if (ready) handler.post { speakNextNotification() } else handler.post { finishNotificationBatch() }
            }
        }
    }

    fun announceIncomingCall(context: Context, message: String) {
        val app = context.applicationContext
        synchronized(lock) {
            scheduledAnnouncements.forEach { handler.removeCallbacks(it) }
            scheduledAnnouncements.clear()
            val startedAt = System.currentTimeMillis()
            val repeatAnnouncement = object : Runnable {
                override fun run() {
                    if (isStillRinging(app)) {
                        val elapsedSeconds = (System.currentTimeMillis() - startedAt) / 1_000L
                        saveStatus("$elapsedSeconds. saniye arama anonsu")
                        announce(app, message)
                        handler.postDelayed(this, 7_000L)
                    } else {
                        handler.removeCallbacks(this)
                        scheduledAnnouncements.remove(this)
                        saveStatus("Arama cevaplandı veya sona erdi; tekrar anonslar durduruldu")
                        speakNextNotification()
                    }
                }
            }
            scheduledAnnouncements.add(repeatAnnouncement)
            handler.postDelayed(repeatAnnouncement, 3_000L)
        }
    }

    fun isCallRinging(context: Context): Boolean = isStillRinging(context)

    private fun isStillRinging(context: Context): Boolean {
        return try {
            val telephony = context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
            telephony.callState == TelephonyManager.CALL_STATE_RINGING
        } catch (_: Exception) { false }
    }

    fun enqueueNotifications(context: Context, messages: List<String>, onFinished: (() -> Unit)? = null) {
        initialize(context)
        synchronized(lock) {
            // A fresh button press starts a fresh snapshot. Never inherit stale queue state.
            notificationQueue.clear()
            notificationQueue.addAll(messages.filter { it.isNotBlank() })
            batchFinished = onFinished
        }
        handler.post { speakNextNotification() }
    }

    private fun scheduleNotificationCheck() {
        handler.postDelayed({ speakNextNotification() }, 1_000L)
    }

    /** Complete a notification even if Android TTS omits a terminal callback. */
    private fun completeNotificationUtterance(utteranceId: String?) {
        if (utteranceId == null || !utteranceId.startsWith("hanife_notification_")) return
        handler.post {
            synchronized(lock) {
                if (currentNotificationId != utteranceId) return@synchronized
                notificationWatchdog?.let { handler.removeCallbacks(it) }
                notificationWatchdog = null
                currentNotificationId = null
                notificationSpeaking = false
            }
            speakNextNotification()
        }
    }

    private fun finishNotificationBatch() {
        val callback: (() -> Unit)?
        synchronized(lock) {
            notificationQueue.clear()
            notificationWatchdog?.let { handler.removeCallbacks(it) }
            notificationWatchdog = null
            currentNotificationId = null
            notificationSpeaking = false
            callback = batchFinished
            batchFinished = null
        }
        callback?.let { handler.post(it) }
    }

    private fun speakNextNotification() {
        if (isCallRinging(appContext ?: return)) {
            scheduleNotificationCheck()
            return
        }
        if (!ready) {
            initialize(appContext ?: return)
            scheduleNotificationCheck()
            return
        }
        if (notificationSpeaking) return
        val next: String?
        synchronized(lock) {
            next = if (notificationQueue.isEmpty()) null else notificationQueue.removeFirst()
            if (next == null) {
                val callback = batchFinished
                batchFinished = null
                callback?.let { handler.post(it) }
                return
            }
            notificationSpeaking = true
        }
        saveMessage(next!!)
        val id = "hanife_notification_${System.currentTimeMillis()}_${System.nanoTime()}"
        synchronized(lock) {
            currentNotificationId = id
            // Safety net: if the device TTS engine never sends onDone/onError/onStop,
            // release the batch so the next tap is not permanently locked out.
            val watchdog = Runnable { completeNotificationUtterance(id) }
            notificationWatchdog = watchdog
            handler.postDelayed(watchdog, (next!!.length * 180L).coerceIn(15_000L, 90_000L))
        }
        val result = engine?.speak(next, TextToSpeech.QUEUE_FLUSH, null, id) ?: TextToSpeech.ERROR
        if (result == TextToSpeech.ERROR) completeNotificationUtterance(id)
    }

    /** Stops notification narration without cancelling incoming-call announcements. */
    fun stopNotifications() {
        synchronized(lock) {
            notificationQueue.clear()
            batchFinished = null
            notificationWatchdog?.let { handler.removeCallbacks(it) }
            notificationWatchdog = null
            currentNotificationId = null
            val context = appContext
            if (notificationSpeaking && context != null && !isCallRinging(context)) {
                notificationSpeaking = false
                engine?.stop()
            }
            saveStatus("Bildirimleri sesli okuma kullanıcı tarafından durduruldu")
        }
    }
    fun announce(context: Context, message: String) {
        val shouldSpeak: Boolean
        synchronized(lock) {
            if (appContext == null) appContext = context.applicationContext
            if (!initializing && !ready) {
                initializing = true
                val app = appContext!!
                engine = TextToSpeech(app) { status ->
                    var queued: String? = null
                    synchronized(lock) {
                        val tts = engine
                        initializing = false
                        if (status == TextToSpeech.SUCCESS && tts != null) {
                            val offlineTurkish = tts.voices
                                ?.filter { it.locale.language == "tr" && !it.isNetworkConnectionRequired }
                                ?.sortedByDescending { it.locale.country == "TR" }
                                ?.firstOrNull()
                            ready = offlineTurkish != null
                            if (offlineTurkish != null) tts.voice = offlineTurkish
                            queued = if (ready) pendingMessage else null
                            pendingMessage = null
                            saveStatus(if (ready) "Çevrimdışı Türkçe ses hazır" else "Çevrimdışı Türkçe ses paketi yüklü değil. Android metin okuma ayarlarından Türkçe çevrimdışı ses yükleyin.")
                        } else saveStatus("Metin okuma motoru başlatılamadı")
                    }
                    if (queued != null) speak(queued!!)
                    if (ready) handler.post { speakNextNotification() }
                }
            }
            shouldSpeak = ready
            if (!shouldSpeak) {
                pendingMessage = message
                saveMessage(message)
                saveStatus(if (initializing) "Ses motoru hazırlanıyor" else "Ses motoru hazır değil")
            }
        }
        if (shouldSpeak) speak(message)
    }

    private fun speak(message: String) {
        val tts = engine
        if (tts == null || !ready) {
            synchronized(lock) { pendingMessage = message }
            return
        }
        saveMessage(message)
        val result = tts.speak(message, TextToSpeech.QUEUE_FLUSH, null, "hanife_call_${System.currentTimeMillis()}")
        saveStatus(if (result == TextToSpeech.ERROR) "Seslendirme başlatılamadı" else "Seslendirme gönderildi")
    }

    private fun saveMessage(message: String) {
        appContext?.getSharedPreferences("hanife_call_status", Context.MODE_PRIVATE)
            ?.edit()?.putString("last_message", message)?.putLong("last_time", System.currentTimeMillis())?.apply()
    }

    private fun saveStatus(status: String) {
        appContext?.getSharedPreferences("hanife_call_status", Context.MODE_PRIVATE)
            ?.edit()?.putString("tts_status", status)?.apply()
    }

    fun statusText(context: Context): String {
        val prefs = context.getSharedPreferences("hanife_call_status", Context.MODE_PRIVATE)
        val message = prefs.getString("last_message", null)
        val status = prefs.getString("tts_status", "Henüz arama algılanmadı")
        return if (message == null) status ?: "Henüz arama algılanmadı" else "${status ?: ""}\nSon duyuru: $message"
    }
}
