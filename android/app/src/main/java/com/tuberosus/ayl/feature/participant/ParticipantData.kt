package com.tuberosus.ayl.feature.participant

import com.google.firebase.Timestamp
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.functions.FirebaseFunctions
import java.util.Date
import com.tuberosus.ayl.domain.model.events.EventType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

internal class ParticipantData(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance()
) {
    val currentUid: String?
        get() = auth.currentUser?.uid

    val session = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { trySend(it.currentUser?.uid) }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    suspend fun isAdmin(uid: String): Boolean =
        db.collection("admins").document(uid).get().await().exists()

    suspend fun login(email: String, password: String) {
        auth.signInWithEmailAndPassword(email.trim(), password).await()
    }

    suspend fun resetPassword(email: String) {
        auth.sendPasswordResetEmail(email.trim()).await()
    }

    suspend fun register(
        name: String, phone: String, email: String, password: String,
        birthDate: Date, role: String, representativeConsent: Boolean
    ) {
        val user = try {
            auth.createUserWithEmailAndPassword(email.trim(), password).await().user
        } catch (_: FirebaseAuthUserCollisionException) {
            auth.signInWithEmailAndPassword(email.trim(), password).await().user
        } ?: error("Не удалось создать аккаунт")
        val ref = db.collection("participants").document(user.uid)
        val fields = mutableMapOf<String, Any>(
            "name" to name.trim(), "phone" to phone.trim(), "role" to role,
            "email" to email.trim(), "birthDate" to Timestamp(birthDate),
            "createdAt" to FieldValue.serverTimestamp(),
            "personalDataConsentAt" to FieldValue.serverTimestamp()
        )
        if (representativeConsent) {
            fields["legalRepresentativeConsentAt"] = FieldValue.serverTimestamp()
        }
        db.runTransaction { transaction ->
            if (!transaction.get(ref).exists()) transaction.set(ref, fields)
        }.await()
    }

    suspend fun deleteAccount(password: String) {
        val user = auth.currentUser ?: error("Необходимо войти в аккаунт")
        val email = user.email ?: error("В аккаунте нет электронной почты")
        user.reauthenticate(EmailAuthProvider.getCredential(email, password)).await()
        FirebaseFunctions.getInstance().getHttpsCallable("deleteMyAccountData").call().await()
        auth.signOut()
    }

    fun logout() = auth.signOut()

    suspend fun profile(uid: String): DocumentSnapshot =
        db.collection("participants").document(uid).get().await()

    suspend fun saveEventNotificationConsent(uid: String, enabled: Boolean) {
        val participant = db.collection("participants").document(uid)
        if (!participant.get().await().exists()) return
        participant.update(mapOf(
            "marketingPushConsent" to enabled,
            "marketingPushConsentAt" to if (enabled) FieldValue.serverTimestamp() else FieldValue.delete()
        )).await()
    }

    suspend fun updateProfile(uid: String, name: String, phone: String, role: String) {
        db.collection("participants").document(uid)
            .update(mapOf("name" to name.trim(), "phone" to phone.trim(), "role" to role)).await()
    }

    suspend fun history(uid: String, section: String): List<DocumentSnapshot> =
        db.collection("participants").document(uid).collection(section)
            .orderBy("eventDate", Query.Direction.DESCENDING).get().await().documents

    suspend fun upcomingSignups(uid: String): List<DocumentSnapshot> =
        db.collection("participants").document(uid).collection("eventSignups")
            .get().await().documents.sortedByDescending { it.getDate("eventDate")?.time }

    suspend fun cancelSignup(uid: String, id: String) {
        db.collection("participants").document(uid).collection("eventSignups").document(id).delete().await()
    }

    suspend fun addManualParticipation(uid: String, id: String, title: String, date: Date, role: String) {
        val trimmedTitle = title.trim()
        require(trimmedTitle.isNotEmpty())
        val record = participation(uid, id)
        db.runTransaction { transaction ->
            if (!transaction.get(record).exists()) {
                transaction.set(record, mapOf(
                    "eventTitle" to trimmedTitle,
                    "eventDate" to Timestamp(date),
                    "role" to role,
                    "createdAt" to FieldValue.serverTimestamp()
                ))
            }
        }.await()
    }

    suspend fun deleteParticipation(uid: String, id: String) {
        participation(uid, id).delete().await()
    }

    private fun participation(uid: String, id: String) =
        db.collection("participants").document(uid).collection("participations").document(id)

    suspend fun hasParticipation(uid: String, event: ArchiveEvent): Boolean {
        val record = participation(uid, event.id)
        if (record.get().await().exists()) return true

        // Older automatic transfers stored the original news ID under a random document ID.
        val newsId = event.sourceNewsId ?: return false
        return !record.parent.whereEqualTo("newsId", newsId).limit(1).get().await().isEmpty
    }

    suspend fun markParticipation(uid: String, event: ArchiveEvent, role: String) {
        val eventDate = event.date?.let { Timestamp(Date(it)) } ?: error("У мероприятия нет даты")
        if (event.sourceNewsId != null && hasParticipation(uid, event)) return

        val ref = participation(uid, event.id)
        db.runTransaction { transaction ->
            if (!transaction.get(ref).exists()) transaction.set(ref, mapOf(
                "eventTitle" to event.displayTitle, "eventDate" to eventDate, "role" to role,
                "newsId" to (event.sourceNewsId ?: event.id), "createdAt" to FieldValue.serverTimestamp()
            ))
        }.await()
    }

    suspend fun blockInComments(uid: String, blockedUid: String, name: String) {
        db.collection("participants").document(uid)
            .set(mapOf("blockedUsers" to mapOf(blockedUid to name)), SetOptions.merge()).await()
    }

    suspend fun banAuthorAndDeleteComments(authorUid: String) {
        require(authorUid.isNotBlank() && '/' !in authorUid && authorUid != currentUid)
        FirebaseFunctions.getInstance().getHttpsCallable("banParticipant")
            .call(mapOf("uid" to authorUid)).await()
        try {
            deleteBannedAuthorComments(authorUid)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            throw BannedAuthorCleanupException(error)
        }
    }

    suspend fun deleteBannedAuthorComments(authorUid: String) {
        FirebaseFunctions.getInstance().getHttpsCallable("deleteBannedAuthorComments")
            .call(mapOf("uid" to authorUid)).await()
    }

    suspend fun unblock(uid: String, blockedUid: String) {
        db.collection("participants").document(uid)
            .update(FieldPath.of("blockedUsers", blockedUid), FieldValue.delete()).await()
    }

    suspend fun events(): EventArchive = coroutineScope {
        val now = System.currentTimeMillis()
        val manualLoad = async {
            db.collection("Events").orderBy("eventDate", Query.Direction.DESCENDING)
                .limit(300).get().await().documents.mapNotNull(::manualEvent)
        }
        val newsLoad = async {
            try {
                db.collection("News")
                    .whereEqualTo("isEvent", true)
                    .whereLessThanOrEqualTo("eventDate", Timestamp(Date(now)))
                    .orderBy("eventDate")
                    .get().await().documents.mapNotNull { archivedNewsEvent(it, now) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.w("EventArchive", "Unable to load archived news events", e)
                null
            }
        }
        val manualEvents = manualLoad.await()
        val newsEvents = newsLoad.await()
        EventArchive(
            events = (manualEvents + newsEvents.orEmpty()).sortedByDescending { it.date },
            newsLoadFailed = newsEvents == null,
        )
    }

    private fun manualEvent(doc: DocumentSnapshot): ArchiveEvent? {
        val type = EventType.fromFirestore(doc.getString("type")) ?: return null
        return ArchiveEvent(
            id = doc.id,
            type = type,
            title = doc.getString("title").orEmpty(),
            city = doc.getString("city").orEmpty(),
            date = doc.getDate("eventDate")?.time,
            imageUrl = doc.getString("imageUrl"),
            people = eventPeopleFields.keys.associateWith { doc.getString(it).orEmpty() },
            photoUrls = (doc.get("photoUrls") as? List<*>).orEmpty().filterIsInstance<String>(),
            authorUid = doc.getString("authorUid"),
        )
    }

    private fun archivedNewsEvent(doc: DocumentSnapshot, now: Long): ArchiveEvent? {
        val start = doc.getDate("eventDate")?.time ?: return null
        if (archiveEndDate(start, doc.getDate("eventEndDate")?.time) > now) return null
        return ArchiveEvent(
            id = "news-${doc.id}",
            type = EventType.fromFirestore(doc.getString("eventType")) ?: EventType.CONFERENCE,
            title = doc.getString("archiveDetails.title").orEmpty(),
            city = doc.getString("eventCity").orEmpty(),
            date = doc.getDate("archiveDetails.eventDate")?.time ?: start,
            imageUrl = doc.getString("archiveDetails.imageUrl") ?: doc.getString("imageUrl"),
            people = eventPeopleFields.keys.associateWith { doc.getString("archiveDetails.$it").orEmpty() },
            photoUrls = (doc.get("archiveDetails.photoUrls") as? List<*>).orEmpty().filterIsInstance<String>(),
            sourceNewsId = doc.id,
        )
    }

    suspend fun questions(): List<QuizQuestion> = db.collection("QuizQuestions")
        .orderBy("createdAt").get().await().documents.mapNotNull { doc ->
            val text = doc.getString("text") ?: return@mapNotNull null
            val options = doc.get("options") as? List<*> ?: return@mapNotNull null
            val answers = options.filterIsInstance<String>()
            val correctIndex = doc.getLong("correctIndex") ?: return@mapNotNull null
            if (answers.size != options.size || correctIndex < 0 || correctIndex >= answers.size) {
                return@mapNotNull null
            }
            QuizQuestion(text, answers, correctIndex.toInt())
        }

    suspend fun leaderboard(): List<DocumentSnapshot> = db.collection("PublicProfiles")
        .orderBy("quizBestScore", Query.Direction.DESCENDING).get().await().documents

    suspend fun submitQuiz(uid: String, score: Int, total: Int) {
        val participant = profile(uid)
        val name = participant.getString("name") ?: error("Сначала заполните профиль участника")
        val publicProfile = db.collection("PublicProfiles").document(uid)
        db.runTransaction { transaction ->
            val previous = transaction.get(publicProfile)
            val previousScore = previous.getLong("quizBestScore") ?: -1
            val changes = mutableMapOf<String, Any>(
                "name" to name,
                "role" to (participant.getString("role") ?: "unspecified")
            )
            participant.getString("photoUrl")?.let { changes["photoUrl"] = it }
            if (score > previousScore) {
                changes["quizBestScore"] = score
                changes["quizBestTotal"] = total
                changes["quizBestAt"] = FieldValue.serverTimestamp()
            }
            if (score > previousScore || changes.any { (key, value) -> previous.get(key) != value }) {
                transaction.set(publicProfile, changes, SetOptions.merge())
            }
        }.await()
    }
}

internal data class QuizQuestion(val text: String, val options: List<String>, val correctIndex: Int)

internal class BannedAuthorCleanupException(cause: Exception) : Exception(
    "Аккаунт заблокирован. Повторите удаление комментариев и жалоб в разделе «Заблокированные вами».",
    cause,
)
