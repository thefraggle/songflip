import SwiftUI
import AVFoundation
import SongFlipKit
import os

struct DisambiguationCandidateItem: Identifiable, Equatable {
    let id: String
    let title: String
    let artist: String
    let album: String?
    let targetUrl: String
    let coverUrl: String?
    let previewUrl: String?
    let durationSec: Int
    var isCurrentMatch: Bool

    var formattedDuration: String {
        let mins = durationSec / 60
        let secs = durationSec % 60
        return String(format: "%d:%02d", mins, secs)
    }
}

struct DisambiguationSheetView: View {
    private static let logger = Logger(subsystem: "de.goork.songflip", category: "Disambiguation")
    let item: HistoryItem?
    private let trackTitle: String
    private let trackArtist: String?
    private let rawTargetPlatform: String
    private let currentMatchedUrl: String
    private let trackThumbnailUrl: String?
    private let launchTargetOnSelect: Bool
    var onMatchUpdated: (String) -> Void
    private var onCandidateSelected: ((String, DisambiguationCandidateItem) -> Void)?

    init(item: HistoryItem, onMatchUpdated: @escaping (String) -> Void) {
        self.item = item
        self.trackTitle = item.title
        self.trackArtist = item.artist
        self.rawTargetPlatform = item.targetPlatform
        self.currentMatchedUrl = item.targetUrl
        self.trackThumbnailUrl = item.thumbnailUrl
        self.launchTargetOnSelect = true
        self.onMatchUpdated = onMatchUpdated
        self.onCandidateSelected = nil
    }

    init(
        title: String,
        artist: String,
        targetPlatform: String,
        currentMatchedUrl: String?,
        thumbnailUrl: String? = nil,
        onCandidateSelected: @escaping (String, DisambiguationCandidateItem) -> Void
    ) {
        self.item = nil
        self.trackTitle = title
        self.trackArtist = artist.isEmpty ? nil : artist
        self.rawTargetPlatform = targetPlatform
        self.currentMatchedUrl = currentMatchedUrl ?? ""
        self.trackThumbnailUrl = thumbnailUrl
        self.launchTargetOnSelect = false
        self.onMatchUpdated = { _ in }
        self.onCandidateSelected = onCandidateSelected
    }

    @Environment(\.dismiss) private var dismiss
    @EnvironmentObject var settings: SettingsModel
    @ObservedObject var history = HistoryModel.shared

    @State private var candidates: [DisambiguationCandidateItem] = []
    @State private var isLoading: Bool = true
    @State private var errorMessage: String? = nil
    @State private var applyingCandidateId: String? = nil

    // Audio Preview playback
    @State private var player: AVPlayer? = nil
    @State private var playingPreviewUrl: String? = nil
    @State private var playerEndObserver: NSObjectProtocol? = nil

    var lang: String { settings.selectedLanguage }

    private var targetPlatformName: String {
        PlatformChoice(rawValue: rawTargetPlatform)?.displayName ?? rawTargetPlatform
    }

    var body: some View {
        NavigationStack {
            ZStack {
                Color("BackgroundColor")
                    .ignoresSafeArea()

                VStack(spacing: 14) {
                    // Header Subtitle / Info
                    HStack(spacing: 8) {
                        Image(systemName: "slider.horizontal.3")
                            .font(.caption)
                            .foregroundColor(Color("AccentColor"))

                        Text(String(format: LocalizationManager.string(for: "disambiguate_subtitle", lang: lang), targetPlatformName))
                            .font(.caption)
                            .foregroundColor(.secondary)
                            .lineLimit(2)

                        Spacer()
                    }
                    .padding(.horizontal, 16)
                    .padding(.top, 12)

                    // Song context card
                    HStack(spacing: 12) {
                        if let thumbStr = trackThumbnailUrl, let url = URL(string: thumbStr) {
                            AsyncImage(url: url) { phase in
                                switch phase {
                                case .success(let img):
                                    img
                                        .resizable()
                                        .scaledToFill()
                                        .frame(width: 44, height: 44)
                                        .clipped()
                                default:
                                    fallbackCover
                                }
                            }
                            .frame(width: 44, height: 44)
                            .cornerRadius(8)
                        } else {
                            fallbackCover
                        }

                        VStack(alignment: .leading, spacing: 2) {
                            Text(trackTitle)
                                .font(.system(size: 14, weight: .bold))
                                .foregroundColor(.primary)
                                .lineLimit(1)

                            if let artist = trackArtist, !artist.isEmpty {
                                Text(artist)
                                    .font(.caption)
                                    .foregroundColor(.secondary)
                                    .lineLimit(1)
                            }
                        }

                        Spacer()
                    }
                    .padding(12)
                    .background(Color(uiColor: .secondarySystemBackground))
                    .cornerRadius(12)
                    .padding(.horizontal, 16)

                    // Candidate List
                    if isLoading {
                        Spacer()
                        VStack(spacing: 12) {
                            ProgressView()
                                .progressViewStyle(CircularProgressViewStyle())
                                .scaleEffect(1.2)
                            Text(LocalizationManager.string(for: "test_converting", lang: lang))
                                .font(.caption)
                                .foregroundColor(.secondary)
                        }
                        Spacer()
                    } else if candidates.isEmpty {
                        Spacer()
                        VStack(spacing: 10) {
                            Image(systemName: "exclamationmark.triangle")
                                .font(.system(size: 36))
                                .foregroundColor(.secondary)
                            Text(errorMessage ?? LocalizationManager.string(for: "disambiguate_empty", lang: lang))
                                .font(.subheadline)
                                .foregroundColor(.secondary)
                                .multilineTextAlignment(.center)
                                .padding(.horizontal, 24)
                        }
                        Spacer()
                    } else {
                        List {
                            ForEach(candidates) { candidate in
                                candidateRow(candidate: candidate)
                                    .listRowBackground(
                                        candidate.isCurrentMatch
                                            ? SongFlipTheme.emerald.opacity(0.12)
                                            : Color("CardBackgroundColor")
                                    )
                            }
                        }
                        .listStyle(.insetGrouped)
                    }
                }
            }
            .navigationTitle(LocalizationManager.string(for: "disambiguate_title", lang: lang))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button(action: {
                        stopPreview()
                        dismiss()
                    }) {
                        Image(systemName: "xmark.circle.fill")
                            .font(.title3)
                            .foregroundColor(.secondary.opacity(0.7))
                    }
                    .accessibilityLabel(Text(LocalizationManager.string(for: "action_close", lang: lang)))
                }
            }
            .onAppear {
                loadCandidates()
            }
            .onDisappear {
                stopPreview()
            }
        }
    }

    @ViewBuilder
    private func candidateRow(candidate: DisambiguationCandidateItem) -> some View {
        let isApplying = applyingCandidateId == candidate.id
        let isPlaying = playingPreviewUrl == candidate.previewUrl && candidate.previewUrl != nil

        HStack(spacing: 12) {
            // Radio / Checkmark Indicator
            Image(systemName: candidate.isCurrentMatch ? "checkmark.circle.fill" : "circle")
                .font(.system(size: 20))
                .foregroundColor(candidate.isCurrentMatch ? SongFlipTheme.emerald : .secondary.opacity(0.6))

            // Cover Image with 1-tap Preview Button
            ZStack(alignment: .bottomTrailing) {
                if let coverStr = candidate.coverUrl, let url = URL(string: coverStr) {
                    AsyncImage(url: url) { phase in
                        switch phase {
                        case .success(let img):
                            img
                                .resizable()
                                .scaledToFill()
                                .frame(width: 44, height: 44)
                                .clipped()
                        default:
                            fallbackCover
                        }
                    }
                    .frame(width: 44, height: 44)
                    .cornerRadius(8)
                } else {
                    fallbackCover
                }

                if let preview = candidate.previewUrl, !preview.isEmpty {
                    Button(action: {
                        togglePreview(url: preview)
                    }) {
                        Image(systemName: isPlaying ? "pause.circle.fill" : "play.circle.fill")
                            .font(.system(size: 14))
                            .foregroundColor(.white)
                            .background(Circle().fill(Color.black.opacity(0.55)).frame(width: 14, height: 14))
                            .offset(x: 2, y: 2)
                    }
                    .buttonStyle(.plain)
                }
            }

            // Title, Album & Duration
            VStack(alignment: .leading, spacing: 3) {
                HStack(spacing: 6) {
                    Text(candidate.title)
                        .font(.system(size: 14, weight: .semibold))
                        .foregroundColor(.primary)
                        .lineLimit(1)

                    if candidate.isCurrentMatch {
                        Text(LocalizationManager.string(for: "disambiguate_current", lang: lang))
                            .font(.system(size: 10, weight: .bold))
                            .padding(.horizontal, 6)
                            .padding(.vertical, 2)
                            .background(SongFlipTheme.emerald.opacity(0.2))
                            .foregroundColor(SongFlipTheme.emerald)
                            .cornerRadius(4)
                    }
                }

                HStack(spacing: 4) {
                    if let album = candidate.album, !album.isEmpty {
                        Text(album)
                            .font(.caption)
                            .foregroundColor(.secondary)
                            .lineLimit(1)

                        Text("•")
                            .font(.caption2)
                            .foregroundColor(.secondary)
                    }

                    if candidate.durationSec > 0 {
                        Text(candidate.formattedDuration)
                            .font(.caption2)
                            .foregroundColor(.secondary)
                    }
                }
            }

            Spacer()

            if isApplying {
                ProgressView()
                    .progressViewStyle(CircularProgressViewStyle())
                    .scaleEffect(0.85)
            }
        }
        .contentShape(Rectangle())
        .onTapGesture {
            if !isApplying {
                selectCandidate(candidate)
            }
        }
    }

    private var fallbackCover: some View {
        ZStack {
            RoundedRectangle(cornerRadius: 8)
                .fill(Color("AccentColor").opacity(0.12))
                .frame(width: 44, height: 44)
            Image(systemName: "music.note")
                .foregroundColor(Color("AccentColor"))
                .font(.system(size: 18))
        }
    }

    // MARK: - Load Candidates
    private func loadCandidates() {
        isLoading = true
        errorMessage = nil

        let cleanPlatform = rawTargetPlatform.replacingOccurrences(of: "_playlist", with: "")

        Task {
            do {
                let trimmedMatchedUrl = currentMatchedUrl.trimmingCharacters(in: .whitespacesAndNewlines)
                let kmpCandidates = try await DisambiguationEngine.companion.shared.getCandidatesOrThrow(
                    title: trackTitle,
                    artist: trackArtist ?? "",
                    targetPlatformKey: cleanPlatform,
                    currentMatchedUrl: trimmedMatchedUrl.isEmpty ? nil : trimmedMatchedUrl,
                    limit: 10
                )

                var list: [DisambiguationCandidateItem] = kmpCandidates.map { c in
                    let durationSec = Int((c.durationMs?.int64Value ?? 0) / 1000)
                    let isCurrent = c.isCurrentMatch || (!trimmedMatchedUrl.isEmpty && (
                        c.targetUrl == trimmedMatchedUrl ||
                        (!c.id.isEmpty && trimmedMatchedUrl.contains(c.id))
                    ))
                    return DisambiguationCandidateItem(
                        id: c.id,
                        title: c.title,
                        artist: c.artist,
                        album: c.album,
                        targetUrl: c.targetUrl,
                        coverUrl: c.coverUrl,
                        previewUrl: c.previewUrl,
                        durationSec: durationSec,
                        isCurrentMatch: isCurrent
                    )
                }

                await MainActor.run {
                    self.candidates = list
                    self.isLoading = false
                    if list.isEmpty {
                        self.errorMessage = LocalizationManager.string(for: "disambiguate_empty", lang: lang)
                    }
                }
            } catch {
                await MainActor.run {
                    self.isLoading = false
                    self.errorMessage = LocalizationManager.string(for: "disambiguate_error", lang: lang)
                }
            }
        }
    }

    // MARK: - Select Candidate
    private func selectCandidate(_ candidate: DisambiguationCandidateItem) {
        stopPreview()
        applyingCandidateId = candidate.id
        UIImpactFeedbackGenerator(style: .medium).impactOccurred()

        Task {
            // If target platform is different from the raw candidate source, resolve it
            let finalTargetUrl: String
            let cleanPlatform = rawTargetPlatform.replacingOccurrences(of: "_playlist", with: "")

            if cleanPlatform == "appleMusic" || cleanPlatform == "itunes" || cleanPlatform == "deezer" {
                finalTargetUrl = candidate.targetUrl
            } else {
                do {
                    let res = try await SongLinkEngine.shared.resolveTargetUrl(
                        inputUrl: candidate.targetUrl,
                        targetPlatformKey: cleanPlatform,
                        customApiUrl: settings.customApiUrl,
                        customApiToken: settings.customApiToken,
                        isPro: ProManager.shared.isPro,
                        authToken: ProManager.shared.authToken,
                        isPrefetch: false,
                        forceRefresh: true,
                        audiophileMode: ProManager.shared.isPro && settings.audiophileMode
                    )
                    if let success = res as? ResolutionResult.Success {
                        finalTargetUrl = success.targetUrl
                    } else {
                        finalTargetUrl = candidate.targetUrl
                    }
                } catch {
                    finalTargetUrl = candidate.targetUrl
                }
            }

            // Update LinkCache & HistoryModel only when invoked for a HistoryItem
            if let historyItem = item {
                let cacheKey = historyItem.cacheKey
                do {
                    try await SongLinkEngine.shared.cache.updateTargetUrl(
                        cacheKey: cacheKey,
                        newTargetUrl: finalTargetUrl,
                        newNativeAppUri: nil,
                        currentTimeMs: Int64(Date().timeIntervalSince1970 * 1000)
                    )
                } catch {
                    Self.logger.error("[DisambiguationSheet] Failed to update target url in cache: \(error.localizedDescription)")
                }
            }

            await MainActor.run {
                applyingCandidateId = nil

                if let historyItem = item {
                    history.updateItem(
                        id: historyItem.id,
                        newTargetUrl: finalTargetUrl,
                        newTitle: candidate.title,
                        newArtist: candidate.artist,
                        newTargetPlatform: historyItem.targetPlatform,
                        isAlbum: historyItem.isAlbum,
                        thumbnailUrl: candidate.coverUrl ?? historyItem.thumbnailUrl
                    )
                }

                // Analytics
                AptabaseClient.shared.trackEvent(
                    eventName: "match_disambiguated",
                    props: [
                        "target": rawTargetPlatform,
                        "title": candidate.title,
                        "artist": candidate.artist
                    ]
                )

                onCandidateSelected?(finalTargetUrl, candidate)
                onMatchUpdated(finalTargetUrl)

                if launchTargetOnSelect {
                    settings.openResolvedTarget(
                        targetUrl: finalTargetUrl,
                        nativeAppUri: nil,
                        platformKey: rawTargetPlatform,
                        title: candidate.title,
                        artist: candidate.artist
                    )
                }

                dismiss()
            }
        }
    }

    // MARK: - Audio Preview
    private func togglePreview(url: String) {
        UIImpactFeedbackGenerator(style: .light).impactOccurred()
        if playingPreviewUrl == url {
            stopPreview()
        } else {
            stopPreview()
            guard let audioUrl = URL(string: url) else { return }
            let playerItem = AVPlayerItem(url: audioUrl)
            let newPlayer = AVPlayer(playerItem: playerItem)
            self.player = newPlayer
            self.playingPreviewUrl = url
            newPlayer.play()

            playerEndObserver = NotificationCenter.default.addObserver(
                forName: .AVPlayerItemDidPlayToEndTime,
                object: playerItem,
                queue: .main
            ) { _ in
                self.stopPreview()
            }
        }
    }

    private func stopPreview() {
        if let obs = playerEndObserver {
            NotificationCenter.default.removeObserver(obs)
            playerEndObserver = nil
        }
        player?.pause()
        player = nil
        playingPreviewUrl = nil
    }
}
