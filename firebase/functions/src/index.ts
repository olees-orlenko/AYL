import { initializeApp } from "firebase-admin/app";
import { getFirestore, Timestamp, FieldValue, type Query } from "firebase-admin/firestore";
import { getMessaging } from "firebase-admin/messaging";
import { onDocumentCreated } from "firebase-functions/v2/firestore";
import { onSchedule } from "firebase-functions/v2/scheduler";
import { logger } from "firebase-functions";
import { getStorage } from "firebase-admin/storage";
import { onCall, HttpsError } from "firebase-functions/v2/https";
import { getAuth } from "firebase-admin/auth";

initializeApp();
const db = getFirestore();
const messaging = getMessaging();

const TOPIC_ALL_USERS = "news_all";

const MOSCOW_OFFSET_MS = 3 * 60 * 60 * 1000;

function truncate(text: string, maxLength: number): string {
  const trimmed = text.trim();
  return trimmed.length > maxLength ? `${trimmed.slice(0, maxLength - 1)}…` : trimmed;
}

export const onNewsCreated = onDocumentCreated("News/{newsId}", async (event) => {
  const snapshot = event.data;
  if (!snapshot) {
    return;
  }
  const news = snapshot.data();

  if (!news?.isEvent) {
    return;
  }

  const title = `Новое мероприятие: ${news.title ?? ""}`;
  const body = news.content
    ? truncate(String(news.content), 140)
    : "Загляните в приложение, чтобы узнать подробности.";

  try {
    await messaging.send({
      topic: TOPIC_ALL_USERS,
      notification: { title, body },
      data: {
        newsId: event.params.newsId,
        type: "new_event",
      },
      apns: {
        payload: { aps: { sound: "default" } },
      },
    });
    logger.info(`onNewsCreated: push о новом мероприятии ${event.params.newsId} отправлен`);
  } catch (error) {
    logger.error(`onNewsCreated: ошибка отправки push для ${event.params.newsId}`, error);
  }
});

export const sendEventReminders = onSchedule(
  { schedule: "0 9 * * *", timeZone: "Europe/Moscow" },
  async () => {
    const nowMoscow = new Date(Date.now() + MOSCOW_OFFSET_MS);
    const startOfTomorrowMoscow = Date.UTC(
      nowMoscow.getUTCFullYear(),
      nowMoscow.getUTCMonth(),
      nowMoscow.getUTCDate() + 1,
      0, 0, 0
    );
    const endOfTomorrowMoscow = startOfTomorrowMoscow + 24 * 60 * 60 * 1000;

    const startUTC = new Date(startOfTomorrowMoscow - MOSCOW_OFFSET_MS);
    const endUTC = new Date(endOfTomorrowMoscow - MOSCOW_OFFSET_MS);

    const snapshot = await db
      .collection("News")
      .where("isEvent", "==", true)
      .where("eventDate", ">=", Timestamp.fromDate(startUTC))
      .where("eventDate", "<", Timestamp.fromDate(endUTC))
      .get();

    if (snapshot.empty) {
      logger.info("sendEventReminders: на завтра мероприятий нет");
      return;
    }

    for (const doc of snapshot.docs) {
      const news = doc.data();

      if (news.reminderSent === true) {
        continue;
      }

      try {
        await messaging.send({
          topic: TOPIC_ALL_USERS,
          notification: {
            title: `Завтра: ${news.title ?? "мероприятие"}`,
            body: "Не забудьте — мероприятие уже завтра. Подробности в приложении.",
          },
          data: {
            newsId: doc.id,
            type: "event_reminder",
          },
          apns: {
            payload: { aps: { sound: "default" } },
          },
        });
        await doc.ref.update({ reminderSent: true });
        logger.info(`sendEventReminders: напоминание по ${doc.id} отправлено`);
      } catch (error) {
        logger.error(`sendEventReminders: ошибка отправки напоминания для ${doc.id}`, error);
      }
    }
  }
);

export const convertPastEventSignups = onSchedule(
  { schedule: "0 3 * * *", timeZone: "Europe/Moscow" },
  async () => {
    const snapshot = await db
      .collectionGroup("eventSignups")
      .where("eventDate", "<", Timestamp.now())
      .get();

    if (snapshot.empty) {
      logger.info("convertPastEventSignups: прошедших записей нет");
      return;
    }

    for (const doc of snapshot.docs) {
      const participantRef = doc.ref.parent.parent;
      if (!participantRef) {
        continue;
      }
      try {
        await db.runTransaction(async (transaction) => {
          const currentSignup = await transaction.get(doc.ref);
          const signup = currentSignup.data();
          if (!signup) {
            return;
          }

          const newsId = typeof signup.newsId === "string" && signup.newsId
            ? signup.newsId
            : doc.id;
          const participations = participantRef.collection("participations");
          const participationRef = participations.doc("news-" + newsId);
          const participation = await transaction.get(participationRef);

          if (!participation.exists) {
            const existing = await transaction.get(
              participations.where("newsId", "==", newsId).limit(1)
            );
            if (existing.empty) {
              transaction.create(participationRef, {
                eventTitle: signup.eventTitle,
                eventDate: signup.eventDate,
                role: signup.role,
                newsId,
                createdAt: Timestamp.now(),
              });
            }
          }

          transaction.delete(doc.ref);
        });
        logger.info(`convertPastEventSignups: запись ${doc.id} участника ${participantRef.id} перенесена в участие`);
      } catch (error) {
        logger.error(`convertPastEventSignups: ошибка переноса ${doc.id} участника ${participantRef.id}`, error);
      }
    }
  }
);

async function deleteQueryDocuments(query: Query): Promise<void> {
  const page = query.limit(400);
  while (true) {
    const snapshot = await page.get();
    if (snapshot.empty) return;

    const batch = db.batch();
    for (const doc of snapshot.docs) {
      batch.delete(doc.ref);
    }
    await batch.commit();
    if (snapshot.size < 400) return;
  }
}

export const deleteMyAccountData = onCall(async (request) => {
  if (!request.auth) {
    throw new HttpsError("unauthenticated", "Нужно быть авторизованным");
  }
  const uid = request.auth.uid;

  try {
    const contacts = db.collection("ContactRequests");
    await deleteQueryDocuments(contacts.where("fromUid", "==", uid));
    await deleteQueryDocuments(contacts.where("toUid", "==", uid));
    await deleteQueryDocuments(db.collection("CertificateRequests").where("participantUid", "==", uid));
    await deleteQueryDocuments(db.collectionGroup("comments").where("authorUid", "==", uid));
    await deleteQueryDocuments(db.collection("deviceTokens").where("userId", "==", uid));

    await getStorage().bucket().file(`participant_photos/${uid}.jpg`).delete({ ignoreNotFound: true });
    await db.collection("PublicProfiles").doc(uid).delete();
    await db.recursiveDelete(db.collection("participants").doc(uid));

    // Keep the user authenticated until cleanup finishes so a failed operation can be retried.
    await getAuth().deleteUser(uid).catch((error: unknown) => {
      if (!(error instanceof Error && "code" in error && error.code === "auth/user-not-found")) {
        throw error;
      }
    });
  } catch (error) {
    logger.error("deleteMyAccountData: не удалось завершить удаление", { uid, error });
    throw new HttpsError("internal", "Не удалось полностью удалить аккаунт. Попробуйте ещё раз.");
  }

  logger.info(`deleteMyAccountData: аккаунт и данные участника ${uid} удалены`);
  return { success: true };
});

export const banParticipant = onCall(async (request) => {
  if (!request.auth) {
    throw new HttpsError("unauthenticated", "Нужно быть авторизованным");
  }
  const adminDoc = await db.collection("admins").doc(request.auth.uid).get();
  if (!adminDoc.exists) {
    throw new HttpsError("permission-denied", "Только администратор может блокировать пользователей");
  }
  const targetUid = request.data?.uid;
  if (!targetUid || typeof targetUid !== "string") {
    throw new HttpsError("invalid-argument", "Не передан uid пользователя");
  }

  await getAuth().updateUser(targetUid, { disabled: true });
  await db.collection("participants").doc(targetUid).set(
    { isBanned: true, bannedBy: request.auth.uid },
    { merge: true }
  );

  logger.info(`banParticipant: пользователь ${targetUid} заблокирован администратором ${request.auth.uid}`);
  return { success: true };
});

export const deleteBannedAuthorComments = onCall(async (request) => {
  if (!request.auth) {
    throw new HttpsError("unauthenticated", "Нужно быть авторизованным");
  }
  if (!(await db.collection("admins").doc(request.auth.uid).get()).exists) {
    throw new HttpsError("permission-denied", "Только администратор может удалять комментарии заблокированных авторов");
  }
  const uid = request.data?.uid;
  if (typeof uid !== "string" || !uid.trim() || uid.includes("/") || uid === request.auth.uid) {
    throw new HttpsError("invalid-argument", "Не передан корректный uid автора");
  }
  const participant = await db.collection("participants").doc(uid).get();
  if (participant.get("isBanned") !== true) {
    throw new HttpsError("failed-precondition", "Сначала заблокируйте аккаунт автора");
  }

  await deleteQueryDocuments(db.collectionGroup("comments").where("authorUid", "==", uid));
  await deleteQueryDocuments(db.collection("CommentReports").where("commentAuthorUid", "==", uid));
  return { success: true };
});

export const unbanParticipant = onCall(async (request) => {
  if (!request.auth) {
    throw new HttpsError("unauthenticated", "Нужно быть авторизованным");
  }
  const adminDoc = await db.collection("admins").doc(request.auth.uid).get();
  if (!adminDoc.exists) {
    throw new HttpsError("permission-denied", "Только администратор может разблокировать пользователей");
  }
  const targetUid = request.data?.uid;
  if (!targetUid || typeof targetUid !== "string") {
    throw new HttpsError("invalid-argument", "Не передан uid пользователя");
  }

  await getAuth().updateUser(targetUid, { disabled: false });
  await db.collection("participants").doc(targetUid).set(
    { isBanned: false, bannedBy: FieldValue.delete() },
    { merge: true }
  );

  logger.info(`unbanParticipant: пользователь ${targetUid} разблокирован администратором ${request.auth.uid}`);
  return { success: true };
});