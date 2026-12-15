package com.tuberosus.ayl.feature.participant

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
internal fun PublicParticipantDialog(
    uid: String, targetId: String, authorName: String, data: ParticipantData, onClose: () -> Unit,
    snapshot: DocumentSnapshot? = null, knownTopThree: Boolean? = null
) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        QuizPanel(fullHeight = false, wallpaper = false, heading = null, onClose = onClose) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                if (snapshot != null) {
                    PublicParticipantContent(uid, targetId, authorName, snapshot, data, knownTopThree)
                } else {
                    val db = remember { FirebaseFirestore.getInstance() }
                    RemoteContent(targetId, "Не удалось загрузить профиль", {
                        db.collection("PublicProfiles").document(targetId).get().await()
                    }) { profile -> PublicParticipantContent(uid, targetId, authorName, profile, data, knownTopThree) }
                }
            }
        }
    }
}

@Composable
private fun PublicParticipantContent(
    uid: String, targetId: String, authorName: String, snapshot: DocumentSnapshot, data: ParticipantData,
    knownTopThree: Boolean?
) {
    val name = snapshot.getString("name")?.takeIf { it.isNotBlank() } ?: authorName
    ParticipantBanner(name, snapshot.getString("photoUrl"))
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 25.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            if (snapshot.exists()) Text(quizRole(snapshot.getString("role")),
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (snapshot.exists()) {
            val score = snapshot.getLong("quizBestScore") ?: 0
            val total = snapshot.getLong("quizBestTotal") ?: 0
            Text("Лучший результат квиза: $score/$total", fontWeight = FontWeight.Medium)
        }
        RemoteContent(targetId, "Не удалось загрузить участие", { data.history(targetId, "participations") }) { entries ->
            ParticipantBadges(targetId, entries.size, snapshot, knownTopThree, compact = true)
            if (uid != targetId) {
                ProfileSectionTitle("Контакты")
                ContactRequestSection(uid, targetId, name, data)
            }
            ProfileSectionTitle("Участие в мероприятиях")
            if (entries.isEmpty()) Text("Пока нет ни одной записи", color = MaterialTheme.colorScheme.onSurfaceVariant)
            val formatter = remember { SimpleDateFormat("d MMMM yyyy", Locale.forLanguageTag("ru-RU")) }
            entries.forEach { entry ->
                Text(entry.getString("eventTitle").orEmpty(), fontWeight = FontWeight.SemiBold)
                val date = entry.getDate("eventDate")?.let { formatter.format(it) }
                Text(listOfNotNull(date, quizRole(entry.getString("role"))).joinToString(" · "),
                    color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
