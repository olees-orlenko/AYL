package com.tuberosus.ayl.feature.participant

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.IconButton
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Icon
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import com.tuberosus.ayl.R
import com.tuberosus.ayl.ui.theme.Blue
import com.tuberosus.ayl.ui.theme.Green
import com.tuberosus.ayl.ui.theme.Pink
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageMetadata
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

@Composable
internal fun ProfilePhoto(uid: String, initialUrl: String?, name: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var photo by remember(uid, initialUrl) { mutableStateOf(initialUrl) }
    var busy by remember(uid) { mutableStateOf(false) }
    var failed by remember(uid) { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null && !busy) {
            busy = true
            failed = false
            scope.launch {
                try {
                    val url = uploadJpeg(context, uri, "participant_photos/$uid.jpg")
                    FirebaseFirestore.getInstance().collection("participants").document(uid)
                        .update("photoUrl", url).await()
                    photo = url
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    failed = true
                } finally {
                    busy = false
                }
            }
        }
    }
    ParticipantBanner(name, photo) {
        IconButton(
            enabled = !busy, onClick = { picker.launch("image/*") },
            modifier = Modifier.align(Alignment.BottomEnd).size(44.dp).clip(CircleShape)
                .background(Green).border(2.dp, Color.White, CircleShape)
        ) {
            Icon(painterResource(R.drawable.ic_profile_camera),
                contentDescription = if (busy) "Загружаем фото" else "Изменить фото профиля",
                tint = Color.White)
        }
    }
    if (failed) Text("Не удалось загрузить фото")
}

@Composable
internal fun ParticipantBanner(
    name: String,
    photoUrl: String?,
    avatarIcon: Int = R.drawable.ic_profile_guest,
    action: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit = {}
) {
    Box(
        modifier = Modifier.fillMaxWidth().height(220.dp).drawWithCache {
            val softTint = Brush.radialGradient(
                listOf(Color(0xFF83F5D6), Color.Transparent),
                center = Offset(size.width * 0.94f, size.height * 0.94f),
                radius = size.width * 0.78f
            )
            val lilac = Brush.radialGradient(
                listOf(Color(0xFFC38BF1), Color.Transparent),
                center = Offset(size.width * 0.23f, size.height),
                radius = size.width * 0.62f
            )
            val base = Brush.linearGradient(
                listOf(Color(0xFF91C3F0), Color(0xFFB790EC), Color(0xFFA1E6DB)),
                end = Offset(size.width, size.height)
            )
            onDrawBehind {
                drawRect(base)
                drawRect(lilac)
                drawRect(softTint)
            }
        },
        contentAlignment = Alignment.Center
    ) {
        Box(Modifier.size(144.dp)) {
            Box(
                Modifier.matchParentSize().shadow(10.dp, CircleShape)
                    .clip(CircleShape).background(Color(0xFFD2D6DE).copy(alpha = 0.57f))
                    .border(4.dp, Color.White, CircleShape).padding(4.dp),
                contentAlignment = Alignment.Center
            ) {
                if (!photoUrl.isNullOrBlank()) {
                    AsyncImage(model = photoUrl, contentDescription = "Фото профиля",
                        modifier = Modifier.matchParentSize(), contentScale = ContentScale.Crop)
                } else if (name.isBlank()) {
                    Icon(painterResource(avatarIcon), contentDescription = null,
                        modifier = Modifier.size(48.dp), tint = Color.White)
                } else {
                    Text(name.trim().split(Regex("""\s+""")).take(2).mapNotNull { it.firstOrNull() }
                        .joinToString("").uppercase(),
                        color = Color.White, fontSize = 48.sp, lineHeight = 54.sp,
                        fontWeight = FontWeight.Bold)
                }
            }
            action()
        }
    }
}

internal fun aylProfileGradient() =
    Brush.linearGradient(listOf(Blue.copy(alpha = 0.65f), Pink, Green.copy(alpha = 0.72f)))

internal suspend fun uploadJpeg(context: Context, uri: Uri, path: String): String {
    val jpg = withContext(Dispatchers.IO) {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
        require(options.outWidth > 0 && options.outHeight > 0)
        var sample = 1
        while (maxOf(options.outWidth, options.outHeight) / sample > 2048) sample *= 2
        val bitmap = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: error("Не удалось открыть изображение")
        try {
            ByteArrayOutputStream().use {
                check(bitmap.compress(Bitmap.CompressFormat.JPEG, 88, it))
                it.toByteArray()
            }
        } finally {
            bitmap.recycle()
        }
    }
    val ref = FirebaseStorage.getInstance().reference.child(path)
    ref.putBytes(jpg, StorageMetadata.Builder().setContentType("image/jpeg").build()).await()
    return ref.downloadUrl.await().toString()
}

@Composable
internal fun ParticipantBadges(
    uid: String, participationCount: Int, publicProfile: DocumentSnapshot? = null,
    knownTopThree: Boolean? = null, compact: Boolean = false
) {
    val db = remember { FirebaseFirestore.getInstance() }
    ProfileSectionTitle("Достижения")
    RemoteContent(uid, "Не удалось загрузить достижения квиза", {
        val profiles = db.collection("PublicProfiles")
        val own = publicProfile ?: profiles.document(uid).get().await()
        val top = knownTopThree ?: profiles.orderBy("quizBestScore", Query.Direction.DESCENDING)
            .limit(3).get().await().documents.any { it.id == uid }
        val score = own.getLong("quizBestScore") ?: 0
        val total = own.getLong("quizBestTotal") ?: 0
        listOf(total > 0, total > 0 && score == total, top)
    }) { quiz ->
        val badges = listOf(
            ProfileBadge("Первый шаг", "Первое участие", R.drawable.badge_first_event, Green, participationCount >= 1),
            ProfileBadge("Активист", "5 мероприятий", R.drawable.badge_active, Blue, participationCount >= 5),
            ProfileBadge("Рекордсмен", "10 мероприятий", R.drawable.badge_record, Pink, participationCount >= 10),
            ProfileBadge("Знаток", "Прошёл квиз", R.drawable.badge_quiz, Green, quiz[0]),
            ProfileBadge("Отличник", "Все ответы верны", R.drawable.badge_perfect, Blue, quiz[1]),
            ProfileBadge("Топ-3", "Лучшие в рейтинге", R.drawable.badge_top, Pink, quiz[2])
        )
        if (compact) {
            badges.filter { it.unlocked }.chunked(6).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { badge ->
                        Box(Modifier.size(36.dp).background(badge.color, CircleShape), contentAlignment = Alignment.Center) {
                            Icon(painterResource(badge.icon), contentDescription = badge.title,
                                tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        } else Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            badges.chunked(3).forEach { row ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { badge -> BadgeCell(badge, Modifier.weight(1f)) }
                }
            }
        }
    }
}

private data class ProfileBadge(
    val title: String, val subtitle: String, val icon: Int, val color: Color, val unlocked: Boolean
)

@Composable
private fun BadgeCell(badge: ProfileBadge, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = modifier.semantics(mergeDescendants = true) {
            stateDescription = if (badge.unlocked) "Получено" else "Пока недоступно"
        },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier.size(56.dp).background(
                if (badge.unlocked) badge.color else colors.onSurfaceVariant.copy(alpha = 0.15f),
                CircleShape
            ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(badge.icon),
                contentDescription = null,
                tint = if (badge.unlocked) Color.White else colors.onSurfaceVariant,
                modifier = Modifier.size(24.dp)
            )
        }
        Text(
            badge.title,
            color = if (badge.unlocked) colors.onSurface else colors.onSurfaceVariant,
            style = MaterialTheme.typography.labelMedium,
            textAlign = TextAlign.Center
        )
        Text(
            badge.subtitle,
            color = colors.onSurfaceVariant,
            style = MaterialTheme.typography.labelSmall,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
internal fun ProfileSectionTitle(title: String) {
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Box(Modifier.width(40.dp).height(3.dp).background(Pink)) {}
    }
}
