//
//  EventSignupManager.swift
//  AYL
//
//  Created by Олеся Орленко on 03.09.2026.
//

import Foundation
import FirebaseFirestore
internal import Combine

final class EventSignupManager: ObservableObject {
    
    @Published var upcomingSignups: [EventSignup] = []
    @Published var errorMessage = ""
    
    private let db = Firestore.firestore()
    private var currentUid: String?
    private var currentRole: ParticipantRole = .unspecified
    
    func setParticipant(uid: String?) {
        guard currentUid != uid else { return }
        
        currentUid = uid
        currentRole = .unspecified
        upcomingSignups = []
        errorMessage = ""
        
        guard let uid else { return }
        
        db.collection("participants").document(uid).getDocument { [weak self] snapshot, _ in
            guard let self, self.currentUid == uid else { return }
            
            if let roleRaw = snapshot?.data()?["role"] as? String {
                self.currentRole = ParticipantRole(rawValue: roleRaw) ?? .unspecified
            }
        }
    }
    
    func load(uid: String?) {
        setParticipant(uid: uid)
        guard let uid else { return }
        
        db.collection("participants").document(uid)
            .collection("eventSignups")
            .getDocuments { [weak self] snapshot, error in
                guard let self, self.currentUid == uid else { return }
                
                if let error {
                    print("EventSignup: не удалось загрузить «Планирую пойти» — \(error.localizedDescription)")
                    return
                }
                
                guard let documents = snapshot?.documents else { return }
                
                let signups = documents.compactMap { doc -> EventSignup? in
                    let data = doc.data()
                    guard let title = data["eventTitle"] as? String,
                          let timestamp = data["eventDate"] as? Timestamp,
                          let roleRaw = data["role"] as? String,
                          let role = ParticipantRole(rawValue: roleRaw) else { return nil }
                    
                    return EventSignup(
                        id: doc.documentID,
                        newsId: doc.documentID,
                        eventTitle: title,
                        eventDate: timestamp.dateValue(),
                        role: role
                    )
                }
                
                self.upcomingSignups = signups.sorted { $0.eventDate < $1.eventDate }
            }
    }
    
    func fetchSignupStatus(uid: String, newsId: String) async throws -> Bool {
        let snapshot = try await db.collection("participants").document(uid)
            .collection("eventSignups").document(newsId)
            .getDocument(source: .server)
        return snapshot.exists
    }
    
    func toggleSignup(
        isSignedUp: Bool,
        newsId: String,
        eventTitle: String,
        eventDate: Date,
        completion: @escaping (Bool) -> Void = { _ in }
    ) {
        if isSignedUp {
            cancelSignup(newsId: newsId, completion: completion)
            return
        }
        
        guard let uid = currentUid else {
            completion(false)
            return
        }
        
        let role = currentRole
        let data: [String: Any] = [
            "newsId": newsId,
            "eventTitle": eventTitle,
            "eventDate": Timestamp(date: eventDate),
            "role": role.rawValue,
            "signedUpAt": FieldValue.serverTimestamp()
        ]
        
        db.collection("participants").document(uid)
            .collection("eventSignups").document(newsId)
            .setData(data) { [weak self] error in
                guard let self, self.currentUid == uid else {
                    completion(false)
                    return
                }
                
                if let error {
                    print("EventSignup: не удалось записаться на \(newsId) — \(error.localizedDescription)")
                    self.errorMessage = error.localizedDescription
                } else {
                    self.upcomingSignups.removeAll { $0.newsId == newsId }
                    self.upcomingSignups.append(
                        EventSignup(
                            id: newsId,
                            newsId: newsId,
                            eventTitle: eventTitle,
                            eventDate: eventDate,
                            role: role
                        )
                    )
                    self.upcomingSignups.sort { $0.eventDate < $1.eventDate }
                    CalendarManager.shared.addEvent(
                        newsId: newsId,
                        title: eventTitle,
                        startDate: eventDate
                    )
                }
                
                completion(error == nil)
            }
    }
    
    func cancelSignup(newsId: String, completion: @escaping (Bool) -> Void = { _ in }) {
        guard let uid = currentUid else {
            completion(false)
            return
        }
        
        db.collection("participants").document(uid)
            .collection("eventSignups").document(newsId)
            .delete { [weak self] error in
                guard let self, self.currentUid == uid else {
                    completion(false)
                    return
                }
                
                if let error {
                    print("EventSignup: не удалось отменить запись \(newsId) — \(error.localizedDescription)")
                    self.errorMessage = error.localizedDescription
                } else {
                    self.upcomingSignups.removeAll { $0.newsId == newsId }
                    CalendarManager.shared.removeEvent(newsId: newsId)
                }
                
                completion(error == nil)
            }
    }
}
