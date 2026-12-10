package com.ahmet.hanifeguvenliarama

import android.app.Application

class HanifeApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // Prepare Turkish speech as soon as Android starts this app process.
        SpeechAnnouncer.initialize(this)
    }
}
