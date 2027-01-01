import SwiftUI
import Combine
import SongFlipKit
import os

private let logger = Logger(subsystem: "de.goork.songflip", category: "PlaylistConverter")

struct SwiftPlaylistTrackItem: Codable, Identifiable {
    var id: String { targetId ?? "\(title)_\(artist)" }
    let title: String
    let artist: String
    let matched: Bool
    let targetUrl: String?
    let targetId: String?
    let sourceUrl: String?
    let thumbnailUrl: String?
    let matchConfidence: String?

    enum CodingKeys: String, CodingKey {
        case title, artist, matched, targetUrl, targetId, sourceUrl, thumbnailUrl, matchConfidence
    }

    init(
        title: String,
        artist: String,
        matched: Bool,
        targetUrl: String?,
        targetId: String?,
        sourceUrl: String?,
        thumbnailUrl: String?,
        matchConfidence: String? = nil
    ) {
        self.title = title
        self.artist = artist
        self.matched = matched
        self.targetUrl = targetUrl
        self.targetId = targetId
        self.sourceUrl = sourceUrl
        self.thumbnailUrl = thumbnailUrl
        self.matchConfidence = matchConfidence
    }

    var isSuspectedGhost: Bool {
        PlaylistTrackItem(
            title: title,
            artist: artist,
            matched: matched,
            targetUrl: targetUrl,
            targetId: targetId,
            sourceUrl: sourceUrl,
            thumbnailUrl: thumbnailUrl,
            matchConfidence: matchConfidence
        ).isSuspectedGhost()
    }

    var resolvedConfidenceKey: String {
        PlaylistTrackItem(
            title: title,
            artist: artist,
            matched: matched,
            targetUrl: targetUrl,
            targetId: targetId,
            sourceUrl: sourceUrl,
            thumbnailUrl: thumbnailUrl,
            matchConfidence: matchConfidence
        ).resolvedConfidenceKey()
    }
}

struct DisambiguatingPlaylistTrack: Identifiable {
    let id = UUID()
    let baseIndex: Int
    let track: SwiftPlaylistTrackItem
}

struct SwiftPlaylistChunk: Codable, Identifiable {
    var id: Int { partIndex }
    let partIndex: Int
    let rangeStart: Int
    let rangeEnd: Int
    let zeroOAuthUrl: String?
    let matchedCount: Int
    let totalTracks: Int
}

struct ShareSheetItem: Identifiable {
    var id: String { url.absoluteString }
    let url: URL
}

struct ActivityViewController: UIViewControllerRepresentable {
    var activityItems: [Any]
    var applicationActivities: [UIActivity]? = nil

    func makeUIViewController(context: UIViewControllerRepresentableContext<ActivityViewController>) -> UIActivityViewController {
        UIActivityViewController(activityItems: activityItems, applicationActivities: applicationActivities)
    }

    func updateUIViewController(_ uiViewController: UIActivityViewController, context: UIViewControllerRepresentableContext<ActivityViewController>) {}
}

struct SwiftPlaylistConversionResult: Codable {
    let status: String?
    let playlistId: String?
    let title: String?
    let sourcePlatform: String?
    let targetPlatform: String?
    let thumbnailUrl: String?
    let totalTracks: Int
    let originalTotalTracks: Int?
    let convertedTracks: Int
    let matchedCount: Int
    let zeroOAuthUrl: String?
    let webShareUrl: String?
    let isLimited: Bool
    let isPartial: Bool?
    let ghostTracksFiltered: Int
    let tracks: [SwiftPlaylistTrackItem]
    let parts: [SwiftPlaylistChunk]?
}

enum PlaylistErrorType {
    case privateOrRestricted
    case unsupportedPlatform
    case timeout
    case empty
    case notFound
    case generic
}

enum ActivePlaylistState {
    case loading(step: Int)
    case success(result: SwiftPlaylistConversionResult)
    case error(type: PlaylistErrorType, message: String)
}

struct ActivePlaylistData {
    let playlistUrl: String
    let targetPlatformKey: String
    let state: ActivePlaylistState
}

class ActivePlaylistModel: ObservableObject {
    static let shared = ActivePlaylistModel()

    @Published var current: ActivePlaylistData? = nil

    private init() {}

    func clear() {
        current = nil
    }
}

struct PlaylistConverterView: View {
    let playlistUrl: String
    let targetPlatformKey: String
    var dismissAction: () -> Void
    var onOpenPaywall: () -> Void
    var importedFileUrl: URL? = nil
    var onOpenFileImport: (() -> Void)? = nil
    var canRequestReview: Bool = true
    @State private var paywallShownInSheet: Bool = false

    @Environment(\.dismiss) private var dismiss
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @EnvironmentObject var settings: SettingsModel
    @ObservedObject var proManager = ProManager.shared

    @State private var isLoading = true
    @State private var progressStep = 0
    @State private var conversionResult: SwiftPlaylistConversionResult? = nil
    @State private var errorType: PlaylistErrorType? = nil
    @State private var errorMessage: String? = nil
    @State private var showCopiedAlert = false
    @State private var selectedPartIndex = 0
    @State private var shareFileItem: ShareSheetItem? = nil
    @State private var stepTimer: Timer? = nil
    @State private var retryCooldownSeconds = 0
    @State private var retryTimer: Timer? = nil
    @State private var conversionTask: Task<Void, Never>? = nil
    @State private var isSavingToLibrary = false
    @State private var savedLibraryOpenUrl: String? = nil
    @State private var savedLibraryPlaylistId: String? = nil
    @State private var savedLibraryTrackCount = 0
    @State private var saveLibraryError: String? = nil
    @State private var hideGhostTracks = false
    @State private var disambiguatingTrack: DisambiguatingPlaylistTrack? = nil

    var lang: String { settings.selectedLanguage }

    private var isFileImport: Bool {
        importedFileUrl != nil || playlistUrl.contains("file-import") || playlistUrl.hasPrefix("file://")
    }

    private var sourcePlatformName: String {
        if isFileImport {
            return LocalizationManager.string(for: "playlist_import_source_chip", lang: lang)
        }
        return detectSourcePlatformName(url: playlistUrl)
    }

    private var targetPlatformName: String {
        PlatformChoice(rawValue: targetPlatformKey)?.displayName ?? targetPlatformKey
    }

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                // Header Bar with Platforms
                HStack(spacing: 8) {
                    Text(sourcePlatformName)
                        .font(.caption2)
                        .fontWeight(.bold)
                        .padding(.horizontal, 8)
                        .padding(.vertical, 4)
                        .background(Color.orange.opacity(0.18))
                        .foregroundColor(.orange)
                        .cornerRadius(6)

                    Image(systemName: "arrow.right")
                        .font(.caption2)
                        .foregroundColor(.secondary)

                    Text(targetPlatformName)
                        .font(.caption2)
                        .fontWeight(.bold)
                        .padding(.horizontal, 8)
                        .padding(.vertical, 4)
                        .background(SongFlipTheme.emerald.opacity(0.18))
                        .foregroundColor(SongFlipTheme.emerald)
                        .cornerRadius(6)

                    Spacer()

                    Button(action: {
                        dismissAction()
                        dismiss()
                    }) {
                        Image(systemName: "xmark.circle.fill")
                            .font(.title3)
                            .foregroundColor(.secondary.opacity(0.7))
                    }
                    .accessibilityLabel(Text(LocalizationManager.string(for: "action_close", lang: lang)))
                }
                .padding(.horizontal, 20)
                .padding(.top, 16)
                .padding(.bottom, 12)

                Divider()

                if isLoading {
                    loadingView
                } else if let err = errorType {
                    errorView(type: err)
                } else if let res = conversionResult {
                    successView(result: res)
                }
            }
            .background(Color(uiColor: .systemBackground))
            .navigationBarHidden(true)
            .sheet(item: $shareFileItem) { item in
                ActivityViewController(activityItems: [item.url])
            }
            .sheet(item: $disambiguatingTrack) { target in
                DisambiguationSheetView(
                    title: target.track.title,
                    artist: target.track.artist,
                    targetPlatform: targetPlatformKey,
                    currentMatchedUrl: target.track.targetUrl,
                    thumbnailUrl: target.track.thumbnailUrl
                ) { newTargetUrl, candidate in
                    applyReplacedTrackMatch(baseIndex: target.baseIndex, newTargetUrl: newTargetUrl, candidate: candidate)
                }
            }
            .onAppear {
                if let fileUrl = importedFileUrl {
                    handleImportedFile(url: fileUrl)
                    return
                }
                if let current = ActivePlaylistModel.shared.current,
                   current.playlistUrl == playlistUrl,
                   current.targetPlatformKey == targetPlatformKey {
                    switch current.state {
                    case .success(let res):
                        if proManager.isPro && res.isLimited {
                            break
                        }
                        self.conversionResult = res
                        self.isLoading = false
                        return
                    case .error(let type, let msg):
                        self.errorType = type
                        self.errorMessage = msg
                        self.isLoading = false
                        return
                    case .loading:
                        break
                    }
                }
                startConversion()
            }
            .onDisappear {
                if isLoading {
                    ActivePlaylistModel.shared.clear()
                }
                conversionTask?.cancel()
                conversionTask = nil
                stepTimer?.invalidate()
                stepTimer = nil
                retryTimer?.invalidate()
                retryTimer = nil
            }
            .onChange(of: proManager.isPro) { isPro in
                if isPro && (conversionResult?.isLimited == true) {
                    startConversion(forceRefresh: true)
                }
            }
        }
    }

    // MARK: - Loading View
    private var loadingView: some View {
        VStack(spacing: 24) {
            Spacer()

            ZStack {
                Circle()
                    .stroke(Color.gray.opacity(0.2), lineWidth: 5)
                    .frame(width: 80, height: 80)

                Circle()
                    .trim(from: 0, to: 0.7)
                    .stroke(SongFlipTheme.emerald, style: StrokeStyle(lineWidth: 5, lineCap: .round))
                    .frame(width: 80, height: 80)
                    .rotationEffect(.degrees(reduceMotion ? 0 : Double(progressStep) * 60))
                    .animation(reduceMotion ? nil : .linear(duration: 0.6), value: progressStep)

                Image(systemName: "music.note.list")
                    .font(.title)
                    .foregroundColor(SongFlipTheme.emerald)
            }

            VStack(spacing: 8) {
                Text(statusTextForStep(progressStep))
                    .font(.headline)
                    .multilineTextAlignment(.center)

                Text(LocalizationManager.string(for: "playlist_dialog_body", lang: lang))
                    .font(.caption)
                    .foregroundColor(.secondary)
                    .multilineTextAlignment(.center)
                    .padding(.horizontal, 32)
            }

            Spacer()
        }
        .padding(.horizontal, 24)
    }

    // MARK: - Error View
    @ViewBuilder
    private func errorView(type: PlaylistErrorType) -> some View {
        VStack(spacing: 20) {
            Spacer()

            if type == .privateOrRestricted {
                Image(systemName: "lock.shield.fill")
                    .font(.system(size: 48))
                    .foregroundColor(.orange)

                VStack(spacing: 10) {
                    Text(errorTitle(for: type))
                        .font(.headline)
                        .multilineTextAlignment(.center)

                    Text(errorDescription(for: type))
                        .font(.subheadline)
                        .foregroundColor(.secondary)
                        .multilineTextAlignment(.center)
                }
                .padding(16)
                .background(Color(uiColor: .secondarySystemBackground))
                .cornerRadius(16)
                .padding(.horizontal, 20)
            } else {
                Image(systemName: "exclamationmark.triangle.fill")
                    .font(.system(size: 48))
                    .foregroundColor(.orange)

                VStack(spacing: 8) {
                    Text(errorTitle(for: type))
                        .font(.headline)
                        .multilineTextAlignment(.center)

                    Text(errorDescription(for: type))
                        .font(.subheadline)
                        .foregroundColor(.secondary)
                        .multilineTextAlignment(.center)
                        .padding(.horizontal, 24)
                }

                if type == .unsupportedPlatform {
                    HStack(alignment: .top, spacing: 10) {
                        Image(systemName: "info.circle.fill")
                            .font(.body)
                            .foregroundColor(.secondary)
                            .padding(.top, 2)

                        Text(LocalizationManager.string(for: "playlist_error_unsupported_import_hint", lang: lang))
                            .font(.caption)
                            .foregroundColor(.secondary)

                        Spacer()
                    }
                    .padding(12)
                    .background(Color(uiColor: .secondarySystemBackground))
                    .cornerRadius(12)
                    .padding(.horizontal, 20)
                }
            }

            Spacer()

            VStack(spacing: 12) {
                Button(action: {
                    UIImpactFeedbackGenerator(style: .medium).impactOccurred()
                    if UrlUtils.shared.isSafeTargetUrl(url: playlistUrl), let url = URL(string: playlistUrl) {
                        UIApplication.shared.open(url)
                    }
                    dismissAction()
                    dismiss()
                }) {
                    Text(LocalizationManager.string(for: "playlist_btn_open_original", lang: lang))
                        .font(.headline)
                        .foregroundColor(.white)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 14)
                        .background(Color.orange)
                        .cornerRadius(12)
                }

                if (type == .unsupportedPlatform || type == .privateOrRestricted || type == .empty), let onOpenFileImport = onOpenFileImport {
                    Button(action: {
                        UIImpactFeedbackGenerator(style: .medium).impactOccurred()
                        dismissAction()
                        dismiss()
                        onOpenFileImport()
                    }) {
                        Text(LocalizationManager.string(for: "playlist_btn_import_file", lang: lang))
                            .font(.headline)
                            .foregroundColor(.primary)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 14)
                            .background(Color(uiColor: .secondarySystemBackground))
                            .cornerRadius(12)
                    }
                }

                if type != .privateOrRestricted && type != .unsupportedPlatform && type != .empty && type != .notFound {
                    Button(action: {
                        guard retryCooldownSeconds <= 0 else { return }
                        retryCooldownSeconds = 4
                        retryTimer?.invalidate()
                        retryTimer = Timer.scheduledTimer(withTimeInterval: 1.0, repeats: true) { timer in
                            if retryCooldownSeconds > 1 {
                                retryCooldownSeconds -= 1
                            } else {
                                retryCooldownSeconds = 0
                                timer.invalidate()
                            }
                        }
                        startConversion(forceRefresh: true)
                    }) {
                        Text(retryCooldownSeconds > 0
                            ? "\(LocalizationManager.string(for: "playlist_btn_retry", lang: lang)) (\(retryCooldownSeconds)s)"
                            : LocalizationManager.string(for: "playlist_btn_retry", lang: lang))
                            .font(.headline)
                            .foregroundColor(retryCooldownSeconds > 0 ? .secondary : .primary)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 14)
                            .background(Color(uiColor: .secondarySystemBackground))
                            .cornerRadius(12)
                    }
                    .disabled(retryCooldownSeconds > 0)
                }
            }
            .padding(.horizontal, 20)
            .padding(.bottom, 24)
        }
    }

    // MARK: - Success View
    @ViewBuilder
    private func successView(result baseResult: SwiftPlaylistConversionResult) -> some View {
        let suspectedGhostCount = baseResult.tracks.filter { $0.isSuspectedGhost }.count
        let result: SwiftPlaylistConversionResult = {
            guard hideGhostTracks, suspectedGhostCount > 0 else { return baseResult }
            let visibleTracks = baseResult.tracks.filter { !$0.isSuspectedGhost }
            let recomputedChunks = calculateChunks(
                tracks: visibleTracks,
                targetPlatform: targetPlatformKey,
                playlistTitle: baseResult.title ?? ""
            )
            let recomputedZero = recomputedChunks.first?.zeroOAuthUrl ?? baseResult.zeroOAuthUrl
            return SwiftPlaylistConversionResult(
                status: baseResult.status,
                playlistId: baseResult.playlistId,
                title: baseResult.title,
                sourcePlatform: baseResult.sourcePlatform,
                targetPlatform: baseResult.targetPlatform,
                thumbnailUrl: baseResult.thumbnailUrl,
                totalTracks: baseResult.totalTracks,
                originalTotalTracks: baseResult.originalTotalTracks,
                convertedTracks: visibleTracks.count,
                matchedCount: visibleTracks.filter { $0.matched }.count,
                zeroOAuthUrl: recomputedZero,
                webShareUrl: baseResult.webShareUrl,
                isLimited: baseResult.isLimited,
                isPartial: baseResult.isPartial,
                ghostTracksFiltered: baseResult.tracks.count - visibleTracks.count,
                tracks: visibleTracks,
                parts: recomputedChunks.isEmpty ? nil : recomputedChunks
            )
        }()
        VStack(spacing: 12) {
            // Cover Artwork (if available)
            if let thumbStr = result.thumbnailUrl, let thumbUrl = URL(string: thumbStr) {
                AsyncImage(url: thumbUrl) { phase in
                    switch phase {
                    case .success(let image):
                        image
                            .resizable()
                            .scaledToFill()
                            .frame(width: 64, height: 64)
                            .clipShape(RoundedRectangle(cornerRadius: 14))
                    default:
                        EmptyView()
                    }
                }
                .frame(width: 64, height: 64)
                .padding(.top, 6)
            }

            // Title & Matched Count
            VStack(spacing: 4) {
                Text(result.title?.isEmpty == false ? result.title! : LocalizationManager.string(for: "playlist_converter_title", lang: lang))
                    .font(.title3)
                    .fontWeight(.bold)
                    .multilineTextAlignment(.center)
                    .lineLimit(2)
                    .padding(.horizontal, 20)

                let displayTotal = max(result.totalTracks, result.originalTotalTracks ?? 0)
                let matchedMsg = String(format: LocalizationManager.string(for: "playlist_matched_count", lang: lang), result.matchedCount, displayTotal)
                Text(matchedMsg)
                    .font(.subheadline)
                    .foregroundColor(.secondary)
            }

            let chunks: [SwiftPlaylistChunk] = {
                if let p = result.parts, !p.isEmpty {
                    return p
                }
                return calculateChunks(tracks: result.tracks, targetPlatform: targetPlatformKey, playlistTitle: result.title ?? "")
            }()
            let currentChunk = chunks.indices.contains(selectedPartIndex) ? chunks[selectedPartIndex] : nil
            let displayedTracks: [SwiftPlaylistTrackItem] = {
                if chunks.count > 1, let c = currentChunk {
                    let fromIdx = max(0, c.rangeStart - 1)
                    let toIdx = min(result.tracks.count, c.rangeEnd)
                    if fromIdx < toIdx {
                        return Array(result.tracks[fromIdx..<toIdx])
                    }
                }
                return result.tracks
            }()
            let trackOffset = (chunks.count > 1 && currentChunk != nil) ? max(0, currentChunk!.rangeStart - 1) : 0

            // Part selector chips (when playlist has multiple chunks)
            if chunks.count > 1 {
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 8) {
                        ForEach(chunks) { chunk in
                            let isSelected = selectedPartIndex == (chunk.partIndex - 1)
                            Button(action: {
                                selectedPartIndex = chunk.partIndex - 1
                            }) {
                                let partFmt = LocalizationManager.string(for: "playlist_part_chip", lang: lang)
                                Text(String(format: partFmt, chunk.partIndex, chunk.rangeStart, chunk.rangeEnd))
                                    .font(.system(size: 13, weight: .semibold))
                                    .padding(.horizontal, 12)
                                    .padding(.vertical, 6)
                                    .background(isSelected ? Color(red: 0.016, green: 0.471, blue: 0.341) : Color.secondary.opacity(0.15))
                                    .foregroundColor(isSelected ? .white : .primary)
                                    .cornerRadius(10)
                            }
                        }
                    }
                    .padding(.horizontal, 20)
                }
            }

            // Track list
            List {
                ForEach(Array(displayedTracks.enumerated()), id: \.offset) { index, track in
                    let visibleGlobalIdx = trackOffset + index
                    let canPlay = track.targetUrl?.isEmpty == false
                    let confKey = track.resolvedConfidenceKey
                    let rowContent = HStack(spacing: 10) {
                        Text("\(visibleGlobalIdx + 1)")
                            .font(.caption)
                            .foregroundColor(.secondary)
                            .frame(width: 24, alignment: .trailing)

                        VStack(alignment: .leading, spacing: 2) {
                            Text(track.title)
                                .font(.system(size: 14, weight: .medium))
                                .foregroundColor(.primary)
                                .lineLimit(1)
                            HStack(spacing: 6) {
                                Text(track.artist)
                                    .font(.caption)
                                    .foregroundColor(.secondary)
                                    .lineLimit(1)

                                if confKey == "isrc" {
                                    Text(LocalizationManager.string(for: "playlist_confidence_isrc", lang: lang))
                                        .font(.caption2.weight(.semibold))
                                        .foregroundColor(SongFlipTheme.emerald)
                                        .lineLimit(1)
                                } else if confKey == "title" {
                                    Text(LocalizationManager.string(for: "playlist_confidence_direct", lang: lang))
                                        .font(.caption2)
                                        .foregroundColor(.secondary)
                                        .lineLimit(1)
                                } else if confKey == "search_fallback" {
                                    Text(LocalizationManager.string(for: "playlist_confidence_fallback", lang: lang))
                                        .font(.caption2.weight(.semibold))
                                        .foregroundColor(.orange)
                                        .padding(.horizontal, 5)
                                        .padding(.vertical, 1)
                                        .background(Color.orange.opacity(0.14))
                                        .cornerRadius(4)
                                        .lineLimit(1)
                                }
                            }
                        }

                        Spacer()

                        if canPlay {
                            Image(systemName: "play.circle.fill")
                                .foregroundColor(SongFlipTheme.emerald)
                                .font(.title3)
                        } else if track.matched {
                            Image(systemName: "checkmark.circle.fill")
                                .foregroundColor(SongFlipTheme.emerald)
                                .font(.subheadline)
                        } else {
                            Image(systemName: "questionmark.circle")
                                .foregroundColor(.secondary.opacity(0.6))
                                .font(.subheadline)
                        }

                        Button(action: {
                            let baseIdx: Int
                            if !hideGhostTracks {
                                baseIdx = visibleGlobalIdx
                            } else {
                                let visibleBaseIndices = baseResult.tracks.indices.filter { !baseResult.tracks[$0].isSuspectedGhost }
                                baseIdx = visibleBaseIndices.indices.contains(visibleGlobalIdx) ? visibleBaseIndices[visibleGlobalIdx] : visibleGlobalIdx
                            }
                            disambiguatingTrack = DisambiguatingPlaylistTrack(baseIndex: baseIdx, track: track)
                        }) {
                            Image(systemName: "slider.horizontal.3")
                                .font(.subheadline)
                                .foregroundColor(.secondary)
                                .frame(width: 32, height: 32)
                        }
                        .buttonStyle(.borderless)
                        .accessibilityLabel(LocalizationManager.string(for: "disambiguate_action", lang: lang))
                    }
                    .frame(minHeight: 40)
                    .contentShape(Rectangle())
                    .padding(.vertical, 2)

                    Group {
                        if canPlay {
                            Button(action: {
                                openTrackInTargetPlayer(track)
                            }) {
                                rowContent
                            }
                            .buttonStyle(.plain)
                        } else {
                            rowContent
                        }
                    }
                    .listRowInsets(EdgeInsets(top: 6, leading: 16, bottom: 6, trailing: 16))
                    .listRowBackground(Color.clear)
                }
            }
            .listStyle(.plain)
            .frame(minHeight: 150, maxHeight: .infinity)
            .layoutPriority(1)

            // Opt-in Ghost & AI / Ambient Track Filter Toggle (#211, #302)
            if suspectedGhostCount > 0 {
                HStack(spacing: 10) {
                    Image(systemName: "line.3.horizontal.decrease.circle")
                        .font(.body)
                        .foregroundColor(SongFlipTheme.emerald)
                    VStack(alignment: .leading, spacing: 2) {
                        Text(String(
                            format: LocalizationManager.string(
                                for: hideGhostTracks ? "playlist_ghost_filter_hidden" : "playlist_ghost_filter_detected",
                                lang: lang
                            ),
                            suspectedGhostCount
                        ))
                        .font(.caption.weight(.semibold))
                        .foregroundColor(.primary)
                        Text(LocalizationManager.string(for: "playlist_ghost_filter_toggle", lang: lang))
                            .font(.caption2)
                            .foregroundColor(.secondary)
                    }
                    Spacer()
                    Toggle("", isOn: $hideGhostTracks)
                        .labelsHidden()
                        .tint(SongFlipTheme.emerald)
                        .onChange(of: hideGhostTracks) { _ in
                            selectedPartIndex = 0
                        }
                }
                .padding(.horizontal, 12)
                .padding(.vertical, 8)
                .background(Color(uiColor: .secondarySystemBackground))
                .cornerRadius(12)
                .padding(.horizontal, 20)
            }

            // Large Playlist Notice Banner (only shown if total tracks exceeds 200)
            let isLargePlaylist = (result.originalTotalTracks ?? 0) > 200
            if isLargePlaylist {
                let origCount = (result.originalTotalTracks ?? 0) > 0 ? (result.originalTotalTracks ?? 0) : result.totalTracks
                let titleMsg = String(format: LocalizationManager.string(for: "playlist_large_notice_title", lang: lang), origCount)
                HStack(alignment: .top, spacing: 10) {
                    Image(systemName: "info.circle.fill")
                        .font(.body)
                        .foregroundColor(.blue)
                        .padding(.top, 2)

                    VStack(alignment: .leading, spacing: 2) {
                        Text(titleMsg)
                            .font(.caption)
                            .fontWeight(.bold)
                            .foregroundColor(.primary)
                        Text(LocalizationManager.string(for: "playlist_large_notice_desc", lang: lang))
                            .font(.caption2)
                            .foregroundColor(.secondary)
                    }

                    Spacer()
                }
                .padding(12)
                .background(Color.blue.opacity(0.1))
                .cornerRadius(12)
                .padding(.horizontal, 20)
            }

            // Spotify 100-Track Limit Notice (shown when Spotify playlist reaches public 100-track boundary)
            let isSpotify100Limit = (result.sourcePlatform == "spotify") && (result.tracks.count >= 100)
            if isSpotify100Limit && !isLargePlaylist {
                HStack(alignment: .center, spacing: 10) {
                    Image(systemName: "info.circle.fill")
                        .font(.body)
                        .foregroundColor(.secondary)

                    Text(LocalizationManager.string(for: "playlist_spotify_limit_notice", lang: lang))
                        .font(.caption2)
                        .foregroundColor(.secondary)

                    Spacer()
                }
                .padding(12)
                .background(Color.secondary.opacity(0.08))
                .cornerRadius(12)
                .padding(.horizontal, 20)
            }

            // Freemium Pro Banner
            if !proManager.isPro && result.isLimited {
                HStack(spacing: 12) {
                    SongFlipProLogoBadgeView(size: 34)

                    VStack(alignment: .leading, spacing: 2) {
                        Text(LocalizationManager.string(for: "playlist_free_limit_title", lang: lang))
                            .font(.caption)
                            .fontWeight(.bold)
                        Text(LocalizationManager.string(for: "playlist_free_limit_desc", lang: lang))
                            .font(.caption2)
                            .foregroundColor(.secondary)
                    }

                    if ProManager.purchasesEnabled {
                        Spacer()

                        Button(action: {
                            AptabaseClient.shared.trackEvent(eventName: "paywall_viewed", props: ["source": "playlist_limit_gate"])
                            onOpenPaywall()
                        }) {
                            Text(LocalizationManager.string(for: "playlist_btn_unlock_pro", lang: lang))
                                .font(.caption)
                                .fontWeight(.bold)
                                .foregroundColor(.white)
                                .padding(.horizontal, 10)
                                .padding(.vertical, 6)
                                .background(SongFlipTheme.emerald)
                                .cornerRadius(8)
                        }
                    } else {
                        Spacer()
                    }
                }
                .padding(12)
                .background(SongFlipTheme.emerald.opacity(0.12))
                .cornerRadius(12)
                .padding(.horizontal, 20)
            }

            // Action Buttons
            VStack(spacing: 10) {
                let matchedLibraryIds = MusicLibrarySaveHelper.shared.extractMatchedTrackIds(
                    targetPlatformKey: targetPlatformKey,
                    tracks: result.tracks
                )
                let supportsDirectLibrarySave = !matchedLibraryIds.isEmpty && (
                    targetPlatformKey == "appleMusic" ||
                    (targetPlatformKey == "tidal" && MusicLibrarySaveHelper.shared.isTidalConfigured)
                )

                if supportsDirectLibrarySave {
                    if let savedUrl = savedLibraryOpenUrl, !savedUrl.isEmpty {
                        Button(action: {
                            let targetKey = targetPlatformKey
                            let pid = savedLibraryPlaylistId
                            Task {
                                await MusicLibrarySaveHelper.shared.openSavedLibraryPlaylist(
                                    targetPlatformKey: targetKey,
                                    openUrl: savedUrl,
                                    playlistId: pid
                                )
                                await MainActor.run {
                                    dismissAction()
                                    dismiss()
                                }
                            }
                        }) {
                            HStack(spacing: 8) {
                                Image(systemName: "arrow.up.forward.app.fill")
                                    .font(.headline)
                                Text(String(format: LocalizationManager.string(for: "playlist_open_saved_library", lang: lang), targetPlatformName))
                                    .font(.headline)
                            }
                            .foregroundColor(.white)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 14)
                            .background(SongFlipTheme.emerald)
                            .cornerRadius(14)
                        }

                        Text(String(format: LocalizationManager.string(for: "playlist_save_to_library_success", lang: lang), savedLibraryTrackCount, targetPlatformName))
                            .font(.caption)
                            .foregroundColor(SongFlipTheme.emerald)
                            .multilineTextAlignment(.center)
                    } else {
                        Button(action: {
                            if !proManager.isPro && ProManager.purchasesEnabled {
                                AptabaseClient.shared.trackEvent(eventName: "paywall_viewed", props: ["source": "playlist_library_save"])
                                onOpenPaywall()
                            } else if !isSavingToLibrary {
                                isSavingToLibrary = true
                                saveLibraryError = nil
                                let playlistTitle = result.title?.isEmpty == false ? result.title! : LocalizationManager.string(for: "playlist_converter_title", lang: lang)
                                Task {
                                    let outcome = await MusicLibrarySaveHelper.shared.savePlaylist(
                                        targetPlatformKey: targetPlatformKey,
                                        title: playlistTitle,
                                        tracks: result.tracks
                                    )
                                    await MainActor.run {
                                        isSavingToLibrary = false
                                        switch outcome {
                                        case .success(let openUrl, let count, let playlistId):
                                            savedLibraryOpenUrl = openUrl
                                            savedLibraryPlaylistId = playlistId
                                            savedLibraryTrackCount = count
                                        case .cancelled:
                                            break
                                        case .permissionDenied:
                                            saveLibraryError = String(format: LocalizationManager.string(for: "playlist_save_error_permission", lang: lang), targetPlatformName)
                                        case .subscriptionRequired:
                                            saveLibraryError = String(format: LocalizationManager.string(for: "playlist_save_error_subscription", lang: lang), targetPlatformName)
                                        case .failed:
                                            saveLibraryError = String(format: LocalizationManager.string(for: "playlist_save_error_generic", lang: lang), targetPlatformName)
                                        }
                                    }
                                }
                            }
                        }) {
                            HStack(spacing: 8) {
                                if isSavingToLibrary {
                                    ProgressView()
                                        .tint(.white)
                                    Text(String(format: LocalizationManager.string(for: "playlist_save_to_library_saving", lang: lang), targetPlatformName))
                                        .font(.headline)
                                } else {
                                    Image(systemName: "text.badge.plus")
                                        .font(.headline)
                                    let baseCta = String(format: LocalizationManager.string(for: "playlist_save_to_library_cta", lang: lang), targetPlatformName)
                                    Text(baseCta)
                                        .font(.headline)
                                    if !proManager.isPro && ProManager.purchasesEnabled {
                                        Image(systemName: "crown.fill")
                                            .font(.subheadline.weight(.bold))
                                    }
                                }
                            }
                            .foregroundColor(.white)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 14)
                            .background(SongFlipTheme.emerald)
                            .cornerRadius(14)
                        }
                        .disabled(isSavingToLibrary)

                        if let errMsg = saveLibraryError, !errMsg.isEmpty {
                            Text(errMsg)
                                .font(.caption)
                                .foregroundColor(.red)
                                .multilineTextAlignment(.center)
                        }
                    }
                }

                let supportsBatchQueue = PlaylistExporter.shared.supportsBatchQueue(targetPlatform: targetPlatformKey)
                let ctaText: String = {
                    if !supportsBatchQueue {
                        let fmt = LocalizationManager.string(for: "playlist_open_first_track", lang: lang)
                        return String(format: fmt, targetPlatformName)
                    }
                    if chunks.count > 1, let c = currentChunk {
                        let partFmt = LocalizationManager.string(for: "playlist_open_import_part", lang: lang)
                        return String(format: partFmt, c.partIndex, targetPlatformName)
                    }
                    return String(format: LocalizationManager.string(for: "playlist_open_import", lang: lang), targetPlatformName)
                }()
                let firstMatchedTrackUrl = (
                    displayedTracks.first(where: { $0.matched && ($0.targetUrl?.isEmpty == false) })
                    ?? result.tracks.first(where: { $0.matched && ($0.targetUrl?.isEmpty == false) })
                )?.targetUrl
                let rawZeroUrl = (chunks.count > 1 && (currentChunk?.zeroOAuthUrl?.isEmpty == false))
                    ? currentChunk?.zeroOAuthUrl
                    : result.zeroOAuthUrl
                let activeZeroUrl = (rawZeroUrl?.isEmpty == false) ? rawZeroUrl : firstMatchedTrackUrl

                if !supportsBatchQueue && !(supportsDirectLibrarySave && proManager.isPro) {
                    // Info notice for platforms that don't support direct batch playlist creation via URL
                    HStack(alignment: .top, spacing: 10) {
                        Image(systemName: "info.circle.fill")
                            .foregroundColor(.blue)
                            .font(.title3)
                        Text(String(format: LocalizationManager.string(for: "playlist_no_batch_queue_desc", lang: lang), targetPlatformName))
                            .font(.caption)
                            .foregroundColor(.secondary)
                            .multilineTextAlignment(.leading)
                            .fixedSize(horizontal: false, vertical: true)
                    }
                    .padding(12)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .background(Color.blue.opacity(0.1))
                    .cornerRadius(12)
                }

                if let zeroUrl = activeZeroUrl, !zeroUrl.isEmpty {
                    // Primary: Open in Target Player (Queue or First Track)
                    Button(action: {
                        openInTargetPlayer(result: result, customZeroUrl: zeroUrl)
                    }) {
                        HStack(spacing: 8) {
                            Image(systemName: "play.circle.fill")
                                .font(.headline)
                            Text(ctaText)
                                .font(.headline)
                        }
                        .foregroundColor(.white)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 14)
                        .background(supportsBatchQueue ? SongFlipTheme.emerald : Color.blue)
                        .cornerRadius(14)
                    }
                }

                // File Export Row (M3U8 & CSV) - Highlighted when batch queue is not supported
                HStack(spacing: 10) {
                    Button(action: {
                        if let url = exportM3U8(title: result.title ?? "Playlist", tracks: result.tracks) {
                            shareFileItem = ShareSheetItem(url: url)
                        }
                    }) {
                        HStack(spacing: 6) {
                            Image(systemName: "arrow.down.doc")
                                .font(.subheadline)
                            Text(LocalizationManager.string(for: "playlist_export_m3u8", lang: lang))
                                .font(.system(size: 13, weight: .semibold))
                                .lineLimit(1)
                        }
                        .foregroundColor(!supportsBatchQueue ? .blue : .primary)
                        .frame(maxWidth: .infinity)
                        .frame(height: 44)
                        .background(!supportsBatchQueue ? Color.blue.opacity(0.12) : Color(uiColor: .secondarySystemBackground))
                        .cornerRadius(12)
                    }

                    Button(action: {
                        if let url = exportCSV(title: result.title ?? "Playlist", tracks: result.tracks) {
                            shareFileItem = ShareSheetItem(url: url)
                        }
                    }) {
                        HStack(spacing: 6) {
                            Image(systemName: "tablecells")
                                .font(.subheadline)
                            Text(LocalizationManager.string(for: "playlist_export_csv", lang: lang))
                                .font(.system(size: 13, weight: .semibold))
                                .lineLimit(1)
                        }
                        .foregroundColor(!supportsBatchQueue ? .blue : .primary)
                        .frame(maxWidth: .infinity)
                        .frame(height: 44)
                        .background(!supportsBatchQueue ? Color.blue.opacity(0.12) : Color(uiColor: .secondarySystemBackground))
                        .cornerRadius(12)
                    }
                }

                // Secondary: Copy / Share Web Link
                let effectiveShareUrl: String? = {
                    guard let base = result.webShareUrl else { return nil }
                    if (result.parts?.count ?? 0) > 1 && selectedPartIndex > 0 {
                        let partNum = selectedPartIndex + 1
                        return base.contains("?") ? "\(base)&part=\(partNum)" : "\(base)?part=\(partNum)"
                    }
                    return base
                }()

                if let webUrl = effectiveShareUrl, let url = URL(string: webUrl) {
                    ShareLink(item: url, message: Text(result.title ?? "SongFlip Playlist")) {
                        HStack(spacing: 8) {
                            Image(systemName: "square.and.arrow.up")
                            Text(LocalizationManager.string(for: "playlist_share_link", lang: lang))
                                .font(.subheadline)
                                .fontWeight(.medium)
                        }
                        .foregroundColor(.primary)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 12)
                        .background(Color(uiColor: .secondarySystemBackground))
                        .cornerRadius(12)
                    }
                }
            }
            .padding(.horizontal, 20)
            .padding(.bottom, 20)
        }
    }

    // MARK: - Actions
    private func startConversion(forceRefresh: Bool = false) {
        isLoading = true
        errorType = nil
        errorMessage = nil
        conversionResult = nil
        progressStep = 0

        ActivePlaylistModel.shared.current = ActivePlaylistData(
            playlistUrl: playlistUrl,
            targetPlatformKey: targetPlatformKey,
            state: .loading(step: 0)
        )

        // Progress timer
        stepTimer?.invalidate()
        stepTimer = Timer.scheduledTimer(withTimeInterval: 0.6, repeats: true) { timer in
            if !isLoading {
                timer.invalidate()
            } else {
                progressStep += 1
            }
        }

        let maxTracks: Int32 = proManager.isPro ? ProLimits.shared.MAX_PRO_PLAYLIST_TRACKS : ProLimits.shared.MAX_FREE_PLAYLIST_TRACKS
        let token = proManager.authToken
        let srcKey = (playlistUrl.contains("file-import") || playlistUrl.hasPrefix("file://"))
            ? "file"
            : (UrlUtils.shared.detectPlatform(url: playlistUrl)?.key ?? "unknown")

        AptabaseClient.shared.trackPlaylistConversionStarted(
            sourcePlatform: srcKey,
            targetPlatform: targetPlatformKey,
            trackCount: maxTracks
        )

        conversionTask?.cancel()
        conversionTask = Task {
            do {
                let kmpResult = try await PlaylistConverterEngine.companion.shared.convertPlaylistOrThrow(
                    url: playlistUrl,
                    targetPlatformKey: targetPlatformKey,
                    isPro: proManager.isPro,
                    maxTracks: maxTracks,
                    authToken: token.isEmpty ? nil : token,
                    forceRefresh: forceRefresh
                )

                if Task.isCancelled { return }

                let mappedTracks = kmpResult.tracks.map { t in
                    SwiftPlaylistTrackItem(
                        title: t.title,
                        artist: t.artist,
                        matched: t.matched,
                        targetUrl: t.targetUrl,
                        targetId: t.targetId,
                        sourceUrl: t.sourceUrl,
                        thumbnailUrl: t.thumbnailUrl,
                        matchConfidence: t.matchConfidence
                    )
                }
                let mappedParts = kmpResult.parts.map { p in
                    SwiftPlaylistChunk(
                        partIndex: Int(p.partIndex),
                        rangeStart: Int(p.rangeStart),
                        rangeEnd: Int(p.rangeEnd),
                        zeroOAuthUrl: p.zeroOAuthUrl,
                        matchedCount: Int(p.matchedCount),
                        totalTracks: Int(p.totalTracks)
                    )
                }

                let decoded = SwiftPlaylistConversionResult(
                    status: kmpResult.status,
                    playlistId: kmpResult.playlistId,
                    title: kmpResult.title,
                    sourcePlatform: kmpResult.sourcePlatform,
                    targetPlatform: kmpResult.targetPlatform,
                    thumbnailUrl: kmpResult.thumbnailUrl,
                    totalTracks: Int(kmpResult.totalTracks),
                    originalTotalTracks: kmpResult.originalTotalTracks > 0 ? Int(kmpResult.originalTotalTracks) : nil,
                    convertedTracks: Int(kmpResult.convertedTracks),
                    matchedCount: Int(kmpResult.matchedCount),
                    zeroOAuthUrl: kmpResult.zeroOAuthUrl,
                    webShareUrl: kmpResult.webShareUrl,
                    isLimited: kmpResult.isLimited,
                    isPartial: kmpResult.isPartial,
                    ghostTracksFiltered: Int(kmpResult.ghostTracksFiltered),
                    tracks: mappedTracks,
                    parts: mappedParts
                )

                await MainActor.run {
                    self.conversionResult = decoded
                    self.isLoading = false
                    ActivePlaylistModel.shared.current = ActivePlaylistData(
                        playlistUrl: playlistUrl,
                        targetPlatformKey: targetPlatformKey,
                        state: .success(result: decoded)
                    )
                    // Save to history
                    let targetLink = decoded.zeroOAuthUrl ?? decoded.webShareUrl ?? playlistUrl
                    let histTotal = max(decoded.totalTracks, decoded.originalTotalTracks ?? 0)
                    HistoryModel.shared.add(
                        title: decoded.title?.isEmpty == false ? decoded.title! : "Playlist",
                        artist: String(format: LocalizationManager.string(for: "history_playlist_tracks_summary", lang: self.lang), decoded.matchedCount, histTotal),
                        sourceUrl: playlistUrl,
                        targetUrl: targetLink,
                        targetPlatform: "\(targetPlatformKey)_playlist",
                        isAlbum: false,
                        thumbnailUrl: decoded.thumbnailUrl
                    )
                    let failedCount = Int32(max(0, decoded.totalTracks - decoded.matchedCount))
                    AptabaseClient.shared.trackPlaylistConversionCompleted(
                        sourcePlatform: srcKey,
                        targetPlatform: targetPlatformKey,
                        totalTracks: Int32(decoded.totalTracks),
                        resolvedTracks: Int32(decoded.matchedCount),
                        failedTracks: failedCount,
                        isBatch: decoded.totalTracks > 50
                    )
                    AptabaseClient.shared.trackLinkFlipped(
                        target: targetPlatformKey,
                        isAlbum: false,
                        isSearch: false,
                        source: srcKey
                    )
                    AptabaseClient.shared.trackEvent(eventName: "playlist_converted_ios", props: [
                        "source": sourcePlatformName,
                        "target": targetPlatformKey,
                        "matched": "\(decoded.matchedCount)",
                        "total": "\(decoded.totalTracks)"
                    ])
                    if decoded.matchedCount > 0 {
                        self.settings.incrementSuccessfulFlipCount()
                        ReviewManager.shared.maybeRequestReview(
                            trigger: "playlist_success",
                            settings: self.settings,
                            canRequestInSession: self.canRequestReview && !self.paywallShownInSheet
                        )
                    }
                }
            } catch {
                let nsError = error as NSError
                let kmpException = nsError.userInfo["KotlinException"] as? PlaylistConversionException
                let codeName = kmpException?.errorCode.name ?? ""
                let reason = kmpException?.reason ?? (codeName.isEmpty ? "unknown_error" : codeName.lowercased())
                let resolvedErrorType = mapErrorCode(codeName)
                AptabaseClient.shared.trackPlaylistConversionFailed(
                    sourcePlatform: srcKey,
                    targetPlatform: targetPlatformKey,
                    reason: reason,
                    errorCode: codeName.isEmpty ? "unknown_error" : codeName.lowercased()
                )
                await MainActor.run {
                    self.errorType = resolvedErrorType
                    self.isLoading = false
                    ActivePlaylistModel.shared.current = ActivePlaylistData(
                        playlistUrl: playlistUrl,
                        targetPlatformKey: targetPlatformKey,
                        state: .error(type: resolvedErrorType, message: errorDescription(for: resolvedErrorType))
                    )
                }
            }
        }
    }

    private func readStringContents(of url: URL) -> String? {
        guard let data = try? Data(contentsOf: url), data.count <= 2 * 1024 * 1024 else {
            return nil
        }
        if let utf8 = String(data: data, encoding: .utf8) {
            return utf8
        }
        if let utf16 = String(data: data, encoding: .utf16) {
            return utf16
        }
        if let latin1 = String(data: data, encoding: .isoLatin1) {
            return latin1
        }
        if let win1252 = String(data: data, encoding: .windowsCP1252) {
            return win1252
        }
        var convertedString: NSString?
        let encoding = NSString.stringEncoding(for: data, encodingOptions: nil, convertedString: &convertedString, usedLossyConversion: nil)
        if encoding != 0, let str = convertedString as? String {
            return str
        }
        return nil
    }

    private func handleImportedFile(url: URL) {
        let hasAccess = url.startAccessingSecurityScopedResource()
        Task.detached(priority: .userInitiated) {
            defer {
                if hasAccess {
                    url.stopAccessingSecurityScopedResource()
                }
            }
            let fileName = url.lastPathComponent
            let isZipExtension = url.pathExtension.lowercased() == "zip"
            let fileSize = (try? url.resourceValues(forKeys: [.fileSizeKey]).fileSize) ?? 0
            if fileSize > 15 * 1024 * 1024 {
                await MainActor.run {
                    self.isLoading = false
                    self.errorType = .generic
                }
                return
            }
            let rawData = try? Data(contentsOf: url, options: [.mappedIfSafe])
            let hasZipMagic: Bool = {
                guard let d = rawData, d.count >= 4 else { return false }
                return d[d.startIndex] == 0x50 && d[d.index(d.startIndex, offsetBy: 1)] == 0x4B &&
                    ((d[d.index(d.startIndex, offsetBy: 2)] == 0x03 && d[d.index(d.startIndex, offsetBy: 3)] == 0x04) ||
                     (d[d.index(d.startIndex, offsetBy: 2)] == 0x05 && d[d.index(d.startIndex, offsetBy: 3)] == 0x06))
            }()

            let parsed: [ParsedImportTrack]
            if isZipExtension || hasZipMagic {
                guard let zipData = rawData, zipData.count <= 15 * 1024 * 1024 else {
                    await MainActor.run {
                        self.isLoading = false
                        self.errorType = .generic
                    }
                    return
                }
                parsed = PlaylistImportParser.shared.parseZipBase64(base64: zipData.base64EncodedString())
            } else {
                guard let content = self.readStringContents(of: url) else {
                    await MainActor.run {
                        self.isLoading = false
                        self.errorType = .generic
                    }
                    return
                }
                parsed = PlaylistImportParser.shared.parse(content: content, fileNameHint: fileName)
            }
            guard !parsed.isEmpty else {
                await MainActor.run {
                    self.isLoading = false
                    self.errorType = .empty
                }
                return
            }

            await MainActor.run {
                self.startImportConversion(parsed: parsed, url: url)
            }
        }
    }

    @MainActor
    private func startImportConversion(parsed: [ParsedImportTrack], url: URL) {
        isLoading = true
        progressStep = 0
        stepTimer?.invalidate()
        stepTimer = Timer.scheduledTimer(withTimeInterval: 0.6, repeats: true) { timer in
            if !isLoading {
                timer.invalidate()
            } else {
                progressStep += 1
            }
        }

        let token = proManager.authToken
        let cleanTitle = url.deletingPathExtension().lastPathComponent

        conversionTask?.cancel()
        conversionTask = Task {
            do {
                let kmpResult = try await PlaylistConverterEngine.companion.shared.convertImportedTracksOrThrow(
                    tracks: parsed,
                    targetPlatformKey: targetPlatformKey,
                    isPro: proManager.isPro,
                    playlistTitle: cleanTitle,
                    authToken: token.isEmpty ? nil : token
                )

                if Task.isCancelled { return }

                let mappedTracks = kmpResult.tracks.map { t in
                    SwiftPlaylistTrackItem(
                        title: t.title,
                        artist: t.artist,
                        matched: t.matched,
                        targetUrl: t.targetUrl,
                        targetId: t.targetId,
                        sourceUrl: t.sourceUrl,
                        thumbnailUrl: t.thumbnailUrl,
                        matchConfidence: t.matchConfidence
                    )
                }
                let mappedParts = kmpResult.parts.map { p in
                    SwiftPlaylistChunk(
                        partIndex: Int(p.partIndex),
                        rangeStart: Int(p.rangeStart),
                        rangeEnd: Int(p.rangeEnd),
                        zeroOAuthUrl: p.zeroOAuthUrl,
                        matchedCount: Int(p.matchedCount),
                        totalTracks: Int(p.totalTracks)
                    )
                }

                let decoded = SwiftPlaylistConversionResult(
                    status: kmpResult.status,
                    playlistId: kmpResult.playlistId,
                    title: kmpResult.title,
                    sourcePlatform: kmpResult.sourcePlatform,
                    targetPlatform: kmpResult.targetPlatform,
                    thumbnailUrl: kmpResult.thumbnailUrl,
                    totalTracks: Int(kmpResult.totalTracks),
                    originalTotalTracks: kmpResult.originalTotalTracks > 0 ? Int(kmpResult.originalTotalTracks) : nil,
                    convertedTracks: Int(kmpResult.convertedTracks),
                    matchedCount: Int(kmpResult.matchedCount),
                    zeroOAuthUrl: kmpResult.zeroOAuthUrl,
                    webShareUrl: kmpResult.webShareUrl,
                    isLimited: kmpResult.isLimited,
                    isPartial: kmpResult.isPartial,
                    ghostTracksFiltered: Int(kmpResult.ghostTracksFiltered),
                    tracks: mappedTracks,
                    parts: mappedParts
                )

                await MainActor.run {
                    self.conversionResult = decoded
                    self.isLoading = false
                    ActivePlaylistModel.shared.current = ActivePlaylistData(
                        playlistUrl: "https://songflip.link/file-import/\(decoded.playlistId ?? "file")",
                        targetPlatformKey: targetPlatformKey,
                        state: .success(result: decoded)
                    )
                    // Save to history
                    let targetLink = decoded.zeroOAuthUrl ?? decoded.webShareUrl ?? playlistUrl
                    let histTotal = max(decoded.totalTracks, decoded.originalTotalTracks ?? 0)
                    HistoryModel.shared.add(
                        title: decoded.title?.isEmpty == false ? decoded.title! : "Playlist",
                        artist: String(format: LocalizationManager.string(for: "history_playlist_tracks_summary", lang: self.lang), decoded.matchedCount, histTotal),
                        sourceUrl: "https://songflip.link/file-import/\(decoded.playlistId ?? "file")",
                        targetUrl: targetLink,
                        targetPlatform: "\(targetPlatformKey)_playlist",
                        isAlbum: false,
                        thumbnailUrl: decoded.thumbnailUrl
                    )
                    if decoded.matchedCount > 0 {
                        self.settings.incrementSuccessfulFlipCount()
                        ReviewManager.shared.maybeRequestReview(
                            trigger: "playlist_success",
                            settings: self.settings,
                            canRequestInSession: self.canRequestReview && !self.paywallShownInSheet
                        )
                    }
                }
            } catch {
                let nsError = error as NSError
                let kmpException = nsError.userInfo["KotlinException"] as? PlaylistConversionException
                let codeName = kmpException?.errorCode.name ?? ""
                let resolvedErrorType = mapErrorCode(codeName)
                await MainActor.run {
                    self.errorType = resolvedErrorType
                    self.isLoading = false
                }
            }
        }
    }

    private func applyReplacedTrackMatch(baseIndex: Int, newTargetUrl: String, candidate: DisambiguationCandidateItem) {
        guard let current = conversionResult, current.tracks.indices.contains(baseIndex) else { return }
        let kmpRes = PlaylistConversionResult(
            status: current.status ?? "success",
            playlistId: current.playlistId ?? "",
            title: current.title ?? "",
            sourcePlatform: current.sourcePlatform ?? "",
            targetPlatform: current.targetPlatform ?? targetPlatformKey,
            thumbnailUrl: current.thumbnailUrl,
            totalTracks: Int32(current.totalTracks),
            originalTotalTracks: Int32(current.originalTotalTracks ?? current.totalTracks),
            convertedTracks: Int32(current.convertedTracks),
            matchedCount: Int32(current.matchedCount),
            zeroOAuthUrl: current.zeroOAuthUrl,
            webShareUrl: current.webShareUrl,
            isLimited: current.isLimited,
            isPartial: current.isPartial ?? false,
            tracks: toKmpTracks(current.tracks),
            parts: (current.parts ?? []).map { p in
                PlaylistChunk(
                    partIndex: Int32(p.partIndex),
                    rangeStart: Int32(p.rangeStart),
                    rangeEnd: Int32(p.rangeEnd),
                    zeroOAuthUrl: p.zeroOAuthUrl,
                    matchedCount: Int32(p.matchedCount),
                    totalTracks: Int32(p.totalTracks)
                )
            },
            duplicateTracksRemoved: 0,
            ghostTracksFiltered: Int32(current.ghostTracksFiltered)
        ).replaceTrackMatch(
            index: Int32(baseIndex),
            newTargetUrl: newTargetUrl,
            newTitle: candidate.title,
            newArtist: candidate.artist,
            newThumbnailUrl: candidate.coverUrl,
            targetPlatformOverride: targetPlatformKey
        )

        let updatedTracks = kmpRes.tracks.map { t in
            SwiftPlaylistTrackItem(
                title: t.title,
                artist: t.artist,
                matched: t.matched,
                targetUrl: t.targetUrl,
                targetId: t.targetId,
                sourceUrl: t.sourceUrl,
                thumbnailUrl: t.thumbnailUrl,
                matchConfidence: t.matchConfidence
            )
        }
        let updatedParts = kmpRes.parts.map { p in
            SwiftPlaylistChunk(
                partIndex: Int(p.partIndex),
                rangeStart: Int(p.rangeStart),
                rangeEnd: Int(p.rangeEnd),
                zeroOAuthUrl: p.zeroOAuthUrl,
                matchedCount: Int(p.matchedCount),
                totalTracks: Int(p.totalTracks)
            )
        }
        let updated = SwiftPlaylistConversionResult(
            status: current.status,
            playlistId: current.playlistId,
            title: current.title,
            sourcePlatform: current.sourcePlatform,
            targetPlatform: current.targetPlatform,
            thumbnailUrl: current.thumbnailUrl,
            totalTracks: current.totalTracks,
            originalTotalTracks: current.originalTotalTracks,
            convertedTracks: updatedTracks.count,
            matchedCount: Int(kmpRes.matchedCount),
            zeroOAuthUrl: kmpRes.zeroOAuthUrl,
            webShareUrl: current.webShareUrl,
            isLimited: current.isLimited,
            isPartial: current.isPartial,
            ghostTracksFiltered: current.ghostTracksFiltered,
            tracks: updatedTracks,
            parts: updatedParts.isEmpty ? nil : updatedParts
        )
        conversionResult = updated
        ActivePlaylistModel.shared.current = ActivePlaylistData(
            playlistUrl: playlistUrl,
            targetPlatformKey: targetPlatformKey,
            state: .success(result: updated)
        )
    }

    private func openTrackInTargetPlayer(_ track: SwiftPlaylistTrackItem) {
        guard let raw = track.targetUrl,
              UrlUtils.shared.isSafeTargetUrl(url: raw),
              let url = URL(string: raw) else {
            return
        }
        UIImpactFeedbackGenerator(style: .light).impactOccurred()
        UIApplication.shared.open(url)
    }

    private func openInTargetPlayer(result: SwiftPlaylistConversionResult, customZeroUrl: String? = nil) {
        UIImpactFeedbackGenerator(style: .medium).impactOccurred()
        let targetZeroUrl = customZeroUrl ?? result.zeroOAuthUrl
        if let zeroUrl = targetZeroUrl, let url = URL(string: zeroUrl) {
            UIApplication.shared.open(url) { success in
                if !success, let web = result.webShareUrl, let webUrl = URL(string: web) {
                    UIApplication.shared.open(webUrl)
                }
            }
        } else if let web = result.webShareUrl, let webUrl = URL(string: web) {
            UIApplication.shared.open(webUrl)
        }
        dismissAction()
        dismiss()
    }

    private func toKmpTracks(_ tracks: [SwiftPlaylistTrackItem]) -> [PlaylistTrackItem] {
        return tracks.map { t in
            PlaylistTrackItem(
                title: t.title,
                artist: t.artist,
                matched: t.matched,
                targetUrl: t.targetUrl,
                targetId: t.targetId,
                sourceUrl: t.sourceUrl,
                thumbnailUrl: t.thumbnailUrl,
                matchConfidence: t.matchConfidence
            )
        }
    }

    private func calculateChunks(tracks: [SwiftPlaylistTrackItem], targetPlatform: String, playlistTitle: String) -> [SwiftPlaylistChunk] {
        let kmpChunks = PlaylistExporter.shared.calculateChunks(
            tracks: toKmpTracks(tracks),
            chunkSize: PlaylistExporter.shared.DEFAULT_CHUNK_SIZE,
            targetPlatform: targetPlatform,
            playlistTitle: playlistTitle
        )
        return kmpChunks.map { c in
            SwiftPlaylistChunk(
                partIndex: Int(c.partIndex),
                rangeStart: Int(c.rangeStart),
                rangeEnd: Int(c.rangeEnd),
                zeroOAuthUrl: c.zeroOAuthUrl,
                matchedCount: Int(c.matchedCount),
                totalTracks: Int(c.totalTracks)
            )
        }
    }

    private func exportM3U8(title: String, tracks: [SwiftPlaylistTrackItem]) -> URL? {
        let safeTitle = title.isEmpty ? "SongFlip Playlist" : title
        let content = PlaylistExporter.shared.exportToM3u8(title: safeTitle, tracks: toKmpTracks(tracks))
        let tempDir = FileManager.default.temporaryDirectory
        let fileUrl = tempDir.appendingPathComponent("\(sanitizeFilename(safeTitle)).m3u8")
        do {
            try content.write(to: fileUrl, atomically: true, encoding: .utf8)
            return fileUrl
        } catch {
            logger.warning("Failed to export M3U8 file: \(error.localizedDescription, privacy: .public)")
            return nil
        }
    }

    private func exportCSV(title: String, tracks: [SwiftPlaylistTrackItem]) -> URL? {
        let safeTitle = title.isEmpty ? "SongFlip Playlist" : title
        let content = PlaylistExporter.shared.exportToCsv(title: safeTitle, tracks: toKmpTracks(tracks))
        let tempDir = FileManager.default.temporaryDirectory
        let fileUrl = tempDir.appendingPathComponent("\(sanitizeFilename(safeTitle)).csv")
        do {
            try content.write(to: fileUrl, atomically: true, encoding: .utf8)
            return fileUrl
        } catch {
            logger.warning("Failed to export CSV file: \(error.localizedDescription, privacy: .public)")
            return nil
        }
    }

    private func sanitizeFilename(_ input: String) -> String {
        return input.components(separatedBy: CharacterSet.alphanumerics.inverted).joined(separator: "_").prefix(50).description
    }

    private func statusTextForStep(_ step: Int) -> String {
        switch step {
        case 0, 1:
            return LocalizationManager.string(for: "playlist_converting", lang: lang)
        case 2, 3, 4:
            return String(format: LocalizationManager.string(for: "playlist_searching_tracks", lang: lang), targetPlatformName)
        default:
            return LocalizationManager.string(for: "playlist_creating_queue", lang: lang)
        }
    }

    private func mapErrorCode(_ code: String) -> PlaylistErrorType {
        switch code.uppercased() {
        case "PRIVATE_OR_RESTRICTED": return .privateOrRestricted
        case "UNSUPPORTED_PLATFORM": return .unsupportedPlatform
        case "UPSTREAM_TIMEOUT": return .timeout
        case "EMPTY_PLAYLIST": return .empty
        case "NOT_FOUND": return .notFound
        default: return .generic
        }
    }

    private func errorTitle(for type: PlaylistErrorType) -> String {
        switch type {
        case .privateOrRestricted: return LocalizationManager.string(for: "playlist_error_private_title", lang: lang)
        case .unsupportedPlatform: return LocalizationManager.string(for: "playlist_error_unsupported_title", lang: lang)
        case .timeout: return LocalizationManager.string(for: "playlist_error_timeout_title", lang: lang)
        case .empty: return LocalizationManager.string(for: "playlist_error_empty_title", lang: lang)
        case .notFound, .generic: return LocalizationManager.string(for: "playlist_error_title", lang: lang)
        }
    }

    private func errorDescription(for type: PlaylistErrorType) -> String {
        switch type {
        case .privateOrRestricted: return LocalizationManager.string(for: "playlist_error_private_desc", lang: lang)
        case .unsupportedPlatform: return LocalizationManager.string(for: "playlist_error_unsupported_desc", lang: lang)
        case .timeout: return LocalizationManager.string(for: "playlist_error_timeout_desc", lang: lang)
        case .empty: return LocalizationManager.string(for: "playlist_error_empty_desc", lang: lang)
        case .notFound, .generic: return LocalizationManager.string(for: "playlist_error_desc", lang: lang)
        }
    }
}
