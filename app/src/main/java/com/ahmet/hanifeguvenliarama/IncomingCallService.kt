package com.ahmet.hanifeguvenliarama

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.telecom.Call
import android.telecom.CallScreeningService
import android.speech.tts.TextToSpeech
import androidx.core.content.ContextCompat
import java.util.Locale

class IncomingCallService : CallScreeningService(), TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private var pendingMessage: String? = null
    private lateinit var store: NumberStore

    override fun onCreate() {
        super.onCreate()
        store = NumberStore(this)
        tts = TextToSpeech(this, this)
    }

    override fun onScreenCall(callDetails: Call.Details) {
        val handle: Uri? = callDetails.handle
        val number = handle?.schemeSpecificPart.orEmpty()
        respondToCall(callDetails, CallResponse.Builder().build())
        if (number.isBlank()) return

        val contact = findContactName(number)
        val known = store.find(number)
        val message = when {
            !contact.isNullOrBlank() -> "Hanife teyzem, $contact seni arıyor."
            known?.trusted == true && !known.label.isNullOrBlank() ->
                "Hanife teyzem, ${known.label} arıyor. Yine de kişisel bilgilerini paylaşma."
            known != null ->
                "Hanife teyzem, daha önce arayan ancak rehberinde kayıtlı olmayan bir numara tekrar arıyor. Dikkatli ol."
            else -> {
                store.rememberUnknown(number)
                "Hanife teyzem, telefonunda kayıtlı olmayan bir numara seni arıyor. Dikkatli olmanda fayda var. Dolandırıcılık ihtimali olabilir."
            }
        }
        pendingMessage = message
        speakIfReady()
    }

    private fun findContactName(number: String): String? {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return null
        val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
        val projection = arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME)
        contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) return cursor.getString(0)
        }
        return null
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val languageResult = tts?.setLanguage(Locale("tr", "TR"))
            if (languageResult == TextToSpeech.LANG_MISSING_DATA || languageResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                pendingMessage = "Türkçe ses paketi bulunamadı. Lütfen telefonun metin okuma ayarlarından Türkçe ses yükleyin."
            }
            speakIfReady()
        }
    }

    private fun speakIfReady() {
        val message = pendingMessage ?: return
        val engine = tts ?: return
        pendingMessage = null
        engine.speak(message, TextToSpeech.QUEUE_FLUSH, null, "hanife_incoming_call")
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }
}
