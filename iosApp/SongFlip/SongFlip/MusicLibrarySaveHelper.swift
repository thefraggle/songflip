import Foundation
import MusicKit
import AuthenticationServices
import UIKit
import SongFlipKit

enum MusicSaveOutcome {
    case success(openUrl: String, addedCount: Int, playlistId: String?)
    case cancelled
    case permissionDenied
    case subscriptionRequired
    case failed
}

@MainActor
final class MusicLibrarySaveHelper: NSObject, ASWebAuthenticationPresentationContextProviding {
    static let shared = MusicLibrarySaveHelper()

    private var activeWebAuthSession: ASWebAuthenticationSession?

    var tidalClientId: String {
        let raw = (Bundle.main.infoDictionary?["TIDAL_CLIENT_ID"] as? String)?
            .trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        if raw.isEmpty || raw.hasPrefix("$(") {
            return ""
        }
        return raw
    }

    var isTidalConfigured: Bool {
        !tidalClientId.isEmpty
    }

    func extractMatchedTrackIds(targetPlatformKey: String, tracks: [SwiftPlaylistTrackItem]) -> [String] {
        var result: [String] = []
        var seen = Set<String>()
        for track in tracks where track.matched {
            let trimmedId = track.targetId?.trimmingCharacters(in: .whitespacesAndNewlines)
            let resolvedId: String?
            if let tid = trimmedId, !tid.isEmpty {
                resolvedId = tid
            } else {
                resolvedId = PlaylistLibraryWriter.companion.shared.extractTrackIdFromTargetUrl(
                    targetPlatformKey: targetPlatformKey,
                    targetUrl: track.targetUrl
                )
            }
            if let id = resolvedId, !id.isEmpty, seen.insert(id).inserted {
                result.append(id)
                if result.count >= 200 { break }
            }
        }
        return result
    }

    func savePlaylist(
        targetPlatformKey: String,
        title: String,
        tracks: [SwiftPlaylistTrackItem]
    ) async -> MusicSaveOutcome {
        let trackIds = extractMatchedTrackIds(targetPlatformKey: targetPlatformKey, tracks: tracks)
        guard !trackIds.isEmpty else { return .failed }

        switch targetPlatformKey {
        case "appleMusic":
            return await saveToAppleMusic(title: title, description: "Converted with SongFlip", trackIds: trackIds)
        case "tidal":
            return await saveToTidal(title: title, description: "Converted with SongFlip", trackIds: trackIds)
        default:
            return .failed
        }
    }

    // MARK: - Native Apple Music (MusicKit)
    func saveToAppleMusic(title: String, description: String?, trackIds: [String]) async -> MusicSaveOutcome {
        let status = await MusicAuthorization.request()
        guard status == .authorized else {
            return .permissionDenied
        }

        ProManager.shared.saveConnectedMusicToken(
            providerKey: "appleMusic",
            token: OAuthProviderToken(
                accessToken: "ios_musickit",
                refreshToken: nil,
                expiresAtMs: nil,
                scope: "musickit"
            )
        )

        guard let url = URL(string: "https://api.music.apple.com/v1/me/library/playlists") else {
            return .failed
        }

        var attributes: [String: Any] = [
            "name": title.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? "SongFlip Playlist" : title
        ]
        if let desc = description, !desc.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            attributes["description"] = desc
        }

        let trackEntries: [[String: String]] = trackIds.prefix(200).map { ["id": $0, "type": "songs"] }
        let payload: [String: Any] = [
            "attributes": attributes,
            "relationships": [
                "tracks": [
                    "data": trackEntries
                ]
            ]
        ]

        guard let bodyData = try? JSONSerialization.data(withJSONObject: payload) else {
            return .failed
        }

        var request = URLRequest(url: url)
        request.httpMethod = "POST"
        request.setValue("application/json", forHTTPHeaderField: "Content-Type")
        request.httpBody = bodyData

        do {
            let dataRequest = MusicDataRequest(urlRequest: request)
            let response = try await dataRequest.response()
            let statusCode = response.urlResponse.statusCode

            if (200...299).contains(statusCode) {
                if let json = try? JSONSerialization.jsonObject(with: response.data) as? [String: Any],
                   let dataArray = json["data"] as? [[String: Any]],
                   let firstItem = dataArray.first,
                   let playlistId = firstItem["id"] as? String,
                   !playlistId.isEmpty {
                    let attrs = firstItem["attributes"] as? [String: Any]
                    let playParams = attrs?["playParams"] as? [String: Any]
                    let resolvedOpenUrl: String
                    if let attrUrl = attrs?["url"] as? String,
                       attrUrl.hasPrefix("https://music.apple.com/"),
                       !attrUrl.localizedCaseInsensitiveContains("/library/playlist/p.") {
                        resolvedOpenUrl = attrUrl.replacingOccurrences(of: "https://music.apple.com", with: "music://music.apple.com")
                    } else if let globalId = playParams?["globalId"] as? String,
                              globalId.hasPrefix("pl.") {
                        resolvedOpenUrl = "music://music.apple.com/playlist/\(globalId)"
                    } else {
                        resolvedOpenUrl = "music://"
                    }
                    return .success(
                        openUrl: resolvedOpenUrl,
                        addedCount: trackEntries.count,
                        playlistId: playlistId
                    )
                }
                return .failed
            } else if statusCode == 403 {
                return .subscriptionRequired
            } else {
                return .failed
            }
        } catch {
            return .failed
        }
    }

    // MARK: - Native TIDAL OAuth 2.0 + PKCE (ASWebAuthenticationSession)
    func saveToTidal(title: String, description: String?, trackIds: [String]) async -> MusicSaveOutcome {
        let clientId = tidalClientId
        guard !clientId.isEmpty else { return .failed }

        let store = ProManager.shared.musicAuthStore
        var token = store.getToken(providerKey: "tidal")

        if let existing = token, !store.isAccessTokenFresh(providerKey: "tidal", safetyMarginMs: 60_000) {
            if let refresh = existing.refreshToken,
               let refreshed = try? await PlaylistLibraryWriter.companion.shared.refreshTidalAccessToken(
                   clientId: clientId,
                   refreshToken: refresh
               ) {
                ProManager.shared.saveConnectedMusicToken(providerKey: "tidal", token: refreshed)
                token = refreshed
            } else {
                ProManager.shared.disconnectMusicProvider("tidal")
                token = nil
            }
        }

        if token == nil {
            guard let authorized = await authorizeTidalViaWebSession(clientId: clientId) else {
                return .cancelled
            }
            token = authorized
        }

        guard let activeToken = token else { return .cancelled }
        var writeResult = try? await PlaylistLibraryWriter.companion.shared.createTidalPlaylist(
            title: title,
            description: description,
            trackIds: trackIds,
            accessToken: activeToken.accessToken
        )

        if let failure = writeResult as? LibraryWriteResult.Failure,
           failure.error == LibraryWriteError.authExpired {
            ProManager.shared.disconnectMusicProvider("tidal")
            guard let reauthToken = await authorizeTidalViaWebSession(clientId: clientId) else {
                return .cancelled
            }
            writeResult = try? await PlaylistLibraryWriter.companion.shared.createTidalPlaylist(
                title: title,
                description: description,
                trackIds: trackIds,
                accessToken: reauthToken.accessToken
            )
        }

        if let success = writeResult as? LibraryWriteResult.Success {
            return .success(openUrl: success.openUrl, addedCount: Int(success.addedTracks), playlistId: success.playlistId)
        }
        if let failure = writeResult as? LibraryWriteResult.Failure,
           failure.error == LibraryWriteError.subscriptionRequired {
            return .subscriptionRequired
        }
        return .failed
    }

    func openSavedLibraryPlaylist(targetPlatformKey: String, openUrl: String, playlistId: String?) async {
        if targetPlatformKey == "appleMusic",
           (openUrl == "music://" || openUrl.localizedCaseInsensitiveContains("/library/playlist/p.")) {
            if let pid = playlistId, !pid.isEmpty {
                let resolvedShareUrl: URL? = await withTaskGroup(of: URL?.self) { group in
                    group.addTask {
                        var request = MusicLibraryRequest<Playlist>()
                        request.filter(matching: \.id, equalTo: MusicItemID(pid))
                        guard let response = try? await request.response(),
                              let pl = response.items.first else {
                            return nil
                        }
                        await MainActor.run {
                            SystemMusicPlayer.shared.queue = [pl]
                        }
                        try? await SystemMusicPlayer.shared.prepareToPlay()
                        if let shareUrl = pl.url,
                           !shareUrl.absoluteString.localizedCaseInsensitiveContains("/library/playlist/p.") {
                            return shareUrl
                        }
                        return nil
                    }
                    group.addTask {
                        try? await Task.sleep(nanoseconds: 800_000_000)
                        return nil
                    }
                    let first = await group.next() ?? nil
                    group.cancelAll()
                    return first
                }
                if let shareUrl = resolvedShareUrl {
                    await UIApplication.shared.open(shareUrl)
                    return
                }
            }
            if let musicRoot = URL(string: "music://") {
                await UIApplication.shared.open(musicRoot)
            }
            return
        }

        if let url = URL(string: openUrl) {
            await UIApplication.shared.open(url)
        }
    }

    private func authorizeTidalViaWebSession(clientId: String) async -> OAuthProviderToken? {
        let redirectUri = "songflip://oauth/callback"
        let codeVerifier = OAuthPkceHelper.shared.generateCodeVerifier(length: 64)
        let codeChallenge = OAuthPkceHelper.shared.computeS256CodeChallenge(codeVerifier: codeVerifier)
        let state = OAuthPkceHelper.shared.generateStateNonce(length: 24)
        let authorizeUrlString = OAuthPkceHelper.shared.buildTidalAuthorizeUrl(
            clientId: clientId,
            redirectUri: redirectUri,
            codeChallenge: codeChallenge,
            state: state
        )
        guard let authorizeUrl = URL(string: authorizeUrlString) else { return nil }

        let callbackUrl: URL? = await withCheckedContinuation { continuation in
            let session = ASWebAuthenticationSession(
                url: authorizeUrl,
                callbackURLScheme: "songflip"
            ) { url, _ in
                self.activeWebAuthSession = nil
                continuation.resume(returning: url)
            }
            session.presentationContextProvider = self
            session.prefersEphemeralWebBrowserSession = false
            self.activeWebAuthSession = session
            if !session.start() {
                self.activeWebAuthSession = nil
                continuation.resume(returning: nil)
            }
        }

        guard let cbUrl = callbackUrl,
              let components = URLComponents(url: cbUrl, resolvingAgainstBaseURL: false),
              let items = components.queryItems else {
            return nil
        }

        let paramMap = Dictionary(items.map { ($0.name, $0.value ?? "") }, uniquingKeysWith: { _, new in new })
        guard paramMap["state"] == state,
              paramMap["error"] == nil,
              let code = paramMap["code"], !code.isEmpty else {
            return nil
        }

        guard let exchanged = try? await PlaylistLibraryWriter.companion.shared.exchangeTidalCodeForToken(
            clientId: clientId,
            code: code,
            redirectUri: redirectUri,
            codeVerifier: codeVerifier
        ) else {
            return nil
        }

        ProManager.shared.saveConnectedMusicToken(providerKey: "tidal", token: exchanged)
        return exchanged
    }

    func presentationAnchor(for session: ASWebAuthenticationSession) -> ASPresentationAnchor {
        let scenes = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }
        return scenes.flatMap { $0.windows }.first { $0.isKeyWindow }
            ?? scenes.first?.windows.first
            ?? ASPresentationAnchor()
    }
}
