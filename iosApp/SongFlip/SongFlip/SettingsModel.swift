import SwiftUI
import Combine
import SongFlipKit

struct LanguageOption: Identifiable, Hashable {
    let code: String
    let name: String
    let flag: String
    var id: String { code }
}

enum PlatformChoice: String, CaseIterable, Identifiable {
    case youtubeMusic = "youtubeMusic"
    case appleMusic = "appleMusic"
    case spotify = "spotify"
    case tidal = "tidal"
    case deezer = "deezer"
    case amazonMusic = "amazonMusic"
    case soundcloud = "soundcloud"
    case qobuz = "qobuz"
    case audiomack = "audiomack"
    case idagio = "idagio"
    case anghami = "anghami"

    var id: String { rawValue }

    var displayName: String {
        switch self {
        case .youtubeMusic: return "YouTube Music"
        case .appleMusic: return "Apple Music"
        case .spotify: return "Spotify"
        case .tidal: return "Tidal"
        case .deezer: return "Deezer"
        case .amazonMusic: return "Amazon Music"
        case .soundcloud: return "SoundCloud"
        case .qobuz: return "Qobuz"
        case .audiomack: return "Audiomack"
        case .idagio: return "Idagio"
        case .anghami: return "Anghami"
        }
    }

    var iconAssetName: String {
        switch self {
        case .youtubeMusic: return "ic_youtube_music"
        case .appleMusic: return "ic_apple_music"
        case .spotify: return "ic_spotify"
        case .tidal: return "ic_tidal"
        case .deezer: return "ic_deezer"
        case .amazonMusic: return "ic_amazon_music"
        case .soundcloud: return "ic_soundcloud"
        case .qobuz: return "ic_qobuz"
        case .audiomack: return "ic_audiomack"
        case .idagio: return "ic_idagio"
        case .anghami: return "ic_anghami"
        }
    }

    var probeScheme: String {
        switch self {
        case .youtubeMusic: return "youtubemusic://"
        case .appleMusic: return "music://"
        case .spotify: return "spotify://"
        case .tidal: return "tidal://"
        case .deezer: return "deezer://"
        case .amazonMusic: return "amznmp3://"
        case .soundcloud: return "soundcloud://"
        case .qobuz: return "qobuz://"
        case .audiomack: return "audiomack://"
        case .idagio: return "idagio://"
        case .anghami: return "anghami://"
        }
    }

    var iconName: String {
        switch self {
        case .youtubeMusic: return "play.circle.fill"
        case .appleMusic: return "music.note"
        case .spotify: return "dot.radiowaves.left.and.right"
        case .tidal: return "waveform"
        case .deezer: return "music.quarternote.3"
        case .amazonMusic: return "cart.fill"
        case .soundcloud: return "cloud.fill"
        case .qobuz: return "waveform.circle.fill"
        case .audiomack: return "waveform.and.mic"
        case .idagio: return "tuningfork"
        case .anghami: return "waveform.path"
        }
    }

    var brandColor: Color {
        switch self {
        case .youtubeMusic: return Color(red: 1.0, green: 0.0, blue: 0.0)
        case .appleMusic: return Color(red: 0.99, green: 0.24, blue: 0.27)
        case .spotify: return Color(red: 0.11, green: 0.73, blue: 0.33)
        case .tidal: return Color(red: 0.0, green: 0.85, blue: 0.9)
        case .deezer: return Color(red: 0.64, green: 0.22, blue: 1.0)
        case .amazonMusic: return Color(red: 0.15, green: 0.82, blue: 0.85)
        case .soundcloud: return Color(red: 1.0, green: 0.33, blue: 0.0)
        case .qobuz: return Color(red: 0.0, green: 0.45, blue: 0.82)
        case .audiomack: return Color(red: 1.0, green: 0.635, blue: 0.0)
        case .idagio: return Color(red: 0.106, green: 0.212, blue: 0.365)
        case .anghami: return Color(red: 121/255, green: 36/255, blue: 130/255)
        }
    }
}

struct IosAlternativePlayer: Identifiable, Hashable {
    let id: String
    let appName: String
    let platformKey: String
    let probeScheme: String

    static let allCandidates: [IosAlternativePlayer] = [
        IosAlternativePlayer(id: "demus", appName: "Demus", platformKey: "youtubeMusic", probeScheme: "demus://"),
        IosAlternativePlayer(id: "yattee", appName: "Yattee", platformKey: "youtubeMusic", probeScheme: "yattee://"),
        IosAlternativePlayer(id: "marvispro", appName: "Marvis Pro", platformKey: "appleMusic", probeScheme: "marvispro://"),
        IosAlternativePlayer(id: "soor", appName: "Soor", platformKey: "appleMusic", probeScheme: "soor://"),
        IosAlternativePlayer(id: "joitunes", appName: "Joi Tunes", platformKey: "appleMusic", probeScheme: "joitunes://")
    ]
}

func platformColor(for key: String) -> Color {
    let clean = key.lowercased()
        .replacingOccurrences(of: "_playlist", with: "")
        .replacingOccurrences(of: "_search", with: "")
        .replacingOccurrences(of: "_artist", with: "")
        .replacingOccurrences(of: "_fallback", with: "")
    switch clean {
    case "spotify": return Color(red: 0.11, green: 0.73, blue: 0.33)
    case "applemusic", "apple": return Color(red: 0.99, green: 0.24, blue: 0.27)
    case "youtubemusic", "youtube": return Color(red: 1.0, green: 0.0, blue: 0.0)
    case "deezer": return Color(red: 0.64, green: 0.22, blue: 1.0)
    case "tidal": return Color(red: 0.0, green: 0.9, blue: 0.9)
    case "amazonmusic", "amazon": return Color(red: 0.15, green: 0.82, blue: 0.85)
    case "soundcloud": return Color(red: 1.0, green: 0.33, blue: 0.0)
    case "bandcamp": return Color(red: 0.11, green: 0.63, blue: 0.76)
    case "qobuz": return Color(red: 0.0, green: 0.45, blue: 0.82)
    case "beatport": return Color(red: 0.0, green: 0.85, blue: 0.5)
    case "audiomack": return Color(red: 1.0, green: 0.635, blue: 0.0)
    case "idagio": return Color(red: 0.106, green: 0.212, blue: 0.365)
    case "anghami": return Color(red: 121/255, green: 36/255, blue: 130/255)
    default: return .green
    }
}

func platformIconAsset(for key: String) -> String? {
    let clean = key.lowercased()
        .replacingOccurrences(of: "_playlist", with: "")
        .replacingOccurrences(of: "_search", with: "")
        .replacingOccurrences(of: "_artist", with: "")
        .replacingOccurrences(of: "_fallback", with: "")
    switch clean {
    case "spotify": return "ic_spotify"
    case "applemusic", "apple": return "ic_apple_music"
    case "youtubemusic": return "ic_youtube_music"
    case "deezer": return "ic_deezer"
    case "tidal": return "ic_tidal"
    case "amazonmusic", "amazon": return "ic_amazon_music"
    case "soundcloud": return "ic_soundcloud"
    case "bandcamp": return "ic_bandcamp"
    case "qobuz": return "ic_qobuz"
    case "beatport": return "ic_beatport"
    case "audiomack": return "ic_audiomack"
    case "idagio": return "ic_idagio"
    case "anghami": return "ic_anghami"
    default: return nil
    }
}

func platformIcon(for key: String) -> String {
    let clean = key.lowercased()
        .replacingOccurrences(of: "_playlist", with: "")
        .replacingOccurrences(of: "_search", with: "")
        .replacingOccurrences(of: "_artist", with: "")
        .replacingOccurrences(of: "_fallback", with: "")
    switch clean {
    case "spotify": return "dot.radiowaves.left.and.right"
    case "applemusic", "apple": return "music.note"
    case "youtubemusic": return "play.circle.fill"
    case "youtube": return "play.rectangle.fill"
    case "deezer": return "music.quarternote.3"
    case "tidal": return "waveform"
    case "amazonmusic", "amazon": return "cart.fill"
    case "soundcloud": return "cloud.fill"
    case "bandcamp": return "opticaldisc"
    case "qobuz": return "waveform.circle.fill"
    case "beatport": return "headphones"
    case "audiomack": return "waveform.and.mic"
    case "idagio": return "tuningfork"
    case "anghami": return "waveform.path"
    default: return "music.note.list"
    }
}

func detectSourcePlatformName(url: String, lang: String = LocalizationManager.currentLanguage()) -> String {
    if let platform = UrlUtils.shared.detectPlatform(url: url) {
        return platform.displayName
    }
    let lower = url.lowercased()
    if lower.contains("anghami.com") {
        return "Anghami"
    }
    if lower.contains("last.fm") {
        return "Last.fm"
    }
    if lower.contains("song.link") || lower.contains("album.link") || lower.contains("odesli.co") {
        return LocalizationManager.string(for: "platform_label_universal", lang: lang)
    }
    return LocalizationManager.string(for: "platform_label_unknown", lang: lang)
}

class SettingsModel: ObservableObject {
    static let appGroupId = "group.de.goork.songflip"

    private var defaults: UserDefaults {
        UserDefaults(suiteName: Self.appGroupId) ?? UserDefaults.standard
    }

    static let supportedLanguages: [LanguageOption] = [
        LanguageOption(code: "de", name: "Deutsch", flag: "🇩🇪"),
        LanguageOption(code: "en", name: "English", flag: "🇬🇧"),
        LanguageOption(code: "da", name: "Dansk", flag: "🇩🇰"),
        LanguageOption(code: "nb", name: "Norsk", flag: "🇳🇴"),
        LanguageOption(code: "sv", name: "Svenska", flag: "🇸🇪"),
        LanguageOption(code: "nl", name: "Nederlands", flag: "🇳🇱"),
        LanguageOption(code: "fr", name: "Français", flag: "🇫🇷"),
        LanguageOption(code: "es", name: "Español", flag: "🇪🇸"),
        LanguageOption(code: "it", name: "Italiano", flag: "🇮🇹"),
        LanguageOption(code: "pt", name: "Português", flag: "🇵🇹"),
        LanguageOption(code: "pl", name: "Polski", flag: "🇵🇱"),
        LanguageOption(code: "ru", name: "Русский", flag: "🇷🇺"),
        LanguageOption(code: "tr", name: "Türkçe", flag: "🇹🇷"),
        LanguageOption(code: "uk", name: "Українська", flag: "🇺🇦"),
        LanguageOption(code: "ja", name: "日本語", flag: "🇯🇵"),
        LanguageOption(code: "ko", name: "한국어", flag: "🇰🇷"),
        LanguageOption(code: "zh", name: "简体中文", flag: "🇨🇳"),
        LanguageOption(code: "zh-Hant", name: "繁體中文", flag: "🇹🇼"),
        LanguageOption(code: "id", name: "Bahasa Indonesia", flag: "🇮🇩"),
        LanguageOption(code: "vi", name: "Tiếng Việt", flag: "🇻🇳"),
        LanguageOption(code: "bn", name: "বাংলা", flag: "🇧🇩"),
        LanguageOption(code: "hi", name: "हिन्दी", flag: "🇮🇳"),
        LanguageOption(code: "mr", name: "मराठी", flag: "🇮🇳"),
        LanguageOption(code: "cs", name: "Čeština", flag: "🇨🇿"),
        LanguageOption(code: "el", name: "Ελληνικά", flag: "🇬🇷"),
        LanguageOption(code: "fi", name: "Suomi", flag: "🇫🇮"),
        LanguageOption(code: "hu", name: "Magyar", flag: "🇭🇺"),
        LanguageOption(code: "ro", name: "Română", flag: "🇷🇴"),
        LanguageOption(code: "th", name: "ไทย", flag: "🇹🇭"),
        LanguageOption(code: "ar", name: "العربية", flag: "🇸🇦")
    ]

    @Published var targetPlatform: String {
        didSet { defaults.set(targetPlatform, forKey: "target_platform") }
    }
    @Published var autoClipboardDetect: Bool {
        didSet { defaults.set(autoClipboardDetect, forKey: "auto_clipboard_detect") }
    }
    @Published var telemetryEnabled: Bool {
        didSet {
            defaults.set(telemetryEnabled, forKey: "telemetry_enabled")
            AptabaseClient.shared.setEnabled(enabled: telemetryEnabled)
        }
    }
    @Published var askEveryTime: Bool {
        didSet { defaults.set(askEveryTime, forKey: "ask_every_time") }
    }
    @Published var quickPickerPlatforms: Set<String> {
        didSet {
            let ordered = PlatformChoice.allCases.map(\.rawValue).filter { quickPickerPlatforms.contains($0) }
            defaults.set(ordered.joined(separator: ","), forKey: "quick_picker_platforms")
        }
    }

    static func resolveQuickPickerChoices(from defaults: UserDefaults) -> [PlatformChoice] {
        guard let rawCsv = defaults.string(forKey: "quick_picker_platforms"), !rawCsv.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else {
            return PlatformChoice.allCases
        }
        let validSet = Set(rawCsv.split(separator: ",").map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }.filter { !$0.isEmpty })
        let filtered = PlatformChoice.allCases.filter { validSet.contains($0.rawValue) }
        return filtered.count >= 2 ? filtered : PlatformChoice.allCases
    }

    var enabledQuickPickerChoices: [PlatformChoice] {
        let filtered = PlatformChoice.allCases.filter { quickPickerPlatforms.contains($0.rawValue) }
        return filtered.count >= 2 ? filtered : PlatformChoice.allCases
    }

    func toggleQuickPickerPlatform(_ key: String) {
        guard PlatformChoice(rawValue: key) != nil else { return }
        if quickPickerPlatforms.contains(key) {
            if quickPickerPlatforms.count > 2 {
                quickPickerPlatforms.remove(key)
            }
        } else {
            quickPickerPlatforms.insert(key)
        }
    }
    @Published var audiophileMode: Bool {
        didSet { defaults.set(audiophileMode, forKey: "audiophile_mode") }
    }
    @Published var selectedLanguage: String {
        didSet { defaults.set(selectedLanguage, forKey: "app_language") }
    }
    @Published var themeMode: String {
        didSet { defaults.set(themeMode, forKey: "theme_mode") }
    }
    @Published var customApiUrl: String {
        didSet { defaults.set(customApiUrl, forKey: "custom_api_url") }
    }
    @Published var customApiToken: String {
        didSet {
            SharedKeychainStore.writeString(account: SharedKeychainStore.accountCustomApiToken, value: customApiToken)
            defaults.removeObject(forKey: "custom_api_token")
        }
    }

    @Published var isResolving: Bool = false
    @Published var installedPlatforms: Set<String> = []

    var colorScheme: ColorScheme? {
        switch themeMode {
        case "light": return .light
        case "dark": return .dark
        default: return nil
        }
    }

    let engine = SongLinkEngine.shared

    init() {
        let storage = UserDefaults(suiteName: Self.appGroupId) ?? UserDefaults.standard
        let savedTarget = storage.string(forKey: "target_platform") ?? "appleMusic"
        let validTarget = PlatformChoice(rawValue: savedTarget) != nil ? savedTarget : "appleMusic"
        self.targetPlatform = validTarget
        if savedTarget != validTarget {
            storage.set(validTarget, forKey: "target_platform")
        }
        self.autoClipboardDetect = storage.object(forKey: "auto_clipboard_detect") as? Bool ?? true
        let initialTelemetry = storage.object(forKey: "telemetry_enabled") as? Bool ?? true
        self.telemetryEnabled = initialTelemetry
        AptabaseClient.shared.setEnabled(enabled: initialTelemetry)
        self.askEveryTime = storage.object(forKey: "ask_every_time") as? Bool ?? false
        self.quickPickerPlatforms = Set(Self.resolveQuickPickerChoices(from: storage).map(\.rawValue))
        self.audiophileMode = storage.object(forKey: "audiophile_mode") as? Bool ?? false

        let savedLang = storage.string(forKey: "app_language")
        if let savedLang = savedLang {
            self.selectedLanguage = savedLang
        } else {
            // Auto-detect system language with fallback to EN
            var detectedLang = "en"
            for preferred in Locale.preferredLanguages {
                let lower = preferred.lowercased()
                let prefix2 = String(lower.prefix(2))

                if lower.starts(with: "zh-hant") || lower.starts(with: "zh-tw") || lower.starts(with: "zh-hk") || lower.starts(with: "zh-mo") {
                    detectedLang = "zh-Hant"
                    break
                } else if lower.starts(with: "zh") {
                    detectedLang = "zh"
                    break
                } else if prefix2 == "id" || prefix2 == "in" {
                    detectedLang = "id"
                    break
                } else if prefix2 == "no" || prefix2 == "nb" || prefix2 == "nn" {
                    detectedLang = "nb"
                    break
                } else if SettingsModel.supportedLanguages.contains(where: { $0.code == prefix2 }) {
                    detectedLang = prefix2
                    break
                }
            }
            self.selectedLanguage = detectedLang
        }

        self.themeMode = storage.string(forKey: "theme_mode") ?? "dark"
        self.customApiUrl = storage.string(forKey: "custom_api_url") ?? ""
        self.customApiToken = SharedKeychainStore.readOrMigrateString(
            account: SharedKeychainStore.accountCustomApiToken,
            legacyDefaults: storage,
            legacyKey: "custom_api_token"
        )

        self.successfulFlipCount = storage.integer(forKey: Self.keySuccessfulFlipCount)
        self.lastDismissedProNudgeMilestone = storage.integer(forKey: Self.keyLastDismissedProNudgeMilestone)
        let savedInstall = storage.double(forKey: Self.keyFirstInstallTimestamp)
        if savedInstall == 0 {
            let now = Date().timeIntervalSince1970 * 1000
            storage.set(now, forKey: Self.keyFirstInstallTimestamp)
            self.firstInstallTimestamp = now
        } else {
            self.firstInstallTimestamp = savedInstall
        }
        self.lastReviewPromptTimestamp = storage.double(forKey: Self.keyLastReviewPromptTimestamp)
        self.hasShownPostFlipPaywall = storage.bool(forKey: Self.keyHasShownPostFlipPaywall)
        refreshInstalledPlatforms()
    }

    func refreshInstalledPlatforms() {
        var detected = Set<String>()
        for choice in PlatformChoice.allCases {
            if let url = URL(string: choice.probeScheme), UIApplication.shared.canOpenURL(url) {
                detected.insert(choice.rawValue)
            }
        }
        if detected != installedPlatforms {
            installedPlatforms = detected
        }
    }

    static let keySuccessfulFlipCount = "successful_flip_count"
    static let keyLastDismissedProNudgeMilestone = "last_dismissed_pro_nudge_milestone"
    static let keyFirstInstallTimestamp = "first_install_timestamp"
    static let keyLastReviewPromptTimestamp = "last_review_prompt_timestamp"
    static let keyPendingReviewTrigger = "pending_review_trigger"
    static let keyHasShownPostFlipPaywall = "has_shown_post_flip_paywall"

    @Published var successfulFlipCount: Int {
        didSet { defaults.set(successfulFlipCount, forKey: Self.keySuccessfulFlipCount) }
    }
    @Published var lastDismissedProNudgeMilestone: Int {
        didSet { defaults.set(lastDismissedProNudgeMilestone, forKey: Self.keyLastDismissedProNudgeMilestone) }
    }
    @Published var firstInstallTimestamp: Double {
        didSet { defaults.set(firstInstallTimestamp, forKey: Self.keyFirstInstallTimestamp) }
    }
    @Published var lastReviewPromptTimestamp: Double {
        didSet { defaults.set(lastReviewPromptTimestamp, forKey: Self.keyLastReviewPromptTimestamp) }
    }
    @Published var hasShownPostFlipPaywall: Bool {
        didSet { defaults.set(hasShownPostFlipPaywall, forKey: Self.keyHasShownPostFlipPaywall) }
    }

    @discardableResult
    func incrementSuccessfulFlipCount() -> Int {
        successfulFlipCount += 1
        return successfulFlipCount
    }

    func reloadSharedCounters() {
        let latest = defaults.integer(forKey: Self.keySuccessfulFlipCount)
        if latest != successfulFlipCount {
            successfulFlipCount = latest
        }
        let savedInstall = defaults.double(forKey: Self.keyFirstInstallTimestamp)
        if savedInstall > 0 && savedInstall != firstInstallTimestamp {
            firstInstallTimestamp = savedInstall
        }
    }

    func setPendingReviewTrigger(_ trigger: String) {
        let trimmed = trigger.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return }
        defaults.set(trimmed, forKey: Self.keyPendingReviewTrigger)
    }

    func consumePendingReviewTrigger() -> String? {
        guard let raw = defaults.string(forKey: Self.keyPendingReviewTrigger)?
            .trimmingCharacters(in: .whitespacesAndNewlines),
            !raw.isEmpty else {
            return nil
        }
        defaults.removeObject(forKey: Self.keyPendingReviewTrigger)
        return raw
    }

    func shouldTriggerPostFlipPaywall(isPro: Bool) -> Bool {
        !isPro && successfulFlipCount == 5 && !hasShownPostFlipPaywall
    }

    func getActiveProNudgeMilestone() -> Int {
        let flips = successfulFlipCount
        let milestone: Int
        switch flips {
        case 100...:
            milestone = (flips / 50) * 50
        case 50..<100:
            milestone = 50
        case 20..<50:
            milestone = 20
        case 5..<20:
            milestone = 5
        default:
            milestone = 0
        }
        return (milestone > 0 && lastDismissedProNudgeMilestone < milestone) ? milestone : 0
    }

    func dismissProNudgeMilestone(_ milestone: Int) {
        lastDismissedProNudgeMilestone = milestone
    }

    // MARK: - Alternative Player Selection & Unified Launch Routing (#139)

    func preferredPlayerId(for platformKey: String) -> String? {
        let cleanKey = platformKey.components(separatedBy: "_").first ?? platformKey
        let val = defaults.string(forKey: "preferred_player_\(cleanKey)")?.trimmingCharacters(in: .whitespacesAndNewlines)
        return (val?.isEmpty == false) ? val : nil
    }

    func setPreferredPlayerId(_ playerId: String?, for platformKey: String) {
        let cleanKey = platformKey.components(separatedBy: "_").first ?? platformKey
        objectWillChange.send()
        if let playerId = playerId, !playerId.isEmpty {
            defaults.set(playerId, forKey: "preferred_player_\(cleanKey)")
        } else {
            defaults.removeObject(forKey: "preferred_player_\(cleanKey)")
        }
    }

    func installedAlternativePlayers(for platformKey: String) -> [IosAlternativePlayer] {
        let cleanKey = platformKey.components(separatedBy: "_").first ?? platformKey
        return IosAlternativePlayer.allCandidates.filter { candidate in
            guard candidate.platformKey == cleanKey,
                  let url = URL(string: candidate.probeScheme) else { return false }
            return UIApplication.shared.canOpenURL(url)
        }
    }

    func openResolvedTarget(
        targetUrl: String,
        nativeAppUri: String? = nil,
        platformKey: String,
        title: String? = nil,
        artist: String? = nil
    ) {
        let cleanKey = platformKey.components(separatedBy: "_").first ?? platformKey
        let webFallbackStr = UrlUtils.shared.toWebFallbackUrl(rawUrl: targetUrl, targetPlatformKey: cleanKey)
        let fallbackUrl = URL(string: webFallbackStr) ?? URL(string: targetUrl)

        var primaryStr = nativeAppUri ?? UrlUtils.shared.toNativeAppUri(url: targetUrl, platformKey: cleanKey)
        if let preferredId = preferredPlayerId(for: cleanKey) {
            if let customUri = UrlUtils.shared.toAlternativeClientUri(
                url: targetUrl,
                platformKey: cleanKey,
                clientId: preferredId,
                title: title,
                artist: artist
            ) {
                primaryStr = customUri
            }
        }

        if let primaryUrl = URL(string: primaryStr) {
            UIApplication.shared.open(primaryUrl, options: [:]) { opened in
                if !opened, let fallbackUrl = fallbackUrl, primaryUrl != fallbackUrl {
                    UIApplication.shared.open(fallbackUrl)
                }
            }
        } else if let fallbackUrl = fallbackUrl {
            UIApplication.shared.open(fallbackUrl)
        }
    }
}
