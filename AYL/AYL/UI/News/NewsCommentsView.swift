//
//  NewsCommentsView.swift
//  AYL
//
//  Created by Олеся Орленко on 16.09.2026.
//

import SwiftUI

struct NewsCommentsView: View {
    
    // MARK: - Properties
    
    let newsId: String
    @EnvironmentObject var authManager: AuthManager
    @StateObject private var viewModel = NewsCommentsViewModel()
    @StateObject private var quizViewModel = QuizViewModel()
    @State private var selectedProfile: PublicProfile? = nil
    @Environment(\.dismiss) var dismiss
    @State private var authorToBan: NewsComment?
    @State private var confirmingAuthorBan = false
    @State private var isBanningAuthor = false
    @State private var showingModerationMessage = false
    @State private var moderationMessage = ""
    @State private var newCommentText = ""
    @State private var showingReportConfirmation = false
    @State private var reactingComment: NewsComment? = nil
    @State private var showingSendError = false
    @FocusState private var isInputFocused: Bool
    
    private var visibleComments: [NewsComment] {
        viewModel.comments.filter { !viewModel.blockedUserIds.contains($0.authorUid) }
    }
    
    private let reactionEmojis = ["reaction_fire", "reaction_heart", "reaction_hug", "reaction_laugh", "reaction_sparkle", "reaction_cry"]
    
    // MARK: - Body
    
    var body: some View {
        NavigationStack {
            ZStack {
                Image("QuizWallpaper")
                    .resizable()
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
                    .ignoresSafeArea()
                VStack(spacing: 0) {
                    List {
                        ForEach(visibleComments) { comment in
                            commentRow(comment)
                                .listRowSeparator(.hidden)
                                .listRowBackground(Color.clear)
                                .listRowInsets(EdgeInsets(top: 6, leading: 16, bottom: 6, trailing: 16))
                                .onAppear {
                                    viewModel.loadNextPageIfNeeded(currentComment: comment, newsId: newsId)
                                }
                        }
                        if viewModel.isLoadingMore {
                            ProgressView()
                                .frame(maxWidth: .infinity)
                                .listRowBackground(Color.clear)
                        }
                    }
                    .listStyle(.plain)
                    .scrollContentBackground(.hidden)
                    .overlay {
                        if viewModel.isLoading && viewModel.comments.isEmpty {
                            ProgressView()
                        } else if viewModel.comments.isEmpty && !viewModel.isLoading {
                            emptyState
                        }
                    }
                    inputBar
                }
            }
            .navigationTitle("Комментарии")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarLeading) {
                    Button("Закрыть") { dismiss() }
                }
            }
            .onAppear {
                viewModel.loadFirstPage(newsId: newsId)
                viewModel.loadBlockedUsers(currentUid: authManager.currentUserId)
                quizViewModel.fetchLeaderboard()
            }
            .sheet(item: $selectedProfile) { profile in
                QuizParticipantProfileView(profile: profile, viewModel: quizViewModel)
                    .environmentObject(authManager)
            }
            .confirmationDialog(
                "Заблокировать автора и удалить все его комментарии?",
                isPresented: $confirmingAuthorBan,
                titleVisibility: .visible,
                presenting: authorToBan
            ) { comment in
                Button("Заблокировать и удалить", role: .destructive) {
                    banAuthor(comment)
                }
                Button("Отмена", role: .cancel) {}
            } message: { _ in
                Text("Комментарии будут удалены из всех новостей. Разблокировка аккаунта их не восстановит.")
            }
            .alert("Модерация", isPresented: $showingModerationMessage) {
                Button("Ок", role: .cancel) {}
            } message: {
                Text(moderationMessage)
            }
            .alert("Жалоба отправлена", isPresented: $showingReportConfirmation) {
                Button("Ок", role: .cancel) {}
            } message: {
                Text("Спасибо, мы проверим этот комментарий.")
            }
            .alert("Комментарий не отправлен", isPresented: $showingSendError) {
                Button("Ок", role: .cancel) {}
            } message: {
                Text(viewModel.errorMessage)
            }
            .overlay {
                if let comment = reactingComment {
                    ReactionPickerOverlay(emojis: reactionEmojis) { emoji in
                        toggleReaction(comment, emoji: emoji)
                        withAnimation { reactingComment = nil }
                    } onDismiss: {
                        withAnimation { reactingComment = nil }
                    }
                }
            }
        }
    }
    
    // MARK: - EmptyState
    
    private var emptyState: some View {
        VStack(spacing: 12) {
            Image(systemName: "bubble.left.and.bubble.right")
                .font(.system(size: 36))
                .foregroundColor(.secondary)
            Text("Комментариев пока нет — будьте первым!")
                .font(.footnote)
                .foregroundColor(.secondary)
                .multilineTextAlignment(.center)
        }
        .padding(.horizontal, 40)
    }
    
    // MARK: - Row
    
    private func commentRow(_ comment: NewsComment) -> some View {
        Button {
            guard authManager.isParticipantLoggedIn || authManager.isAdminLoggedIn else { return }
            withAnimation(.spring(response: 0.3, dampingFraction: 0.8)) {
                reactingComment = comment
            }
        } label: {
            VStack(alignment: .leading, spacing: 4) {
                HStack {
                    Button {
                        openProfile(for: comment)
                    } label: {
                        Text(comment.authorName)
                            .font(.subheadline.bold())
                            .foregroundColor(.minty)
                    }
                    .buttonStyle(.plain)
                    Spacer()
                    Text(comment.createdAt.formatted(
                        Date.FormatStyle(date: .abbreviated, time: .shortened, locale: Locale(identifier: "ru_RU"))
                    ))
                    .font(.caption2)
                    .foregroundColor(.secondary)
                }
                Text(comment.text)
                    .font(.body)
                    .foregroundColor(.primary)
                if !comment.reactions.isEmpty {
                    reactionSummary(for: comment)
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .padding()
        .background(Color(.secondarySystemBackground))
        .cornerRadius(14)
        .shadow(color: Color.black.opacity(0.03), radius: 6, x: 0, y: 3)
        .swipeActions(edge: .trailing) {
            if authManager.isAdminLoggedIn || comment.authorUid == authManager.currentUserId {
                Button(role: .destructive) {
                    viewModel.deleteComment(comment, newsId: newsId)
                } label: {
                    Label("Удалить", systemImage: "trash")
                }
            }
            if comment.authorUid != authManager.currentUserId {
                Button {
                    report(comment)
                } label: {
                    Label("Пожаловаться", systemImage: "flag")
                }
                .tint(.orange)
                Button {
                    if authManager.isAdminLoggedIn {
                        authorToBan = comment
                        confirmingAuthorBan = true
                    } else {
                        viewModel.blockUser(
                            uid: comment.authorUid,
                            name: comment.authorName,
                            currentUid: authManager.currentUserId
                        )
                    }
                } label: {
                    Label("Заблокировать", systemImage: "person.fill.xmark")
                }
                .tint(.red)
                .disabled(isBanningAuthor)
            }
        }
    }
    
    private func banAuthor(_ comment: NewsComment) {
        guard authManager.isAdminLoggedIn, !isBanningAuthor,
              comment.authorUid != authManager.currentUserId else { return }

        isBanningAuthor = true
        Task {
            defer { isBanningAuthor = false }
            do {
                let deleted = try await viewModel.banAuthorAndDeleteComments(uid: comment.authorUid)
                moderationMessage = deleted
                    ? "Аккаунт заблокирован, комментарии удалены."
                    : "Аккаунт заблокирован. Повтори удаление в разделе «Заблокированные вами»."
            } catch {
                moderationMessage = "Не удалось заблокировать аккаунт. " + error.localizedDescription
            }
            showingModerationMessage = true
        }
    }
    
    // MARK: - Reactions
    
    private func reactionSummary(for comment: NewsComment) -> some View {
        HStack(spacing: 6) {
            ForEach(reactionEmojis.filter { comment.reactions.values.contains($0) }, id: \.self) { emoji in
                let count = comment.reactions.values.filter { $0 == emoji }.count
                let isMine = authManager.currentUserId.map { comment.reactions[$0] == emoji } ?? false
                HStack(spacing: 2) {
                    Image(emoji)
                        .resizable()
                        .scaledToFit()
                        .frame(width: 18, height: 18)
                    Text("\(count)")
                        .font(.system(size: 10, weight: .bold))
                        .foregroundColor(isMine ? .white : .secondary)
                }
                .padding(.horizontal, 6)
                .padding(.vertical, 2)
                .background(isMine ? Color.minty : Color.minty.opacity(0.25))
                .clipShape(Capsule())
            }
            Spacer(minLength: 0)
        }
        .padding(.top, 2)
    }
    
    private func toggleReaction(_ comment: NewsComment, emoji: String) {
        guard let uid = authManager.currentUserId else { return }
        viewModel.toggleReaction(comment, emoji: emoji, uid: uid, newsId: newsId)
    }
    
    private func report(_ comment: NewsComment) {
        guard let uid = authManager.currentUserId else { return }
        viewModel.reportComment(comment, newsId: newsId, reportedByUid: uid) { success in
            if success {
                showingReportConfirmation = true
            }
        }
    }
    
    private func openProfile(for comment: NewsComment) {
        quizViewModel.fetchPublicProfile(uid: comment.authorUid) { profile in
            selectedProfile = profile
        }
    }
    
    // MARK: - Input
    
    @ViewBuilder
    private var inputBar: some View {
        if authManager.isParticipantLoggedIn || authManager.isAdminLoggedIn {
            HStack(spacing: 8) {
                TextField("Ваш комментарий...", text: $newCommentText, axis: .vertical)
                    .lineLimit(1...4)
                    .focused($isInputFocused)
                    .padding(.horizontal, 12)
                    .padding(.vertical, 10)
                    .background(Color(.tertiarySystemBackground))
                    .cornerRadius(14)
                Button {
                    send()
                } label: {
                    Image(systemName: "arrow.up")
                        .font(.system(size: 16, weight: .bold))
                        .foregroundColor(.white)
                        .frame(width: 44, height: 44)
                        .background(isCommentValid ? Color.minty : Color.gray.opacity(0.3))
                        .cornerRadius(14)
                }
                .disabled(!isCommentValid || viewModel.isSending)
            }
            .padding(.horizontal)
            .padding(.vertical, 10)
            .background(.ultraThinMaterial)
        } else {
            Text("Войдите в личный кабинет, чтобы оставить комментарий")
                .font(.caption)
                .foregroundColor(.secondary)
                .padding()
                .frame(maxWidth: .infinity)
                .background(.ultraThinMaterial)
        }
    }
    
    private var isCommentValid: Bool {
        !newCommentText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
    }
    
    private func send() {
        guard let uid = authManager.currentUserId, isCommentValid else { return }

        viewModel.addComment(newsId: newsId, authorUid: uid, text: newCommentText) { success in
            if success {
                newCommentText = ""
                isInputFocused = false
            } else {
                showingSendError = true
            }
        }
    }
}

// MARK: - Reaction Picker Overlay

private struct ReactionPickerOverlay: View {
    let emojis: [String]
    let onSelect: (String) -> Void
    let onDismiss: () -> Void
    
    var body: some View {
        ZStack {
            Color.clear
                .contentShape(Rectangle())
                .ignoresSafeArea()
                .onTapGesture { onDismiss() }
            HStack(spacing: 6) {
                ForEach(emojis, id: \.self) { emoji in
                    Button {
                        onSelect(emoji)
                    } label: {
                        Image(emoji)
                            .resizable()
                            .scaledToFit()
                            .frame(width: 28, height: 28)
                            .frame(width: 48, height: 48)
                            .background(Color.minty.opacity(0.25))
                            .clipShape(Circle())
                    }
                }
            }
            .padding(8)
            .background(.ultraThinMaterial)
            .clipShape(Capsule())
            .shadow(radius: 8)
        }
        .transition(.opacity.combined(with: .scale(scale: 0.9)))
        .zIndex(10)
    }
}
