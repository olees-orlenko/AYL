//
//  NewsItem.swift
//  AYL
//
//  Created by Олеся Орленко on 20.04.2026.
//

import Foundation

struct NewsItem: Identifiable, Hashable {
    let id: String
    let title: String
    let content: String
    let imageUrl: String
    let date: Date
    let linkUrl: String
    let isEvent: Bool
    let eventDate: Date?
    let eventEndDate: Date?
    let eventCity: String?
    let eventType: EventType?

    init(
        id: String, title: String, content: String, imageUrl: String, date: Date,
        linkUrl: String, isEvent: Bool = false, eventDate: Date? = nil,
        eventEndDate: Date? = nil, eventCity: String? = nil, eventType: EventType? = nil
    ) {
        self.id = id
        self.title = title
        self.content = content
        self.imageUrl = imageUrl
        self.date = date
        self.linkUrl = linkUrl
        self.isEvent = isEvent
        self.eventDate = eventDate
        self.eventEndDate = eventEndDate
        self.eventCity = Self.normalizedEventCity(eventCity)
        self.eventType = eventType
    }

    static func normalizedEventCity(_ city: String?) -> String? {
        guard let city = city?.trimmingCharacters(in: .whitespacesAndNewlines),
              !city.isEmpty else { return nil }
        return city
    }

    var archiveDate: Date? {
        guard isEvent, let eventDate else { return nil }
        if let eventEndDate, eventEndDate >= eventDate {
            return eventEndDate
        }
        return Self.defaultEventEnd(after: eventDate)
    }

    static func defaultEventEnd(after date: Date) -> Date {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone(identifier: "Europe/Moscow") ?? .gmt
        return calendar.dateInterval(of: .day, for: date)?.end ?? date
    }
    
    var formattedDate: String {
        let formatter = DateFormatter()
        formatter.locale = Locale(identifier: "ru_RU")
        formatter.dateFormat = "d MMMM yyyy"
        return formatter.string(from: date)
    }
    
    var formattedEventDate: String? {
        guard let eventDate else { return nil }
        let formatter = DateFormatter()
        formatter.locale = Locale(identifier: "ru_RU")
        formatter.dateFormat = "d MMMM yyyy, HH:mm"
        return formatter.string(from: eventDate)
    }
}
