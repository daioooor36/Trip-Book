package io.github.daioooor36.tripbook

import android.os.Bundle
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.github.daioooor36.tripbook.ui.TripBookApp
import io.github.daioooor36.tripbook.ui.theme.TripBookTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (BuildConfig.TRIPBOOK_WEB_URL.isNotEmpty()) {
            if (savedInstanceState == null) startActivity(Intent(this, WebLedgerActivity::class.java))
        }
        enableEdgeToEdge()
        setContent {
            TripBookTheme { TripBookApp() }
        }
    }
}
