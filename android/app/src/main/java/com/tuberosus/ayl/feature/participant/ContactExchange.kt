package com.tuberosus.ayl.feature.participant

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

@Composable
internal fun IncomingContacts(uid: String, data: ParticipantData) {
    val db = remember { FirebaseFirestore.getInstance() }
    val scope = rememberCoroutineScope()
    var requests by remember(uid) { mutableStateOf(emptyList<DocumentSnapshot>()) }
    var busy by remember(uid) { mutableStateOf(false) }
    var error by remember(uid) { mutableStateOf(false) }
    var confirmation by remember(uid) { mutableStateOf<DocumentSnapshot?>(null) }

    DisposableEffect(db, uid) {
        val listener = db.collection("ContactRequests").whereEqualTo("toUid", uid)
            .whereEqualTo("status", "pending")
            .addSnapshotListener { snapshot, _ ->
                requests = snapshot?.documents.orEmpty()
            }
        onDispose { listener.remove() }
    }

    fun respond(item: DocumentSnapshot, approve: Boolean) {
        busy = true
        error = false
        scope.launch {
            try {
                val fields = mutableMapOf<String, Any>(
                    "status" to if (approve) "approved" else "declined",
                    "respondedAt" to FieldValue.serverTimestamp()
                )
                if (approve) {
                    val profile = data.profile(uid)
                    fields["phone"] = profile.getString("phone").orEmpty()
                    fields["email"] = profile.getString("email").orEmpty()
                }
                db.runTransaction { transaction ->
                    val latest = transaction.get(item.reference)
                    if (latest.getString("toUid") == uid && latest.getString("status") == "pending") {
                        transaction.update(item.reference, fields)
                    }
                }.await()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                error = true
            } finally {
                busy = false
            }
        }
    }

    if (requests.isNotEmpty()) {
        ProfileSectionTitle("Запросы на контакты")
        for (item in requests) {
            Text("${item.getString("fromName").orEmpty()} хочет узнать ваши контакты")
            TextButton(enabled = !busy, onClick = { confirmation = item }) { Text("Разрешить") }
            TextButton(enabled = !busy, onClick = { respond(item, false) }) { Text("Отклонить") }
        }
        if (error) Text("Не удалось ответить на запрос")
    }
    confirmation?.let { item ->
        AlertDialog(
            onDismissRequest = { confirmation = null },
            title = { Text("Поделиться телефоном и почтой?") },
            text = { Text("Ваши контакты получит ${item.getString("fromName").orEmpty()}.") },
            confirmButton = {
                TextButton(onClick = { confirmation = null; respond(item, true) }) { Text("Поделиться") }
            },
            dismissButton = { TextButton(onClick = { confirmation = null }) { Text("Отмена") } }
        )
    }
}

@Composable
internal fun ContactRequestSection(uid: String, targetId: String, targetName: String, data: ParticipantData) {
    if (uid == targetId) return
    val scope = rememberCoroutineScope()
    val db = remember { FirebaseFirestore.getInstance() }
    val requests = db.collection("ContactRequests")
    var version by remember(uid, targetId) { mutableIntStateOf(0) }
    var busy by remember(uid, targetId) { mutableStateOf(false) }
    var failed by remember(uid, targetId) { mutableStateOf(false) }
    RemoteContent("$uid/${targetId}/$version", "Не удалось загрузить статус запроса", {
        requests.whereEqualTo("fromUid", uid).whereEqualTo("toUid", targetId)
            .get().await().documents
    }) { records ->
        val status = records.maxByOrNull { it.getDate("createdAt")?.time ?: 0 }
        when (status?.getString("status")) {
            "pending" -> Text("Запрос контактов отправлен")
            "declined" -> Text("Запрос контактов отклонён")
            "approved" -> {
                listOf("phone" to "Телефон", "email" to "Почта").forEach { (field, label) ->
                    status.getString(field)?.takeIf { it.isNotBlank() }?.let { Text("$label: $it") }
                }
            }
            else -> Button(
                enabled = !busy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                shape = RoundedCornerShape(15.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF86F6D5),
                    contentColor = Color.White
                ),
                onClick = {
                    busy = true
                    failed = false
                    scope.launch {
                        try {
                            val name = data.profile(uid).getString("name") ?: error("Отсутствует профиль")
                            requests.document("${uid}_${targetId}").set(mapOf(
                                "fromUid" to uid, "fromName" to name,
                                "toUid" to targetId, "toName" to targetName,
                                "status" to "pending", "createdAt" to FieldValue.serverTimestamp()
                            )).await()
                            version++
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            failed = true
                        } finally {
                            busy = false
                        }
                    }
                }
            ) {
                Text(
                    if (busy) "Отправляем…" else "Запросить контакты",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
    if (failed) Text("Не удалось отправить запрос")
}
