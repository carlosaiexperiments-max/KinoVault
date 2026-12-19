package com.example

import android.app.Application
import com.example.data.download.VideoDownloader
import com.example.data.local.KinoDatabase
import com.example.data.local.PreferencesRepository
import com.example.data.repository.KinoRepository

class KinoVaultApp : Application() {
    lateinit var repository: KinoRepository
        private set

    override fun onCreate() {
        super.onCreate()
        val database = KinoDatabase.getInstance(this)
        val prefs = PreferencesRepository(this)
        val downloader = VideoDownloader(this, database.downloadDao())
        repository = KinoRepository(database, prefs, downloader)
    }
}
