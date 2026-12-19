package com.ahmet.hanifeguvenliarama

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.telephony.TelephonyManager
import java.util.Locale

/**
 * Process-wide TTS engine. Incoming-call announcements are delayed to reduce
 * collisions with the ringtone and are repeated only while the phone is ringing.
 */
object SpeechAnnouncer {
    private val lock = Any()
    private val handler = Handler(Looper.getMainLooper())
    private val scheduledAnnouncements = mutableListOf<Runnable>()
    @Volatile private var engine: TextToSpeech? = null
    @Volatile private var ready = false
    @Volatile private var initializing = false
    private var pendingMessage: String? = null
    private var callAnnouncementStartedAt: Long = 0L
    private var appContext: Context? = null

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
                        val language = tts.setLanguage(Locale("tr", "TR"))
                        ready = language != TextToSpeech.LANG_MISSING_DATA &&
                            language != TextToSpeech.LANG_NOT_SUPPORTED
                        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                            override fun onStart(utteranceId: String?) { saveStatus("Konuşma başladı") }
                            override fun onDone(utteranceId: String?) { saveStatus("Konuşma tamamlandı") }
                            @Deprecated("Deprecated in Java")
                            override fun onError(utteranceId: String?) { saveStatus("Seslendirme hatası") }
                        })
                        queued = if (ready) pendingMessage else null
                        pendingMessage = null
                        saveStatus(if (ready) "Türkçe ses hazır" else "Türkçe ses paketi eksik")
                    } else {
                        ready = false
                        saveStatus("Metin okuma motoru başlatılamadı")
                    }
                }
                if (queued != null) speak(queued!!)
            }
        }
    }

    fun announceIncomingCall(context: Context, message: String) {
        val app = context.applicationContext
        synchronized(lock) {
            // Önceki aramadan kalmış tekrarları iptal et.
            scheduledAnnouncements.forEach { handler.removeCallbacks(it) }
            scheduledAnnouncements.clear()

            // İlk anons 3. saniyede; devam eden aramalarda 7 saniyede bir tekrarlanır:
            // 3, 10, 17, 24... Arama cevaplanır veya biterse döngü durur.
            val startedAt = System.currentTimeMillis()
            callAnnouncementStartedAt = startedAt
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
                    }
                }
            }
            scheduledAnnouncements.add(repeatAnnouncement)
            handler.postDelayed(repeatAnnouncement, 3_000L)
        }
    }

    private fun isStillRinging(context: Context): Boolean {
        return try {
            val telephony = context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
            telephony.callState == TelephonyManager.CALL_STATE_RINGING
        } catch (_: SecurityException) {
            false
        } catch (_: Exception) {
            false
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
                            val language = tts.setLanguage(Locale("tr", "TR"))
                            ready = language != TextToSpeech.LANG_MISSING_DATA &&
                                language != TextToSpeech.LANG_NOT_SUPPORTED
                            queued = if (ready) pendingMessage else null
                            pendingMessage = null
                            saveStatus(if (ready) "Türkçe ses hazır" else "Türkçe ses paketi eksik")
                        } else saveStatus("Metin okuma motoru başlatılamadı")
                    }
                    if (queued != null) speak(queued!!)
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
            ?.edit()?.putString("last_message", message)
            ?.putLong("last_time", System.currentTimeMillis())?.apply()
    }

    private fun saveStatus(status: String) {
        appContext?.getSharedPreferences("hanife_call_status", Context.MODE_PRIVATE)
            ?.edit()?.putString("tts_status", status)?.apply()
    }

    fun statusText(context: Context): String {
        val prefs = context.getSharedPreferences("hanife_call_status", Context.MODE_PRIVATE)
        val message = prefs.getString("last_message", null)
        val status = prefs.getString("tts_status", "Henüz arama algılanmadı")
        return if (message == null) status ?: "Henüz arama algılanmadı"
        else "${status ?: ""}\nSon duyuru: $message"
    }
}
