//
//  BannedUsersAdminView.swift
//  AYL
//
//  Created by Олеся Орленко on 17.09.2026.
//

import SwiftUI

struct BannedUsersAdminView: View {
    
    @Environment(\.dismiss) var dismiss
    @EnvironmentObject var authManager: AuthManager
    @StateObject private var viewModel = BannedUsersAdminViewModel()
    @State private var authorToClean: (uid: String, name: String)?
    @State private var confirmingDeletion = false
    @State private var isModerating = false
    @State private var showingResult = false
    @State private var resultMessage = ""
    
    var body: some View {
        NavigationStack {
            Group {
                if viewModel.isLoading && viewModel.bannedUsers.isEmpty {
                    ProgressView()
                } else if viewModel.bannedUsers.isEmpty {
                    Text("Вы пока никого не заблокировали")
                        .foregroundColor(.secondary)
                } else {
                    List {
                        ForEach(viewModel.bannedUsers, id: \.uid) { user in
                            VStack(alignment: .leading, spacing: 8) {
                                Text(user.name).font(.headline)
                                Text("Аккаунт заблокирован")
                                    .font(.caption)
                                    .foregroundStyle(.secondary)
                                
                                Button("Разблокировать") {
                                    isModerating = true
                                    viewModel.unban(uid: user.uid) { success in
                                        isModerating = false
                                        if !success {
                                            resultMessage = "Не удалось разблокировать аккаунт."
                                            showingResult = true
                                        }
                                    }
                                }
                                .buttonStyle(.borderless)
                                
                                Button("Удалить все комментарии", role: .destructive) {
                                    authorToClean = user
                                    confirmingDeletion = true
                                }
                                .buttonStyle(.borderless)
                            }
                            .disabled(isModerating)
                        }
                    }
                }
            }
            .navigationTitle("Заблокированные вами")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarLeading) {
                    Button("Закрыть") { dismiss() }
                }
            }
            .confirmationDialog(
                "Удалить все комментарии автора?",
                isPresented: $confirmingDeletion,
                titleVisibility: .visible,
                presenting: authorToClean
            ) { author in
                Button("Удалить все комментарии", role: .destructive) {
                    deleteComments(uid: author.uid)
                }
                Button("Отмена", role: .cancel) {}
            } message: { author in
                Text("Все комментарии автора «\(author.name)» будут удалены без возможности восстановления.")
            }
            .alert("Модерация", isPresented: $showingResult) {
                Button("Ок", role: .cancel) {}
            } message: {
                Text(resultMessage)
            }
            .onAppear {
                if let uid = authManager.currentUserId {
                    viewModel.fetchBannedUsers(adminUid: uid)
                }
            }
        }
    }
    
    private func deleteComments(uid: String) {
        guard !isModerating else { return }
        isModerating = true
        
        Task {
            defer { isModerating = false }
            do {
                try await viewModel.deleteAllComments(uid: uid)
                resultMessage = "Все комментарии автора удалены."
            } catch {
                resultMessage = "Не удалось удалить все комментарии. " + error.localizedDescription
            }
            showingResult = true
        }
    }
}
