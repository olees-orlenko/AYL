//
//  CommentReportsAdminView.swift
//  AYL
//
//  Created by Олеся Орленко on 16.09.2026.
//

import SwiftUI

struct CommentReportsAdminView: View {
    
    @Environment(\.dismiss) var dismiss
    @StateObject private var viewModel = CommentReportsAdminViewModel()
    @State private var reportToBan: CommentReport?
    @State private var confirmingBan = false
    @State private var isModerating = false
    @State private var showingModerationError = false
    @State private var moderationError = ""
    
    var body: some View {
        NavigationStack {
            Group {
                if viewModel.isLoading && viewModel.reports.isEmpty {
                    ProgressView()
                } else if viewModel.reports.isEmpty {
                    Text("Жалоб нет")
                        .foregroundColor(.secondary)
                } else {
                    List {
                        ForEach(viewModel.reports) { report in
                            VStack(alignment: .leading, spacing: 6) {
                                Text(report.commentText)
                                    .font(.body)
                                Text(report.createdAt.formatted(date: .abbreviated, time: .shortened))
                                    .font(.caption2)
                                    .foregroundColor(.secondary)
                                HStack {
                                    Button("Удалить комментарий", role: .destructive) {
                                        viewModel.deleteCommentAndDismiss(report)
                                    }
                                    .font(.caption)
                                    .buttonStyle(.borderless)
                                    Button("Удалить и заблокировать автора", role: .destructive) {
                                        reportToBan = report
                                        confirmingBan = true
                                    }
                                    .font(.caption)
                                    .buttonStyle(.borderless)
                                    Spacer()
                                    Button("Оставить, закрыть жалобу") {
                                        viewModel.dismissReport(report)
                                    }
                                    .font(.caption)
                                    .buttonStyle(.borderless)
                                }
                            }
                            .disabled(isModerating || viewModel.isLoading)
                            .padding(.vertical, 4)
                        }
                    }
                }
            }
            .navigationTitle("Жалобы на комментарии")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarLeading) {
                    Button("Закрыть") { dismiss() }
                }
            }
            .confirmationDialog(
                "Заблокировать автора и удалить все его комментарии?",
                isPresented: $confirmingBan,
                titleVisibility: .visible,
                presenting: reportToBan
            ) { report in
                Button("Заблокировать и удалить", role: .destructive) {
                    banAuthor(from: report)
                }
                Button("Отмена", role: .cancel) {}
            } message: { _ in
                Text("Все комментарии автора и жалобы на них будут удалены.")
            }
            .alert("Модерация", isPresented: $showingModerationError) {
                Button("Ок", role: .cancel) {}
            } message: {
                Text(moderationError)
            }
            .onAppear {
                viewModel.fetchReports()
            }
        }
    }
    
    private func banAuthor(from report: CommentReport) {
        guard !isModerating else { return }
        isModerating = true

        Task {
            defer { isModerating = false }
            do {
                if try await viewModel.deleteCommentAndBanAuthor(report) {
                    return
                }
                moderationError = "Аккаунт заблокирован. Повтори удаление комментариев и жалоб из списка жалоб или из раздела «Заблокированные вами»."
            } catch {
                moderationError = "Не удалось заблокировать аккаунт. " + error.localizedDescription
            }
            showingModerationError = true
        }
    }
}
