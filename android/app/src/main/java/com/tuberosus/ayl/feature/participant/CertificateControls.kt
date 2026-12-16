package com.tuberosus.ayl.feature.participant

import android.content.Context
import android.content.ClipData
import android.content.Intent
import androidx.core.content.FileProvider
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.tuberosus.ayl.app.MainActivity
import com.tuberosus.ayl.ui.theme.Blue
import com.tuberosus.ayl.ui.theme.Green
import com.tuberosus.ayl.ui.theme.Pink
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.tuberosus.ayl.R
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

@Composable
internal fun CertificateControls(
    uid: String, items: List<DocumentSnapshot>, data: ParticipantData,
    content: @Composable (certificateAction: @Composable (DocumentSnapshot) -> Unit) -> Unit
) {
    val db = remember { FirebaseFirestore.getInstance() }
    val scope = rememberCoroutineScope()
    val cutoff = remember { Calendar.getInstance().apply { clear(); set(2025, Calendar.JANUARY, 1) }.time }
    val eligible = items.filter { item ->
        !item.getString("newsId").isNullOrBlank() &&
            item.getDate("eventDate")?.let { it >= cutoff && it.time < System.currentTimeMillis() } == true
    }.distinctBy { it.getString("newsId") }
    if (eligible.isEmpty()) {
        content {}
        return
    }
    val eligibleIds = eligible.map { it.id }.toSet()

    var version by remember(uid) { mutableIntStateOf(0) }
    var busy by remember(uid) { mutableStateOf(false) }
    var failed by remember(uid) { mutableStateOf(false) }
    var certificate by remember(uid) { mutableStateOf<DocumentSnapshot?>(null) }
    val requests = db.collection("CertificateRequests")
    var byEvent by remember(uid) { mutableStateOf<Map<String?, DocumentSnapshot?>?>(null) }
    var loadFailed by remember(uid) { mutableStateOf(false) }
    LaunchedEffect(uid, version) {
        loadFailed = false
        try {
            byEvent = requests.whereEqualTo("participantUid", uid).get().await().documents
                .groupBy { it.getString("newsId") }
                .mapValues { (_, attempts) -> attempts.maxWithOrNull(certificateRequestOrder) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            loadFailed = true
        }
    }
    content { item ->
        val id = item.getString("newsId")
        val statuses = byEvent
        if (item.id in eligibleIds && id != null && statuses != null) {
            val title = item.getString("eventTitle").orEmpty()
            val request = statuses[id]
            when (request?.getString("status")) {
                "approved" -> TextButton(onClick = { certificate = request },
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
                    Text("Посмотреть сертификат", color = Green, fontWeight = FontWeight.SemiBold)
                }
                "pending" -> Text("Сертификат: ожидает подтверждения", color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall)
                else -> {
                    val declined = request?.takeIf { it.getString("status") == "declined" }
                    if (declined != null) Text("Запрос на сертификат отклонён")
                    TextButton(enabled = !busy, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp), onClick = {
                        val date = item.getTimestamp("eventDate") ?: return@TextButton
                        val requestId = if (declined == null) {
                            "${uid}_$id"
                        } else {
                            // One successor per rejected request, even if two devices submit it.
                            "retry_${UUID.nameUUIDFromBytes(declined.id.toByteArray(Charsets.UTF_8))}"
                        }
                        busy = true
                        failed = false
                        scope.launch {
                            try {
                                val name = data.profile(uid).getString("name")?.takeIf { it.isNotBlank() }
                                    ?: error("В профиле не указано имя")
                                val fields = mutableMapOf<String, Any>(
                                    "participantUid" to uid, "participantName" to name, "newsId" to id,
                                    "eventTitle" to title, "eventDate" to date,
                                    "status" to "pending", "requestedAt" to FieldValue.serverTimestamp()
                                )
                                if (declined != null) fields["previousRequestId"] = declined.id
                                requests.document(requestId).set(fields).await()
                                version++
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                failed = true
                                version++
                            } finally {
                                busy = false
                            }
                        }
                    }) {
                        Text(if (declined == null) "Запросить сертификат" else "Отправить снова",
                            color = if (busy) MaterialTheme.colorScheme.onSurfaceVariant else Pink,
                            fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
    if (loadFailed) {
        Text("Не удалось загрузить сертификаты", color = MaterialTheme.colorScheme.error)
        TextButton(onClick = { version++ }) { Text("Повторить") }
    }
    if (failed) Text("Не удалось запросить сертификат", color = MaterialTheme.colorScheme.error)
    certificate?.let { PreviewCertificate(it) { certificate = null } }
}

private val certificateRequestOrder = compareBy<DocumentSnapshot> {
    when (it.getString("status")) {
        "approved" -> 3
        "pending" -> 2
        "declined" -> 1
        else -> 0
    }
}.thenBy { it.getTimestamp("requestedAt") }.thenBy { it.id }

@Composable
private fun PreviewCertificate(request: DocumentSnapshot, close: () -> Unit) {
    val context = LocalContext.current
    val activity = LocalActivity.current as? MainActivity
    val scope = rememberCoroutineScope()
    var bitmap by remember(request.id) { mutableStateOf<Bitmap?>(null) }
    var saving by remember(request.id) { mutableStateOf(false) }
    var sharing by remember(request.id) { mutableStateOf(false) }
    var message by remember(request.id) { mutableStateOf("") }
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        QuizPanel(fullHeight = false, wallpaper = false, heading = null, onClose = close,
            trailingAction = {
                IconButton(enabled = bitmap != null && !sharing, onClick = {
                    val image = bitmap ?: return@IconButton
                    sharing = true
                    message = ""
                    scope.launch {
                        try {
                            shareCertificate(context, image)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            message = "Не удалось поделиться изображением"
                        } finally {
                            sharing = false
                        }
                    }
                }) {
                    Icon(painterResource(R.drawable.ic_certificate_share), "Поделиться", tint = Blue,
                        modifier = Modifier.size(24.dp))
                }
            }
        ) {
            Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    RemoteContent(request.id, "Не удалось подготовить изображение", {
                        withContext(Dispatchers.Default) { renderCertificate(context, request) }.also { bitmap = it }
                    }) { image ->
                        Image(image.asImageBitmap(), contentDescription = "Сертификат участника", modifier = Modifier.fillMaxWidth())
                    }
                }
                if (message.isNotEmpty()) Text(message, color = MaterialTheme.colorScheme.error)
                TextButton(enabled = bitmap != null && activity != null && !saving, onClick = {
                    val image = bitmap ?: return@TextButton
                    saving = true
                    message = ""
                    scope.launch {
                        try {
                            activity?.saveCertificate(image)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            message = "Не удалось сохранить изображение"
                        } finally {
                            saving = false
                        }
                    }
                }) { Text("Сохранить PNG", color = Blue) }
            }
        }
    }
}

private suspend fun shareCertificate(context: Context, image: Bitmap) {
    val uri = withContext(Dispatchers.IO) {
        val directory = File(context.cacheDir, "certificate-share")
        check(directory.isDirectory || directory.mkdirs())
        directory.listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > 86_400_000L }
            ?.forEach { it.delete() }
        val file = File.createTempFile("AYL-certificate-", ".png", directory)
        file.outputStream().use { check(image.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        FileProvider.getUriForFile(context, "${context.packageName}.certificates", file)
    }
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newUri(context.contentResolver, "Сертификат АЮЛ", uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, "Поделиться сертификатом"))
}

private fun renderCertificate(context: Context, request: DocumentSnapshot): Bitmap {
    val template = BitmapFactory.decodeResource(context.resources, R.drawable.ayl_certificate_template)
    val image = requireNotNull(template.copy(Bitmap.Config.ARGB_8888, true))
    val canvas = Canvas(image)
    fun text(value: String, y: Float, scale: Float, width: Float, color: Int, style: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create("sans-serif", style)
            textSize = image.width * scale
        }
        val measured = paint.measureText(value)
        val maxWidth = image.width * width
        if (measured > maxWidth) paint.textSize *= maxWidth / measured
        canvas.drawText(value, image.width / 2f, image.height * y - (paint.ascent() + paint.descent()) / 2, paint)
    }
    text(request.getString("participantName").orEmpty(), 0.335f, 0.0413f, 0.90f, Color.rgb(36, 36, 48), Typeface.BOLD)
    text(request.getString("eventTitle").orEmpty(), 0.438f, 0.0325f, 0.72f, Color.rgb(62, 155, 216), Typeface.ITALIC)
    val date = request.getDate("eventDate")?.let {
        SimpleDateFormat("d MMMM yyyy", Locale.forLanguageTag("ru-RU")).format(it)
    }.orEmpty()
    text(date, 0.5075f, 0.02f, 0.90f, Color.rgb(154, 154, 165), Typeface.NORMAL)
    return image
}
