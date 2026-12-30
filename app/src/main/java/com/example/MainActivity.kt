package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.FolioApp
import com.example.ui.theme.FolioTheme

class MainActivity : ComponentActivity() {
    private var incomingDocumentUri by mutableStateOf<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        incomingDocumentUri = extractIncomingUri(intent)

        val container = (application as FolioApplication).container
        setContent {
            val prefs by container.preferencesRepository.preferences.collectAsStateWithLifecycle(
                initialValue = com.example.data.local.UserPreferences()
            )
            FolioTheme(themeMode = prefs.themeMode) {
                FolioApp(
                    container = container,
                    incomingUri = incomingDocumentUri,
                    onIncomingUriConsumed = { incomingDocumentUri = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        incomingDocumentUri = extractIncomingUri(intent)
    }

    private fun extractIncomingUri(intent: Intent?): Uri? {
        if (intent?.action == Intent.ACTION_VIEW) {
            return intent.data
        }
        return null
    }
}
