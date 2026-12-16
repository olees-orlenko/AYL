package com.tuberosus.ayl.app

import androidx.core.content.edit
import android.os.Bundle
import android.content.Intent
import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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

    private var pendingCertificate: String? = null
    private val certificatePicker = registerForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri ->
        val source = pendingCertificate?.let { File(cacheDir, it) }
        pendingCertificate = null
        if (source != null) {
            lifecycleScope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        if (uri != null) {
                            source.inputStream().use { input ->
                                requireNotNull(contentResolver.openOutputStream(uri)).use { output ->
                                    input.copyTo(output)
                                }
                            }
                        }
                    }
                    if (uri != null) Toast.makeText(this@MainActivity, "Сертификат сохранён", Toast.LENGTH_SHORT).show()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    Toast.makeText(this@MainActivity, "Не удалось сохранить сертификат", Toast.LENGTH_LONG).show()
                } finally {
                    source.delete()
                }
            }
        }
    }

    internal suspend fun saveCertificate(image: Bitmap) {
        if (pendingCertificate != null) return
        val source = withContext(Dispatchers.IO) {
            val file = File.createTempFile("certificate-export-", ".png", cacheDir)
            try {
                file.outputStream().use { check(image.compress(Bitmap.CompressFormat.PNG, 100, it)) }
                file
            } catch (e: Exception) {
                file.delete()
                throw e
            }
        }
        pendingCertificate = source.name
        try {
            certificatePicker.launch("AYL-сертификат.png")
        } catch (e: Exception) {
            pendingCertificate = null
            source.delete()
            throw e
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("pendingCertificate", pendingCertificate)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        notificationNewsId = intent.eventNewsId()
    }

    private fun Intent.eventNewsId(): String? =
        getStringExtra(EVENT_NEWS_ID)?.takeIf { it.isNotBlank() && '/' !in it }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pendingCertificate = savedInstanceState?.getString("pendingCertificate")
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
