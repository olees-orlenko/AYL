//
//  AddNewsView.swift
//  AYL
//
//  Created by Олеся Орленко on 20.04.2026.
//

import SwiftUI
import PhotosUI
import ImageIO
import UIKit

struct AddNewsView: View {
    
    // MARK: - Properties
    
    @ObservedObject var viewModel: NewsViewModel
    @Environment(\.dismiss) var dismiss
    @State private var title: String = ""
    @State private var selectedPhoto: PhotosPickerItem?
    @State private var photoData: Data?
    @State private var previewImage: UIImage?
    @State private var photoID = UUID().uuidString
    @State private var uploadedPhotoURL: String?
    @State private var draftID = UUID().uuidString
    @State private var isLoadingPhoto = false
    @State private var isSaving = false
    @State private var showingError = false
    @State private var errorMessage = ""
    @State private var content: String = ""
    @State private var linkUrl: String = ""
    @State private var isEvent: Bool = false
    @State private var eventCity = ""
    @State private var eventType: EventType = .conference
    @State private var eventDate: Date = Date().addingTimeInterval(60 * 60 * 24)
    @State private var hasEventEndDate = false
    @State private var eventEndDate = Date().addingTimeInterval(2 * 24 * 60 * 60)

    var isFormValid: Bool {
        !title.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty &&
        !content.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty &&
        photoData != nil && !isLoadingPhoto && !isSaving
    }
    
    // MARK: - Body
    
    var body: some View {
        NavigationStack {
            Form {
                Section(header: Text("Основная информация")) {
                    PhotosPicker(selection: $selectedPhoto, matching: .images) {
                        Label(
                            previewImage == nil ? "Выбрать фото" : "Заменить фото",
                            systemImage: "photo"
                        )
                    }

                    if isLoadingPhoto {
                        ProgressView("Загружаем фото…")
                    }
                    VStack(alignment: .leading, spacing: 4) {
                        Text("Заголовок новости")
                            .font(.caption)
                            .foregroundColor(.violet)
                        TextField("Введите название...", text: $title)
                    }
                    .padding(.vertical, 2)
                    VStack(alignment: .leading, spacing: 4) {
                        Text("Ссылка на источник (подробнее)")
                            .font(.caption)
                            .foregroundColor(.violet)
                        TextField("https://...", text: $linkUrl)
                            .autocapitalization(.none)
                            .disableAutocorrection(true)
                    }
                    .padding(.vertical, 2)
                }
                Section(header: Text("Push-уведомления")) {
                    Toggle("Это конференция/тренинг", isOn: $isEvent)
                    if isEvent {
                        Picker("Тип мероприятия", selection: $eventType) {
                            ForEach(EventType.allCases) { type in
                                Text(type.displayName).tag(type)
                            }
                        }
                        .pickerStyle(.segmented)
                        TextField("Город (необязательно)", text: $eventCity)
                            .textContentType(.addressCity)
                        DatePicker("Начало мероприятия", selection: $eventDate, displayedComponents: [.date, .hourAndMinute])
                            .onChange(of: eventDate) { _, newStart in
                                if hasEventEndDate {
                                    eventEndDate = max(eventEndDate, newStart)
                                }
                            }
                        Toggle("Указать окончание", isOn: $hasEventEndDate)
                            .onChange(of: hasEventEndDate) { _, enabled in
                                if enabled {
                                    eventEndDate = NewsItem.defaultEventEnd(after: eventDate)
                                }
                            }
                        if hasEventEndDate {
                            DatePicker(
                                "Окончание мероприятия", selection: $eventEndDate,
                                in: eventDate..., displayedComponents: [.date, .hourAndMinute]
                            )
                        }
                        Text("Без времени окончания новость появится в архиве после окончания дня мероприятия по Москве.")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                        Text("Подписчикам сразу придёт push о новом мероприятии и ещё один — за день до даты выше.")
                            .font(.caption)
                            .foregroundColor(.gray)
                    } else {
                        Text("Обычная новость: push не отправляется автоматически.")
                            .font(.caption)
                            .foregroundColor(.gray)
                    }
                }
                Section(header: Text("Текст новости")) {
                    VStack(alignment: .leading, spacing: 4) {
                        Text("Основное содержание")
                            .font(.caption)
                            .foregroundColor(.violet)
                        TextEditor(text: $content)
                            .frame(minHeight: 200)
                    }
                }
                if let previewImage {
                    Section(header: Text("Предпросмотр фото")) {
                        Image(uiImage: previewImage)
                            .resizable()
                            .scaledToFit()
                            .frame(maxHeight: 220)
                            .accessibilityLabel("Выбранное фото новости")
                    }
                }
            }
            .disabled(isSaving)
            .task(id: selectedPhoto) {
                await loadPhoto()
            }
            .alert("Не получилось", isPresented: $showingError) {
                Button("Ок", role: .cancel) {}
            } message: {
                Text(errorMessage)
            }
            .navigationTitle("Добавить новость")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarLeading) {
                    Button("Отмена") {
                        dismiss()
                    }
                    .disabled(isSaving)
                }
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button(isSaving ? "Сохраняем…" : "Сохранить") {
                        Task { await publishNews() }
                    }
                    .disabled(!isFormValid)
                }
            }
        }
        .interactiveDismissDisabled(isSaving)
    }
    
    private func loadPhoto() async {
        guard let item = selectedPhoto else { return }
        isLoadingPhoto = true
        defer {
            if !Task.isCancelled { isLoadingPhoto = false }
        }

        do {
            guard let bytes = try await item.loadTransferable(type: Data.self),
                  let source = CGImageSourceCreateWithData(bytes as CFData, nil),
                  let thumbnail = CGImageSourceCreateThumbnailAtIndex(source, 0, [
                    kCGImageSourceCreateThumbnailFromImageAlways: true,
                    kCGImageSourceCreateThumbnailWithTransform: true,
                    kCGImageSourceThumbnailMaxPixelSize: 1600
                  ] as CFDictionary) else {
                throw CocoaError(.fileReadCorruptFile)
            }

            let image = UIImage(cgImage: thumbnail)
            guard let jpeg = image.jpegData(compressionQuality: 0.82) else {
                throw CocoaError(.fileWriteUnknown)
            }
            guard !Task.isCancelled else { return }

            photoID = UUID().uuidString
            photoData = jpeg
            previewImage = image
            uploadedPhotoURL = nil
        } catch {
            guard !Task.isCancelled else { return }
            errorMessage = "Не удалось открыть выбранное фото."
            showingError = true
            isLoadingPhoto = false
            selectedPhoto = nil
        }
    }

    private func publishNews() async {
        guard isFormValid, let photoData else { return }
        isSaving = true
        defer { isSaving = false }

        do {
            let url: String
            if let uploadedPhotoURL {
                url = uploadedPhotoURL
            } else {
                url = try await viewModel.uploadNewsPhoto(photoData, photoID: photoID)
                uploadedPhotoURL = url
            }

            try await viewModel.addNews(
                id: draftID,
                title: title.trimmingCharacters(in: .whitespacesAndNewlines),
                content: content.trimmingCharacters(in: .whitespacesAndNewlines),
                imageUrl: url,
                linkUrl: linkUrl.trimmingCharacters(in: .whitespacesAndNewlines),
                isEvent: isEvent,
                eventDate: isEvent ? eventDate : nil,
                eventEndDate: isEvent && hasEventEndDate ? eventEndDate : nil,
                eventCity: isEvent ? eventCity : nil,
                eventType: isEvent ? eventType : nil
            )
            dismiss()
        } catch {
            errorMessage = "Не удалось опубликовать новость. " + error.localizedDescription
            showingError = true
        }
    }
}

// MARK: - Preview

struct AddNewsView_Previews: PreviewProvider {
    static var previews: some View {
        AddNewsView(viewModel: NewsViewModel())
    }
}
