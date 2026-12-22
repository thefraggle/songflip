import SwiftUI
import SongFlipKit
import CryptoKit
import UniformTypeIdentifiers
import os

private let logger = Logger(subsystem: "de.goork.songflip", category: "ContentView")

private struct PlaylistSheetItem: Identifiable {
    let id = UUID()
    let url: String
    let targetPlatform: String?
    let importedFileUrl: URL?
}

private struct PodcastSheetItem: Identifiable {
    let id = UUID()
    let url: String
    let isAudiobook: Bool
}

private struct QuickPickerSheetItem: Identifiable {
    let id = UUID()
    let url: String
}

private enum PendingRootModal {
    case search
    case listen
    case settings
    case history
    case shortcutsGuide
    case shareGuide
    case paywall
    case playlist(PlaylistSheetItem)
    case podcast(PodcastSheetItem)
    case quickPicker(QuickPickerSheetItem)
    case fileImporter
}

struct ContentView: View {
    @Environment(\.scenePhase) private var scenePhase
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @EnvironmentObject var settings: SettingsModel
    @ObservedObject var history = HistoryModel.shared
    @ObservedObject var proManager = ProManager.shared
    @ObservedObject var promoBannerManager = PromoBannerManager.shared
    @ObservedObject var activePlaylistModel = ActivePlaylistModel.shared

    @State private var detectedClipboardUrl: String? = nil
    @State private var dismissedClipboardUrl: String? = nil
    @State private var showingSettingsSheet = false
    @State private var showingSearchSheet = false
    @State private var showingListenSheet = false
    @State private var showingHistorySheet = false
    @State private var showingPaywallSheet = false
    @State private var showingShortcutsGuide = false
    @State private var showingShareGuide = false
    @State private var activePlaylistSheet: PlaylistSheetItem? = nil
    @State private var showingPlaylistFileImporter = false
    @State private var activePodcastSheet: PodcastSheetItem? = nil
    @State private var showingToast = false
    @State private var toastMessage: String? = nil
    @State private var activeMilestone: Int = 0
    @State private var paywallShownThisSession: Bool = false
    @State private var activeQuickPickerSheet: QuickPickerSheetItem? = nil
    @State private var pendingRootModal: PendingRootModal? = nil
    @State private var isPlatformGridExpanded = false

    var lang: String { settings.selectedLanguage }
    var appVersion: String {
        Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "1.5.0"
    }

    var body: some View {
        NavigationStack {
            ZStack {
                SongFlipBackgroundView()

                ScrollView {
                    VStack(spacing: 16) {
                        headerBannerView

                        if let activePlaylist = activePlaylistModel.current {
                            ActivePlaylistBannerView(
                                activePlaylist: activePlaylist,
                                lang: lang,
                                isPro: proManager.isPro,
                                onDismiss: {
                                    withAnimation(.easeInOut(duration: 0.2)) {
                                        activePlaylistModel.clear()
                                    }
                                },
                                onOpenDetails: { url in
                                    presentRootModal(.playlist(PlaylistSheetItem(url: url, targetPlatform: nil, importedFileUrl: nil)))
                                }
                            )
                        }

                        if let detectedUrl = detectedClipboardUrl {
                            ClipboardSmartBannerView(
                                detectedUrl: detectedUrl,
                                lang: lang,
                                targetPlatform: settings.targetPlatform,
                                isResolving: settings.isResolving,
                                askEveryTime: settings.askEveryTime,
                                isPro: proManager.isPro,
                                onDismiss: {
                                    withAnimation(.easeInOut(duration: 0.2)) {
                                        dismissedClipboardUrl = detectedUrl
                                        detectedClipboardUrl = nil
                                    }
                                },
                                onOpenPlaylist: { url in
                                    presentRootModal(.playlist(PlaylistSheetItem(url: url, targetPlatform: nil, importedFileUrl: nil)))
                                },
                                onOpenAudiobook: { url in
                                    presentRootModal(.podcast(PodcastSheetItem(url: url, isAudiobook: true)))
                                },
                                onConvert: { url in
                                    if settings.askEveryTime {
                                        activeQuickPickerSheet = QuickPickerSheetItem(url: url)
                                    } else {
                                        convertLink(urlToConvert: url)
                                    }
                                },
                                onShareUniversalLink: (ProManager.purchasesEnabled || proManager.isPro) ? { url in
                                    if proManager.isPro {
                                        shareUniversalLink(for: url)
                                    } else {
                                        AptabaseClient.shared.trackEvent(eventName: "paywall_viewed", props: ["source": "clipboard_universal_share"])
                                        presentRootModal(.paywall)
                                    }
                                } : nil
                            )
                        }

                        if ProManager.purchasesEnabled && promoBannerManager.isBannerVisible(isPro: proManager.isPro) {
                            PromoBannerCardView(
                                config: promoBannerManager.config,
                                lang: lang,
                                onClick: {
                                    AptabaseClient.shared.trackEvent(eventName: "paywall_viewed", props: [
                                        "source": "promo_banner_\(promoBannerManager.config.campaignId)",
                                        "layout": "lifetime_first",
                                        "is_sale": "true"
                                    ])
                                    presentRootModal(.paywall)
                                },
                                onDismiss: {
                                    withAnimation(.easeInOut(duration: 0.25)) {
                                        promoBannerManager.dismiss()
                                    }
                                }
                            )
                            .transition(.opacity.combined(with: .scale(scale: 0.96)))
                        }

                        // PRO Upgrade Milestone Nudge Banner
                        if ProManager.purchasesEnabled && !proManager.isPro && activeMilestone > 0 {
                            ProNudgeBannerCardView(
                                milestone: activeMilestone,
                                lang: lang,
                                onLearnMore: {
                                    AptabaseClient.shared.trackEvent(eventName: "paywall_viewed", props: [
                                        "source": "milestone_\(activeMilestone)_learn_more"
                                    ])
                                    presentRootModal(.paywall)
                                },
                                onDismiss: {
                                    withAnimation(.easeInOut(duration: 0.25)) {
                                        settings.dismissProNudgeMilestone(activeMilestone)
                                        activeMilestone = 0
                                    }
                                }
                            )
                            .transition(.opacity.combined(with: .scale(scale: 0.96)))
                        }

                        platformPickerSection

                        if !history.items.isEmpty {
                            recentSongsSection
                        }

                        GuideCardsSectionView(
                            lang: lang,
                            initiallyCollapsed: !history.items.isEmpty || settings.successfulFlipCount >= 3,
                            onOpenShareGuide: { showingShareGuide = true },
                            onOpenShortcutsGuide: { showingShortcutsGuide = true }
                        )

                        footerSection
                    }
                    .padding(.horizontal, 16)
                    .padding(.top, 10)
                }

                toastOverlayView
            }
            .toolbar(.hidden, for: .navigationBar)
            .sheet(isPresented: $showingSearchSheet, onDismiss: flushPendingRootModal) {
                SearchSheetView(
                    canRequestReview: ReviewManager.shared.canAutoRequestReviewInSession(
                        showingPaywallSheet: showingPaywallSheet,
                        paywallShownThisSession: paywallShownThisSession
                    ),
                    onImportPlaylistFile: {
                        presentRootModal(.fileImporter)
                    },
                    onOpenPlaylistConversion: { pUrl in
                        presentRootModal(.playlist(PlaylistSheetItem(url: pUrl, targetPlatform: nil, importedFileUrl: nil)))
                    }
                )
                    .environmentObject(settings)
                    .preferredColorScheme(settings.colorScheme)
            }
            .sheet(isPresented: $showingListenSheet, onDismiss: flushPendingRootModal) {
                ListenAndFlipSheetView(
                    canRequestReview: ReviewManager.shared.canAutoRequestReviewInSession(
                        showingPaywallSheet: showingPaywallSheet,
                        paywallShownThisSession: paywallShownThisSession
                    ),
                    onOpenPaywall: {
                        presentRootModal(.paywall)
                    },
                    onOpenSearch: {
                        presentRootModal(.search)
                    }
                )
                .environmentObject(settings)
                .preferredColorScheme(settings.colorScheme)
            }
            .sheet(isPresented: $showingSettingsSheet, onDismiss: flushPendingRootModal) {
                SettingsSheetView(onImportPlaylistFile: {
                    presentRootModal(.fileImporter)
                })
                    .environmentObject(settings)
                    .preferredColorScheme(settings.colorScheme)
            }
            .sheet(isPresented: $showingHistorySheet, onDismiss: flushPendingRootModal) {
                HistorySheetView(onOpenPlaylist: { url, targetPlatform in
                    presentRootModal(.playlist(PlaylistSheetItem(url: url, targetPlatform: targetPlatform, importedFileUrl: nil)))
                })
                    .environmentObject(settings)
                    .preferredColorScheme(settings.colorScheme)
            }
            .sheet(isPresented: $showingShortcutsGuide, onDismiss: flushPendingRootModal) {
                ShortcutsGuideSheet(lang: lang)
                    .preferredColorScheme(settings.colorScheme)
            }
            .sheet(isPresented: $showingShareGuide, onDismiss: flushPendingRootModal) {
                ShareGuideSheet(lang: lang)
                    .preferredColorScheme(settings.colorScheme)
            }
            .sheet(item: $activePlaylistSheet) { sheet in
                let effectiveTarget = sheet.targetPlatform ?? settings.targetPlatform
                PlaylistConverterView(
                    playlistUrl: sheet.url,
                    targetPlatformKey: effectiveTarget,
                    dismissAction: {
                        activePlaylistSheet = nil
                    },
                    onOpenPaywall: {
                        presentRootModal(.paywall)
                    },
                    importedFileUrl: sheet.importedFileUrl,
                    onOpenFileImport: {
                        presentRootModal(.fileImporter)
                    },
                    canRequestReview: ReviewManager.shared.canAutoRequestReviewInSession(
                        showingPaywallSheet: showingPaywallSheet,
                        paywallShownThisSession: paywallShownThisSession
                    )
                )
                .id("\(sheet.url)|\(effectiveTarget)")
                .environmentObject(settings)
                .preferredColorScheme(settings.colorScheme)
                .onDisappear {
                    DispatchQueue.main.async {
                        flushPendingRootModal()
                    }
                }
            }
            .fileImporter(
                isPresented: $showingPlaylistFileImporter,
                allowedContentTypes: [.item],
                allowsMultipleSelection: false
            ) { result in
                switch result {
                case .success(let urls):
                    if let firstUrl = urls.first {
                        presentRootModal(.playlist(PlaylistSheetItem(
                            url: "https://songflip.link/file-import/\(firstUrl.lastPathComponent)",
                            targetPlatform: nil,
                            importedFileUrl: firstUrl
                        )))
                    }
                case .failure(let error):
                    logger.warning("File import failed or cancelled: \(error.localizedDescription)")
                }
            }
            .sheet(item: $activePodcastSheet, onDismiss: flushPendingRootModal) { sheet in
                PodcastNoticeSheetView(
                    url: sheet.url,
                    platformName: detectSourcePlatformName(url: sheet.url),
                    isAudiobook: sheet.isAudiobook,
                    dismissAction: { activePodcastSheet = nil }
                )
                .preferredColorScheme(settings.colorScheme)
            }
            .sheet(isPresented: $showingPaywallSheet, onDismiss: flushPendingRootModal) {
                ProPaywallSheetView()
                    .environmentObject(settings)
                    .preferredColorScheme(settings.colorScheme)
            }
            .sheet(item: $activeQuickPickerSheet, onDismiss: flushPendingRootModal) { sheet in
                QuickTargetPickerSheetView(
                    url: sheet.url,
                    lang: lang,
                    isPro: proManager.isPro,
                    onSelectTarget: { chosenPlatform in
                        convertLink(urlToConvert: sheet.url, overrideTarget: chosenPlatform)
                    },
                    onShareUniversalLink: { shareUrl in
                        shareUniversalLink(for: shareUrl)
                    },
                    onOpenPaywall: {
                        guard ProManager.purchasesEnabled else { return }
                        AptabaseClient.shared.trackEvent(eventName: "paywall_viewed", props: ["source": "quick_picker_universal_share"])
                        presentRootModal(.paywall)
                    },
                    onDismiss: {
                        activeQuickPickerSheet = nil
                    }
                )
                .preferredColorScheme(settings.colorScheme)
            }
            .onAppear {
                AptabaseClient.shared.trackAppLaunched(platform: "iOS", language: lang)
                AppDelegate.updateQuickActions(lang: lang)
                consumePendingListenSheetIfNeeded()
                consumePendingFlipClipboardIfNeeded()
                consumePendingPaywallIfNeeded()
                consumePendingPlaylistIfNeeded()
                settings.reloadSharedCounters()
                settings.refreshInstalledPlatforms()
                history.loadHistory()
                activeMilestone = settings.getActiveProNudgeMilestone()
                Task {
                    await promoBannerManager.fetchPromoBanner()
                    let resolved = await AcousticRecognizer.shared.processPendingOfflineScansIfNeeded(
                        targetPlatformKey: settings.targetPlatform,
                        isPro: proManager.isPro
                    )
                    if resolved > 0 {
                        showToast(LocalizationManager.plural(for: "listen_offline_resolved_toast", count: resolved, lang: lang))
                    }
                }
                DispatchQueue.main.asyncAfter(deadline: .now() + 0.2) {
                    checkClipboard()
                }
                scheduleForegroundReviewOrPaywallCheck()
            }
            // Single foreground hook: a parallel didBecomeActive observer caused double reloads
            // and duplicate pasteboard access prompts (#116).
            .onChange(of: scenePhase) { newPhase in
                if newPhase == .active {
                    AppDelegate.updateQuickActions(lang: lang)
                    consumePendingListenSheetIfNeeded()
                    consumePendingFlipClipboardIfNeeded()
                    consumePendingPaywallIfNeeded()
                    consumePendingPlaylistIfNeeded()
                    settings.reloadSharedCounters()
                    settings.refreshInstalledPlatforms()
                    history.loadHistory()
                    activeMilestone = settings.getActiveProNudgeMilestone()
                    Task {
                        await promoBannerManager.fetchPromoBanner()
                        let resolved = await AcousticRecognizer.shared.processPendingOfflineScansIfNeeded(
                            targetPlatformKey: settings.targetPlatform,
                            isPro: proManager.isPro
                        )
                        if resolved > 0 {
                            showToast(LocalizationManager.plural(for: "listen_offline_resolved_toast", count: resolved, lang: lang))
                        }
                    }
                    DispatchQueue.main.asyncAfter(deadline: .now() + 0.1) {
                        checkClipboard()
                    }
                    scheduleForegroundReviewOrPaywallCheck()
                }
            }
            .onReceive(NotificationCenter.default.publisher(for: .openListenAndFlip)) { _ in
                consumePendingListenSheetIfNeeded(force: true)
            }
            .onReceive(NotificationCenter.default.publisher(for: .openFlipClipboard)) { _ in
                consumePendingFlipClipboardIfNeeded(force: true)
            }
            .onReceive(NotificationCenter.default.publisher(for: .openProPaywall)) { _ in
                consumePendingPaywallIfNeeded(force: true)
            }
            .onReceive(NotificationCenter.default.publisher(for: .openPlaylistConverter)) { _ in
                consumePendingPlaylistIfNeeded()
            }
            .onChange(of: settings.selectedLanguage) { _ in
                AppDelegate.updateQuickActions(lang: lang)
            }
        }
    }

    // MARK: - Subviews

    @ViewBuilder
    private var headerBannerView: some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack(alignment: .center, spacing: 10) {
                VStack(alignment: .leading, spacing: 4) {
                    HStack(spacing: 8) {
                        SongFlipLogoBadgeView(size: 34)

                        Text(LocalizationManager.string(for: "app_name", lang: lang))
                            .font(.system(size: 24, weight: .heavy))
                            .foregroundColor(.primary)
                            .lineLimit(1)

                        if ProManager.purchasesEnabled || proManager.isPro {
                            Button(action: {
                                UIImpactFeedbackGenerator(style: .light).impactOccurred()
                                if !proManager.isPro {
                                    AptabaseClient.shared.trackEvent(eventName: "paywall_viewed", props: ["source": "header_pro_badge"])
                                }
                                presentRootModal(.paywall)
                            }) {
                                HStack(spacing: 3) {
                                    if !proManager.isPro {
                                        Image(systemName: "lock.fill")
                                            .font(.system(size: 9, weight: .semibold))
                                    }
                                    Text("PRO")
                                        .font(.system(size: 11, weight: proManager.isPro ? .black : .semibold))
                                }
                                .foregroundColor(proManager.isPro ? SongFlipTheme.emerald : .secondary)
                                .padding(.horizontal, 7)
                                .padding(.vertical, 3)
                                .background(proManager.isPro ? SongFlipTheme.emerald.opacity(0.18) : Color.secondary.opacity(0.10))
                                .overlay(
                                    RoundedRectangle(cornerRadius: 6)
                                        .stroke(proManager.isPro ? SongFlipTheme.activeBorder(for: colorScheme) : Color.secondary.opacity(0.24), lineWidth: 1)
                                )
                                .cornerRadius(6)
                            }
                            .buttonStyle(.plain)
                        }
                    }

                    Text(LocalizationManager.string(for: "app_tagline", lang: lang))
                        .font(.caption)
                        .foregroundColor(.secondary)
                        .lineLimit(2)
                }

                Spacer(minLength: 4)

                HStack(spacing: 8) {
                    Button(action: {
                        UIImpactFeedbackGenerator(style: .light).impactOccurred()
                        showingHistorySheet = true
                    }) {
                        Image(systemName: "clock.arrow.circlepath")
                            .font(.system(size: 17, weight: .semibold))
                            .foregroundColor(.primary)
                            .frame(width: 44, height: 44)
                            .background(SongFlipTheme.elevatedSurface(for: colorScheme))
                            .clipShape(Circle())
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel(Text(LocalizationManager.string(for: "history_title", lang: lang)))

                    Button(action: {
                        UIImpactFeedbackGenerator(style: .light).impactOccurred()
                        showingSettingsSheet = true
                    }) {
                        Image(systemName: "gearshape")
                            .font(.system(size: 17, weight: .semibold))
                            .foregroundColor(.primary)
                            .frame(width: 44, height: 44)
                            .background(SongFlipTheme.elevatedSurface(for: colorScheme))
                            .clipShape(Circle())
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel(Text(LocalizationManager.string(for: "settings_title", lang: lang)))
                }
            }

            // Prominent In-App Search Bar (#77) + Listen & Flip Action Button (#78)
            HStack(spacing: 10) {
                Button(action: {
                    UIImpactFeedbackGenerator(style: .medium).impactOccurred()
                    showingSearchSheet = true
                }) {
                    HStack(spacing: 8) {
                        Image(systemName: "magnifyingglass")
                            .font(.system(size: 15))
                            .foregroundColor(.secondary)

                        Text(LocalizationManager.string(for: "search_hint", lang: lang))
                            .font(.subheadline)
                            .foregroundColor(.secondary)
                            .lineLimit(1)
                            .minimumScaleFactor(0.82)

                        Spacer(minLength: 0)
                    }
                    .padding(.horizontal, 12)
                    .frame(minHeight: 44)
                    .background(SongFlipTheme.inputSurface(for: colorScheme))
                    .overlay(
                        RoundedRectangle(cornerRadius: 14, style: .continuous)
                            .stroke(SongFlipTheme.subtleBorder(for: colorScheme), lineWidth: 1)
                    )
                    .cornerRadius(14)
                }
                .buttonStyle(.plain)
                .layoutPriority(1)

                Button(action: {
                    UIImpactFeedbackGenerator(style: .medium).impactOccurred()
                    showingListenSheet = true
                }) {
                    HStack(spacing: 6) {
                        Image(systemName: "waveform")
                            .font(.system(size: 16, weight: .bold))
                            .foregroundColor(SongFlipTheme.emerald)

                        Text(LocalizationManager.string(for: "listen_and_flip_title", lang: lang))
                            .font(.caption.weight(.bold))
                            .foregroundColor(SongFlipTheme.emerald)
                            .lineLimit(1)
                            .fixedSize(horizontal: true, vertical: false)
                    }
                    .padding(.horizontal, 12)
                    .frame(minHeight: 44)
                    .background(SongFlipTheme.emerald.opacity(colorScheme == .dark ? 0.16 : 0.12))
                    .overlay(
                        RoundedRectangle(cornerRadius: 14, style: .continuous)
                            .stroke(SongFlipTheme.activeBorder(for: colorScheme), lineWidth: 1)
                    )
                    .cornerRadius(14)
                }
                .buttonStyle(.plain)
            }
        }
        .padding(16)
        .background(SongFlipTheme.cardSurface(for: colorScheme))
        .cornerRadius(22)
        .overlay(
            RoundedRectangle(cornerRadius: 22, style: .continuous)
                .stroke(
                    LinearGradient(
                        colors: [SongFlipTheme.activeBorder(for: colorScheme), SongFlipTheme.subtleBorder(for: colorScheme)],
                        startPoint: .topLeading,
                        endPoint: .bottomTrailing
                    ),
                    lineWidth: 1
                )
        )
    }

    @ViewBuilder
    private var platformPickerSection: some View {
        let selectedChoice = PlatformChoice(rawValue: settings.targetPlatform) ?? .appleMusic
        let isSelectedInstalled = settings.installedPlatforms.contains(selectedChoice.rawValue)
        let remainingChoices = PlatformChoice.allCases
            .filter { $0 != selectedChoice }
            .sorted { a, b in
                let aInstalled = settings.installedPlatforms.contains(a.rawValue)
                let bInstalled = settings.installedPlatforms.contains(b.rawValue)
                if aInstalled != bInstalled { return aInstalled && !bInstalled }
                return false
            }
        let visibleRemaining = isPlatformGridExpanded ? remainingChoices : Array(remainingChoices.prefix(4))
        let hiddenCount = max(0, remainingChoices.count - 4)

        VStack(alignment: .leading, spacing: 10) {
            HStack {
                Text(LocalizationManager.string(for: "target_service_label", lang: lang).uppercased())
                    .font(.caption)
                    .fontWeight(.bold)
                    .foregroundColor(.secondary)

                Spacer()

                Text(LocalizationManager.string(for: "one_tap_selection", lang: lang))
                    .font(.caption2)
                    .fontWeight(.semibold)
                    .foregroundColor(SongFlipTheme.emerald)
            }

            // Active Target Player (full-width card)
            HStack(spacing: 12) {
                PlatformBrandIconView(platformKey: selectedChoice.rawValue, size: 28)

                VStack(alignment: .leading, spacing: 2) {
                    Text(selectedChoice.displayName)
                        .font(.system(size: 15, weight: .bold))
                        .foregroundColor(.primary)

                    HStack(spacing: 4) {
                        Image(systemName: isSelectedInstalled ? "checkmark" : "globe")
                            .font(.system(size: 10, weight: .semibold))
                        Text(LocalizationManager.string(for: isSelectedInstalled ? "status_installed" : "status_browser", lang: lang))
                            .font(.caption2)
                    }
                    .foregroundColor(isSelectedInstalled ? SongFlipTheme.emerald : .secondary)
                }

                Spacer()

                Image(systemName: "checkmark.circle.fill")
                    .font(.system(size: 20))
                    .foregroundColor(SongFlipTheme.emerald)
            }
            .padding(.horizontal, 14)
            .frame(maxWidth: .infinity)
            .frame(height: 56)
            .background(SongFlipTheme.emerald.opacity(colorScheme == .dark ? 0.14 : 0.10))
            .overlay(
                RoundedRectangle(cornerRadius: 14, style: .continuous)
                    .stroke(SongFlipTheme.activeBorder(for: colorScheme), lineWidth: 1.5)
            )
            .cornerRadius(14)

            // Symmetric 2-column grid of remaining 10 platforms (4 collapsed = 2x2, 10 expanded = 5x2)
            LazyVGrid(
                columns: [GridItem(.flexible(), spacing: 10), GridItem(.flexible(), spacing: 10)],
                spacing: 10
            ) {
                ForEach(visibleRemaining) { platform in
                    let isInstalled = settings.installedPlatforms.contains(platform.rawValue)
                    Button(action: {
                        UIImpactFeedbackGenerator(style: .medium).impactOccurred()
                        if settings.targetPlatform != platform.rawValue {
                            settings.targetPlatform = platform.rawValue
                            AptabaseClient.shared.trackTargetPlatformChanged(target: platform.rawValue)
                        }
                    }) {
                        HStack(spacing: 10) {
                            PlatformBrandIconView(platformKey: platform.rawValue, size: 22)

                            VStack(alignment: .leading, spacing: 1) {
                                Text(platform.displayName)
                                    .font(.system(size: 13, weight: .semibold))
                                    .lineLimit(1)
                                    .minimumScaleFactor(0.8)
                                    .foregroundColor(.primary)

                                if isInstalled {
                                    Text(LocalizationManager.string(for: "status_installed", lang: lang))
                                        .font(.system(size: 10))
                                        .foregroundColor(SongFlipTheme.emerald)
                                        .lineLimit(1)
                                }
                            }

                            Spacer(minLength: 0)
                        }
                        .padding(.horizontal, 12)
                        .frame(maxWidth: .infinity)
                        .frame(height: 52)
                        .background(SongFlipTheme.cardSurface(for: colorScheme))
                        .overlay(
                            RoundedRectangle(cornerRadius: 14, style: .continuous)
                                .stroke(SongFlipTheme.subtleBorder(for: colorScheme), lineWidth: 1)
                        )
                        .cornerRadius(14)
                    }
                    .buttonStyle(.plain)
                }
            }

            if hiddenCount > 0 {
                Button(action: {
                    UIImpactFeedbackGenerator(style: .light).impactOccurred()
                    if reduceMotion {
                        isPlatformGridExpanded.toggle()
                    } else {
                        withAnimation(.easeInOut(duration: 0.2)) {
                            isPlatformGridExpanded.toggle()
                        }
                    }
                }) {
                    HStack(spacing: 6) {
                        Text(isPlatformGridExpanded
                             ? LocalizationManager.string(for: "action_more_options", lang: lang)
                             : "\(LocalizationManager.string(for: "action_more_options", lang: lang)) (+\(hiddenCount))")
                            .font(.caption.weight(.semibold))
                        Image(systemName: isPlatformGridExpanded ? "chevron.up" : "chevron.down")
                            .font(.system(size: 11, weight: .semibold))
                    }
                    .foregroundColor(SongFlipTheme.emerald)
                    .frame(maxWidth: .infinity)
                    .frame(height: 44)
                    .background(SongFlipTheme.cardSurface(for: colorScheme))
                    .overlay(
                        RoundedRectangle(cornerRadius: 12, style: .continuous)
                            .stroke(SongFlipTheme.subtleBorder(for: colorScheme), lineWidth: 1)
                    )
                    .cornerRadius(12)
                }
                .buttonStyle(.plain)
            }

            if settings.targetPlatform == "soundcloud" {
                Text(LocalizationManager.string(for: "soundcloud_target_hint", lang: lang))
                    .font(.caption)
                    .foregroundColor(.secondary)
                    .padding(.horizontal, 12)
                    .padding(.vertical, 8)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .background(Color(red: 1.0, green: 0.33, blue: 0.0).opacity(0.10))
                    .cornerRadius(10)
            }
        }
    }

    @ViewBuilder
    private var recentSongsSection: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack {
                Text(LocalizationManager.string(for: "recent_songs", lang: lang))
                    .font(.caption)
                    .fontWeight(.bold)
                    .foregroundColor(.secondary)

                Spacer()

                Button(action: { showingHistorySheet = true }) {
                    HStack(spacing: 4) {
                        Text(LocalizationManager.string(for: "show_all", lang: lang))
                        Image(systemName: "chevron.right")
                    }
                    .font(.caption.weight(.semibold))
                    .foregroundColor(SongFlipTheme.emerald)
                    .frame(minHeight: 44)
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
            }

            ForEach(history.items.prefix(3)) { item in
                let cleanPlatform = item.targetPlatform
                    .replacingOccurrences(of: "_playlist", with: "")
                    .replacingOccurrences(of: "_search", with: "")
                    .replacingOccurrences(of: "_artist", with: "")
                    .replacingOccurrences(of: "_fallback", with: "")
                let sourceName = detectSourcePlatformName(url: item.sourceUrl, lang: lang)
                let targetName = PlatformChoice(rawValue: cleanPlatform)?.displayName ?? cleanPlatform
                Button(action: {
                    UIImpactFeedbackGenerator(style: .medium).impactOccurred()
                    if item.targetPlatform.contains("_playlist") {
                        activePlaylistSheet = PlaylistSheetItem(url: item.sourceUrl, targetPlatform: cleanPlatform, importedFileUrl: nil)
                    } else {
                        settings.openResolvedTarget(
                            targetUrl: item.targetUrl,
                            nativeAppUri: nil,
                            platformKey: cleanPlatform,
                            title: item.title,
                            artist: item.artist
                        )
                    }
                }) {
                    HStack(spacing: 12) {
                        Group {
                            if let thumbStr = item.thumbnailUrl, let thumbUrl = URL(string: thumbStr) {
                                AsyncImage(url: thumbUrl) { phase in
                                    switch phase {
                                    case .success(let image):
                                        image
                                            .resizable()
                                            .scaledToFill()
                                    default:
                                        ZStack {
                                            SongFlipTheme.elevatedSurface(for: colorScheme)
                                            PlatformBrandIconView(platformKey: cleanPlatform, size: 22)
                                        }
                                    }
                                }
                            } else {
                                ZStack {
                                    SongFlipTheme.elevatedSurface(for: colorScheme)
                                    PlatformBrandIconView(platformKey: cleanPlatform, size: 22)
                                }
                            }
                        }
                        .frame(width: 48, height: 48)
                        .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))

                        VStack(alignment: .leading, spacing: 3) {
                            Text(item.title)
                                .font(.system(size: 14, weight: .semibold))
                                .foregroundColor(.primary)
                                .lineLimit(1)

                            HStack(spacing: 5) {
                                PlatformBrandIconView(platformKey: cleanPlatform, size: 13)
                                Text(item.artist?.isEmpty == false ? "\(sourceName) ➔ \(targetName) • \(item.artist!)" : "\(sourceName) ➔ \(targetName)")
                                    .font(.caption)
                                    .foregroundColor(.secondary)
                                    .lineLimit(1)
                            }
                        }

                        Spacer(minLength: 4)

                        Image(systemName: "arrow.up.forward.app")
                            .font(.caption)
                            .foregroundColor(.secondary)
                    }
                    .padding(10)
                    .background(SongFlipTheme.cardSurface(for: colorScheme))
                    .cornerRadius(14)
                    .overlay(
                        RoundedRectangle(cornerRadius: 14, style: .continuous)
                            .stroke(SongFlipTheme.subtleBorder(for: colorScheme), lineWidth: 1)
                    )
                }
                .buttonStyle(.plain)
            }
        }
    }

    @ViewBuilder
    private var footerSection: some View {
        VStack(spacing: 6) {
            Text("SongFlip v\(appVersion)")
                .font(.caption)
                .fontWeight(.semibold)
                .foregroundColor(.primary)

            Text("© 2026 Daniel Notthoff")
                .font(.caption2)
                .foregroundColor(.secondary)

            HStack(spacing: 10) {
                Link(LocalizationManager.string(for: "legal_privacy", lang: lang), destination: URL(string: "https://songflip.link/privacy-policy.html")!)
                Text("•").foregroundColor(.secondary.opacity(0.6))
                Link(LocalizationManager.string(for: "legal_imprint", lang: lang), destination: URL(string: "https://songflip.link/imprint.html")!)
                Text("•").foregroundColor(.secondary.opacity(0.6))
                Link(LocalizationManager.string(for: "legal_terms", lang: lang), destination: URL(string: "https://songflip.link/terms.html")!)
            }
            .font(.caption)
            .foregroundColor(.secondary)
        }
        .padding(.top, 8)
        .padding(.bottom, 24)
    }

    @ViewBuilder
    private var toastOverlayView: some View {
        if showingToast, let msg = toastMessage {
            VStack {
                Spacer()
                HStack(spacing: 8) {
                    Image(systemName: "exclamationmark.circle.fill")
                        .foregroundColor(.orange)
                    Text(msg)
                        .font(.footnote)
                        .fontWeight(.semibold)
                        .foregroundColor(.white)
                }
                .padding(.vertical, 10)
                .padding(.horizontal, 16)
                .background(Color.black.opacity(0.85))
                .cornerRadius(20)
                .padding(.bottom, 24)
                .transition(.move(edge: .bottom).combined(with: .opacity))
            }
            .zIndex(10)
        }
    }

    private var hasAnyRootSheetOpen: Bool {
        showingSearchSheet ||
        showingListenSheet ||
        showingSettingsSheet ||
        showingHistorySheet ||
        showingShortcutsGuide ||
        showingShareGuide ||
        showingPaywallSheet ||
        activePlaylistSheet != nil ||
        activePodcastSheet != nil ||
        activeQuickPickerSheet != nil
    }

    private func applyRootModal(_ modal: PendingRootModal) {
        switch modal {
        case .search:
            showingSearchSheet = true
        case .listen:
            showingListenSheet = true
        case .settings:
            showingSettingsSheet = true
        case .history:
            showingHistorySheet = true
        case .shortcutsGuide:
            showingShortcutsGuide = true
        case .shareGuide:
            showingShareGuide = true
        case .paywall:
            guard ProManager.purchasesEnabled || proManager.isPro else { return }
            showingPaywallSheet = true
        case .playlist(let item):
            activePlaylistSheet = item
        case .podcast(let item):
            activePodcastSheet = item
        case .quickPicker(let item):
            activeQuickPickerSheet = item
        case .fileImporter:
            showingPlaylistFileImporter = true
        }
    }

    private func presentRootModal(_ modal: PendingRootModal) {
        if case .paywall = modal {
            guard ProManager.purchasesEnabled || proManager.isPro else { return }
        }
        if !hasAnyRootSheetOpen {
            pendingRootModal = nil
            applyRootModal(modal)
            return
        }
        pendingRootModal = modal
        if showingSearchSheet { showingSearchSheet = false }
        if showingListenSheet { showingListenSheet = false }
        if showingSettingsSheet { showingSettingsSheet = false }
        if showingHistorySheet { showingHistorySheet = false }
        if showingShortcutsGuide { showingShortcutsGuide = false }
        if showingShareGuide { showingShareGuide = false }
        if showingPaywallSheet { showingPaywallSheet = false }
        if activePlaylistSheet != nil { activePlaylistSheet = nil }
        if activePodcastSheet != nil { activePodcastSheet = nil }
        if activeQuickPickerSheet != nil { activeQuickPickerSheet = nil }
    }

    private func flushPendingRootModal() {
        guard !hasAnyRootSheetOpen, let next = pendingRootModal else { return }
        pendingRootModal = nil
        applyRootModal(next)
    }

    private func consumePendingListenSheetIfNeeded(force: Bool = false) {
        let defaults = UserDefaults(suiteName: "group.de.goork.songflip") ?? UserDefaults.standard
        if force || defaults.bool(forKey: "pending_open_listen_sheet") {
            defaults.set(false, forKey: "pending_open_listen_sheet")
            presentRootModal(.listen)
        }
    }

    private func consumePendingPaywallIfNeeded(force: Bool = false) {
        let defaults = UserDefaults(suiteName: "group.de.goork.songflip") ?? UserDefaults.standard
        if force || defaults.bool(forKey: "pending_open_paywall") {
            defaults.set(false, forKey: "pending_open_paywall")
            if ProManager.purchasesEnabled {
                presentRootModal(.paywall)
            }
        }
    }

    private func consumePendingFlipClipboardIfNeeded(force: Bool = false) {
        let defaults = UserDefaults(suiteName: "group.de.goork.songflip") ?? UserDefaults.standard
        guard force || defaults.bool(forKey: "pending_flip_clipboard") else { return }
        defaults.set(false, forKey: "pending_flip_clipboard")

        let rawClip = UIPasteboard.general.string ?? UIPasteboard.general.url?.absoluteString
        guard let clip = rawClip, !clip.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else {
            showToast(LocalizationManager.string(for: "clipboard_empty_toast", lang: lang))
            return
        }
        let clean = UrlUtils.shared.extractCleanUrl(rawInput: clip) ?? clip
        guard UrlUtils.shared.isSupportedMusicOrAggregatorUrl(url: clean) else {
            showToast(LocalizationManager.string(for: "clipboard_empty_toast", lang: lang))
            return
        }
        if UrlUtils.shared.isPlaylistUrl(url: clean) {
            presentRootModal(.playlist(PlaylistSheetItem(url: clean, targetPlatform: nil, importedFileUrl: nil)))
        } else {
            convertLink(urlToConvert: clean)
        }
    }

    private func consumePendingPlaylistIfNeeded() {
        let defaults = UserDefaults(suiteName: "group.de.goork.songflip") ?? UserDefaults.standard
        guard let pendingUrl = defaults.string(forKey: "pending_playlist_url")?.trimmingCharacters(in: .whitespacesAndNewlines),
              !pendingUrl.isEmpty else {
            return
        }
        defaults.removeObject(forKey: "pending_playlist_url")
        presentRootModal(.playlist(PlaylistSheetItem(url: pendingUrl, targetPlatform: nil, importedFileUrl: nil)))
    }

    private func shareUniversalLink(for sourceUrl: String) {
        Task {
            let canonical: String
            if UrlUtils.shared.isShortLinkDomain(url: sourceUrl) {
                canonical = (try? await settings.engine.resolveCanonicalUrl(url: sourceUrl)) ?? sourceUrl
            } else {
                canonical = sourceUrl
            }

            let isPlaylistShare = UrlUtils.shared.isPlaylistUrl(url: canonical) || UrlUtils.shared.extractSongFlipPlaylistId(rawUrl: canonical) != nil
            let targetKey = settings.targetPlatform
            let isProUser = proManager.isPro
            let shareUrlString: String
            if isPlaylistShare {
                shareUrlString = UrlUtils.shared.buildPlaylistWebShareUrl(rawUrl: canonical, targetPlatformKey: targetKey)
            } else {
                let normalized = UrlUtils.shared.normalizeUrl(url: canonical).trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
                let digest = SHA256.hash(data: Data(normalized.utf8))
                let shortId = String(digest.map { String(format: "%02x", $0) }.joined().prefix(12))
                shareUrlString = "https://songflip.link/s/\(shortId)"
            }

            let authToken = proManager.authToken
            Task.detached(priority: .utility) { [engine = settings.engine] in
                if isPlaylistShare {
                    let maxTracks: Int32 = isProUser ? ProLimits.shared.MAX_PRO_PLAYLIST_TRACKS : ProLimits.shared.MAX_FREE_PLAYLIST_TRACKS
                    _ = try? await PlaylistConverterEngine.companion.shared.convertPlaylistOrThrow(
                        url: canonical,
                        targetPlatformKey: targetKey,
                        isPro: isProUser,
                        maxTracks: maxTracks,
                        authToken: authToken.isEmpty ? nil : authToken,
                        forceRefresh: false
                    )
                } else {
                    await FlipCoordinator.shared.warmupUniversalShare(
                        rawUrl: canonical,
                        authToken: authToken
                    )
                }
            }

            await MainActor.run {
                UIPasteboard.general.string = shareUrlString
                showToast(LocalizationManager.string(for: "share_universal_link_copied", lang: lang))
                AptabaseClient.shared.trackSharePageGenerated(target: "ios_quick_picker")
                guard let url = URL(string: shareUrlString),
                      let windowScene = UIApplication.shared.connectedScenes.first as? UIWindowScene,
                      let rootVC = windowScene.windows.first?.rootViewController else {
                    return
                }
                var topVC = rootVC
                while let presented = topVC.presentedViewController {
                    topVC = presented
                }
                let activityVC = UIActivityViewController(activityItems: [url], applicationActivities: nil)
                if let popover = activityVC.popoverPresentationController {
                    popover.sourceView = topVC.view
                    popover.sourceRect = CGRect(x: topVC.view.bounds.midX, y: topVC.view.bounds.midY, width: 0, height: 0)
                    popover.permittedArrowDirections = []
                }
                topVC.present(activityVC, animated: true)
            }
        }
    }

    private func checkClipboard() {
        guard settings.autoClipboardDetect else {
            detectedClipboardUrl = nil
            return
        }

        // Check if pasteboard has a URL before reading string to avoid triggering iOS paste banners on plain text
        guard UIPasteboard.general.hasURLs else {
            detectedClipboardUrl = nil
            return
        }

        let rawClip = UIPasteboard.general.url?.absoluteString ?? UIPasteboard.general.string
        guard let clip = rawClip, !clip.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else {
            return
        }
        let clean = UrlUtils.shared.extractCleanUrl(rawInput: clip) ?? clip
        let isMusic = UrlUtils.shared.isSupportedMusicOrAggregatorUrl(url: clean)

        if isMusic && clean != dismissedClipboardUrl {
            detectedClipboardUrl = clean
            // Privacy: Do not prefetch over the network unprompted; prefetch occurs upon user interaction
        } else if !isMusic {
            detectedClipboardUrl = nil
        }
    }

    private func convertLink(urlToConvert: String, overrideTarget: String? = nil) {
        guard !urlToConvert.isEmpty, !settings.isResolving else { return }
        if overrideTarget == nil && settings.askEveryTime {
            activeQuickPickerSheet = QuickPickerSheetItem(url: urlToConvert)
            return
        }
        settings.isResolving = true
        let effectiveTarget = overrideTarget ?? settings.targetPlatform

        Task {
            let outcome = await FlipCoordinator.shared.executeFlip(
                FlipExecutionRequest(
                    inputUrl: urlToConvert,
                    targetPlatformOverride: effectiveTarget,
                    customApiUrlOverride: settings.customApiUrl,
                    customApiTokenOverride: settings.customApiToken,
                    isProOverride: proManager.isPro,
                    authTokenOverride: proManager.authToken,
                    audiophileModeOverride: proManager.isPro && settings.audiophileMode
                )
            )

            await MainActor.run {
                settings.isResolving = false
                let action = outcome.action

                switch action {
                case .openResolved(let targetUrl, let nativeAppUri, let platformKey, let title, let artist, let isAlbum, let isSearchFallback, _, let thumb):
                    if isSearchFallback {
                        let cleanKey = platformKey.components(separatedBy: "_").first ?? platformKey
                        let platformName = MusicPlatform.companion.fromKey(key: cleanKey).displayName
                        let format = LocalizationManager.string(for: "redirect_search_fallback_toast", lang: lang)
                        showToast(String(format: format, platformName))
                    }
                    HistoryModel.shared.add(
                        title: title ?? LocalizationManager.string(for: "unknown_song", lang: lang),
                        artist: artist,
                        sourceUrl: urlToConvert,
                        targetUrl: targetUrl,
                        targetPlatform: platformKey,
                        isAlbum: isAlbum,
                        thumbnailUrl: thumb
                    )
                    settings.openResolvedTarget(
                        targetUrl: targetUrl,
                        nativeAppUri: nativeAppUri,
                        platformKey: platformKey,
                        title: title,
                        artist: artist
                    )
                    settings.reloadSharedCounters()
                    activeMilestone = settings.getActiveProNudgeMilestone()
                    if ProManager.purchasesEnabled && settings.shouldTriggerPostFlipPaywall(isPro: proManager.isPro) && !showingPaywallSheet {
                        settings.hasShownPostFlipPaywall = true
                        paywallShownThisSession = true
                        presentRootModal(.paywall)
                    } else if ReviewManager.shared.canAutoRequestReviewInSession(
                        showingPaywallSheet: showingPaywallSheet,
                        paywallShownThisSession: paywallShownThisSession
                    ) {
                        ReviewManager.shared.deferReviewUntilNextActive(trigger: "flip_success", settings: settings)
                    }

                case .openPodcast(let targetUrl, let nativeAppUri, _):
                    let target = nativeAppUri ?? targetUrl
                    if let url = URL(string: target) {
                        UIApplication.shared.open(url)
                    }
                    dismissedClipboardUrl = urlToConvert
                    detectedClipboardUrl = nil

                case .showPlaylistNotice(let originalUrl):
                    presentRootModal(.playlist(PlaylistSheetItem(url: originalUrl, targetPlatform: nil, importedFileUrl: nil)))

                case .preRelease(let targetUrl, _, _):
                    showToast(LocalizationManager.string(for: "redirect_search_fallback_toast", lang: lang))
                    if let url = URL(string: targetUrl) {
                        UIApplication.shared.open(url)
                    }
                    dismissedClipboardUrl = urlToConvert
                    detectedClipboardUrl = nil

                case .showPodcastNotice(let originalUrl, let isAudiobook):
                    presentRootModal(.podcast(PodcastSheetItem(url: originalUrl, isAudiobook: isAudiobook)))

                case .unsupportedEntity(let originalUrl, let entityType):
                    if entityType == "unsupported_music_service",
                       let service = UrlUtils.shared.detectUnsupportedKnownMusicService(url: originalUrl.isEmpty ? urlToConvert : originalUrl) {
                        let format = LocalizationManager.string(for: "unsupported_music_service_toast", lang: lang)
                        let msg = String(format: format, service)
                        showToast(msg)
                    } else if entityType == "unsupported_domain" {
                        showToast(LocalizationManager.string(for: "unsupported_domain_toast", lang: lang))
                    }
                    let targetUrlStr = originalUrl.isEmpty ? urlToConvert : originalUrl
                    if UrlUtils.shared.isSafeTargetUrl(url: targetUrlStr), let original = URL(string: targetUrlStr) {
                        UIApplication.shared.open(original)
                    }
                    dismissedClipboardUrl = urlToConvert
                    detectedClipboardUrl = nil

                case .failure:
                    showToast(LocalizationManager.string(for: "redirect_error_toast", lang: lang))
                    if UrlUtils.shared.isSafeTargetUrl(url: urlToConvert), let original = URL(string: urlToConvert) {
                        UIApplication.shared.open(original)
                    } else {
                        presentRootModal(.search)
                    }
                    dismissedClipboardUrl = urlToConvert
                    detectedClipboardUrl = nil
                }
            }
        }
    }

    private func scheduleForegroundReviewOrPaywallCheck(delay: TimeInterval = 0.35) {
        DispatchQueue.main.asyncAfter(deadline: .now() + delay) {
            guard scenePhase == .active,
                  !hasAnyRootSheetOpen,
                  pendingRootModal == nil,
                  !showingPlaylistFileImporter else {
                return
            }
            if ProManager.purchasesEnabled && settings.shouldTriggerPostFlipPaywall(isPro: proManager.isPro) && !showingPaywallSheet {
                settings.hasShownPostFlipPaywall = true
                paywallShownThisSession = true
                presentRootModal(.paywall)
            } else if ReviewManager.shared.canAutoRequestReviewInSession(
                showingPaywallSheet: showingPaywallSheet,
                paywallShownThisSession: paywallShownThisSession
            ) {
                let trigger = settings.consumePendingReviewTrigger() ?? "resume_milestone_idle"
                ReviewManager.shared.maybeRequestReview(trigger: trigger, settings: settings, canRequestInSession: true)
            }
        }
    }

    private func showToast(_ message: String) {
        toastMessage = message
        withAnimation(.easeInOut(duration: 0.2)) {
            showingToast = true
        }
        DispatchQueue.main.asyncAfter(deadline: .now() + 2.5) {
            withAnimation(.easeInOut(duration: 0.2)) {
                showingToast = false
            }
        }
    }
}

struct ShortcutsGuideSheet: View {
    let lang: String
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 20) {
                    VStack(spacing: 8) {
                        ZStack {
                            Circle()
                                .fill(Color.orange.opacity(0.15))
                                .frame(width: 64, height: 64)
                            Image(systemName: "button.programmable")
                                .font(.system(size: 30, weight: .bold))
                                .foregroundColor(.orange)
                        }
                        .padding(.top, 12)

                        Text(LocalizationManager.string(for: "shortcuts_guide_title", lang: lang))
                            .font(.title2)
                            .fontWeight(.bold)
                            .multilineTextAlignment(.center)

                        Text(LocalizationManager.string(for: "shortcuts_guide_subtitle", lang: lang))
                            .font(.subheadline)
                            .foregroundColor(.secondary)
                            .multilineTextAlignment(.center)
                            .padding(.horizontal)
                    }

                    VStack(spacing: 12) {
                        GuideStepCard(
                            stepNumber: "1",
                            iconName: "plus.circle.fill",
                            iconColor: .orange,
                            title: LocalizationManager.string(for: "shortcuts_step1_title", lang: lang),
                            description: LocalizationManager.string(for: "shortcuts_step1_desc", lang: lang)
                        )

                        GuideStepCard(
                            stepNumber: "2",
                            iconName: "square.stack.3d.up.fill",
                            iconColor: .blue,
                            title: LocalizationManager.string(for: "shortcuts_step2_title", lang: lang),
                            description: LocalizationManager.string(for: "shortcuts_step2_desc", lang: lang)
                        )

                        GuideStepCard(
                            stepNumber: "3",
                            iconName: "button.programmable",
                            iconColor: SongFlipTheme.emerald,
                            title: LocalizationManager.string(for: "shortcuts_step3_title", lang: lang),
                            description: LocalizationManager.string(for: "shortcuts_step3_desc", lang: lang)
                        )
                    }
                    .padding(.horizontal, 16)

                    Button(action: {
                        UIImpactFeedbackGenerator(style: .light).impactOccurred()
                        dismiss()
                    }) {
                        Text(LocalizationManager.string(for: "btn_done", lang: lang))
                            .font(.headline)
                            .foregroundColor(.white)
                            .frame(maxWidth: .infinity)
                            .frame(height: 50)
                            .background(Color.accentColor)
                            .cornerRadius(14)
                    }
                    .padding(.horizontal, 16)
                    .padding(.top, 10)
                }
                .padding(.bottom, 24)
            }
            .background(Color("BackgroundColor").ignoresSafeArea())
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    Button(action: { dismiss() }) {
                        Image(systemName: "xmark.circle.fill")
                            .foregroundColor(.secondary)
                            .font(.title3)
                    }
                    .accessibilityLabel(Text(LocalizationManager.string(for: "action_close", lang: lang)))
                }
            }
        }
        .presentationDetents([.medium, .large])
        .presentationDragIndicator(.visible)
    }
}

struct ShareGuideSheet: View {
    let lang: String
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 20) {
                    VStack(spacing: 8) {
                        ZStack {
                            Circle()
                                .fill(Color.blue.opacity(0.15))
                                .frame(width: 64, height: 64)
                            Image(systemName: "square.and.arrow.up.fill")
                                .font(.system(size: 30, weight: .bold))
                                .foregroundColor(.blue)
                        }
                        .padding(.top, 12)

                        Text(LocalizationManager.string(for: "share_guide_title", lang: lang))
                            .font(.title2)
                            .fontWeight(.bold)
                            .multilineTextAlignment(.center)

                        Text(LocalizationManager.string(for: "share_guide_subtitle", lang: lang))
                            .font(.subheadline)
                            .foregroundColor(.secondary)
                            .multilineTextAlignment(.center)
                            .padding(.horizontal)
                    }

                    VStack(spacing: 12) {
                        GuideStepCard(
                            stepNumber: "1",
                            iconName: "music.note",
                            iconColor: .blue,
                            title: LocalizationManager.string(for: "share_step1_title", lang: lang),
                            description: LocalizationManager.string(for: "share_step1_desc", lang: lang)
                        )

                        GuideStepCard(
                            stepNumber: "2",
                            iconName: "ellipsis.circle.fill",
                            iconColor: .orange,
                            title: LocalizationManager.string(for: "share_step2_title", lang: lang),
                            description: LocalizationManager.string(for: "share_step2_desc", lang: lang)
                        )

                        GuideStepCard(
                            stepNumber: "3",
                            iconName: "star.fill",
                            iconColor: SongFlipTheme.emerald,
                            title: LocalizationManager.string(for: "share_step3_title", lang: lang),
                            description: LocalizationManager.string(for: "share_step3_desc", lang: lang)
                        )
                    }
                    .padding(.horizontal, 16)

                    Button(action: {
                        UIImpactFeedbackGenerator(style: .light).impactOccurred()
                        dismiss()
                    }) {
                        Text(LocalizationManager.string(for: "btn_done", lang: lang))
                            .font(.headline)
                            .foregroundColor(.white)
                            .frame(maxWidth: .infinity)
                            .frame(height: 50)
                            .background(Color.accentColor)
                            .cornerRadius(14)
                    }
                    .padding(.horizontal, 16)
                    .padding(.top, 10)
                }
                .padding(.bottom, 24)
            }
            .background(Color("BackgroundColor").ignoresSafeArea())
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    Button(action: { dismiss() }) {
                        Image(systemName: "xmark.circle.fill")
                            .foregroundColor(.secondary)
                            .font(.title3)
                    }
                    .accessibilityLabel(Text(LocalizationManager.string(for: "action_close", lang: lang)))
                }
            }
        }
        .presentationDetents([.medium, .large])
        .presentationDragIndicator(.visible)
    }
}

struct GuideStepCard: View {
    let stepNumber: String
    let iconName: String
    let iconColor: Color
    let title: String
    let description: String

    var body: some View {
        HStack(alignment: .top, spacing: 14) {
            ZStack {
                Circle()
                    .fill(iconColor.opacity(0.15))
                    .frame(width: 36, height: 36)
                Image(systemName: iconName)
                    .font(.system(size: 16, weight: .bold))
                    .foregroundColor(iconColor)
            }

            VStack(alignment: .leading, spacing: 4) {
                Text(title)
                    .font(.subheadline)
                    .fontWeight(.bold)
                    .foregroundColor(.primary)

                Text(description)
                    .font(.caption)
                    .foregroundColor(.secondary)
                    .fixedSize(horizontal: false, vertical: true)
                    .lineSpacing(2)
            }

            Spacer(minLength: 0)
        }
        .padding(14)
        .background(Color("CardBackgroundColor"))
        .cornerRadius(14)
        .overlay(
            RoundedRectangle(cornerRadius: 14)
                .stroke(Color(uiColor: .separator).opacity(0.25), lineWidth: 1)
        )
    }
}
