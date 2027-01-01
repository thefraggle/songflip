package de.goork.songflip

import androidx.compose.ui.graphics.Color
import de.goork.songflip.data.SettingsRepository
import de.goork.songflip.ui.ServiceInfo
import de.goork.songflip.ui.components.HomeStatusDisplay
import de.goork.songflip.ui.components.TargetServicePartition
import de.goork.songflip.ui.components.partitionTargetServices
import de.goork.songflip.ui.components.resolveHomeStatusDisplay
import de.goork.songflip.ui.viewmodel.MainUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class UiDesignParityTest {

    private fun resolveRepoFile(relativePath: String): File {
        val cwd = File(System.getProperty("user.dir") ?: ".")
        val candidates = listOf(
            File(cwd, relativePath),
            File(cwd, "../$relativePath")
        )
        return candidates.firstOrNull { it.exists() }
            ?: error("Could not locate $relativePath from ${cwd.absolutePath}")
    }

    private fun sampleServices(): List<ServiceInfo> = listOf(
        "youtubeMusic", "appleMusic", "spotify", "tidal", "deezer",
        "amazonMusic", "soundcloud", "qobuz", "audiomack", "idagio", "anghami"
    ).mapIndexed { index, key ->
        ServiceInfo(key = key, nameResId = index, brandColor = Color.White, iconResId = index)
    }

    @Test
    fun defaultThemeMode_isDarkAcrossAndroidAndIos() {
        assertEquals("dark", SettingsRepository.DEFAULT_THEME_MODE)
        assertEquals("dark", MainUiState().themeMode)

        val settingsSwift = resolveRepoFile("iosApp/SongFlip/SongFlip/SettingsModel.swift").readText()
        assertTrue(
            "iOS SettingsModel should default theme_mode to \"dark\"",
            settingsSwift.contains("storage.string(forKey: \"theme_mode\") ?? \"dark\"")
        )
    }

    @Test
    fun partitionTargetServices_prioritizesInstalledKeepsSelectedVisibleAndCollapsesRest() {
        val services = sampleServices()

        // Case A: 2 installed, selectedKey is an uninstalled niche service ("idagio")
        val partA: TargetServicePartition = partitionTargetServices(
            services = services,
            installedKeys = setOf("spotify", "tidal"),
            selectedKey = "idagio",
            isExpanded = false,
            minCollapsedCount = 4
        )
        val visibleKeysA = partA.visible.map { it.key }
        assertTrue(visibleKeysA.contains("spotify"))
        assertTrue(visibleKeysA.contains("tidal"))
        assertTrue(visibleKeysA.contains("idagio"))
        assertTrue(partA.visible.size in 4..5)
        assertEquals(services.size - partA.visible.size, partA.hiddenCount)
        assertTrue(partA.hiddenCount > 0)
        assertEquals(visibleKeysA.distinct().size, visibleKeysA.size)

        // Case B: 6 installed apps -> all 6 installed (+ selected if outside) must be visible immediately
        val installedSix = setOf("spotify", "appleMusic", "tidal", "deezer", "qobuz", "soundcloud")
        val partB = partitionTargetServices(
            services = services,
            installedKeys = installedSix,
            selectedKey = "anghami",
            isExpanded = false,
            minCollapsedCount = 4
        )
        val visibleKeysB = partB.visible.map { it.key }
        assertTrue(visibleKeysB.containsAll(installedSix))
        assertTrue(visibleKeysB.contains("anghami"))
        assertTrue(partB.visible.size >= 6)
        assertEquals(services.size - partB.visible.size, partB.hiddenCount)

        // Case C: Expanded -> all services visible, 0 hidden
        val partC = partitionTargetServices(
            services = services,
            installedKeys = setOf("spotify"),
            selectedKey = "spotify",
            isExpanded = true,
            minCollapsedCount = 4
        )
        assertEquals(services.size, partC.visible.size)
        assertEquals(0, partC.hiddenCount)
    }

    @Test
    fun resolveHomeStatusDisplay_eliminatesRedundantGreenCards() {
        // Case A: Not configured (0 hosts), not paused -> only SetupCard, no LiveStatusBanner
        val caseA: HomeStatusDisplay = resolveHomeStatusDisplay(
            isCurrentlyPaused = false,
            enabledHosts = 0,
            linksActive = false,
            blockedCount = 0
        )
        assertFalse(caseA.showLiveStatusBanner)
        assertTrue(caseA.showSetupCard)

        // Case B: Configured (22 hosts), 0 conflicts, not paused -> single compact LiveStatusBanner
        val caseB = resolveHomeStatusDisplay(
            isCurrentlyPaused = false,
            enabledHosts = 22,
            linksActive = true,
            blockedCount = 0
        )
        assertTrue(caseB.showLiveStatusBanner)
        assertTrue(caseB.showDomainCountInLiveBanner)
        assertFalse(caseB.showSetupCard)

        // Case C: Configured with conflicts -> show both so conflict badge stays visible
        val caseC = resolveHomeStatusDisplay(
            isCurrentlyPaused = false,
            enabledHosts = 20,
            linksActive = true,
            blockedCount = 2
        )
        assertTrue(caseC.showLiveStatusBanner)
        assertTrue(caseC.showSetupCard)

        // Case D: Paused with 0 hosts -> show both
        val caseD = resolveHomeStatusDisplay(
            isCurrentlyPaused = true,
            enabledHosts = 0,
            linksActive = false,
            blockedCount = 0
        )
        assertTrue(caseD.showLiveStatusBanner)
        assertTrue(caseD.showSetupCard)
    }

    @Test
    fun iosBrandIconsAndNightSlateTokens_matchWebAndAndroid() {
        val platformIcons = listOf(
            "ic_spotify", "ic_apple_music", "ic_youtube_music", "ic_tidal",
            "ic_deezer", "ic_amazon_music", "ic_soundcloud", "ic_qobuz",
            "ic_audiomack", "ic_idagio", "ic_anghami", "ic_bandcamp", "ic_beatport"
        )
        val mainIcons = platformIcons + "ic_songflip_mark"

        val vectorPreservedRegex = Regex("\"preserves-vector-representation\"\\s*:\\s*true")
        mainIcons.forEach { name ->
            val contents = resolveRepoFile("iosApp/SongFlip/SongFlip/Assets.xcassets/$name.imageset/Contents.json").readText()
            assertTrue("Missing preserves-vector-representation in $name", vectorPreservedRegex.containsMatchIn(contents))
            val svg = resolveRepoFile("iosApp/SongFlip/SongFlip/Assets.xcassets/$name.imageset/$name.svg").readText()
            assertTrue("SVG $name must contain <svg and <path", svg.contains("<svg") && svg.contains("<path"))
        }

        platformIcons.forEach { name ->
            val contents = resolveRepoFile("iosApp/SongFlip/SongFlipShareExtension/Assets.xcassets/$name.imageset/Contents.json").readText()
            assertTrue("ShareExtension missing preserves-vector-representation in $name", vectorPreservedRegex.containsMatchIn(contents))
            val svg = resolveRepoFile("iosApp/SongFlip/SongFlipShareExtension/Assets.xcassets/$name.imageset/$name.svg").readText()
            assertTrue("ShareExtension SVG $name must contain <svg and <path", svg.contains("<svg") && svg.contains("<path"))
        }

        val bgJson = resolveRepoFile("iosApp/SongFlip/SongFlip/Assets.xcassets/BackgroundColor.colorset/Contents.json").readText()
        assertTrue("BackgroundColor dark must use NightSlate950 #070B12", bgJson.contains("0.027") && bgJson.contains("0.043") && bgJson.contains("0.071"))

        val cardJson = resolveRepoFile("iosApp/SongFlip/SongFlip/Assets.xcassets/CardBackgroundColor.colorset/Contents.json").readText()
        assertTrue("CardBackgroundColor dark must use NightSlate900 #0F172A", cardJson.contains("0.059") && cardJson.contains("0.090") && cardJson.contains("0.165"))

        val swiftFilesToCheck = listOf(
            "iosApp/SongFlip/SongFlip/ContentView.swift",
            "iosApp/SongFlip/SongFlip/HistorySheetView.swift",
            "iosApp/SongFlip/SongFlip/QuickTargetPickerSheetView.swift",
            "iosApp/SongFlip/SongFlip/SearchSheetView.swift",
            "iosApp/SongFlip/SongFlip/ClipboardSmartBannerView.swift",
            "iosApp/SongFlip/SongFlip/ActivePlaylistBannerView.swift",
            "iosApp/SongFlip/SongFlip/ProNudgeBannerCardView.swift",
            "iosApp/SongFlip/SongFlip/GuideCardsSectionView.swift"
        )
        swiftFilesToCheck.forEach { path ->
            val text = resolveRepoFile(path).readText()
            assertFalse("$path must not use hardcoded Color.green", text.contains("Color.green"))
            assertFalse("$path must not use hardcoded .foregroundColor(.green)", text.contains(".foregroundColor(.green)"))
            assertFalse("$path must not use hardcoded .tint(.green)", text.contains(".tint(.green)"))
        }
    }

    @Test
    fun playlistSheet_supportsTrackTapFallbackUrlAndPreventsIosTextTruncation() {
        val trackCardKt = resolveRepoFile("app/src/main/java/de/goork/songflip/ui/components/playlist/PlaylistTrackListCard.kt").readText()
        assertTrue("PlaylistTrackListCard must accept onTrackClick", trackCardKt.contains("onTrackClick"))
        assertTrue("PlaylistTrackListCard rows must be clickable for matched tracks", trackCardKt.contains("clickable"))

        val sheetKt = resolveRepoFile("app/src/main/java/de/goork/songflip/ui/components/PlaylistConvertBottomSheet.kt").readText()
        assertTrue("PlaylistConvertBottomSheet must wire onTrackClick", sheetKt.contains("onTrackClick"))
        assertTrue("PlaylistConvertBottomSheet must fall back to firstMatchedTrackUrl", sheetKt.contains("firstMatchedTrackUrl"))

        val iosPlaylistSwift = resolveRepoFile("iosApp/SongFlip/SongFlip/PlaylistConverterView.swift").readText()
        assertTrue("PlaylistConverterView must support openTrackInTargetPlayer", iosPlaylistSwift.contains("openTrackInTargetPlayer"))
        assertTrue("PlaylistConverterView must prevent truncation on playlist_no_batch_queue_desc", iosPlaylistSwift.contains("fixedSize(horizontal: false, vertical: true)"))

        val iosContentSwift = resolveRepoFile("iosApp/SongFlip/SongFlip/ContentView.swift").readText()
        assertTrue("ContentView search bar must use Spacer(minLength: 0)", iosContentSwift.contains("Spacer(minLength: 0)"))
        assertTrue("ContentView Listen & Flip button must fix horizontal size", iosContentSwift.contains("fixedSize(horizontal: true, vertical: false)"))

        val deStrings = resolveRepoFile("app/src/main/res/values-de/strings.xml").readText()
        val enStrings = resolveRepoFile("app/src/main/res/values/strings.xml").readText()
        val deLine = deStrings.lines().first { it.contains("playlist_no_batch_queue_desc") }
        val enLine = enStrings.lines().first { it.contains("playlist_no_batch_queue_desc") }
        assertFalse("DE playlist_no_batch_queue_desc must not say unten", deLine.contains("unten"))
        assertFalse("EN playlist_no_batch_queue_desc must not say below", enLine.contains("below"))
    }

    @Test
    fun playlistSheet_usesScrollableContainerWithNavBarPaddingAndIosItemSheet() {
        val sheetKt = resolveRepoFile("app/src/main/java/de/goork/songflip/ui/components/PlaylistConvertBottomSheet.kt").readText()
        assertTrue("PlaylistConvertBottomSheet must use navigationBarsPadding", sheetKt.contains("navigationBarsPadding()"))
        assertTrue("PlaylistConvertBottomSheet must use verticalScroll", sheetKt.contains("verticalScroll("))

        val iosContentSwift = resolveRepoFile("iosApp/SongFlip/SongFlip/ContentView.swift").readText()
        assertTrue("ContentView must use .sheet(item: \$activePlaylistSheet)", iosContentSwift.contains(".sheet(item: \$activePlaylistSheet)"))
        assertFalse("ContentView must not use .sheet(isPresented: \$showingPlaylistNotice)", iosContentSwift.contains(".sheet(isPresented: \$showingPlaylistNotice)"))

        val iosAppSwift = resolveRepoFile("iosApp/SongFlip/SongFlip/SongFlipApp.swift").readText()
        assertTrue("SongFlipApp must handle songflip://playlist", iosAppSwift.contains("case \"playlist\":"))
    }

    @Test
    fun iosShareExtension_definesIsProUserBeforePlaylistShareTask() {
        val shareVc = resolveRepoFile("iosApp/SongFlip/SongFlipShareExtension/ShareViewController.swift").readText()
        val fnBody = shareVc.substringAfter("private func shareUniversalLinkFromPicker")
        val isProDefIdx = fnBody.indexOf("let isProUser = SharedKeychainStore.isProActive(legacyDefaults: defaults)")
        val taskIdx = fnBody.indexOf("Task.detached")
        assertTrue("shareUniversalLinkFromPicker must define isProUser", isProDefIdx >= 0)
        assertTrue("shareUniversalLinkFromPicker must define isProUser before Task.detached", taskIdx > isProDefIdx)
    }

    @Test
    fun issue302_optInGhostFilterConfidenceAndOneTapDisambiguationParity() {
        val engineKt = resolveRepoFile("shared/src/commonMain/kotlin/de/goork/songflip/core/engine/PlaylistConverterEngine.kt").readText()
        assertFalse(
            "PlaylistConverterEngine must not silently strip suspected ghost tracks via cleanGhostAndAiTracks()",
            engineKt.contains(".cleanGhostAndAiTracks()")
        )

        val trackCardKt = resolveRepoFile("app/src/main/java/de/goork/songflip/ui/components/playlist/PlaylistTrackListCard.kt").readText()
        assertTrue("PlaylistTrackListCard must render resolvedMatchConfidence", trackCardKt.contains("resolvedMatchConfidence()"))
        assertTrue("PlaylistTrackListCard must expose onRefineTrack", trackCardKt.contains("onRefineTrack"))

        val bannersKt = resolveRepoFile("app/src/main/java/de/goork/songflip/ui/components/playlist/PlaylistNoticeBanners.kt").readText()
        assertTrue("PlaylistNoticeBanners must use native Switch for opt-in ghost filter", bannersKt.contains("Switch("))
        assertTrue("PlaylistNoticeBanners must use playlist_ghost_filter_toggle", bannersKt.contains("playlist_ghost_filter_toggle"))

        val iosPlaylistSwift = resolveRepoFile("iosApp/SongFlip/SongFlip/PlaylistConverterView.swift").readText()
        assertTrue("PlaylistConverterView must use native Toggle for opt-in ghost filter", iosPlaylistSwift.contains("Toggle("))
        assertTrue("PlaylistConverterView must render playlist_confidence_fallback", iosPlaylistSwift.contains("playlist_confidence_fallback"))
        assertTrue("PlaylistConverterView must open DisambiguationSheetView for 1-tap version switch", iosPlaylistSwift.contains("DisambiguationSheetView("))
        assertFalse("PlaylistConverterView must not use purple AI slop banner", iosPlaylistSwift.contains("Color.purple"))
        assertFalse("PlaylistConverterView must not use hardcoded Color.green", iosPlaylistSwift.contains("Color.green"))
    }

    @Test
    fun iosSheets_useDeterministicOnDismissHandoverWithoutTimerRacesOrEmptyViewWrappers() {
        val iosContent = resolveRepoFile("iosApp/SongFlip/SongFlip/ContentView.swift").readText()
        assertTrue("ContentView must define PendingRootModal", iosContent.contains("private enum PendingRootModal"))
        assertTrue("ContentView must define presentRootModal(", iosContent.contains("private func presentRootModal("))
        assertTrue("ContentView must define flushPendingRootModal()", iosContent.contains("private func flushPendingRootModal()"))

        val onDismissCount = Regex("""onDismiss:\s*flushPendingRootModal""").findAll(iosContent).count()
        assertTrue("Expected at least 8 root sheets wired with onDismiss: flushPendingRootModal, found $onDismissCount", onDismissCount >= 8)

        assertFalse("ContentView must not use 0.35s asyncAfter sheet handover timers", iosContent.contains("deadline: .now() + 0.35"))
        assertFalse("ContentView must not use 0.3s asyncAfter sheet handover timers", iosContent.contains("deadline: .now() + 0.3)"))

        val paywallSheetSection = iosContent
            .substringAfter(".sheet(isPresented: \$showingPaywallSheet, onDismiss: flushPendingRootModal)")
            .substringBefore(".sheet(item: \$activeQuickPickerSheet")
        assertFalse(
            "Paywall sheet must not wrap ProPaywallSheetView in an EmptyView-producing if guard",
            paywallSheetSection.contains("if ProManager.purchasesEnabled")
        )

        val iosListen = resolveRepoFile("iosApp/SongFlip/SongFlip/ListenAndFlipSheetView.swift").readText()
        assertTrue("ListenAndFlipSheetView must use item-based .sheet(item: \$activeQuickPicker)", iosListen.contains(".sheet(item: \$activeQuickPicker)"))
        assertFalse("ListenAndFlipSheetView must not use .sheet(isPresented: \$showingQuickPicker)", iosListen.contains(".sheet(isPresented: \$showingQuickPicker)"))
        assertFalse("ListenAndFlipSheetView must not use asyncAfter timers for paywall handover", iosListen.contains("asyncAfter"))
    }

    @Test
    fun iosAcousticRecognizer_retainsShazamSessionEnforcesTimeoutAndCancellation() {
        val acousticSwift = resolveRepoFile("iosApp/SongFlip/SongFlip/AcousticRecognizer.swift").readText()
        assertTrue("ShazamSessionBox must retain SHSession explicitly", acousticSwift.contains("private var retainedSession: SHSession?"))
        assertTrue("ShazamSessionBox must expose retainSession(", acousticSwift.contains("func retainSession("))
        assertTrue("ShazamSessionBox must clear retainedSession on completion", acousticSwift.contains("retainedSession = nil"))
        assertTrue("ShazamSessionBox must clear session delegate on completion", acousticSwift.contains("session?.delegate = nil"))
        assertFalse(
            "AcousticRecognizer must not rely on objc_setAssociatedObject for session retention",
            acousticSwift.contains("objc_setAssociatedObject(session, \"box\"")
        )
        assertTrue("AcousticRecognizer must track active single-match boxes", acousticSwift.contains("activeSingleMatchBoxes"))
        assertTrue("matchSingleSignatureOutcome must use withTaskCancellationHandler", acousticSwift.contains("withTaskCancellationHandler"))
        assertTrue(
            "matchSingleSignatureOutcome must enforce a bounded timeout",
            acousticSwift.contains("singleMatchTimeoutSeconds") && acousticSwift.contains("shazam_match_timeout")
        )
        assertTrue(
            "ShazamSessionBox must resume continuation atomically",
            acousticSwift.contains("tryResumeContinuation") && acousticSwift.contains("tryMarkResumed")
        )
    }

    @Test
    fun quickPickerPlatforms_normalizeToggleAndIosParity() {
        val all = SettingsRepository.ALL_QUICK_PICKER_PLATFORM_KEYS
        assertEquals(11, all.size)

        // null or blank -> all 11 platforms
        assertEquals(all.toSet(), SettingsRepository.normalizeQuickPickerPlatforms(null, all))
        assertEquals(all.toSet(), SettingsRepository.normalizeQuickPickerPlatforms("  ", all))

        // Unknown keys dropped; < 2 valid keys -> fallback to all 11
        assertEquals(
            all.toSet(),
            SettingsRepository.normalizeQuickPickerPlatforms("spotify,unknown_service", all)
        )

        // >= 2 valid keys preserved
        assertEquals(
            setOf("spotify", "appleMusic"),
            SettingsRepository.normalizeQuickPickerPlatforms("spotify,appleMusic,invalid", all)
        )

        // Toggle guards: cannot drop below 2 platforms
        val two = setOf("spotify", "appleMusic")
        assertEquals(two, SettingsRepository.toggleQuickPickerPlatformInSet(two, "spotify", all))
        assertEquals(
            setOf("spotify", "appleMusic", "tidal"),
            SettingsRepository.toggleQuickPickerPlatformInSet(two, "tidal", all)
        )
        assertEquals(
            setOf("spotify", "appleMusic"),
            SettingsRepository.toggleQuickPickerPlatformInSet(setOf("spotify", "appleMusic", "tidal"), "tidal", all)
        )

        // iOS parity check for shared App Group key
        val settingsSwift = resolveRepoFile("iosApp/SongFlip/SongFlip/SettingsModel.swift").readText()
        val quickPickerSwift = resolveRepoFile("iosApp/SongFlip/SongFlip/QuickTargetPickerSheetView.swift").readText()
        val shareVcSwift = resolveRepoFile("iosApp/SongFlip/SongFlipShareExtension/ShareViewController.swift").readText()
        assertTrue(settingsSwift.contains("quick_picker_platforms"))
        assertTrue(quickPickerSwift.contains("resolveQuickPickerChoices"))
        assertTrue(shareVcSwift.contains("quick_picker_platforms"))
    }

    @Test
    fun brandLogosAndProCrownBadges_replaceLegacySingleNoteAndDiamondEmojis() {
        val qsTileXml = resolveRepoFile("app/src/main/res/drawable/ic_qs_tile.xml").readText()
        assertFalse("ic_qs_tile.xml must not use legacy single-note path", qsTileXml.contains("10.55"))

        val iosMarkSvg = resolveRepoFile("iosApp/SongFlip/SongFlip/Assets.xcassets/ic_songflip_mark.imageset/ic_songflip_mark.svg").readText()
        assertFalse("ic_songflip_mark.svg must not use legacy single-note path", iosMarkSvg.contains("10.55"))

        val requiredAssets = listOf(
            "app/src/main/res/drawable-nodpi/ic_songflip_logo.webp",
            "app/src/main/res/drawable-nodpi/ic_songflip_pro_logo.webp",
            "app/src/main/res/drawable/ic_pro_crown.xml",
            "iosApp/SongFlip/SongFlip/Assets.xcassets/ic_songflip_logo.imageset/ic_songflip_logo.png",
            "iosApp/SongFlip/SongFlip/Assets.xcassets/ic_songflip_logo.imageset/Contents.json",
            "iosApp/SongFlip/SongFlip/Assets.xcassets/ic_songflip_pro_logo.imageset/ic_songflip_pro_logo.png",
            "iosApp/SongFlip/SongFlip/Assets.xcassets/ic_songflip_pro_logo.imageset/Contents.json",
            "iosApp/SongFlip/SongFlipShareExtension/Assets.xcassets/ic_songflip_logo.imageset/ic_songflip_logo.png",
            "iosApp/SongFlip/SongFlipShareExtension/Assets.xcassets/ic_songflip_logo.imageset/Contents.json"
        )
        requiredAssets.forEach { path ->
            assertTrue("Missing brand asset: $path", resolveRepoFile(path).exists())
        }

        val headerBanner = resolveRepoFile("app/src/main/java/de/goork/songflip/ui/components/HeaderBanner.kt").readText()
        assertTrue("HeaderBanner must use SongFlipLogoBadge", headerBanner.contains("SongFlipLogoBadge"))
        assertFalse("HeaderBanner must not use ic_qs_tile", headerBanner.contains("ic_qs_tile"))

        val iosTheme = resolveRepoFile("iosApp/SongFlip/SongFlip/SongFlipTheme.swift").readText()
        assertTrue("SongFlipLogoBadgeView must use ic_songflip_logo", iosTheme.contains("ic_songflip_logo"))

        val settingsProCard = resolveRepoFile("app/src/main/java/de/goork/songflip/ui/components/settings/SettingsProCard.kt").readText()
        val androidPaywall = resolveRepoFile("app/src/main/java/de/goork/songflip/ui/components/ProPaywallBottomSheet.kt").readText()
        val iosSettings = resolveRepoFile("iosApp/SongFlip/SongFlip/SettingsSheetView.swift").readText()
        val iosPaywall = resolveRepoFile("iosApp/SongFlip/SongFlip/ProPaywallSheetView.swift").readText()

        assertTrue("SettingsProCard must use SongFlipProLogoBadge", settingsProCard.contains("SongFlipProLogoBadge"))
        assertTrue("ProPaywallBottomSheet must use SongFlipProLogoBadge", androidPaywall.contains("SongFlipProLogoBadge"))
        assertFalse("ProPaywallBottomSheet must not use party popper emoji", androidPaywall.contains("\uD83C\uDF89"))
        assertTrue("SettingsSheetView must use SongFlipProLogoBadgeView", iosSettings.contains("SongFlipProLogoBadgeView"))
        assertTrue("ProPaywallSheetView must use SongFlipProLogoBadgeView", iosPaywall.contains("SongFlipProLogoBadgeView"))
        assertFalse("ProPaywallSheetView must not use party popper emoji", iosPaywall.contains("\uD83C\uDF89"))
        assertFalse("ProPaywallSheetView must not use Color.green", iosPaywall.contains("Color.green"))

        val diamondEmoji = "\uD83D\uDC8E"
        resolveRepoFile("app/src/main/java").walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .forEach { file ->
                val text = file.readText()
                assertFalse("${file.name} must not contain diamond emoji", text.contains(diamondEmoji))
                assertFalse("${file.name} must not use Icons.Outlined.Diamond", text.contains("Icons.Outlined.Diamond"))
            }

        resolveRepoFile("iosApp/SongFlip").walkTopDown()
            .filter { it.isFile && it.extension == "swift" }
            .forEach { file ->
                val text = file.readText()
                assertFalse("${file.name} must not contain diamond emoji", text.contains(diamondEmoji))
            }

        val enStrings = resolveRepoFile("app/src/main/res/values/strings.xml").readText()
        val deStrings = resolveRepoFile("app/src/main/res/values-de/strings.xml").readText()
        val xcstrings = resolveRepoFile("iosApp/SongFlip/SongFlip/Localizable.xcstrings").readText()
        assertTrue("EN playlist_import_file_btn must mention .zip", enStrings.contains(".m3u8, .csv, .xml, .json, .zip"))
        assertTrue("DE playlist_import_file_btn must mention .zip", deStrings.contains(".m3u8, .csv, .xml, .json, .zip"))
        assertTrue("iOS playlist_import_file_btn must mention .zip", xcstrings.contains(".m3u8, .csv, .xml, .json, .zip"))
    }
}
