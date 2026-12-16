package com.tuberosus.ayl.app

import androidx.core.content.edit
import android.os.Bundle
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.SideEffect
import androidx.core.view.WindowCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.tuberosus.ayl.ui.theme.AYLTheme

class MainActivity : ComponentActivity() {
    private var notificationNewsId by mutableStateOf<String?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        notificationNewsId = intent.eventNewsId()
    }

    private fun Intent.eventNewsId(): String? =
        getStringExtra(EVENT_NEWS_ID)?.takeIf { it.isNotBlank() && '/' !in it }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        installSplashScreen()
        enableEdgeToEdge()
        createEventChannel()
        if (savedInstanceState == null) notificationNewsId = intent.eventNewsId()

//        if (BuildConfig.DEBUG) {
//            Firebase.firestore.useEmulator("10.0.2.2", 8080)
//        }

        val preferences = getSharedPreferences("appearance", MODE_PRIVATE)
        setContent {
            var darkTheme by remember { mutableStateOf(preferences.getBoolean("darkTheme", false)) }
            SideEffect {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !darkTheme
                    isAppearanceLightNavigationBars = !darkTheme
                }
            }
            AYLTheme(darkTheme = darkTheme) {
                AppRoot(
                    darkTheme = darkTheme,
                    notificationNewsId = notificationNewsId,
                    onNotificationHandled = { notificationNewsId = null },
                    onThemeToggle = {
                        darkTheme = !darkTheme
                        preferences.edit { putBoolean("darkTheme", darkTheme) }
                    }
                )
            }
        }
    }
}
