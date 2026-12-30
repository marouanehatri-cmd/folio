package com.example

import android.app.Application
import com.example.data.engine.DocumentRepository
import com.example.data.engine.OcrEngine
import com.example.data.local.FolioDatabase
import com.example.data.local.PreferencesRepository
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader

class FolioAppContainer(app: Application) {
    val database: FolioDatabase by lazy { FolioDatabase.getInstance(app) }
    val preferencesRepository: PreferencesRepository by lazy { PreferencesRepository(app) }
    val documentRepository: DocumentRepository by lazy {
        DocumentRepository(app, database.documentDao())
    }
}

class FolioApplication : Application() {
    lateinit var container: FolioAppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        PDFBoxResourceLoader.init(this)
        OcrEngine.configure(this)
        container = FolioAppContainer(this)
    }
}
