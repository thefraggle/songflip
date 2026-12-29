# SongFlip Architecture & Internals 🏛️

This document outlines the technical design, architectural patterns, and resolution pipeline powering **SongFlip**.

SongFlip is designed to solve a simple problem with high engineering rigor: **How to intercept, resolve, and redirect cross-platform music links with sub-50ms latency, zero intermediate UI, and no ad trackers or user profiling.**

---

## 1. High-Level System Overview

SongFlip operates across four client layers (Android, iOS, Desktop Browser Extension, Web) backed by a shared Kotlin Multiplatform engine and a serverless edge cache:

```mermaid
graph TD
    A["Incoming Music Link (WhatsApp, Telegram, Browser)"] --> B["Native OS Interception Layer"]
    B -->|"Android: App Links / Intent Filter"| C["Regex Extraction & Parameter Sanitization"]
    B -->|"iOS: Share Extension / Action Button"| C
    B -->|"Web: songflip.link / SSR"| C

    C --> D["KMP Shared Core (Resolution Pipeline)"]

    D --> E{"L1 Local Cache (Memory / KV Store)"}
    E -->|"Hit (<5ms)"| H["Direct Playback Launch Intent"]
    E -->|"Miss"| F{"L2 Edge Cache (Firestore Short-Hash / Pro Tier)"}
    
    F -->|"Hit (~30-50ms)"| H
    F -->|"Miss"| G["L3 Multi-Source Upstream Engine"]
    
    G -->|"Odesli / Shazam / Deezer / YouTube Scraper"| I["Entity Matching & Normalization"]
    I --> J["Write to L1 & L2 Edge Cache"]
    J --> H
```

---

## 2. The Resolution Pipeline (Step-by-Step)

### Step 1: Deterministic URL Sanitization & Robust Search Normalization
Music streaming services append aggressive tracking clutters to share links (e.g. `?si=...`, `?context=...`, `?utm_source=...`, `intl-*` subdomains).
Before hashing or resolving, the URL is strictly canonicalized:
- Tracking query parameters are stripped, bounded social redirect wrappers (`unwrapSocialRedirectUrl`, max 3 hops for `youtube.com/redirect?q=...`, `l.facebook.com/l.php`, `l.instagram.com`) plus Firebase Dynamic Links (`*.app.goo.gl`, `*.page.link` `?link=...`) are unwrapped before validation, normalization, and entity detection, and strict query-parameter boundaries (`[?&]i=(\d+)` preventing `?si=` collisions, clean `watch?v=<id>` canonicalization stripping `&list=`/`&t=`) are enforced. `ShortLinkResolver` (`#299`) falls back across HTTP `HEAD`/`GET` `Location` headers and HTML canonical metadata (`og:url`, `link[rel="canonical"]`, `meta refresh`) over multiple hops without caching unresolved shortlink domains (`on.soundcloud.com`, `soundcloud.app.goo.gl`).
- Canonical entity types (`track`, `album`, `artist`, `playlist`, `podcast`) and platform IDs are extracted via regex guards (including Last.fm `/+noredirect/` track/album routes).
- Eliminating tracking parameters maximizes cache hit rates across different social networks.
- **Strict Host & Domain Verification (`isHostOrSubdomain`):** URL parsing validates hostnames against explicit service domains (and subdomains) instead of substring matching, preventing spoofed URLs (e.g. `evil-spotify.com`, `notspotify.com`) from triggering matching or query extraction.
- **Search Query & Symbol Sanitization (`cleanSearchQuery`):** Fallback and deep-search queries are automatically sanitized across KMP and backend pipelines—stripping noise tags (`- 2011 Remaster`, `(Radio Edit)`, `[Live]`), disruptive search-breaking symbols (`+`, `&`, `#`, `|`, `/`, `:`, quotes), variation selectors, and emojis (`🎙️`, `🔥`) into clean whitespace. This prevents index failures on strict full-text search engines (such as Pocket Casts, Apple Podcasts, Spotify search operators, Tidal, and Deezer).
- **Context-Sensitive Video Title Cleaning (`cleanVideoTitle`) & Remix Safeguards (v1.13.3 / #208):** Strips bracketed and parenthesized video clutter (`[Official Music Video]`, `(Lyrics)`, `[4K 60FPS]`, `(Visualizer)`, `(Audio)`) from YouTube oEmbed and web titles while context-sensitively preserving authentic musical attributes (`(XYZ Remix)`, `(Live at Wembley)`). In `ResolverUtils.findBestCandidate()`, candidate ranking across Apple Music, Deezer, Tidal, and Qobuz penalizes unrequested remixes (`-120`) to protect original studio tracks from remix traps, while rewarding remix candidates when explicitly requested.

### Step 2: Tiered Caching Architecture

| Tier | Technology | Latency | Scope & Invalidation |
|---|---|---|---|
| **L1 (Local)** | In-Memory + SQLDelight ACID SQLite Store (`songflip_store.db`, WAL mode) | `< 5 ms` | Device-only (shared across iOS App Group `group.de.goork.songflip` & Android). Sub-millisecond playback launch for repeated tracks with automatic legacy JSON migration. Resolver hits are fresh for 7 days; conversion history and favorites are retained indefinitely (favorites pinned: up to 10 in Free tier, unlimited in Pro). Always active on all devices. |
| **L2 (Edge Cache)** | Serverless Firestore Edge *(Pro Tier read / Crowdsourced write)* | `~30–50 ms` | Global, indexed via 12-char SHA-256 short hashes (`/resolve` & `/ingest`). Reading is reserved for SongFlip PRO & Web Converter (`songflip.link/s/...`), while background ingestion is crowdsourced across all platforms (Android, iOS, Web). |
| **L3 (Upstream)** | Multi-Provider Aggregator | `~200–500 ms` | Cold fallback only. Queries Odesli, iTunes Search API, Deezer Catalog API, Qobuz Public API, and Shazam REST directly from the client. |

> **Architectural Note on Tiering:** SongFlip's client engine is completely autonomous and operates with 100% functionality on device using L1 + L3 alone. The L2 Edge Cache is an optional, serverless performance tier that eliminates client-side network roundtrips for popular music entities.

### Step 3: Self-Healing & Edge Cases
- **Playlist Entity Interception:** While standard redirect flows focus on single tracks and albums, incoming playlist URLs (`/playlist/...`) are intercepted early and routed to the **Universal Playlist Converter (v1.4+)** bottom sheet in the native client rather than failing (tracked via `playlist_routed`).
- **Dedicated Cross-Platform Podcast Resolution (v1.6+):** Shared podcast episodes and shows (Spotify, Apple Podcasts, YouTube Music, Pocket Casts, Deezer, Amazon Music) are resolved via a dedicated pipeline (`isPodcastUrl()`) using iTunes Lookup API metadata, OpenGraph scraping, serverless L2 caching (`l2_podcast_cache`), and direct deep-search intents (`ResolutionResult.Podcast`), complete with emerald FlipPages and embedded audio playback.
- **Audiobook Interception & Notice:** Due to closed ecosystems and DRM restrictions, audiobooks (e.g. `open.spotify.com/audiobook/...`) are intercepted early (`isAudiobookUrl()`) and short-circuited with a structured explanation (`ResolutionResult.PodcastOrAudiobook`) to prevent 404s or broken redirects.
- **Social Sessions & Personal Profiles (Spotify Blend, Jam, Live, Users):** Non-music session links (such as `open.spotify.com/blend/` or `/jam/`) cannot be converted across providers. SongFlip intercepts these via `isSocialOrSessionUrl()` and seamlessly forwards them directly to the native host app (`ResolutionResult.UnsupportedEntity`), tracking `unsupported_entity_intercepted` instead of error events.
- **Fast-Fail Foreign Domain Interception (v1.9.11 / #132):** When users share social video or generic web links (e.g. `vm.tiktok.com`, `instagram.com/reel/...`, `musiccloud.io`) via the system share sheet, `SongLinkEngine` checks `UrlUtils.isSupportedMusicOrAggregatorUrl(canonicalUrl)` immediately after shortlink expansion. Unrecognized domains short-circuit with `ResolutionResult.UnsupportedEntity(entityType = "unsupported_domain")` without making an upstream API request, display a localized tip pointing to **Listen & Flip**, and forward the original URL without delay while logging `unsupported_entity_intercepted` instead of `link_flip_failed`.
- **YouTube Shorts Normalization:** Shared YouTube Shorts links (`youtube.com/shorts/{id}`) are automatically canonicalized into full video/track links (`music.youtube.com/watch?v={id}`), enabling immediate cross-platform flipping without failure.
- **Self-Titled Albums:** Search APIs frequently map an album name (matching the artist's name) to a single track video instead of the album playlist. SongFlip enforces strict entity type validation (`music.youtube.com/playlist?list=OLAK5uy_...` for albums) to prevent single-video downgrades.
- **Shazam Links (hardened v1.15.17):** Apple's Shazam CDN blocks standard user agents with HTTP 405, and `/song/<id>/<slug>` discovery pages return HTTP 204 on `amp.shazam.com/discovery/v5/.../track/<id>`. SongFlip combines `amp.shazam.com` (for `/track/<id>`) with `facebookexternalhit/1.1` SSR JSON-LD `MusicRecording` parsing (`parseShazamSongHtml` / `parseShazamHtmlMetadata`) and only maps `<id>` to Apple Music when `potentialAction.target.url` confirms `/song/<id>` without `/song/undefined`—preventing cross-track ID collisions on Shazam-only indie entries.
- **Tidal Cold- & Warm-Launch App-Link Routing & Regional Stream Verification (v1.15.18):** `PackageUtils.buildPreferredLaunchUris` and `toCanonicalTidalAppLink` normalize Tidal targets to redirect-free canonical `https://tidal.com/<type>/<id>` App Links (without legacy `/browse/`) and launch third-party players via `buildExplicitPlayerLaunchIntent` with `FLAG_ACTIVITY_NEW_TASK` + `CATEGORY_BROWSABLE` (avoiding `FLAG_ACTIVITY_CLEAR_TOP`, which tears down cold-start trampolines and destroys warm player activities mid-request), while `L2CacheClient` forwards target platform and country so `/resolve` verifies `STREAM` availability on Tidal OpenAPI v2 for the listener's region.
- **Offline Buffering & Intermittent Network Resilience (v1.4.15+, hardened v1.15.14–v1.15.16):** When a user taps a music link during low or missing connectivity (e.g. subway tunnels, elevators, dead zones), SongFlip does not crash or fail with dead-end error toasts. The native layer registers a reactive network state listener (`NetworkUtils.observeNetworkState()`). An animated bottom sheet (`OfflineWaitingBottomSheet`) holds the parsed entity intent, displays real-time connection status with auto-retry, and executes the resolution pipeline the instant `NET_CAPABILITY_INTERNET` and `NET_CAPABILITY_VALIDATED` are restored—launching target playback seamlessly. Timeouts while active connectivity is present (`shouldEnterOfflineWaiting`) fall back directly to `ForwardOriginal` instead of showing a false offline prompt, and `SongLinkEngine.resolveViaCrossPlatformBridge` queries Apple Music and Deezer concurrently via `supervisorScope` for `spotify`, `tidal`, and `amazonMusic` targets while self-healing stale `*_search` L1/L2 entries and keeping server `/resolve` Tidal v2 lookups active when no client Tidal bearer token is configured.
- **Regional Domains & Morphe/ReVanced:** On Android, custom modded packages (e.g. `app.morphe.android.apps.youtube.music`, `app.revanced.android.apps.youtube.music`, `app.rvx...`) are prioritized and regional Amazon Music domains (`music.amazon.de`, `music.amazon.co.uk`) are dynamically supported.
- **Dedicated Player Isolation & Paywall-Free Web Fallback (v1.5.2):** Installed player detection strictly isolates dedicated streaming apps (e.g. YouTube Music, ViMusic, RiMusic vs. standard YouTube video players). If a target streaming app is not installed on the device, SongFlip converts the specialized web URL (e.g. `music.youtube.com/watch?v=...`) via `UrlUtils.toWebFallbackUrl()` to standard `youtube.com/watch?v=...` before browser dispatch. This completely avoids mobile landing paywalls ("Music Premium 1 month free") and ensures immediate, unrestricted playback in standard video players or mobile browsers.
- **Flicker-Free Redirect Overlay Threshold (v1.13.3 / #210):** `RedirectActivity` implements a 350ms debounced loading threshold. Instantaneous link resolutions (<350ms from memory or L2 edge cache) remain completely transparent and flicker-free, while longer network scrapes smoothly display a centered status indicator.
- **Android DomainVerification Conflict & Grabber Detection (v1.13.3 / #207):** `LinkDiagnosisManager` diagnoses 11 streaming platforms (including Anghami) and inspects `DomainVerificationUserState` on Android 12+. When another app captures a domain, SongFlip detects the exact grabber package name and friendly app label, offering 1-tap navigation to `Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS` to easily resolve link hijacking.
- **Settings Backstack Navigation & Sheet M3 Color Consistency (v1.13.3 / #205):** Integrated `BackHandler` in `SettingsBottomSheet` ensures system back gestures dismiss nested sub-sheets (Language Picker, History, Feedback) without closing settings, while explicit `containerColor = surface` and `tonalElevation = 0.dp` across all 16 ModalBottomSheets eliminate Material 3 lilac/purple tint inconsistencies.
- **Alternative & Modded Target Player Support (v1.13.4 / #204):** Deep launch routing and fallback detection across audiophile and FOSS media players: USB Audio Player PRO (UAPP, `com.extreamsd.usbaudioplayerpro`), BubbleUPnP (`com.bubblesoft.android.bubbleupnp`), Musify (`com.github.vicanis.musify`), AntennaPod (`de.danoeh.antennapod`), Pocket Casts (`au.com.shiftyjelly.pocketcasts`), and Podcast Addict (`com.bambuna.podcastaddict`). UAPP and BubbleUPnP receive direct high-resolution web and streaming URLs, Musify receives paywall-free translated web URLs, and dedicated podcast clients receive direct package launch intents without intermediate chooser dialogues.
- **Autonomous Client-Side Emergency Scrapers (v1.13.4 / #209):** When upstream aggregator APIs or third-party catalog endpoints experience downtime, rate limiting, or regional blocks, `:shared` executes zero-auth client-side scrapers: `SpotifyResolver.extractEmbedMetadata` extracts structured metadata directly from the `open.spotify.com/embed/track/...` `__NEXT_DATA__` JSON payload (with OpenGraph tag fallback), while `YouTubeMusicResolver.extractVideoDetails` leverages the anonymous YouTube Music Innertube `WEB_REMIX` client endpoint (`music.youtube.com/youtubei/v1/player`) to retrieve canonical titles, channel names, and durations with zero API keys or user sign-in.
- **Same-Platform Share Quick-Picker (v1.15.11 / #297):** When a free user shares a link directly out of their currently selected default player (`isSamePlatform && isShare && !isPro`, with `askEveryTime == false`), `RedirectViewModel` (`shouldOpenQuickPickerForIncoming`) and iOS `ShareViewController` automatically open the Quick Target Picker instead of bouncing back into the same source player, while explicit picks inside the picker (`fromQuickPicker = true`) proceed immediately.
- **Transparent Search-Fallback Toast (v1.15.11 / #296):** When `SongLinkEngine` returns `ResolutionResult.Success` with `isSearchFallback == true` (e.g. `spotify_search`), Android (`RedirectActivity`, `SearchBottomSheet`) and iOS (`ContentView`, `ShareViewController`) display the localized `redirect_search_fallback_toast` notice before launching the target app's search view.
- **Fail-Closed `ProManager` StorageCipher (v1.15.11 / #276):** `ProManager.kt` delegates AES-GCM encryption of locally cached entitlement tokens and `last_seen_server_time` to an injectable `StorageCipher` (`AndroidKeyStoreStorageCipher` in production, failing closed with `null` and removing the key rather than storing plaintext; `JvmTestStorageCipher` in JVM tests), while `decryptFromStorage` rejects any unprefixed value lacking `enc_v1:`.
- **v1.15.22 Multi-Platform Hardening & Local-First Resilience:**
  - **Local-First Stale Cache Fallback (`shared/`):** `LinkCache.getStale()` provides an offline fallback when network/live resolution fails, while `ResolverUtils.foldDiacritics` normalizes European/Turkish/Nordic diacritics and `PlaylistImportParser` guards against UTF-8 BOMs and false `" by "` splits.
  - **iOS Review-Safe Purchase Gating & Extension v1.0.4:** `FlipCoordinator.purchasesEnabled` gates upsells during App Store Review (`false` until IAP review approval), while the Web Converter and Browser Extension v1.0.4 remain permanently Pro-free and single-link focused (playlist conversion stays in mobile apps).
  - **Backend 30-Day Rolling TTL & 200-Track Video Playlist API:** Firestore `expiresAt` TTL field overrides (`l2_song_cache`, `l2_podcast_cache`, `converted_playlists`) keep server storage bounded, `resolveSongLive` parallelizes independent target resolvers under an 11s budget without blocking L2 `HIT` responses, and `fetchYouTubePlaylistViaApi` paginates `playlistItems` up to 200 tracks when `YOUTUBE_API_KEY` is configured (with HTML scraper fallback).
- **v1.16.0 Unified Design System, Vector Icons & Homescreen Consolidation:** Synchronized dark-first NightSlate (`#070B12` / `#0F172A` / `#131D2F`) and Emerald (`#10B981` / `#047857`) tokens with WCAG-compliant contrast helpers, bundled multi-color vector service icons across main client views and share extensions, eliminated nested card-in-card wrappers via flat surface rows with collapsible player partitioning (`partitionTargetServices`) and merged status indicators (`resolveHomeStatusDisplay`), surfaced asynchronous cover-art recent flips on the start screen, and enforced accessible single-handed touch targets.
- **v1.16.1 Purchase Entitlement Recovery & Web Converter Host Parity:** Added `classifyPurchaseFailure` and `recoverEntitlementAfterStoreError` (`FETCH_CURRENT` + receipt sync) across Android (`ProPaywallBottomSheet.kt`, `ProManager.kt`) and iOS (`ProPaywallSheetView.swift`, `ProManager.swift`) to silently activate background-completed purchases after transient store/network errors, display localized feedback on sideloaded or billing-disabled builds, and suppress automated test-bot telemetry; aligned Web Converter URL parsing (`app.js`) 1:1 with backend `ALLOWED_MUSIC_HOST_PATTERNS` including CJK chat punctuation stripping, `spotify:` URI normalization, regional service detection, and accurate `converter_error` source attribution.
- **v1.16.2 Amazon Music App-Link Handoff & Search Playback Priority (#306):** Kept Amazon Music search fallback URLs on HTTPS in `UrlUtils.toNativeAmazonMusicUri` (with L1 cache self-healing for legacy `amznmp3://.../search/...` entries), prioritized `MEDIA_PLAY_FROM_SEARCH` and `ACTION_SEARCH` ahead of generic `ACTION_VIEW` intents via centralized `PackageUtils.buildOrderedPlayerLaunchIntents` shared by `PackageUtils.launchTargetOrFallback` and `RedirectActivity.openTargetUrl`, prioritized verified HTTPS App Links (`?trackAsin=`) ahead of `amznmp3://` for direct catalog hits, and registered `com.amazon.mp3.galaxy` alongside Android 11+ search intent `<queries>`.
- **v1.16.3 Qobuz Interpreter Artist Resolution, Non-Media Path Guards & Android Memory/DEX Hardening (#311):** Added canonicalization and catalog resolution for Qobuz `/interpreter/<slug>/<id>` and `/artist/<id>` links across `functions/`, KMP (`UrlUtils`, `QobuzResolver`, `MetadataExtractor`), and `songflip-web`; rejected non-playable locale roots and system/download paths (`/download`, `/account`, `/intl-de/`) on typed catalog hosts with HTTP 400 (`isNonMediaCatalogPath`) while keeping user-slug hosts (`soundcloud.com/download`) intact; added transient single-retry resilience to `getTidalV2AccessToken`; migrated adaptive launcher foreground/monochrome layers from densityless `res/drawable/` into `mipmap-{mdpi..xxxhdpi}` (`108..432 px`); bounded Coil `MemoryCache` (12% cap, RGB_565) with `TRIM_MEMORY_UI_HIDDEN` eviction (`ImageMemoryPolicy` in `SongFlipApp`); tightened R8 ProGuard keep rules; and added async startup App Check warm-up (`AppCheckHelper.warmUpAsync`) with versioned monitoring logs on `/getShazamToken`.
- **v1.16.4 Regional Playlist Matching, Direct Track Tap Playback & Cache Invalidation:** Forwarded normalized device country codes from `PlaylistConverterEngine` (`countryCodeProvider`) to `/convertPlaylist` (`extractPreferredPlaylistCountry`), added multi-storefront (`[country, US, DE]`) + live/edition-suffix fallback (`stripPlaylistLiveEditionSuffix`) + NBSP/multi-artist token matching + 5-wide pacing/429 backoff in `resolveTrackToAppleMusic`, added `appleMusic` to `buildZeroOAuthPayload` (with dynamic cache-hit self-healing and playlist hash deletion in `/invalidate`), made matched playlist tracks tappable in `PlaylistTrackListCard.kt` and `PlaylistConverterView.swift` with `firstMatchedTrackUrl` fallback, updated `playlist_no_batch_queue_desc` across all 32 localizations, and fixed iOS `PlaylistConverterView` notice truncation and `ContentView` search placeholder compression.
- **v1.16.5 Portable Backups, Version Previews, Shared Keychain & Player Discovery:** Added `PortableBackupCodec` (`shared/`) with schema-v1 `.songflip` JSON export/import across Android, iOS, and Browser Extension; added 30-second `MediaPlayer` audio preview and `mm:ss` duration display to `DisambiguationBottomSheet.kt`; migrated iOS `pro_auth_token`, `custom_api_token`, and cached Pro state to `SharedKeychainStore` with `keychain-access-groups`; and expanded `PackageUtils` with 2026 FOSS music clients and wildcard-host/dynamic-player precedence fixes.
- **v1.16.6 Qobuz Web-Player Routing, Ephemeral Redirect Task Isolation & Coupon Routing (#315, #316):** Routed Qobuz web/fallback and SSR share target URLs (`toWebFallbackUrl`, `toCanonicalQobuzWebUrl`) directly to `https://play.qobuz.com/<type>/<id>` instead of the `open.qobuz.com` app-launcher shim while canonicalizing `play.qobuz.com/album/<slug>?track=<id>` inputs as single tracks across KMP, Browser Extension v1.0.6, Web Converter, and Cloud Functions; isolated `RedirectActivity` with `android:taskAffinity=""` (removing `android:noHistory="true"`) and held its background lifecycle for `1,500 ms` (`scheduleFinishAfterExternalLaunch` + `onRestart` `finishAndRemoveTask` guard) so opaque asynchronous player trampolines (such as Tidal's `/track/<id>` -> album resolver on Android 15/16) complete without focus steal or BAL blocks; and routed milestone `ProNudgeBanner` voucher redemption directly to `CouponRedeemDialog` with an `isLifetimePromoEligible` sale guard.
- **v1.16.7 Cold-Start Bounce Recovery, Playlist Shortlink Preservation & Metadata Fallbacks (#317, #318):** Added parallel SSR `inAlbum` prefetch (`PackageUtils.fetchTidalParentAlbumAppLink`) and one-shot `onRestart()` bounce recovery (`<= 2,400 ms`) in `RedirectActivity` to recover cold-started Tidal `/track/<id>` launches via `https://tidal.com/album/<albumId>`; preserved expanded `ResolutionResult.Playlist.originalUrl` in `RedirectViewModel.resolvePlaylistRedirectUrl` and added `expandPlaylistShortLink` in `functions/src/playlist.ts` + `dzr.page.link` in `UrlUtils.isShortLinkDomain`; migrated KMP `MetadataExtractor` from 403-blocked `oembed.tidal.com` to SSR OpenGraph extraction with Tidal & Bandcamp `extractArtistInfo` support and non-Latin slug guards; preserved `rawSourceUrl` for Qobuz storefront album/track slug fallbacks across `functions/` (`extractQobuzSlugFallback`) and `QobuzResolver`; and added Pocket Casts `/podcast/<show-slug>/<uuid>` fallbacks in `podcast.ts` (`parsePocketCastsUrlMetadata`) and `PodcastResolver.extractPodcastFallbackQuery`.
- **v1.16.8 Multi-Target Playlist Share, ISRC-First Matching, Qobuz/SoundCloud Playlist Sources & Local-First Library Writer (#319, #320, #310):** Added zero-JS, CSP-compliant `?target=` service switcher (`renderPlaylistPlatformSwitcherHtml`) on `songflip.link/p/<id>` with device-aware `User-Agent` ordering, `targetMappings` L2/Firestore caching, and `playlist_rematch` rate limiting; added `normalizeValidIsrc` ISRC-first track lookups in `matchTracksToTargetPlatform` for Spotify, Deezer, Tidal v2, and Qobuz; added `extractQobuzPlaylistWithDetail` (Qobuz Catalog API `/playlist/get`) and `extractSoundCloudSetWithDetail` (`__sc_hydration` + v2 stub batching with circuit breaker) in `functions/src/playlist.ts`; extended Kotlin/Native-safe `PlaylistImportParser.kt` to parse Apple/iTunes `Library.xml` and Spotify GDPR `Playlist1.json`/`YourLibrary.json` exports; and added the local-first `shared/src/commonMain/kotlin/de/goork/songflip/core/engine/oauth/` foundation (`OAuthPkceHelper`, `ConnectedMusicAuthStore` via `SecureKeyValuePort`, `PlaylistLibraryWriter` for Apple Music & Tidal v2) backed by the PRO- and App-Check-gated ES256 endpoint `/getAppleMusicDeveloperToken` (`shazamToken.ts`).
- **v1.16.9 End-to-End Local-First Playlist Library Export (#310 Phase 2a):** Wired end-to-end client-direct playlist creation into personal Apple Music & TIDAL libraries on Android and iOS: upgraded `OAuthPkceHelper` (`playlists.read playlists.write` + Swift overload) and `PlaylistLibraryWriter` (`refreshTidalAccessToken`, `fetchAppleMusicDeveloperToken`, `extractMatchedTrackIds` with URL fallback); added the static Apple MusicKit JS v3 Custom-Tab bridge (`functions/public/auth/apple-music.{html,css,js}`) with strict `/auth/**` CSP and `Referrer-Policy: no-referrer` headers; implemented `OAuthFlowCoordinator` + `OAuthCallbackActivity` (`songflip://oauth/callback`) on Android and native `MusicKit` (`MusicAuthorization` + `MusicDataRequest` `POST /v1/me/library/playlists`) + `ASWebAuthenticationSession` in `MusicLibrarySaveHelper.swift` on iOS; enforced hardware-backed encryption (`AndroidKeyStore` `enc_v1:` in `ProManager.kt`, `SharedKeychainStore` in `ProManager.swift`) for all `oauth_token_*` keys; and added 5-state PRO library export CTAs plus 1-tap disconnect in Settings.
- **v1.16.10 Canonical Playlist Share Hashing, OAuth Custom-Tab Allowlist & iOS Item-Bound Sheet Presentation:** Unified playlist share URL generation in KMP (`UrlUtils.buildPlaylistWebShareUrl` with `OAuthPkceHelper.sha256Hex`, `stripPlaylistTrackingParams`, lowercase 16-char hashing, and existing `songflip.link/(file-import|p|playlist)/<id>` preservation) across Android (`ProManager`, `HistoryBottomSheet`, `MainActivity`, `RedirectActivity`, `RedirectViewModel`) and iOS (`ContentView`, `ShareViewController`, `HistorySheetView`) with `/convertPlaylist` background warm-up; added 10-char hex prefix fallback (`findPlaylistDocWithLegacyFallback`) and localized `"Playlist not found."` 404 copy in `renderPlaylistWebShare` and `/oembed`; introduced dedicated `UrlUtils.isSafeOAuthAuthorizeUrl` + `PackageUtils.openOAuthBrowser` (preserving `songflip.link` exclusion from `isSafeTargetUrl`) plus `OAuthFlowCoordinator` pause/resume abandonment cancellation (`MainActivity.onPause`/`onResume`) and `music://` -> `https://` web fallback in `toWebFallbackUrl`; migrated iOS `ContentView` sheets to `.sheet(item:)` (`PlaylistSheetItem`, `PodcastSheetItem`, `QuickPickerSheetItem`) and wired `songflip://playlist?url=` deep-link handling in `SongFlipApp`; and made `PlaylistConvertBottomSheet` scrollable with `navigationBarsPadding()` and a `204.dp` track-list cap.
- **v1.16.11 App Check gcmSenderId, Opt-In Playlist Ghost Filter & Multi-Source Resilience (#295, #302, #321–#324):** Programmatic `gcmSenderId` extraction from `FIREBASE_APP_ID` in `AppCheckHelper.kt`; opt-in ghost/ambient playlist filtering with per-track `MatchConfidence` badges (`ISRC`, `TITLE`, `SEARCH_FALLBACK`) and 1-tap playlist version disambiguation (`PlaylistTrackListCard`, `DisambiguationBottomSheet`, `PlaylistConverterView`); iTunes-first + `www.deezer.com` `__DZR_APP_STATE__` SSR fallback + MusicKit 25-ISRC batching + Spotify Embed `__NEXT_DATA__` + MusicBrainz 1-req/s rate gate; and XML DTD rejection / Gradle lockfile hardening.
- **v1.16.12 Saved Apple Music Library Playlist Launch, Guaranteed Universal Share Warm-Up & Desktop Split FlipPages:** Differentiates private library (`p.XXXX`) vs catalog (`pl.u-...`) saved-playlist launches (`MusicLibraryRequest<Playlist>` + `SystemMusicPlayer` queue preload + `music://` root launch on iOS; `getLaunchIntentForPackage` guard with HTTPS web fallback on Android/KMP); adds `warmupUniversalWebShare` (`10s` `/resolve?platform=universal` + automatic public `POST /ingest` fallback) across `AcousticQuotaManager`, Android share/QR dialogs, iOS `HistorySheetView`/`SearchSheetView`/`ListenAndFlipSheetView`/`ContentView`/`ShareViewController` (with `1.8s` pre-sheet and `3.0s` extension completion guards and `ProManager.swift` entitlement token ordering fix); and upgrades desktop FlipPages (`/s/...` & `/album/...`) to a 2-column split layout with top app bar and podcast Overcast/RSS buttons.
- **v1.16.13 Security, Review & Disambiguation/Import Hardening (#326–#329):**
  - **Branch.io `spotify.app.link` Unwrapping & Spotify Navigation Guard (#326):** Unwraps `$full_url`, `$canonical_url`, `$desktop_url`, `$fallback_url`, `$deeplink_path`, and embedded `intent://` / `ms-windows-store://` payloads across KMP (`UrlUtils.unwrapSocialRedirectUrl`, `ShortLinkResolver`), Cloud Functions (`functions/src/utils.ts`), Browser Extension (`extension/shared.js`), and `songflip-web` (`app.js`), while returning `UnsupportedEntity(entityType = "platform_navigation")` on non-playable Spotify routes (`/`, `/wrapped`, `/home`, `/concert`, `/genre`, `/section`, bare `/search`) and fixing 2-column WebShare button/label spacing (`share.css?v=3.12`).
  - **In-App Review Milestone-Decoupling & iOS StoreKit Parity (#327):** Removes `activeMilestone <= 0` / `== 0` gating in `MainActivity.kt` and `ContentView.swift` (`canAutoRequestReviewInSession`), commits `lastReviewPromptTimestamp` only after `requestReviewFlow()` succeeds while `RESUMED`/`foregroundActive`, defers player-launching happy moments (`SearchBottomSheet`, `SearchSheetView`, `ContentView` clipboard flip) to next foreground resume via `pending_review_trigger` to preserve Invariant `#142`, triggers directly on `AcousticRecognitionState.Matched` / `PlaylistConversionState.Success`, and adds foreground review checks for iOS Share Extension flips.
  - **OAuth Callback RFC 3986 Parsing, Task Flags & PKCE CSPRNG (#328):** Replaces `URLDecoder.decode` with strict RFC 3986 `decodeRfc3986Component` (preserving literal `+` in tokens, strict UTF-8 validation, path boundary check, and `runCatching` + `SongFlipLogger.w` without token leaks), adds `Intent.FLAG_ACTIVITY_NEW_TASK` to `OAuthCallbackActivity`, and replaces `kotlin.random.Random` in `OAuthPkceHelper` with `expect`/`actual` `secureRandomBytes` (`java.security.SecureRandom` on Android, `SecRandomCopyBytes` on iOS) using unbiased rejection sampling.
  - **Disambiguation & Structured JSON Import Hardening (#329):** Adds `DisambiguationEngine.isCandidateCurrentMatch` (and `DisambiguationSheetView.swift` trimming/ID guard) so empty or bare-host `currentMatchedUrl` values never mark all candidates as current matches; updates `PlaylistImportParser.parseSpotifyOrGenericJson` to read `JsonArray`/`JsonObject` fields (`artists`, `album`, `external_ids`, `external_urls`) safely, distinguish `[1] Artist - Title` plain-text lines from JSON arrays, and log malformed JSON via `SongFlipLogger.w` without falling back to `parsePlainText`.
- **v1.16.15 Tidal Fallback & iOS Backup Sync Hardening (#332):** Removes the dead `listen.tidal.com/v1/search` redirect hop in `TidalResolver`, caches `401/403/404/410` and HTML responses in `unauthorizedHosts` across track/album/artist lookups, adds `enableLegacyV1Search`, fixes OpenAPI v2 `include` parameters (`tracks,artists` / `albums,artists`), and awaits `HistoryModel.shared.syncFromKmpStore()` before `MainActor.run` in `SettingsSheetView.swift`.
- **v1.16.16 Redirect SSRF Hardening, Playlist Route Parity, URL Parameter Boundaries & iOS ShazamKit Retention:** Bounds social-redirect unwrapping (`unwrapSocialRedirectUrl`) to 3 hops with recursive embedded-target validation in `isSafePublicHttpsUrl`, enforces pre-fetch `isSafeUrlForHost` checks and shared `buildSafeExternalAxiosConfig` redirect/size guards (`maxRedirects: 3`, `5 MiB`, `safeBeforeRedirect`) across `resolveSongLive`/`resolveArtistLive` and secondary Amazon Music OpenGraph subfetches (`music:album`, `music:musician`), restores `/playlist/<id>` prefix stripping alongside `/p/<id>` via `extractPlaylistShareRouteId` in `renderPlaylistWebShare`, fixes `watch?v=` query normalization and strict `[?&]i=(\d+)` parameter boundaries against `?si=` collisions across `utils.ts` and `resolvers.ts`, and retains `SHSession` in `ShazamSessionBox`/`activeSingleMatchBoxes` with `withTaskCancellationHandler` and bounded `4.0 s` / `8.0 s` timeouts in `AcousticRecognizer.swift`.

### Step 4: Cross-Platform Entity Mapping & Graceful Fallback Strategy

SongFlip enforces deterministic 1:1 entity mapping across streaming platforms:
- **Track $\rightarrow$ Track:** Direct playback launch (`autoplay` / native deep-link intent).
- **Album $\rightarrow$ Album:** Direct album view (playlist / collection ID).
- **Artist $\rightarrow$ Artist:** Direct artist profile page.
- **Podcast $\rightarrow$ Podcast:** Direct show/episode deep search and launch (`podcast://`, `spotify:search:`, `pocketcasts://`).
- **Playlist $\rightarrow$ Playlist:** Universal batch conversion with Zero-OAuth queue import (up to 200 tracks with multi-chunking & deduplication).

When an upstream resolver (e.g. Odesli) lacks a mapping for a target platform (frequent with regional identifiers such as Amazon Music ASINs), SongFlip applies a tiered fallback rather than failing hard:

1. **Secondary Auth-Free API Resolvers with Strict Similarity Matching (`ResolverUtils`) & Circuit Breakers:**
   - **Apple Music:** iTunes Search & Lookup API (`?i=<id>`, `/song/<id>`, `/album/<id>` with storefront country routing and HTML OpenGraph fallback) queries collection/track IDs with strict title/artist token overlap verification (rejecting false-positive compilations).
   - **Deezer:** Deezer Public Search API resolves direct album/track URLs with fuzzy name matching.
   - **Tidal:** Tidal OpenAPI v2 (`openapi.tidal.com/v2/searchResults`, `/v2/tracks/{id}`, `/v2/albums/{id}`, `/v2/playlists/{id}`) via OAuth2 Client Credentials (`auth.tidal.com/v1/oauth2/token`) with automatic `401` token refresh and `HTTP 429` retry-backoff across tracks, albums, artists, and playlists.
   - **Qobuz:** Qobuz Public Catalog API resolves direct track, album, and artist IDs with strict title/artist similarity validation. Playlist matching in Cloud Functions backend resolves tracks via public catalog search with Zero-OAuth fallback.
   - **Idagio, Anghami & SoundCloud:** Direct scrapers and oEmbed lookups protected by progressive-backoff in-memory circuit breakers (`15 min → 60 min → 6 h` on HTTP `401`/`403`/`406`/`429`/`503`), a 60-minute per-URL SoundCloud oEmbed negative cache, and deterministic URL-slug fallbacks when cloud IPs or tracks are blocked or rate-limited (mirrored in KMP `SoundCloudResolver` & `MetadataExtractor` via `PlatformCircuitBreaker`).
   - **YouTube Music:** YouTube Music scraper resolves `browse/MPREb_...` album IDs and `watch?v=...` video IDs.
   - **Token & Diacritics Normalization (v1.12.5, hardened v1.15.15):** `ResolverUtils.isMatch` normalizes Unicode accents, diacritics (`é -> e`, `ñ -> n`), stylized leetspeak (`p!nk -> pink`, `ke$ha -> kesha`), and enforces minimum token coverage so tracks with matching artists but different titles (e.g. Queen "Bohemian Rhapsody" vs "Radio Ga Ga") are rejected before falling back to search. `ResolverUtils.keepUnicodeAlphanumeric` and `replaceNonAlphanumericKeepSpaces` use native `Char.isLetterOrDigit()` / `Char.isWhitespace()` checks instead of `\p{...}` regex property classes (enforced by `KotlinNativeRegexGuardTest` to prevent Kotlin/Native `PatternSyntaxException` crashes on `\p{N}`).
2. **Deterministic Search Fallback (Graceful Degradation):**
   Platforms without open, auth-free public search APIs (**Amazon Music**, **Spotify**, **SoundCloud**, **Bandcamp**, **Beatport**, **Pocket Casts**) or when candidate metadata diverges significantly gracefully fall back to pre-populated search deep-links and native playback intents (e.g. `MEDIA_PLAY_FROM_SEARCH` / `https://music.amazon.com/search/<Artist>+<Track>`, `spotify:search:...`, `https://soundcloud.com/search?q=...`, `podcast://...`). This guarantees that the user always lands on the desired content with zero dead-ends and zero wrong-track misdirects.

| Target Platform | Track Intent | Album Intent | Artist Intent | Podcast Intent | Secondary Lookup | Miss Fallback |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **YouTube Music** | `watch?v=` | `browse/MPREb_...` / `playlist?list=` | `channel/UC...` | `search?q=` | ✅ YouTube Scraper | `music.youtube.com/search?q=` |
| **Apple Music / Podcasts** | `/song/<id>` | `/album/<id>` | `/artist/<id>` | `podcast://podcasts.apple.com/search` | ✅ iTunes API | `music.apple.com/search?term=` |
| **Deezer** | `deezer://.../track/` | `deezer://.../album/` | `deezer://.../artist/` | `deezer.com/search/` | ✅ Deezer API | `deezer.com/search/` |
| **Pocket Casts** | — | — | — | `pocketcasts://search?q=` | ❌ None (Search intent) | `play.pocketcasts.com/podcasts/search?q=` |
| **Spotify** | `spotify:track:<id>` | `spotify:album:<id>` | `spotify:artist:<id>` | `spotify:search:<query>` | ✅ Backend Live Resolver (ISRC/Title) | `spotify:search:<query>` |
| **Amazon Music** | `https://music.amazon.*` (`?trackAsin=`, `amznmp3://` fallback) | `https://music.amazon.*/albums/<ASIN>` (`amznmp3://` fallback) | `https://music.amazon.*/artists/<ASIN>` | `music.amazon.com/search/` | ❌ None (ASIN regional) | `MEDIA_PLAY_FROM_SEARCH` / `https://music.amazon.com/search/` |
| **Tidal** | `tidal://track/<id>` | `tidal://album/<id>` | `tidal://artist/<id>` | — | ✅ Tidal OpenAPI v2 (`openapi.tidal.com/v2`) | `listen.tidal.com/search?q=` |
| **SoundCloud** | `https://soundcloud.com/<user>/<track>` (App Link; numeric `soundcloud://tracks:<id>`) | `https://soundcloud.com/<user>/sets/<set>` | `https://soundcloud.com/<user>` | — | ✅ SoundCloud oEmbed / Scraper + Circuit Breaker | `https://soundcloud.com/search?q=` |
| **Bandcamp** | `bandcamp://...` | `bandcamp://...` | `bandcamp://...` | — | ❌ None (Web only) | `bandcamp.com/search?q=` |
| **Qobuz** | `qobuzapp://track/<id>` (`play.qobuz.com/track/<id>` web fallback) | `qobuzapp://album/<id>` (`play.qobuz.com/album/<id>` web fallback) | `qobuzapp://artist/<id>` (`play.qobuz.com/artist/<id>` web fallback) | — | ✅ Qobuz Public API | `play.qobuz.com/search?q=` |
| **Beatport** | *(Source only)* | *(Source only)* | — | — | ✅ Beatport OG Scraper | `beatport.com/search?q=` |
| **Audiomack** | `audiomack://...` | `audiomack://...` | — | `audiomack.com/search?q=` | ✅ Audiomack Scraper | `audiomack.com/search?q=` |
| **Idagio** | `idagio://...` | `idagio://...` | — | `app.idagio.com/search?q=` | ✅ Idagio Scraper | `app.idagio.com/search?q=` |
| **Anghami** | `anghami://song/<id>` | `anghami://album/<id>` | `anghami://artist/<id>` | `play.anghami.com/search?query=` | ✅ Anghami Scraper & Search | `play.anghami.com/search?query=` |
| **Last.fm** | *(Source only)* | *(Source only)* | — | — | ✅ Last.fm Path + OG Fallback | *(Target-agnostic)* |

---

## 3. Universal Playlist Conversion Architecture (Zero-OAuth Pipeline)

SongFlip includes a high-performance **Universal Playlist Converter** operating without requiring user account credentials or OAuth authorizations:

```mermaid
sequenceDiagram
    participant User as User (App / Web)
    participant Client as SongFlip Client (KMP)
    participant Edge as Cloud Edge (convertPlaylist)
    participant Cache as Firestore Cache (L2)
    participant Scraper as Platform Scrapers & APIs
    participant Target as Target Streaming App

    User->>Client: Intercept / Paste Playlist Link
    Client->>Edge: POST /api/playlist/convert (url, target + Bearer Token)
    
    alt Instant Playlist Cache Hit (<100ms)
        Edge->>Cache: Lookup 16-char Playlist Hash (db.getAll with 10-char fallback)
        Cache-->>Edge: Cached Doc + Rolling 30-day TTL Refresh (24h throttled)
        Edge-->>Client: Return Matched Tracks (up to 200) + Zero-OAuth URL
    else Cold Conversion
        Edge->>Scraper: Extract Source Tracks (Deezer/Spotify/Apple/YT/Tidal v2)
        Scraper-->>Edge: Raw Track Metadata (up to 200 tracks)
        Edge->>Cache: L2 Batch Lookup (db.getAll for all track SHA hashes)
        Cache-->>Edge: Pre-resolved Target URLs for popular songs
        Edge->>Scraper: Resolve remaining misses in parallel chunks (15/chunk)
        Edge->>Edge: Build Zero-OAuth URI (watch_videos / trackset)
        Edge->>Cache: Save Doc with 30-Day Rolling TTL
        Edge->>Cache: Async L2 Song Cache Warmup (Batch write up to 200 resolved tracks)
        Edge-->>Client: Return Conversion Result
    end

    Client->>User: Render Animated Bottom Sheet (Live Match List)
    User->>Target: Tap "Open & Save" -> Launch Native Queue Intent
```

### Core Playlist Pipeline Components:
1. **Extraction Scrapers & Early Track Capping:** Zero-auth extraction for Deezer API (`/playlist/{id}`), Spotify embed scraper, YouTube Music initial page data (`playlist?list=`, `watch?list=`, `/browse/VL...`), Apple Music meta tags, Tidal OpenAPI v2 (`/v2/playlists/{id}` with cursor pagination), Qobuz Catalog API (`/playlist/get` with ISRC), and SoundCloud sets (`__sc_hydration` + v2 track stub batching). Both source pagination and file imports (`.m3u8`, `.csv`, `.txt`, Apple/iTunes `.xml`, Spotify GDPR `.json`) enforce the caller's active track cap (`5` for free previews, up to `200` for Pro) before full extraction while preserving `totalTrackCount` for accurate UI indicators. Reconverting existing `songflip.link/(file-import|p|playlist)/<id>` history entries resolves stored track lists directly for any new target platform without requiring the original file again.
2. **L2 Batch Cache Acceleration:** Evaluates all track URLs simultaneously via a single Firestore batch lookup (`db.getAll(...docRefs)`) to reuse previously resolved single-track mappings in `<50ms`.
3. **Parallel Chunk Matching:** Resolves remaining cache misses in concurrent chunks (15 at a time) via target search scrapers and iTunes API.
4. **Zero-OAuth Queue Generation & Local-First Library Export:**
   - **Apple Music & TIDAL (Direct Library Export, PRO):** Client-direct playlist creation using hardware-encrypted local tokens (`AndroidKeyStore` / `SharedKeychainStore`), native iOS `MusicKit` (`MusicDataRequest`) / Android MusicKit JS v3 Custom-Tab bridge (`/auth/apple-music.html`), and TIDAL OAuth 2.0 PKCE (`POST /v2/playlists` + 20-track item batches).
   - **YouTube Music:** Resolves `www.youtube.com/watch_videos?video_ids=...` via HTTP 303 location redirection into a direct `music.youtube.com/watch?v={id}&list=TLGG...` queue playlist, with intelligent direct-track fallback (`music.youtube.com/watch?v={firstId}`) to prevent automated bot traffic blocks.
   - **Spotify:** Generates `spotify:trackset:{Title}:{id1},{id2}...` URI schemes.
5. **Multi-Chunk Scaling (up to 200 tracks), Deduplication & File Export (v1.8.0+):** Extended beyond the 50-track limit to handle large playlists with up to 200 songs.
   - **Track Deduplication:** Case- and whitespace-insensitive deduplication removes duplicate titles before matching.
   - **Part Chunking (`PlaylistChunk`):** Automatically segments large playlists into 50-track sub-queues (`Part 1`, `Part 2`...), each playable with a single tap in YouTube Music and Spotify.
   - **Universal File Export:** Generates Extended M3U8 (`audio/x-mpegurl`) and RFC 4180 CSV files directly on-device for desktop media players and cloud libraries. M3U8 exports strip CR/LF control characters from metadata and validate `https://` target URLs (`UrlUtils.isSafeTargetUrl`) before writing track entries.
6. **SSR Web Sharing (`songflip.link/s/...` & `songflip.link/p/...` / `/playlist/...`) & oEmbed 1.0 (`/api/oembed`):** Server-rendered, localized web pages with strict CSP hardening, CDN edge-cache resilient client-device prioritization (synchronous DOM reordering via `navigator.userAgent` on `/s/...` and zero-JS SSR `?target=` platform switching on `/p/...` & `/playlist/...` via `extractPlaylistShareRouteId` with 10-char legacy hex prefix fallback `findPlaylistDocWithLegacyFallback`, ensuring visitors on Android see YouTube Music & Spotify first while iOS/macOS users see Apple Music first), embedded 30-second audio previews (`og:audio` / `og:audio:secure_url`), oEmbed 1.0 JSON discovery (`<link rel="alternate" type="application/json+oembed">`), and built-in scannable QR code generator modals (with in-app QR code generation in history strictly scoped to Pro users without disruptive paywall prompts for free users).
7. **30-Day Rolling TTL Lifecycle (24h Write-Throttled) & Batch Lookups:** Cache hits across `l2_song_cache`, `l2_podcast_cache`, and `converted_playlists` refresh `lastAccessedAt` and the 30-day `expiresAt` timestamp at most once per 24 hours (`touchRollingTtl`), cutting redundant Firestore hit-writes by >90% while preserving the invariant that heuristic fallbacks never extend `expiresAt`. Multi-key fallbacks (12-char, 64-char legacy, regional Amazon/Apple aliases, playlist hashes) run in a single `db.getAll(...)` roundtrip. Unused records expire cleanly via Firestore TTL policies.
8. **Automatic L2 Song Cache Swarm Warmup:** Every playlist conversion asynchronously writes all successfully resolved tracks into the global Firestore `l2_song_cache` (with canonical 12-char SHA-256 short-hash single-write indexing). This automatically seeds the global cache, guaranteeing sub-30ms instant resolutions for any user subsequently flipping these tracks individually.

---

## 4. Kotlin Multiplatform (KMP) Architecture

The codebase separates platform-specific UI from deterministic platform-agnostic business logic:

```text
├── app/                  # Native Android App (Jetpack Compose, MVVM ViewModels, Material 3, Quick Settings Tile)
├── iosApp/               # Native iOS App (SwiftUI, Share Extension, App Intents)
├── extension/            # Desktop Browser Extension (Chrome, Firefox & Edge Manifest V3, URL-only client)
├── shared/               # Kotlin Multiplatform Core (Shared by Android & iOS)
│   ├── src/commonMain/   # Shared URL sanitizers, SQLDelight cache manager, HTTP engine (Ktor), models
│   ├── src/androidMain/  # Android SQLDelight driver, Keystore coupon storage & PackageUtils
│   └── src/iosMain/      # iOS NativeSqliteDriver, Keychain coupon storage & XCFramework export
└── (cloud backend)      # Firebase Cloud Functions (Private service: TypeScript edge proxy, SSR landing pages, Ed25519 vouchers)
```

### Shared Logic Benefits:
- **Unified Engine (v1.4.7+)**: Both Android and iOS run 100% on the identical `SongLinkEngine.shared` and `LinkCache` core. Legacy redundant Android networking and repository layers were completely eliminated.
- **Consistent Resolver Behavior:** Both platforms share identical regex rules and parsing priority. A song resolved on Android resolves identically on iOS.
- **Video Noise Stripping & Version Match-Protection (#208)**: `UrlUtils.cleanVideoTitle()` strips bracketed noise (`[Official Video]`, `4K`, `(Audio)`) while strictly preserving legitimate track titles like *"Video Games"*. `ResolverUtils.findBestCandidate()` strictly penalizes unrequested remixes, covers, lofi, and live takes when matching against original studio recordings.
- **Zero-Flicker Threshold Guard (#210)**: Both Android (`RedirectActivity`) and iOS (`ShareViewController`) implement a 350ms delay window before drawing progress spinners or overlays, ensuring instantaneous cache hits complete with zero visual flicker.
- **System App-Link Grabber Detection (#207)**: Android 12+ (API 31+) domain verification integration queries `DomainVerificationManager.getDomainVerificationUserState()` to detect third-party streaming clients capturing domain links and provides 1-tap navigation to `Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS`.
- **Harmonized Backstack Navigation & Material 3 Styling (#205)**: Restored backstack state retention when navigating between settings and system link guides, alongside uniform `containerColor = MaterialTheme.colorScheme.surface` across all bottom sheets.
- **Zero Drift:** Bug fixes, URL parsing rules, and caching invariants only need to be written and unit-tested once in `shared/commonMain`.

### Android Architecture: MVVM & Reactive StateFlow (v1.6.4+):
- **ViewModel Decoupling:** Activities and Composables (`RedirectActivity`, `MainActivity`) delegate all business logic, preference mutations, and asynchronous I/O to dedicated ViewModels (`RedirectViewModel`, `MainViewModel`).
- **Reactive State Observation:** UI components observe immutable states exposed as `StateFlow` via `collectAsStateWithLifecycle()`, guaranteeing safe state recreation and preventing leaks during configuration changes or background transitions.

### Concurrency Invariant: Strict Structured Concurrency:
- **`CancellationException` Re-Throwing:** In Kotlin Coroutines, `CancellationException` is a subtype of `Exception` / `Throwable`. All shared engines (`PlaylistConverterEngine`, `SongLinkEngine`, `CatalogSearchEngine`, `PromoBannerManager`, `CouponService`, `AptabaseClient`) and platform resolvers (`SpotifyResolver`, `AppleMusicResolver`, `DeezerResolver`, `TidalResolver`, `QobuzResolver`, `YouTubeMusicResolver`, `SongLinkApiResolver`) strictly re-throw `CancellationException`. This ensures parent coroutine scopes cancel cleanly, preventing orphaned HTTP jobs and deadlock states when redirects are dismissed.

### UI/UX Invariant: 5-State Component Contract & WCAG AA:
- **5 Component States:** All interactive sheets and UI controls (`QuickTargetPickerBottomSheet`, `OfflineWaitingBottomSheet`, `SetupCard`) explicitly support 5 visual states: *Default*, *Hover*, *Active/Focus*, *Disabled*, and *Loading* (with inline progress spinners).
- **Accessible Touch Targets:** All tap targets conform to WCAG AA guidelines with a minimum height and width of 48dp (`Modifier.heightIn(min = 48.dp)`).

### Backend Reliability Invariant: No Silent Failures:
- All Cloud Functions catch blocks strictly prohibit silent discarding (`catch (_) {}`). Any caught non-fatal exception (e.g. background TTL refresh failure or secondary preview lookup miss) is logged with structured diagnostic context (`console.warn`) for seamless production observability.

### iOS Native Share Extension & App Groups:
The iOS architecture decouples the main user interface (`de.goork.SongFlip`) from the background system extension (`de.goork.SongFlip.ShareExtension`):
- **App Group Container (`group.de.goork.songflip`)**: Provides shared IPC storage via `UserDefaults(suiteName:)` for lightweight preferences (`target_platform`, `custom_api_url`, `is_pro_cached`) and a shared SQLDelight SQLite database (`Library/Application Support/songflip_store.db` in WAL mode) for transactional conversion history, favorites, and L1 resolver caching.
- **Static KMP Linking**: The KMP framework (`SongFlipKit.xcframework`) is linked statically (`isStatic = true`) into both the main application and the extension bundle, preventing runtime dynamic library lookup issues across extension boundaries.
- **Zero-Friction Sharing**: The extension intercepts incoming URLs or text from any host app (Spotify, Apple Music, Safari, WhatsApp), resolves the target stream in the background via `SongLinkEngine`, awaits the transactional history write to the shared SQLDelight database, and directly triggers playback in the target player.
- **Unified In-App Purchases & RevenueCat Architecture (`ProManager.kt` & `ProManager.swift`)**: Uses RevenueCat on both platforms (Android: Google Play Billing Library 8+ via `com.revenuecat.purchases:purchases` & `com.revenuecat.purchases:purchases-ui`; iOS: StoreKit 2 via Purchases v5 SPM & `RevenueCatUI`) to manage subscriptions (`songflip_pro_annual`, `songflip_pro_monthly`) and non-consumable lifetime purchases (`songflip_pro_lifetime`). Supports dynamic 50% discount promotions, offline coupon verification via `/redeemPromoCode`, and cross-process App Group entitlement caching on iOS.
- **Server-Driven Paywalls & Offerings Architecture (RevenueCat Paywalls v2)**: Native paywalls are rendered via RevenueCatUI (`PaywallDialog` on Android, `PaywallView` on iOS) powered by remote offerings (`default`, `lifetime_first_offering`, `lifetime_promo_offering`) configured in the RevenueCat Dashboard across 26 languages with dynamic pricing tags and CTAs, while custom Ed25519 promo code redemption is kept strictly in Android Settings to adhere to Apple App Store Review Guideline 3.1.1.
- **Offline Entitlement Caching:** Caches verified Pro state across app and Share Extension via the App Group container (`is_pro_cached` and `pro_cache_exp` with a 15-minute expiry tolerance) backed by Keychain and signed coupon verification.
- **Interactive Playlist & History Parity**: Full feature parity with Android via native SwiftUI components: `PlaylistConverterView` (live progress, match detection, Zero-OAuth queue launch for Spotify/YouTube Music, 5-song free limit gating), `HistorySheetView` (10 free / 100 PRO capacity indicator), and `FeedbackSheetView` (zero-tracking Firestore feedback with mail fallback).

### Acoustic Recognition ("Listen & Flip") & Proprietary SDK Dual-Mode
- **Android (`AcousticRecognizer.kt` & `AppCheckHelper.kt`)**: Captures 44.1 kHz mono PCM (with 48 kHz fallback) via `AudioRecord` (`VOICE_RECOGNITION` with `CAMCORDER`/`MIC` fallback), computes UI amplitude via `applySoftwareAgcAndRms` without mutating raw frames, stabilizes distance warnings via `SignalQualityStabilizer` hysteresis, feeds gently capped room-level gain via `prepareFingerprintPcm` into ShazamKit, and matches progressive snapshots against Apple ShazamKit REST using short-lived ES256 tokens from `/getShazamToken`. When Firebase parameters are provided, `AppCheckHelper` initializes Play Integrity App Check programmatically (without `google-services.json`) and attaches an `X-Firebase-AppCheck` token header with a non-blocking 2.5 s timeout and soft fallback.
- **iOS (`AcousticRecognizer.swift`)**: Captures downmixed mono float32 audio via `AVAudioEngine` and matches natively through Apple's `SHSession` without external token endpoints. Single-signature snapshots and offline queue matching retain `SHSession` via `ShazamSessionBox` / `activeSingleMatchBoxes` under `withTaskCancellationHandler` and bounded `4.0 s` / `8.0 s` timeouts with atomic `NSLock` continuation resumption.
- **Offline Club Mode & Quota (`AcousticQuotaManager.kt`)**: Grants 3 free successful scans/month (repeated matches in history are free) and queues 6-second offline signatures in SQLDelight (`pending_acoustic_scans`) for automatic background matching once connectivity returns.
- **Dual-Mode Open-Source Build**: When `app/libs/shazamkit-android-release.aar` is absent, Gradle automatically compiles against `app/src/stub/java` so public clones build cleanly without proprietary binaries.

### Open-Source Backend Isolation & Security Boundaries
- **Endpoint Decoupling (`EngineConfig.kt`) & Programmatic App Check (`AppCheckHelper.kt`)**: Hosted cloud URLs (`backendCacheBaseUrl`, `backendWebBaseUrl`) and optional Firebase App Check coordinates (`FIREBASE_PROJECT_ID`, `FIREBASE_APP_ID`, `FIREBASE_API_KEY`) default to `""` in the public repository and are injected via `local.properties` / `Config.xcconfig` / CI secrets—eliminating any `google-services.json` or `com.google.gms.google-services` dependency. Unconfigured builds skip proprietary cloud calls (`L2CacheClient`, `PlaylistConverterEngine`, `PodcastResolver`, `CouponService`, `PromoBannerManager`, `AcousticRecognizer`, `ContactHelper`, `FeedbackSheetView`) and operate 100% locally.
- **Web Resolve Guard (`functions/src/security.ts`)**: Unauthenticated `/resolve` requests from the web converter require both an allowed origin/referer (`songflip.link`) and `x-web-client: songflip` with a dedicated per-IP rate limit, blocking mobile forks from bypassing PRO checks via `Origin` spoofing.

---

## 5. Privacy & Zero-Tracking Principles

SongFlip is built around strict data minimalism:
1. **No User Accounts:** Users never log in or provide emails.
2. **No Listening Habit Profiling:** Resolved links are never tied to user identities. When a hosted backend is configured, `GET /resolve?url=...` and `POST /ingest` transmit the music URL over HTTPS and store it server-side under a truncated SHA-256 hash of the canonical URL.
3. **No Third-Party Advertising SDKs:** Zero tracking cookies, zero advertising networks (Google Ads, Meta Pixel, Adjust, AppsFlyer are strictly absent).
4. **Self-Hosted Privacy Telemetry:** Anonymous diagnostic metrics (Aptabase / Umami) with zero cookies, no IP retention, and a user-facing opt-out toggle (`telemetry_enabled` in Android/iOS settings).
5. **Zero-Tracking In-App Feedback:** In-app feedback reports (`/api/feedback`) collect only user-provided messages, category, and basic client version metadata. Client IPs are held in ephemeral memory strictly for sliding-window rate limiting (max 5/min) and are never stored in Firestore.

---

## 6. Timeout-Budgets & Latency Guarantees

To ensure sub-50ms user experience for cached items and prevent hanging UI on flaky networks, SongFlip enforces strict, layered timeout budgets:

| Component / Layer | Timeout Budget | Fallback Strategy / Behavior |
| :--- | :--- | :--- |
| **L1 Local Cache** | `< 5 ms` | Instant in-memory/KV hit $\rightarrow$ Launch player immediately. On miss $\rightarrow$ Proceed to L2 / L3. |
| **L2 Cloud Edge Cache** | `2,500 ms` | If L2 edge lookup does not respond within 2.5s, proceed immediately to L3 direct resolution. |
| **Universal Share Warm-Up (`/resolve` $\rightarrow$ `/ingest`)** | `10,000 ms` | Asynchronous background hydration for `/s/<id>` share & QR actions (with `1.8 s` pre-sheet / `3.0 s` iOS Share Extension completion guard and public `POST /ingest` fallback). |
| **KMP Client Upstream (Ktor)** | `12,000 ms` | Socket & request timeout (`9,000 ms` primary engine resolution budget) for Odesli / Shazam / Deezer / YouTube scrapers. |
| **Secondary Fast-Fail Probes** | `2,500 ms` | Fast fallback to deterministic deep-search URL on API timeout. |
| **Cloud Function `/resolve`** | `15 s` | Enforces parallel upstream racing and returns cached response or structured error. |
| **Playlist Converter Client (KMP / iOS)** | `45 s` (primary) / `55 s` (fallback) | Client-side timeout tolerances for multi-batch matching (>20 songs) before fallback or error reporting. |
| **Cloud Function `/convertPlaylist`** | `60 s` (45s match budget) | Max execution budget for batch-scraping playlists up to 200 tracks; graceful partial-match return on deadline. |
| **Cloud Function `/api/feedback`** | `15 s` | Rate-limited feedback submission with Firestore persistence and fallback to native email intent. |
| **SSR `/renderWebShare`** | `10 s` | Fast server-side rendering for OpenGraph preview tags. |
| **Cache Retention (L1 / L2)** | `7 Days (L1) / 30 Days (L2)` | L1 resolver cache holds 7 days (1h for search fallbacks; history/favorites retained permanently). L2 Firestore cache uses a rolling 30-day TTL. |

## 7. Security & Verification

- **Ed25519 Signed Vouchers (`sct_v3_` / `sct_v2_`):** Promo codes are signed server-side with asymmetric Ed25519 private keys and verified offline on-device via pinned RFC 8032 public keys bound to the persistent device `installId` and monotonic server timestamps.
- **SSRF Hardening:** Incoming URL inputs on cloud endpoints are unwrapped up to 3 hops (`unwrapSocialRedirectUrl`), validated recursively on embedded redirect targets (`isSafePublicHttpsUrl`), verified against per-provider host matchers (`isSafeUrlForHost`), and fetched with `buildSafeExternalAxiosConfig` (`maxRedirects: 3`, `5 MiB` cap, `safeBeforeRedirect`) across both primary lookups and secondary OpenGraph subfetches (`music:album`, `music:musician`).
- **Role-Based Auth (Custom Claims):** Administrative Firestore access is strictly governed via Firebase Auth Custom Claims (`request.auth.token.admin == true`).

---

## 8. Testing & Quality Assurance Architecture

SongFlip enforces automated test coverage across all client layers to ensure zero regressions in the 0-click redirect pipeline:

### Test Suites & Scopes:

| Test Scope | Location | Framework | What is Covered |
| :--- | :--- | :--- | :--- |
| **Shared KMP Core** | `shared/src/commonTest/` | Kotlin Test, Ktor `MockEngine`, Coroutines Test | URL normalization, entity type & platform detection, SQLDelight L1 cache TTL & eviction, unified `MetadataExtractor` + core resolvers (Spotify, Apple Music, Deezer, Tidal OpenAPI v2, YouTube Music, Qobuz, SoundCloud, SongLink API), Ed25519 signature verification, M3U8/CSV export sanitization, Aptabase analytics client. |
| **Android Client** | `app/src/test/` | JUnit 4, OkHttp `MockWebServer`, Coroutines Test | Domain verification info, quick settings tile states & lockscreen guard, dynamic app shortcuts, coupon redemption & error handling, purchase failure classification & entitlement telemetry (`ProPurchaseTelemetryTest`), App Check configuration & header injection, review prompt rules, L1 hit detection, cross-platform design token, service partitioning, and vector icon parity (`UiDesignParityTest`), 32+ locale string formats (`strings.xml`). |
| **Backend Functions** | Cloud Backend (Private Service) | Node.js Test Runner, TypeScript | Automated tests covering SSR crawler rendering, oEmbed 1.0 & `og:audio` social previews, Zero-OAuth playlist generation, Ed25519 signed coupons, promo code rate-limiting, artist resolution, progressive circuit breakers (`Idagio`/`Anghami`/`SoundCloud`) & SoundCloud oEmbed/slug fallback, L2 cache batch candidate lookup, and 24h rolling-TTL write throttling. |

### Deterministic Mocking & Isolation:
- **No Live Network Dependencies:** KMP and Android unit tests mock external endpoints using Ktor's `MockEngine` and OkHttp's `MockWebServer` for instant (< 5s), repeatable execution without flaky upstream API rate limits.
- **Fail-Open Network Safety:** System network manager fallbacks are tested to ensure the app never crashes or hangs when connectivity services are unavailable.

### Automated CI/CD Gates & Abort Triggers:
1. **GitHub Actions CI (`.github/workflows/ci.yml`):** Runs `./gradlew :shared:testDebugUnitTest :app:testDebugUnitTest --no-daemon` on every `push` to `main` and on every `pull_request`. Any failure immediately blocks merge.
2. **Release Build Pipeline (`.github/workflows/build-apk.yml`):** Executes `./gradlew :shared:testReleaseUnitTest :app:testReleaseUnitTest` as a strict gate before building or signing binaries. A single test failure aborts APK/AAB generation and Play Store upload completely.
