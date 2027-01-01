import SwiftUI
import StoreKit
import UniformTypeIdentifiers
import SongFlipKit

private struct SongFlipBackupDocument: FileDocument {
    static var readableContentTypes: [UTType] { [.json, .plainText, .data] }
    var text: String

    init(text: String = "") {
        self.text = text
    }

    init(configuration: ReadConfiguration) throws {
        guard let data = configuration.file.regularFileContents,
              data.count <= Int(PortableBackupCodec.shared.MAX_BACKUP_BYTES),
              let str = String(data: data, encoding: .utf8) else {
            throw CocoaError(.fileReadCorruptFile)
        }
        self.text = str
    }

    func fileWrapper(configuration: WriteConfiguration) throws -> FileWrapper {
        FileWrapper(regularFileWithContents: Data(text.utf8))
    }
}

struct SettingsSheetView: View {
    var onImportPlaylistFile: (() -> Void)? = nil
    @EnvironmentObject var settings: SettingsModel
    @ObservedObject var proManager = ProManager.shared
    @Environment(\.dismiss) var dismiss
    @State private var showingLanguagePicker = false
    @State private var showingPaywallSheet = false
    @State private var showingOfferCodeSheet = false
    @State private var showingFeedbackSheet = false
    @State private var showingBackupExporter = false
    @State private var showingBackupImporter = false
    @State private var backupDocument = SongFlipBackupDocument()
    @State private var backupAlertMessage: String? = nil

    var lang: String { settings.selectedLanguage }

    var currentLanguageItem: LanguageOption {
        SettingsModel.supportedLanguages.first { $0.code == settings.selectedLanguage }
            ?? SettingsModel.supportedLanguages[0]
    }

    private var proSubtitle: String {
        if proManager.isPro {
            if let type = proManager.proType {
                if type.contains("lifetime") {
                    return LocalizationManager.string(for: "pro_active_lifetime", lang: lang)
                } else if let date = proManager.expirationDate {
                    let formatter = DateFormatter()
                    formatter.locale = Locale(identifier: lang)
                    formatter.dateStyle = .medium
                    let dateStr = formatter.string(from: date)
                    let key: String
                    if type.contains("1month") {
                        key = "pro_active_1month"
                    } else if type.contains("3months") {
                        key = "pro_active_3months"
                    } else {
                        key = "pro_active_annual"
                    }
                    return String(format: LocalizationManager.string(for: key, lang: lang), dateStr)
                }
            }
            return LocalizationManager.string(for: "pro_active_lifetime", lang: lang)
        } else {
            return LocalizationManager.string(for: "pro_upgrade_card_subtitle", lang: lang)
        }
    }

    var body: some View {
        NavigationStack {
            List {
                // 0. SongFlip PRO Card
                if ProManager.purchasesEnabled || proManager.isPro {
                    Section {
                        Button(action: {
                            AptabaseClient.shared.trackEvent(eventName: "paywall_viewed", props: ["source": "settings_card"])
                            showingPaywallSheet = true
                        }) {
                            HStack(spacing: 14) {
                                Text("💎")
                                    .font(.title2)
                                VStack(alignment: .leading, spacing: 3) {
                                    Text(proManager.isPro ? LocalizationManager.string(for: "pro_active_status", lang: lang) : LocalizationManager.string(for: "pro_title", lang: lang))
                                        .font(.headline)
                                        .foregroundColor(.primary)

                                    Text(proSubtitle)
                                        .font(.caption)
                                        .foregroundColor(.secondary)
                                }
                                Spacer()
                                Image(systemName: "chevron.right")
                                    .font(.caption)
                                    .foregroundColor(.secondary)
                            }
                            .padding(.vertical, 4)
                        }

                        if ProManager.purchasesEnabled && !proManager.isPro {
                            Button(action: {
                                showingOfferCodeSheet = true
                            }) {
                                Label(
                                    lang.starts(with: "de") ? "App Store Angebotscode einlösen" : "Redeem Offer Code",
                                    systemImage: "ticket"
                                )
                            }
                            .foregroundColor(.primary)
                        }
                    }
                    .offerCodeRedemption(isPresented: $showingOfferCodeSheet) { result in
                        if case .success = result {
                            Task {
                                await proManager.refreshCustomerInfo()
                            }
                        }
                    }
                }

                Section(header: Text(LocalizationManager.string(for: "section_general", lang: lang)).font(.caption).fontWeight(.semibold)) {
                    Button(action: { showingLanguagePicker = true }) {
                        HStack {
                            Label(LocalizationManager.string(for: "language_label", lang: lang), systemImage: "globe")
                            Spacer()
                            Text("\(currentLanguageItem.flag) \(currentLanguageItem.name)")
                                .foregroundColor(.secondary)
                            Image(systemName: "chevron.right")
                                .font(.caption)
                                .foregroundColor(.secondary)
                        }
                    }
                    .foregroundColor(.primary)

                    VStack(alignment: .leading, spacing: 8) {
                        Label(LocalizationManager.string(for: "theme_label", lang: lang), systemImage: "circle.righthalf.filled")
                        Picker(LocalizationManager.string(for: "theme_label", lang: lang), selection: Binding(
                            get: { settings.themeMode },
                            set: { newMode in
                                settings.themeMode = newMode
                            }
                        )) {
                            Text(LocalizationManager.string(for: "theme_dark", lang: lang)).tag("dark")
                            Text(LocalizationManager.string(for: "theme_light", lang: lang)).tag("light")
                            Text(LocalizationManager.string(for: "theme_system", lang: lang)).tag("system")
                        }
                        .pickerStyle(SegmentedPickerStyle())
                    }
                    .padding(.vertical, 4)

                    Toggle(isOn: $settings.autoClipboardDetect) {
                        Label(LocalizationManager.string(for: "auto_clipboard", lang: lang), systemImage: "doc.on.clipboard")
                    }
                    .tint(SongFlipTheme.emerald)

                    Toggle(isOn: $settings.telemetryEnabled) {
                        VStack(alignment: .leading, spacing: 2) {
                            Label(LocalizationManager.string(for: "settings_telemetry_title", lang: lang), systemImage: "chart.bar")
                            Text(LocalizationManager.string(for: "settings_telemetry_subtitle", lang: lang))
                                .font(.caption2)
                                .foregroundColor(.secondary)
                        }
                    }
                    .tint(SongFlipTheme.emerald)

                    Toggle(isOn: $settings.askEveryTime) {
                        Label(LocalizationManager.string(for: "settings_ask_every_time_title", lang: lang), systemImage: "arrow.triangle.branch")
                    }
                    .tint(SongFlipTheme.emerald)

                    if settings.askEveryTime {
                        VStack(alignment: .leading, spacing: 8) {
                            Text(LocalizationManager.string(for: "quick_picker_title", lang: lang))
                                .font(.caption)
                                .foregroundColor(.secondary)

                            ForEach(PlatformChoice.allCases) { choice in
                                let isSelected = settings.quickPickerPlatforms.contains(choice.rawValue)
                                Button(action: {
                                    settings.toggleQuickPickerPlatform(choice.rawValue)
                                }) {
                                    HStack(spacing: 10) {
                                        PlatformBrandIconView(platformKey: choice.rawValue, size: 18)
                                        Text(choice.displayName)
                                            .font(.subheadline)
                                            .foregroundColor(.primary)
                                        Spacer()
                                        if isSelected {
                                            Image(systemName: "checkmark")
                                                .font(.caption.weight(.semibold))
                                                .foregroundColor(SongFlipTheme.emerald)
                                        }
                                    }
                                    .contentShape(Rectangle())
                                }
                                .buttonStyle(.plain)
                                .disabled(isSelected && settings.quickPickerPlatforms.count <= 2)
                            }
                        }
                        .padding(.vertical, 4)
                    }

                    if ProManager.purchasesEnabled || proManager.isPro {
                        Toggle(isOn: Binding(
                            get: { proManager.isPro && settings.audiophileMode },
                            set: { newValue in
                                if proManager.isPro {
                                    settings.audiophileMode = newValue
                                } else {
                                    AptabaseClient.shared.trackEvent(eventName: "paywall_viewed", props: ["source": "settings_audiophile_mode"])
                                    showingPaywallSheet = true
                                }
                            }
                        )) {
                            VStack(alignment: .leading, spacing: 2) {
                                HStack(spacing: 6) {
                                    Label(LocalizationManager.string(for: "settings_audiophile_title", lang: lang), systemImage: "slider.horizontal.3")
                                    Text("💎")
                                        .font(.caption)
                                }
                                Text(LocalizationManager.string(for: "settings_audiophile_subtitle", lang: lang))
                                    .font(.caption)
                                    .foregroundColor(.secondary)
                            }
                        }
                        .tint(SongFlipTheme.emerald)
                    }

                    ForEach(["youtubeMusic", "appleMusic"], id: \.self) { multiPlatformKey in
                        let altPlayers = settings.installedAlternativePlayers(for: multiPlatformKey)
                        if !altPlayers.isEmpty {
                            let platformName = PlatformChoice(rawValue: multiPlatformKey)?.displayName ?? multiPlatformKey
                            Picker(selection: Binding(
                                get: { settings.preferredPlayerId(for: multiPlatformKey) ?? "" },
                                set: { newVal in
                                    settings.setPreferredPlayerId(newVal.isEmpty ? nil : newVal, for: multiPlatformKey)
                                }
                            )) {
                                Text(LocalizationManager.string(for: "settings_preferred_player_auto", lang: lang))
                                    .tag("")
                                ForEach(altPlayers) { player in
                                    Text(player.appName)
                                        .tag(player.id)
                                }
                            } label: {
                                VStack(alignment: .leading, spacing: 2) {
                                    Label(LocalizationManager.string(for: "settings_preferred_player_title", lang: lang), systemImage: "music.note.tv")
                                    Text(platformName)
                                        .font(.caption)
                                        .foregroundColor(.secondary)
                                }
                            }
                        }
                    }
                }

                if let onImport = onImportPlaylistFile {
                    Section {
                        Button(action: {
                            onImport()
                        }) {
                            HStack {
                                Label(LocalizationManager.string(for: "playlist_import_file_btn", lang: lang), systemImage: "doc.badge.plus")
                                Spacer()
                                Image(systemName: "chevron.right")
                                    .font(.caption)
                                    .foregroundColor(.secondary)
                            }
                        }
                        .foregroundColor(.primary)
                    }
                }

                if !proManager.connectedMusicProviders.isEmpty {
                    Section(
                        header: Text(LocalizationManager.string(for: "settings_connected_services_title", lang: lang)).font(.caption).fontWeight(.semibold),
                        footer: Text(LocalizationManager.string(for: "settings_connected_services_subtitle", lang: lang))
                    ) {
                        ForEach(Array(proManager.connectedMusicProviders).sorted(), id: \.self) { providerKey in
                            let displayName = PlatformChoice(rawValue: providerKey)?.displayName ?? providerKey
                            HStack {
                                Label(displayName, systemImage: "link.circle.fill")
                                    .foregroundColor(.primary)
                                Spacer()
                                Button(LocalizationManager.string(for: "settings_service_disconnect", lang: lang), role: .destructive) {
                                    proManager.disconnectMusicProvider(providerKey)
                                }
                            }
                        }
                    }
                }

                Section(header: Text(lang == "de" ? "PORTABLES BACKUP (.SONGFLIP)" : "PORTABLE BACKUP (.SONGFLIP)").font(.caption).fontWeight(.semibold)) {
                    Button(action: {
                        Task {
                            do {
                                let json = try await PortableBackupCodec.shared.exportToJson(
                                    cache: SongLinkEngine.shared.cache,
                                    targetPlatform: settings.targetPlatform,
                                    preferredPlayers: [:],
                                    exportedAtMs: Int64(Date().timeIntervalSince1970 * 1000)
                                )
                                await MainActor.run {
                                    backupDocument = SongFlipBackupDocument(text: json)
                                    showingBackupExporter = true
                                }
                            } catch {
                                await MainActor.run {
                                    backupAlertMessage = lang == "de" ? "Backup konnte nicht erstellt werden." : "Could not create backup."
                                }
                            }
                        }
                    }) {
                        Label(lang == "de" ? "Backup exportieren (.songflip)" : "Export backup (.songflip)", systemImage: "square.and.arrow.up")
                    }
                    .foregroundColor(.primary)

                    Button(action: {
                        showingBackupImporter = true
                    }) {
                        Label(lang == "de" ? "Backup importieren (.songflip)" : "Import backup (.songflip)", systemImage: "square.and.arrow.down")
                    }
                    .foregroundColor(.primary)
                }

                Section(header: Text(LocalizationManager.string(for: "settings_feedback_support", lang: lang)).font(.caption).fontWeight(.semibold)) {
                    ShareLink(
                        item: LocalizationManager.string(for: "share_app_message", lang: lang)
                    ) {
                        HStack {
                            Label(LocalizationManager.string(for: "settings_share_app", lang: lang), systemImage: "square.and.arrow.up")
                            Spacer()
                            Image(systemName: "chevron.right")
                                .font(.caption)
                                .foregroundColor(.secondary)
                        }
                    }
                    .simultaneousGesture(TapGesture().onEnded {
                        AptabaseClient.shared.trackShareAppClicked()
                    })
                    .foregroundColor(.primary)

                    Button(action: {
                        showingFeedbackSheet = true
                    }) {
                        HStack {
                            Label(LocalizationManager.string(for: "settings_feedback_support", lang: lang), systemImage: "envelope")
                            Spacer()
                            Image(systemName: "chevron.right")
                                .font(.caption)
                                .foregroundColor(.secondary)
                        }
                    }
                    .foregroundColor(.primary)
                }
            }
            .navigationTitle(LocalizationManager.string(for: "nav_settings", lang: lang))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button(LocalizationManager.string(for: "btn_done", lang: lang)) { dismiss() }
                        .fontWeight(.semibold)
                }
            }
            .sheet(isPresented: $showingLanguagePicker) {
                NavigationStack {
                    List(SettingsModel.supportedLanguages) { item in
                        Button(action: {
                            settings.selectedLanguage = item.code
                            showingLanguagePicker = false
                        }) {
                            HStack {
                                Text("\(item.flag)  \(item.name)")
                                    .foregroundColor(.primary)
                                Spacer()
                                if settings.selectedLanguage == item.code {
                                    Image(systemName: "checkmark")
                                        .foregroundColor(SongFlipTheme.emerald)
                                        .fontWeight(.bold)
                                }
                            }
                        }
                    }
                    .navigationTitle(LocalizationManager.string(for: "select_language_title", lang: lang))
                    .navigationBarTitleDisplayMode(.inline)
                    .toolbar {
                        ToolbarItem(placement: .navigationBarTrailing) {
                            Button(LocalizationManager.string(for: "btn_close", lang: lang)) { showingLanguagePicker = false }
                        }
                    }
                    .preferredColorScheme(settings.colorScheme)
                }
            }
            .sheet(isPresented: $showingPaywallSheet) {
                ProPaywallSheetView()
                    .environmentObject(settings)
                    .preferredColorScheme(settings.colorScheme)
            }
            .sheet(isPresented: $showingFeedbackSheet) {
                FeedbackSheetView()
                    .environmentObject(settings)
                    .preferredColorScheme(settings.colorScheme)
            }
            .fileExporter(
                isPresented: $showingBackupExporter,
                document: backupDocument,
                contentType: .json,
                defaultFilename: "songflip-backup.songflip"
            ) { result in
                if case .success = result {
                    backupAlertMessage = lang == "de" ? "Backup erfolgreich exportiert." : "Backup exported successfully."
                }
            }
            .fileImporter(
                isPresented: $showingBackupImporter,
                allowedContentTypes: [.json, .plainText, .data],
                allowsMultipleSelection: false
            ) { result in
                guard case .success(let urls) = result, let url = urls.first else { return }
                Task {
                    let accessed = url.startAccessingSecurityScopedResource()
                    defer { if accessed { url.stopAccessingSecurityScopedResource() } }
                    do {
                        let data = try Data(contentsOf: url)
                        guard data.count <= Int(PortableBackupCodec.shared.MAX_BACKUP_BYTES),
                              let rawJson = String(data: data, encoding: .utf8) else {
                            throw CocoaError(.fileReadTooLarge)
                        }
                        let res = try await PortableBackupCodec.shared.importFromJson(
                            rawJson: rawJson,
                            cache: SongLinkEngine.shared.cache,
                            isPro: proManager.isPro,
                            maxFreeFavorites: ProLimits.shared.MAX_FREE_FAVORITES,
                            currentTimeMs: Int64(Date().timeIntervalSince1970 * 1000)
                        )
                        await HistoryModel.shared.syncFromKmpStore()
                        await MainActor.run {
                            if PlatformChoice(rawValue: res.targetPlatform) != nil {
                                settings.targetPlatform = res.targetPlatform
                            }
                            backupAlertMessage = lang == "de"
                                ? "\(res.importedCount) Einträge importiert."
                                : "\(res.importedCount) entries imported."
                        }
                    } catch {
                        await MainActor.run {
                            backupAlertMessage = lang == "de"
                                ? "Backup-Datei ungültig oder zu groß."
                                : "Invalid or oversized backup file."
                        }
                    }
                }
            }
            .alert(lang == "de" ? "Backup" : "Backup", isPresented: Binding(
                get: { backupAlertMessage != nil },
                set: { if !$0 { backupAlertMessage = nil } }
            )) {
                Button("OK", role: .cancel) { backupAlertMessage = nil }
            } message: {
                Text(backupAlertMessage ?? "")
            }
            .preferredColorScheme(settings.colorScheme)
        }
    }
}
