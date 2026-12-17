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
                self.news = documents.compactMap { doc -> NewsItem? in
                    let data = doc.data()
                    let timestamp = data["date"] as? Timestamp ?? Timestamp()
                    let eventTimestamp = data["eventDate"] as? Timestamp
                    return NewsItem(
                        id: doc.documentID,
                        title: data["title"] as? String ?? "",
                        content: data["content"] as? String ?? "",
                        imageUrl: data["imageUrl"] as? String ?? "",
                        date: timestamp.dateValue(),
                        linkUrl: data["linkUrl"] as? String ?? "",
                        isEvent: data["isEvent"] as? Bool ?? false,
                        eventDate: eventTimestamp?.dateValue()
                    )
                }
            }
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
        linkUrl: String, isEvent: Bool, eventDate: Date?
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

        try await db.collection("News").document(id).setData(data)
        fetchData()
    }
    
    func updateNews(id: String, title: String, content: String, imageUrl: String, linkUrl: String, isEvent: Bool = false, eventDate: Date? = nil) {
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
