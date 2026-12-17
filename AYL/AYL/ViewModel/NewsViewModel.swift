//
//  NewsViewModel.swift
//  AYL
//
//  Created by Олеся Орленко on 20.04.2026.
//

import SwiftUI
import FirebaseFirestore
import FirebaseStorage
internal import Combine

class NewsViewModel: ObservableObject {
    
    // MARK: - Properties
    
    @Published var news = [NewsItem]()
    @Published var isLoading = true
    private var db = Firestore.firestore()
    
    // MARK: - Init
    
    init() {
        fetchData()
    }
    
    // MARK: - Data Fetching

    func fetchData() {
        isLoading = true
        db.collection("News")
            .order(by: "date", descending: true)
            .getDocuments { [weak self] querySnapshot, error in
                guard let self else { return }
                self.isLoading = false
                if let error = error {
                    print("Ошибка загрузки новостей: \(error.localizedDescription)")
                    return
                }
                guard let documents = querySnapshot?.documents else { return }
                self.news = documents.map { Self.parseNews($0) }
            }
    }

    static func parseNews(_ document: QueryDocumentSnapshot) -> NewsItem {
        let data = document.data()
        return NewsItem(
            id: document.documentID,
            title: data["title"] as? String ?? "",
            content: data["content"] as? String ?? "",
            imageUrl: data["imageUrl"] as? String ?? "",
            date: (data["date"] as? Timestamp ?? Timestamp()).dateValue(),
            linkUrl: data["linkUrl"] as? String ?? "",
            isEvent: data["isEvent"] as? Bool ?? false,
            eventDate: (data["eventDate"] as? Timestamp)?.dateValue(),
            eventEndDate: (data["eventEndDate"] as? Timestamp)?.dateValue(),
            eventCity: data["eventCity"] as? String,
            eventType: (data["eventType"] as? String).flatMap { EventType(rawValue: $0) }
        )
    }

    // MARK: - Admin Actions (Add/Delete)
    
    func uploadNewsPhoto(_ bytes: Data, photoID: String) async throws -> String {
        let photo = Storage.storage().reference().child("news_photos/\(photoID).jpg")
        let metadata = StorageMetadata()
        metadata.contentType = "image/jpeg"
        _ = try await photo.putDataAsync(bytes, metadata: metadata)
        return try await photo.downloadURL().absoluteString
    }

    func addNews(
        id: String, title: String, content: String, imageUrl: String,
        linkUrl: String, isEvent: Bool, eventDate: Date?, eventEndDate: Date? = nil,
        eventCity: String? = nil, eventType: EventType? = nil
    ) async throws {
        var data: [String: Any] = [
            "title": title,
            "content": content,
            "imageUrl": imageUrl,
            "linkUrl": linkUrl,
            "date": FieldValue.serverTimestamp(),
            "isEvent": isEvent
        ]

        if isEvent, let eventDate {
            data["eventDate"] = Timestamp(date: eventDate)
        }

        if isEvent, let eventDate, let eventEndDate, eventEndDate >= eventDate {
            data["eventEndDate"] = Timestamp(date: eventEndDate)
        }

        if isEvent, let eventCity = NewsItem.normalizedEventCity(eventCity) {
            data["eventCity"] = eventCity
        }

        if isEvent, let eventType {
            data["eventType"] = eventType.rawValue
        }

        try await db.collection("News").document(id).setData(data)
        fetchData()
    }
    
    func updateNews(
        id: String, title: String, content: String, imageUrl: String, linkUrl: String,
        isEvent: Bool = false, eventDate: Date? = nil, eventEndDate: Date? = nil,
        eventCity: String? = nil, eventType: EventType? = nil
    ) {
        var data: [String: Any] = [
            "title": title,
            "content": content,
            "imageUrl": imageUrl,
            "linkUrl": linkUrl,
            "isEvent": isEvent
        ]
        if isEvent, let eventDate {
            data["eventDate"] = Timestamp(date: eventDate)
        } else {
            data["eventDate"] = FieldValue.delete()
        }
        if isEvent, let eventDate, let eventEndDate, eventEndDate >= eventDate {
            data["eventEndDate"] = Timestamp(date: eventEndDate)
        } else {
            data["eventEndDate"] = FieldValue.delete()
        }

        if isEvent, let eventCity = NewsItem.normalizedEventCity(eventCity) {
            data["eventCity"] = eventCity
        } else {
            data["eventCity"] = FieldValue.delete()
        }

        if isEvent, let eventType {
            data["eventType"] = eventType.rawValue
        } else if !isEvent {
            data["eventType"] = FieldValue.delete()
        }

        db.collection("News").document(id).updateData(data) { [weak self] error in
            if let error = error {
                print("Ошибка при обновлении новости: \(error.localizedDescription)")
                return
            }
            self?.fetchData()
        }
    }
    
    func deleteNews(id: String) {
        db.collection("News").document(id).delete() { [weak self] error in
            if let error = error {
                print("Ошибка при удалении новости: \(error.localizedDescription)")
                return
            }
            self?.fetchData()
        }
    }
}
