//
//  EventsViewModel.swift
//  AYL
//
//  Created by Олеся Орленко on 13.10.2026.
//

import Foundation
import FirebaseFirestore
import FirebaseStorage
internal import Combine

final class EventsViewModel: ObservableObject {
    
    @Published var events: [Event] = []
    @Published private(set) var pastNewsEvents: [Event] = []
    @Published private(set) var isLoadingPastNewsEvents = false
    @Published private(set) var pastNewsEventsLoadFailed = false
    @Published var isLoading = false
    @Published var isSaving = false
    @Published var errorMessage = ""
    
    private let db = Firestore.firestore()
    private var pastNewsRequestID: UUID?
    
    // MARK: - Fetch
    
    func fetchEvents() {
        isLoading = true
        db.collection("Events")
            .order(by: "eventDate", descending: true)
            .limit(to: 300)
            .getDocuments { [weak self] snapshot, error in
                guard let self else { return }
                self.isLoading = false
                if let error {
                    self.errorMessage = error.localizedDescription
                    return
                }
                self.events = (snapshot?.documents ?? []).compactMap { Self.parse($0) }
            }
    }
    
    func fetchPastNewsEvents(replacingPending: Bool = false) {
        guard !isLoadingPastNewsEvents || replacingPending else { return }
        let requestID = UUID()
        pastNewsRequestID = requestID
        isLoadingPastNewsEvents = true
        pastNewsEventsLoadFailed = false
        let now = Date()

        db.collection("News")
            .whereField("isEvent", isEqualTo: true)
            .whereField("eventDate", isLessThanOrEqualTo: Timestamp(date: now))
            .order(by: "eventDate")
            .getDocuments { [weak self] snapshot, error in
                guard let self, self.pastNewsRequestID == requestID else { return }
                self.isLoadingPastNewsEvents = false
                if let error {
                    self.pastNewsEventsLoadFailed = true
                    print("Events: не удалось загрузить мероприятия из новостей — \(error.localizedDescription)")
                    return
                }

                self.pastNewsEvents = (snapshot?.documents ?? []).compactMap { document in
                    Self.parseArchivedNews(document, asOf: now)
                }
            }
    }

    private static func parseArchivedNews(_ document: QueryDocumentSnapshot, asOf now: Date) -> Event? {
        let news = NewsViewModel.parseNews(document)
        guard let end = news.archiveDate, end <= now, let start = news.eventDate else { return nil }

        let details = document.data()["archiveDetails"] as? [String: Any] ?? [:]
        let newsCover = news.imageUrl.isEmpty ? nil : news.imageUrl
        return Event(
            id: "news-\(news.id)",
            type: news.eventType ?? .conference,
            title: details["title"] as? String ?? "",
            city: news.eventCity ?? "",
            eventDate: (details["eventDate"] as? Timestamp)?.dateValue() ?? start,
            imageUrl: details["imageUrl"] as? String ?? newsCover,
            directorName: details["directorName"] as? String ?? "",
            executiveDirectorName: details["executiveDirectorName"] as? String ?? "",
            adminTeamNames: details["adminTeamNames"] as? String ?? "",
            gammaNames: details["gammaNames"] as? String ?? "",
            facilitatorNames: details["facilitatorNames"] as? String ?? "",
            delegateNames: details["delegateNames"] as? String ?? "",
            photoUrls: details["photoUrls"] as? [String] ?? [],
            authorUid: "",
            createdAt: news.date,
            sourceNewsId: news.id
        )
    }

    private static func parse(_ doc: QueryDocumentSnapshot) -> Event? {
        let data = doc.data()
        guard let typeRaw = data["type"] as? String,
              let type = EventType(rawValue: typeRaw),
              let city = data["city"] as? String,
              let eventTimestamp = data["eventDate"] as? Timestamp,
              let authorUid = data["authorUid"] as? String else { return nil }
        let createdTimestamp = data["createdAt"] as? Timestamp ?? eventTimestamp
        return Event(
            id: doc.documentID,
            type: type,
            title: data["title"] as? String ?? "",
            city: city,
            eventDate: eventTimestamp.dateValue(),
            imageUrl: data["imageUrl"] as? String,
            directorName: data["directorName"] as? String ?? "",
            executiveDirectorName: data["executiveDirectorName"] as? String ?? "",
            adminTeamNames: data["adminTeamNames"] as? String ?? "",
            gammaNames: data["gammaNames"] as? String ?? "",
            facilitatorNames: data["facilitatorNames"] as? String ?? "",
            delegateNames: data["delegateNames"] as? String ?? "",
            photoUrls: data["photoUrls"] as? [String] ?? [],
            authorUid: authorUid,
            createdAt: createdTimestamp.dateValue()
        )
    }
    
    // MARK: - Add / Edit
    
    func saveEvent(
        id: String,
        isNew: Bool,
        type: EventType,
        title: String,
        city: String,
        eventDate: Date,
        imageUrl: String?,
        directorName: String,
        executiveDirectorName: String,
        adminTeamNames: String,
        gammaNames: String,
        facilitatorNames: String,
        delegateNames: String,
        photoUrls: [String],
        authorUid: String,
        sourceNewsId: String? = nil,
        replacesArchiveCover: Bool = false,
        completion: @escaping (Bool) -> Void
    ) {
        isSaving = true
        errorMessage = ""
        var data: [String: Any] = [
            "type": type.rawValue,
            "title": title.trimmingCharacters(in: .whitespaces),
            "city": city.trimmingCharacters(in: .whitespaces),
            "eventDate": Timestamp(date: eventDate),
            "directorName": directorName.trimmingCharacters(in: .whitespaces),
            "executiveDirectorName": executiveDirectorName.trimmingCharacters(in: .whitespaces),
            "adminTeamNames": adminTeamNames.trimmingCharacters(in: .whitespaces),
            "gammaNames": gammaNames.trimmingCharacters(in: .whitespaces),
            "facilitatorNames": facilitatorNames.trimmingCharacters(in: .whitespaces),
            "delegateNames": delegateNames.trimmingCharacters(in: .whitespaces),
            "photoUrls": photoUrls,
            "authorUid": authorUid
        ]
        if let imageUrl {
            data["imageUrl"] = imageUrl
        }
        if let sourceNewsId {
            data.removeValue(forKey: "type")
            data.removeValue(forKey: "city")
            data.removeValue(forKey: "authorUid")

            if !replacesArchiveCover {
                data.removeValue(forKey: "imageUrl")
            }

            var newsData: [String: Any] = [
                "eventType": type.rawValue,
                "eventCity": NewsItem.normalizedEventCity(city).map { $0 as Any } ?? FieldValue.delete()
            ]
            for (field, value) in data {
                newsData["archiveDetails.\(field)"] = value
            }
            db.collection("News").document(sourceNewsId).updateData(newsData) { [weak self] error in
                guard let self else { return }
                self.isSaving = false
                if let error {
                    self.errorMessage = error.localizedDescription
                    completion(false)
                    return
                }
                self.fetchPastNewsEvents(replacingPending: true)
                completion(true)
            }
            return
        }

        data[isNew ? "createdAt" : "updatedAt"] = FieldValue.serverTimestamp()
        
        db.collection("Events").document(id).setData(data, merge: true) { [weak self] error in
            guard let self else { return }
            self.isSaving = false
            if let error {
                self.errorMessage = error.localizedDescription
                completion(false)
                return
            }
            self.fetchEvents()
            completion(true)
        }
    }
    
    func deleteEvent(_ event: Event, completion: @escaping (Bool) -> Void = { _ in }) {
        db.collection("Events").document(event.id).delete { [weak self] error in
            guard let self else { return }
            if let error {
                self.errorMessage = error.localizedDescription
                completion(false)
                return
            }
            self.events.removeAll { $0.id == event.id }
            completion(true)
        }
    }
    
    // MARK: - Storage
    
    func uploadCoverImage(eventId: String, imageData: Data, completion: @escaping (String?) -> Void) {
        let ref = Storage.storage().reference().child("event_covers/\(eventId).jpg")
        let metadata = StorageMetadata()
        metadata.contentType = "image/jpeg"
        ref.putData(imageData, metadata: metadata) { _, error in
            if error != nil { completion(nil); return }
            ref.downloadURL { url, _ in completion(url?.absoluteString) }
        }
    }
    
    func uploadEventPhoto(eventId: String, imageData: Data, completion: @escaping (String?) -> Void) {
        let ref = Storage.storage().reference().child("event_photos/\(eventId)/\(UUID().uuidString).jpg")
        let metadata = StorageMetadata()
        metadata.contentType = "image/jpeg"
        ref.putData(imageData, metadata: metadata) { _, error in
            if error != nil { completion(nil); return }
            ref.downloadURL { url, _ in completion(url?.absoluteString) }
        }
    }
    
    // MARK: - Participation
    
    func markParticipated(in event: Event, uid: String, role: ParticipantRole, completion: @escaping (Bool) -> Void) {
        let data: [String: Any] = [
            "eventTitle": event.displayTitle,
            "eventDate": Timestamp(date: event.eventDate),
            "role": role.rawValue,
            "newsId": event.sourceNewsId ?? event.id,
            "createdAt": FieldValue.serverTimestamp()
        ]
        db.collection("participants").document(uid)
            .collection("participations").document(event.id)
            .setData(data, merge: true) { error in
                completion(error == nil)
            }
    }
    
    func checkParticipated(in event: Event, uid: String?, completion: @escaping (Bool) -> Void) {
        guard let uid else { completion(false); return }
        let participations = db.collection("participants").document(uid)
            .collection("participations")
        participations.document(event.id).getDocument { snapshot, _ in
            if snapshot?.exists == true {
                completion(true)
                return
            }

            guard let newsId = event.sourceNewsId else {
                completion(false)
                return
            }

            // Older automatic transfers used random document IDs.
            participations.whereField("newsId", isEqualTo: newsId).limit(to: 1)
                .getDocuments { snapshot, _ in
                    completion(snapshot?.isEmpty == false)
                }
        }
    }
}
