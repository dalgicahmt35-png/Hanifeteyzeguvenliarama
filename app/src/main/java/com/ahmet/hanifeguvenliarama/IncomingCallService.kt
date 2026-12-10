package com.ahmet.hanifeguvenliarama

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.telecom.Call
import android.telecom.CallScreeningService
import androidx.core.content.ContextCompat

class IncomingCallService : CallScreeningService() {
    override fun onCreate() {
        super.onCreate()
        SpeechAnnouncer.initialize(applicationContext)
    }

    override fun onScreenCall(callDetails: Call.Details) {
        // Allow the call immediately; speech is scheduled separately.
        respondToCall(callDetails, CallResponse.Builder().build())

        val handle: Uri? = callDetails.handle
        val number = if (handle?.scheme == "tel") handle.schemeSpecificPart.orEmpty() else ""
        val message = when {
            number.isBlank() ->
                "Hanife teyzem, gizli numara arıyor. Muhtemelen dolandırıcı. Hiç açma, telefonu kapat."
            else -> {
                val contact = findContactName(number)
                val store = NumberStore(this)
                val known = store.find(number)
                when {
                    !contact.isNullOrBlank() -> "Hanife teyzem, $contact seni arıyor."
                    known?.trusted == true && !known.label.isNullOrBlank() ->
                        "Hanife teyzem, ${known.label} arıyor."
                    known != null ->
                        "Hanife teyzem, daha önce arayan kayıtlı olmayan bir numara tekrar arıyor."
                    else -> {
                        store.rememberUnknown(number)
                        "Hanife teyzem, rehberinde kayıtlı olmayan bir numara arıyor. Dikkatli ol."
                    }
                }
            }
        }

        // First announcement after 3 seconds, repeat at 10 seconds if still ringing.
        SpeechAnnouncer.announceIncomingCall(applicationContext, message)
    }

    private fun findContactName(number: String): String? {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return null
        return try {
            val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
            val projection = arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME)
            contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        } catch (_: Exception) {
            null
        }
    }
}
