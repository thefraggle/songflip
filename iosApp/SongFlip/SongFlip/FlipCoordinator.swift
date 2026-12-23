import Foundation
import Security
import UIKit
import SongFlipKit

/// Shared Keychain storage across the main app and Share Extension (#278).
/// Migrates legacy plaintext values out of App Group UserDefaults on first read.
enum SharedKeychainStore {
    static let service = "de.goork.songflip.shared"
    static let accountProAuthToken = "pro_auth_token"
    static let accountCustomApiToken = "custom_api_token"
    static let accountCachedProState = "pro_cached_state_v1"

    private struct CachedProPayload: Codable {
        let isPro: Bool
        let proType: String
        let expMs: Int64
    }

    private static var accessGroup: String? {
        guard let prefix = Bundle.main.infoDictionary?["AppIdentifierPrefix"] as? String,
              !prefix.isEmpty,
              !prefix.hasPrefix("$(") else {
            return nil
        }
        return "\(prefix)group.de.goork.songflip"
    }

    static func readString(account: String) -> String? {
        if let group = accessGroup, let val = readString(account: account, group: group) {
            return val
        }
        return readString(account: account, group: nil)
    }

    private static func readString(account: String, group: String?) -> String? {
        var query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: account,
            kSecReturnData as String: true,
            kSecMatchLimit as String: kSecMatchLimitOne
        ]
        if let group = group {
            query[kSecAttrAccessGroup as String] = group
        }
        var dataRef: AnyObject?
        let status = SecItemCopyMatching(query as CFDictionary, &dataRef)
        guard status == errSecSuccess,
              let data = dataRef as? Data,
              let str = String(data: data, encoding: .utf8),
              !str.isEmpty else {
            return nil
        }
        return str
    }

    static func writeString(account: String, value: String?) {
        if let group = accessGroup {
            let status = writeString(account: account, value: value, group: group)
            if status == errSecSuccess || value == nil || value?.isEmpty == true {
                return
            }
        }
        _ = writeString(account: account, value: value, group: nil)
    }

    @discardableResult
    private static func writeString(account: String, value: String?, group: String?) -> OSStatus {
        var deleteQuery: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: account
        ]
        if let group = group {
            deleteQuery[kSecAttrAccessGroup as String] = group
        }
        SecItemDelete(deleteQuery as CFDictionary)

        guard let value = value, !value.isEmpty, let data = value.data(using: .utf8) else {
            return errSecSuccess
        }
        var addQuery: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: account,
            kSecValueData as String: data,
            kSecAttrAccessible as String: kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
        ]
        if let group = group {
            addQuery[kSecAttrAccessGroup as String] = group
        }
        return SecItemAdd(addQuery as CFDictionary, nil)
    }

    static func readOrMigrateString(account: String, legacyDefaults: UserDefaults, legacyKey: String) -> String {
        if let kc = readString(account: account) {
            if legacyDefaults.object(forKey: legacyKey) != nil {
                legacyDefaults.removeObject(forKey: legacyKey)
            }
            return kc
        }
        let legacy = legacyDefaults.string(forKey: legacyKey) ?? ""
        if !legacy.isEmpty {
            writeString(account: account, value: legacy)
            legacyDefaults.removeObject(forKey: legacyKey)
        }
        return legacy
    }

    static func writeVerifiedProState(isPro: Bool, proType: String?, expMs: Int64, legacyDefaults: UserDefaults) {
        let payload = CachedProPayload(isPro: isPro, proType: proType ?? "", expMs: expMs)
        if let data = try? JSONEncoder().encode(payload),
           let json = String(data: data, encoding: .utf8) {
            writeString(account: accountCachedProState, value: json)
        }
        legacyDefaults.removeObject(forKey: "is_pro_cached")
        legacyDefaults.removeObject(forKey: "pro_cache_type")
        legacyDefaults.removeObject(forKey: "pro_cache_exp")
    }

    static func isProActive(legacyDefaults: UserDefaults) -> Bool {
        if let json = readString(account: accountCachedProState),
           let data = json.data(using: .utf8),
           let payload = try? JSONDecoder().decode(CachedProPayload.self, from: data) {
            guard payload.isPro else { return false }
            if payload.expMs > 0 {
                let nowMs = Int64(Date().timeIntervalSince1970 * 1000)
                if nowMs > (payload.expMs + 15 * 60 * 1000) {
                    return false
                }
            }
            return true
        }

        // One-time migration from legacy plaintext App Group UserDefaults
        let legacyIsPro = legacyDefaults.bool(forKey: "is_pro_cached")
        let legacyType = legacyDefaults.string(forKey: "pro_cache_type")
        let legacyExpMs = legacyDefaults.object(forKey: "pro_cache_exp") as? Int64
            ?? (legacyDefaults.object(forKey: "pro_cache_exp") as? NSNumber)?.int64Value
            ?? 0
        if legacyDefaults.object(forKey: "is_pro_cached") != nil {
            writeVerifiedProState(isPro: legacyIsPro, proType: legacyType, expMs: legacyExpMs, legacyDefaults: legacyDefaults)
        }
        guard legacyIsPro else { return false }
        if legacyExpMs > 0 {
            let nowMs = Int64(Date().timeIntervalSince1970 * 1000)
            if nowMs > (legacyExpMs + 15 * 60 * 1000) {
                return false
            }
        }
        return true
    }
}

enum FlipAction {
    case openResolved(
        targetUrl: String,
        nativeAppUri: String?,
        platformKey: String,
        title: String?,
        artist: String?,
        isAlbum: Bool,
        isSearchFallback: Bool,
        isCacheHit: Bool,
        thumbnailUrl: String?
    )
    case openPodcast(
        targetUrl: String,
        nativeAppUri: String?,
        isDeepSearch: Bool
    )
    case showPlaylistNotice(
        originalUrl: String
    )
    case showPodcastNotice(
        originalUrl: String,
        isAudiobook: Bool
    )
    case preRelease(
        targetUrl: String,
        originalUrl: String,
        title: String?
    )
    case unsupportedEntity(
        originalUrl: String,
        entityType: String
    )
    case failure(
        reason: String,
        errorReason: String,
        errorDetail: String?
    )
}

protocol FlipEnginePort {
    func resolveTargetUrl(
        inputUrl: String,
        targetPlatformKey: String,
        customApiUrl: String,
        customApiToken: String,
        isPro: Bool,
        authToken: String,
        isPrefetch: Bool,
        forceRefresh: Bool,
        audiophileMode: Bool
    ) async throws -> ResolutionResult
}

extension SongLinkEngine: FlipEnginePort {}

protocol FlipAnalyticsPort {
    func ensureInitialized()
    func track(action: FlipAction, inputUrl: String, targetPlatform: String, errorDetail: String?)
}

struct DefaultFlipAnalyticsAdapter: FlipAnalyticsPort {
    func ensureInitialized() {
        if AptabaseClient.shared.isInitialized { return }
        let isDebug: Bool = {
            #if DEBUG
            return true
            #else
            return Bundle.main.appStoreReceiptURL?.lastPathComponent == "sandboxReceipt"
            #endif
        }()
        let appVersion = Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "unknown"
        let buildNumber = Bundle.main.infoDictionary?["CFBundleVersion"] as? String ?? "0"
        let osVersion = UIDevice.current.systemVersion
        let locale = Locale.current.identifier
        let aptabaseKey = Bundle.main.infoDictionary?["APTABASE_APP_KEY"] as? String ?? ""
        let rawHost = (Bundle.main.infoDictionary?["APTABASE_HOST"] as? String)?
            .trimmingCharacters(in: .whitespacesAndNewlines)
            .replacingOccurrences(of: "\\/", with: "/") ?? ""
        let aptabaseHost: String
        if rawHost.hasPrefix("https://") || rawHost.hasPrefix("http://") {
            aptabaseHost = rawHost
        } else if rawHost == "https:" || rawHost == "http:" || rawHost.hasPrefix("$(") || rawHost.isEmpty {
            aptabaseHost = "https://api.aptabase.com"
        } else {
            aptabaseHost = rawHost
        }

        let sharedDefaults = UserDefaults(suiteName: "group.de.goork.songflip") ?? .standard
        let telemetryOptIn = sharedDefaults.object(forKey: "telemetry_enabled") as? Bool ?? true
        AptabaseClient.shared.setEnabled(enabled: telemetryOptIn)

        AptabaseClient.shared.doInit(
            appKey: aptabaseKey,
            host: aptabaseHost,
            osName: "iOS",
            osVersion: osVersion,
            locale: locale,
            appVersion: appVersion,
            appBuildNumber: buildNumber,
            isDebug: isDebug
        )
    }

    func track(action: FlipAction, inputUrl: String, targetPlatform: String, errorDetail: String?) {
        FlipCoordinator.trackAction(action, inputUrl: inputUrl, targetPlatform: targetPlatform, errorDetail: errorDetail)
    }
}

struct FlipExecutionRequest {
    let inputUrl: String
    var targetPlatformOverride: String? = nil
    var customApiUrlOverride: String? = nil
    var customApiTokenOverride: String? = nil
    var isProOverride: Bool? = nil
    var authTokenOverride: String? = nil
    var audiophileModeOverride: Bool? = nil
}

struct FlipExecutionOutcome {
    let action: FlipAction
    let targetPlatform: String
    let primaryUrl: URL?
    let fallbackUrl: URL?
}

final class FlipCoordinator {
    static let shared = FlipCoordinator()
    // Controlled via Info.plist / Config.xcconfig (IOS_PURCHASES_ENABLED, default YES; set NO via build-ios.yml free_first_no_iap)
    static var purchasesEnabled: Bool {
        let raw = (Bundle.main.infoDictionary?["IOS_PURCHASES_ENABLED"] as? String)?
            .trimmingCharacters(in: .whitespacesAndNewlines)
            .lowercased() ?? "yes"
        if raw == "no" || raw == "false" || raw == "0" {
            return false
        }
        return true
    }

    private let engine: FlipEnginePort
    private let defaults: UserDefaults
    private let analytics: FlipAnalyticsPort

    init(
        engine: FlipEnginePort = SongLinkEngine.shared,
        defaults: UserDefaults = UserDefaults(suiteName: "group.de.goork.songflip") ?? .standard,
        analytics: FlipAnalyticsPort = DefaultFlipAnalyticsAdapter()
    ) {
        self.engine = engine
        self.defaults = defaults
        self.analytics = analytics
    }

    private static func ensureBackendConfigured() {
        if !EngineConfig.shared.backendCacheBaseUrl.isEmpty || !EngineConfig.shared.backendWebBaseUrl.isEmpty {
            return
        }
        let info = Bundle.main.infoDictionary
        let rawCache = (info?["SONGFLIP_BACKEND_CACHE_URL"] as? String)?
            .trimmingCharacters(in: .whitespacesAndNewlines)
            .replacingOccurrences(of: "\\/", with: "/") ?? ""
        let rawWeb = (info?["SONGFLIP_BACKEND_WEB_URL"] as? String)?
            .trimmingCharacters(in: .whitespacesAndNewlines)
            .replacingOccurrences(of: "\\/", with: "/") ?? ""
        let cacheUrl = (rawCache.hasPrefix("https://") || rawCache.hasPrefix("http://")) && !rawCache.hasPrefix("$(") ? rawCache : ""
        let webUrl = (rawWeb.hasPrefix("https://") || rawWeb.hasPrefix("http://")) && !rawWeb.hasPrefix("$(") ? rawWeb : ""
        EngineConfig.shared.configureBackend(cacheBaseUrl: cacheUrl, webBaseUrl: webUrl)
    }

    private static let supportedTargetPlatforms: Set<String> = [
        "youtubeMusic", "appleMusic", "spotify", "deezer", "tidal",
        "amazonMusic", "soundcloud", "bandcamp", "qobuz", "beatport",
        "audiomack", "idagio", "anghami", "pocketCasts", "youtube"
    ]

    private static func isProActiveInDefaults(_ defaults: UserDefaults) -> Bool {
        return SharedKeychainStore.isProActive(legacyDefaults: defaults)
    }

    func executeFlip(_ request: FlipExecutionRequest) async -> FlipExecutionOutcome {
        Self.ensureBackendConfigured()
        analytics.ensureInitialized()

        let rawTarget = request.targetPlatformOverride ?? defaults.string(forKey: "target_platform") ?? "appleMusic"
        let targetPlatform = Self.supportedTargetPlatforms.contains(rawTarget) ? rawTarget : "appleMusic"
        let customUrl = request.customApiUrlOverride ?? defaults.string(forKey: "custom_api_url") ?? ""
        let customToken = request.customApiTokenOverride ?? SharedKeychainStore.readOrMigrateString(
            account: SharedKeychainStore.accountCustomApiToken,
            legacyDefaults: defaults,
            legacyKey: "custom_api_token"
        )
        let isPro = request.isProOverride ?? Self.isProActiveInDefaults(defaults)
        let authToken = request.authTokenOverride ?? (isPro ? SharedKeychainStore.readOrMigrateString(
            account: SharedKeychainStore.accountProAuthToken,
            legacyDefaults: defaults,
            legacyKey: "pro_auth_token"
        ) : "")
        let audiophileMode = request.audiophileModeOverride ?? (isPro && defaults.bool(forKey: "audiophile_mode"))

        let result: ResolutionResult
        var bridgeErrorDetail: String? = nil
        do {
            result = try await engine.resolveTargetUrl(
                inputUrl: request.inputUrl,
                targetPlatformKey: targetPlatform,
                customApiUrl: customUrl,
                customApiToken: customToken,
                isPro: isPro,
                authToken: authToken,
                isPrefetch: false,
                forceRefresh: false,
                audiophileMode: audiophileMode
            )
        } catch {
            let errInfo = Self.mapError(error)
            bridgeErrorDetail = errInfo.detail
            result = ResolutionResult.Error(message: errInfo.reason, isUnsupported: false, errorReason: errInfo.errorReason)
        }

        let action = Self.resolveAction(result: result, targetPlatform: targetPlatform)
        analytics.track(action: action, inputUrl: request.inputUrl, targetPlatform: targetPlatform, errorDetail: bridgeErrorDetail)

        var primaryUrl: URL? = nil
        var fallbackUrl: URL? = nil
        if case .openResolved(let targetUrl, let nativeAppUri, let platformKey, let title, let artist, _, _, _, _) = action {
            Self.incrementSuccessfulFlipCount(defaults: defaults)
            let urls = Self.computeLaunchUrls(
                targetUrl: targetUrl,
                nativeAppUri: nativeAppUri,
                platformKey: platformKey,
                title: title,
                artist: artist,
                defaults: defaults
            )
            primaryUrl = urls.primaryUrl
            fallbackUrl = urls.fallbackUrl
        }

        return FlipExecutionOutcome(
            action: action,
            targetPlatform: targetPlatform,
            primaryUrl: primaryUrl,
            fallbackUrl: fallbackUrl
        )
    }

    /// Normalizes Swift/ObjC Error into structured error reasons matching KMP engine contract
    static func mapError(_ error: Error) -> (reason: String, errorReason: String, detail: String) {
        let nsError = error as NSError
        let errorReason: String
        if nsError.domain == NSURLErrorDomain {
            switch nsError.code {
            case NSURLErrorTimedOut:
                errorReason = "timeout"
            case NSURLErrorCannotConnectToHost, NSURLErrorNetworkConnectionLost, NSURLErrorNotConnectedToInternet:
                errorReason = "io_error"
            default:
                errorReason = "network_error"
            }
        } else {
            errorReason = "engine_error"
        }
        return (error.localizedDescription, errorReason, error.localizedDescription)
    }

    /// Maps a ResolutionResult into a strongly typed FlipAction
    static func resolveAction(result: ResolutionResult, targetPlatform: String) -> FlipAction {
        if let success = result as? ResolutionResult.Success {
            return .openResolved(
                targetUrl: success.targetUrl,
                nativeAppUri: success.nativeAppUri,
                platformKey: targetPlatform,
                title: success.title,
                artist: success.artist,
                isAlbum: success.isAlbum,
                isSearchFallback: success.isSearchFallback,
                isCacheHit: success.isCacheHit,
                thumbnailUrl: success.thumbnailUrl
            )
        } else if let podcast = result as? ResolutionResult.Podcast {
            return .openPodcast(
                targetUrl: podcast.targetUrl,
                nativeAppUri: podcast.nativeAppUri,
                isDeepSearch: podcast.isDeepSearch
            )
        } else if let playlist = result as? ResolutionResult.Playlist {
            return .showPlaylistNotice(originalUrl: playlist.originalUrl)
        } else if let podcastOrAudiobook = result as? ResolutionResult.PodcastOrAudiobook {
            return .showPodcastNotice(
                originalUrl: podcastOrAudiobook.originalUrl,
                isAudiobook: podcastOrAudiobook.isAudiobook
            )
        } else if let preRelease = result as? ResolutionResult.PreRelease {
            return .preRelease(
                targetUrl: preRelease.targetSearchUrl,
                originalUrl: preRelease.originalUrl,
                title: preRelease.title
            )
        } else if let unsupported = result as? ResolutionResult.UnsupportedEntity {
            return .unsupportedEntity(
                originalUrl: unsupported.originalUrl,
                entityType: unsupported.entityType
            )
        } else {
            let err = result as? ResolutionResult.Error
            let reason = err?.message ?? "unknown_error"
            let errorReason = err?.errorReason ?? "no_match_found"
            return .failure(reason: reason, errorReason: errorReason, errorDetail: nil)
        }
    }

    /// Centralized Aptabase telemetry tracking for all flip outcomes
    static func trackAction(
        _ action: FlipAction,
        inputUrl: String,
        targetPlatform: String,
        errorDetail: String? = nil
    ) {
        let srcKey = UrlUtils.shared.detectPlatform(url: inputUrl)?.key ?? "unknown"
        let srcDomain = UrlUtils.shared.extractDomain(url: inputUrl)

        switch action {
        case .openResolved(_, _, _, _, _, let isAlbum, let isSearchFallback, let isCacheHit, _):
            AptabaseClient.shared.trackLinkFlipped(
                target: targetPlatform,
                isAlbum: isAlbum,
                isSearch: isSearchFallback,
                source: srcKey,
                cacheHit: KotlinBoolean(bool: isCacheHit)
            )

        case .openPodcast(_, _, let isDeepSearch):
            AptabaseClient.shared.trackPodcastFlipped(
                source: srcKey,
                target: targetPlatform,
                isDeepSearch: isDeepSearch
            )

        case .showPlaylistNotice:
            AptabaseClient.shared.trackPlaylistRouted(target: targetPlatform)

        case .showPodcastNotice(_, let isAudiobook):
            if isAudiobook {
                AptabaseClient.shared.trackAudiobookIntercepted(target: targetPlatform)
            } else {
                AptabaseClient.shared.trackPodcastIntercepted(target: targetPlatform)
            }

        case .preRelease:
            AptabaseClient.shared.trackLinkFlipped(
                target: targetPlatform,
                isAlbum: true,
                isSearch: true,
                source: srcKey,
                cacheHit: KotlinBoolean(bool: false)
            )

        case .unsupportedEntity(_, let entityType):
            AptabaseClient.shared.trackUnsupportedEntityIntercepted(
                target: targetPlatform,
                entityType: entityType,
                sourceDomain: srcDomain
            )

        case .failure(let reason, let errorReason, let detail):
            AptabaseClient.shared.trackLinkFlipFailed(
                target: targetPlatform,
                reason: reason,
                sourceDomain: srcDomain,
                sourcePlatform: srcKey,
                errorReason: errorReason,
                errorDetail: detail ?? errorDetail
            )
        }
    }

    /// Computes the primary and fallback launch URLs taking alternative player preferences into account
    static func computeLaunchUrls(
        targetUrl: String,
        nativeAppUri: String?,
        platformKey: String,
        title: String?,
        artist: String?,
        defaults: UserDefaults = UserDefaults(suiteName: "group.de.goork.songflip") ?? .standard
    ) -> (primaryUrl: URL?, fallbackUrl: URL?) {
        let cleanKey = platformKey.components(separatedBy: "_").first ?? platformKey
        let webFallbackStr = UrlUtils.shared.toWebFallbackUrl(rawUrl: targetUrl, targetPlatformKey: cleanKey)
        let fallbackUrl = URL(string: webFallbackStr) ?? URL(string: targetUrl)

        var primaryStr = nativeAppUri ?? UrlUtils.shared.toNativeAppUri(url: targetUrl, platformKey: cleanKey)
        if let preferredClient = defaults.string(forKey: "preferred_player_\(cleanKey)"), !preferredClient.isEmpty {
            if let customUri = UrlUtils.shared.toAlternativeClientUri(
                url: targetUrl,
                platformKey: cleanKey,
                clientId: preferredClient,
                title: title,
                artist: artist
            ) {
                primaryStr = customUri
            }
        }

        let primaryUrl = URL(string: primaryStr)
        return (primaryUrl: primaryUrl, fallbackUrl: fallbackUrl)
    }

    static func incrementSuccessfulFlipCount(
        defaults: UserDefaults = UserDefaults(suiteName: "group.de.goork.songflip") ?? .standard
    ) {
        let installKey = "first_install_timestamp"
        if defaults.double(forKey: installKey) == 0 {
            defaults.set(Date().timeIntervalSince1970 * 1000, forKey: installKey)
        }
        let key = "successful_flip_count"
        let current = defaults.integer(forKey: key)
        defaults.set(current + 1, forKey: key)
    }

    func warmupUniversalShare(rawUrl: String, authToken: String) async {
        Self.ensureBackendConfigured()
        let trimmed = rawUrl.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return }

        let canonical: String
        if UrlUtils.shared.isShortLinkDomain(url: trimmed) {
            canonical = (try? await SongLinkEngine.shared.resolveCanonicalUrl(url: trimmed)) ?? trimmed
        } else {
            canonical = trimmed
        }
        guard !canonical.isEmpty, !UrlUtils.shared.isSearchUrl(url: canonical) else { return }

        let configuredBase = EngineConfig.shared.backendCacheBaseUrl
        let cacheBase = configuredBase.isEmpty ? "https://cache.songflip.link" : configuredBase

        if !authToken.isEmpty,
           let encoded = canonical.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed),
           let resolveUrl = URL(string: "\(cacheBase)/resolve?url=\(encoded)&platform=universal") {
            var request = URLRequest(url: resolveUrl)
            request.httpMethod = "GET"
            request.setValue("Bearer \(authToken)", forHTTPHeaderField: "Authorization")
            request.setValue("application/json", forHTTPHeaderField: "Accept")
            request.timeoutInterval = 10.0
            if let (_, response) = try? await URLSession.shared.data(for: request),
               let http = response as? HTTPURLResponse,
               (200...299).contains(http.statusCode) {
                return
            }
        }

        guard let ingestUrl = URL(string: "\(cacheBase)/ingest"),
              let body = try? JSONSerialization.data(withJSONObject: ["originalUrl": canonical]) else {
            return
        }
        var ingestReq = URLRequest(url: ingestUrl)
        ingestReq.httpMethod = "POST"
        ingestReq.setValue("application/json", forHTTPHeaderField: "Content-Type")
        ingestReq.setValue("songflip-app", forHTTPHeaderField: "x-web-client")
        ingestReq.setValue(EngineConfig.shared.APP_VERSION, forHTTPHeaderField: "x-app-version")
        ingestReq.httpBody = body
        ingestReq.timeoutInterval = 10.0
        _ = try? await URLSession.shared.data(for: ingestReq)
    }
}
