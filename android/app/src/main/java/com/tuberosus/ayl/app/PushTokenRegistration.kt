package com.tuberosus.ayl.app

import androidx.core.content.edit
import android.content.Context
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await

internal object PushTokenRegistration {
    private val lock = Mutex()

    suspend fun sync(context: Context, newToken: String? = null) = lock.withLock {
        val preferences = context.eventNotifications()
        // Skip Firebase Messaging entirely for a device that never opted in.
        if (!preferences.getBoolean("enabled", false) && !preferences.contains("registered_token")) return@withLock
        val token = newToken ?: FirebaseMessaging.getInstance().token.await()
        val uid = FirebaseAuth.getInstance().currentUser?.uid.orEmpty()
        if (preferences.getString("registered_token", null) == token &&
            preferences.getString("registered_uid", null) == uid
        ) return@withLock

        val fields = mutableMapOf<String, Any>(
            "token" to token, "platform" to "android", "updatedAt" to FieldValue.serverTimestamp()
        )
        if (uid.isNotBlank()) fields["userId"] = uid
        // Replace the document so a signed-out device is no longer tied to the previous account.
        FirebaseFirestore.getInstance().collection("deviceTokens").document(token).set(fields).await()
        preferences.edit {
            putString("registered_token", token)
            putString("registered_uid", uid)
        }
    }
}
