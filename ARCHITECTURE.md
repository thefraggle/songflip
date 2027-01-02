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
- Tracking query parameters are stripped, bounded social redirect wrappers (max 3 hops for `youtube.com/redirect?q=...`, `l.facebook.com/l.php`, `l.instagram.com`), Branch.io app-links (`spotify.app.link`, `spotify-alternate.app.link`), and Firebase Dynamic Links (`*.app.goo.gl`, `*.page.link` `?link=...`) are unwrapped before validation, normalization, and entity detection, and strict query-parameter boundaries (`[?&]i=(\d+)` preventing `?si=` collisions, clean `watch?v=<id>` canonicalization stripping `&list=`/`&t=`) are enforced. `ShortLinkResolver` falls back across HTTP `HEAD`/`GET` `Location` headers and HTML canonical metadata (`og:url`, `link[rel="canonical"]`, `meta refresh`) over multiple hops without caching unresolved shortlink domains (`on.soundcloud.com`, `soundcloud.app.goo.gl`).
- Canonical entity types (`track`, `album`, `artist`, `playlist`, `podcast`) and platform IDs are extracted via regex guards (including Last.fm `/+noredirect/` track/album routes, Qobuz `/interpreter/<slug>/<id>` artist routes, and `?track=` album-embedded tracks).
- Eliminating tracking parameters maximizes cache hit rates across different social networks.
- **Strict Host & Domain Verification (`isHostOrSubdomain`):** URL parsing validates hostnames against explicit service domains (and subdomains) instead of substring matching, preventing spoofed URLs (e.g. `evil-spotify.com`, `notspotify.com`) from triggering matching or query extraction. Non-playable navigation, download, and account paths (`/`, `/wrapped`, `/home`, `/download`, `/account`, bare `/search`) are rejected early before upstream lookups.
- **Search Query & Symbol Sanitization (`cleanSearchQuery`):** Fallback and deep-search queries are automatically sanitized across KMP and backend pipelines—stripping noise tags (`- 2011 Remaster`, `(Radio Edit)`, `[Live]`), disruptive search-breaking symbols (`+`, `&`, `#`, `|`, `/`, `:`, quotes), variation selectors, and emojis (`🎙️`, `🔥`) into clean whitespace. This prevents index failures on strict full-text search engines (such as Pocket Casts, Apple Podcasts, Spotify search operators, Tidal, and Deezer).
- **Context-Sensitive Video Title Cleaning (`cleanVideoTitle`) & Remix Safeguards:** Strips bracketed and parenthesized video clutter (`[Official Music Video]`, `(Lyrics)`, `[4K 60FPS]`, `(Visualizer)`, `(Audio)`) from YouTube oEmbed and web titles while context-sensitively preserving authentic musical attributes (`(XYZ Remix)`, `(Live at Wembley)`). In `ResolverUtils.findBestCandidate()`, candidate ranking across Apple Music, Deezer, Tidal, and Qobuz penalizes unrequested remixes (`-120`) to protect original studio tracks from remix traps, while rewarding remix candidates when explicitly requested.

### Step 2: Tiered Caching Architecture

| Tier | Technology | Latency | Scope & Invalidation |
|---|---|---|---|
| **L1 (Local)** | In-Memory + SQLDelight ACID SQLite Store (`songflip_store.db`, WAL mode) | `< 5 ms` | Device-only (shared across iOS App Group `group.de.goork.songflip` & Android). Sub-millisecond playback launch for repeated tracks with automatic legacy JSON migration. Resolver hits are fresh for 7 days; conversion history and favorites are retained indefinitely (favorites pinned: up to 10 in Free tier, unlimited in Pro). Always active on all devices. |
| **L2 (Edge Cache)** | Serverless Firestore Edge *(Pro Tier read / Crowdsourced write)* | `~30–50 ms` | Global, indexed via 12-char SHA-256 short hashes (`/resolve` & `/ingest`). Reading is reserved for SongFlip PRO & Web Converter (`songflip.link/s/...`), while background ingestion is crowdsourced across all platforms (Android, iOS, Web). |
| **L3 (Upstream)** | Multi-Provider Aggregator | `~200–500 ms` | Cold fallback only. Queries Odesli, iTunes Search API, Deezer Catalog API, Qobuz Public API, and Shazam REST directly from the client. |

> **Architectural Note on Tiering:** SongFlip's client engine is completely autonomous and operates with 100% functionality on device using L1 + L3 alone. The L2 Edge Cache is an optional, serverless performance tier that eliminates client-side network roundtrips for popular music entities.

### Step 3: Self-Healing & Edge Cases

#### Entity Routing & Input Guards
- **Playlist, Podcast, Smart-Link & Audiobook Interception:** Incoming playlist URLs (`/playlist/...`, expanded shortlinks via `ResolutionResult.Playlist.originalUrl`) route directly to the **Universal Playlist Converter** bottom sheet (`playlist_routed`). Promo smart-link hubs (`lnk.to`, `ffm.to`, `orcd.co`, `bfan.link`, `hyperfollow.com`, `distrokid.com/hyperfollow/*`) and external aggregator links (`song.link`, `album.link`, `pods.link`, `odesli.co`) are unwrapped in `ShortLinkResolver` and backend `expandSmartLinkAggregatorSeed` (extracting direct streaming seeds from self-canonical HTML or Odesli path shortcuts). Podcasts (`isPodcastUrl()`) resolve through a dedicated pipeline (`ResolutionResult.Podcast`) via iTunes Lookup metadata, OpenGraph scraping, and deep-search intents (`podcast://`, `pocketcasts://`, `spotify:search:`), while DRM-restricted audiobooks (`isAudiobookUrl()`) short-circuit with a structured notice (`ResolutionResult.PodcastOrAudiobook`).
- **Social Sessions, Navigation Routes & Foreign Domains:** Non-convertible social links (`open.spotify.com/blend/`, `/jam/`, `/live/`, user profiles), non-playable navigation paths (`/`, `/wrapped`, `/home`, `/concert`, `/genre`, bare `/search`), and unrecognized third-party domains (`UrlUtils.isSupportedMusicOrAggregatorUrl`) short-circuit immediately with `ResolutionResult.UnsupportedEntity` without upstream API calls—logging `unsupported_entity_intercepted` instead of `link_flip_failed` and forwarding the original URL (or offering a localized **Listen & Flip** tip).
- **YouTube Shorts & Self-Titled Albums:** `youtube.com/shorts/{id}` URLs are normalized to `music.youtube.com/watch?v={id}`. Album resolutions enforce strict entity-type validation (`music.youtube.com/playlist?list=OLAK5uy_...`) so self-titled albums are not downgraded to single-track videos.
- **Same-Platform Quick Picker & Search-Fallback Transparency:** When a free user shares a link directly out of their currently selected default player (`shouldOpenQuickPickerForIncoming`), Android (`RedirectActivity`) and iOS (`ShareViewController`) open the Quick Target Picker instead of bouncing back into the source app. When `SongLinkEngine` falls back to a search intent (`isSearchFallback == true`), both platforms surface `redirect_search_fallback_toast` before launching the target app.

#### Native Player Discovery & Launch Reliability
- **Dedicated Player Isolation & Paywall-Free Web Fallbacks:** Installed player detection (`PackageUtils`) isolates dedicated music clients (including manufacturer store editions like `com.amazon.mp3.galaxy` and modded/FOSS/audiophile clients such as ReVanced/Morphe, Meld, Metrolist, RiMusic, UAPP, BubbleUPnP, Musify, AntennaPod, Pocket Casts, and Podcast Addict) from generic video or OEM browsers. When no dedicated app is installed, `UrlUtils.toWebFallbackUrl()` rewrites `music.youtube.com` to `www.youtube.com/watch?v=...` (avoiding mobile Music Premium paywall gates) and routes Qobuz web fallbacks directly to `play.qobuz.com/<type>/<id>`.
- **Ordered Launch Intents & DomainVerification Diagnosis:** `PackageUtils.buildOrderedPlayerLaunchIntents` prioritizes `MEDIA_PLAY_FROM_SEARCH` / `ACTION_SEARCH` for search fallbacks and verified HTTPS App Links (such as Amazon Music `?trackAsin=` and canonical `https://tidal.com/<type>/<id>`) ahead of legacy custom schemes. On Android 12+ (API 31+), `LinkDiagnosisManager` inspects `DomainVerificationUserState` to identify third-party apps hijacking streaming domains and offers 1-tap navigation to system App-Link settings.
- **Ephemeral Redirect Task Isolation, Cold-Start Recovery & 350 ms Threshold:** `RedirectActivity` runs in an isolated task (`taskAffinity=""`) with a 350 ms debounced loading threshold so sub-350 ms cache hits complete without visual flicker, while holding external launches briefly (`1,500 ms`) and performing parallel SSR parent-album prefetch (`PackageUtils.fetchTidalParentAlbumAppLink`) to recover cold-started player bounces without background-activity-launch blocks.

#### Offline Resilience & Autonomous Client Fallbacks
- **Offline Buffering & Stale Local Cache:** When connectivity is missing or unvalidated (`NetworkUtils.observeNetworkState()`), an animated `OfflineWaitingBottomSheet` queues the parsed intent and triggers resolution automatically once the network returns; timeouts on active connections fall back to `ForwardOriginal` (`shouldEnterOfflineWaiting`), and `LinkCache.getStale()` serves retained local mappings when live resolution fails.
- **Cross-Platform Bridge & Autonomous Client Scrapers:** `SongLinkEngine.resolveViaCrossPlatformBridge` queries Apple Music and Deezer concurrently via `supervisorScope` while self-healing stale `*_search` cache entries. `AppleMusicResolver` and the backend Apple resolver reinforce iTunes Search with duration-delta scoring (`trackTimeMillis`), an Apple Music web-search SSR fallback (`storeAdamID` -> `/lookup`), and reference-track artist homonym disambiguation. When third-party aggregator endpoints rate-limit or fail, `:shared` executes zero-auth client-side fallbacks: `SpotifyResolver.extractEmbedMetadata` (`open.spotify.com/embed/...`), `YouTubeMusicResolver.extractVideoDetails` (Innertube `WEB_REMIX`), Shazam JSON-LD `MusicRecording` parsing (`parseShazamSongHtml`), and SSR OpenGraph extraction protected by progressive `PlatformCircuitBreaker` cooldowns (`15 min → 60 min → 6 h`) and `unauthorizedHosts` short-circuits.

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
   - **Regional Storefront & Token/Transliteration Normalization:** `getSystemCountryCode()` resolves Android storefronts SIM-first (`TelephonyManager.simCountryIso` → non-CDMA `networkCountryIso` → `Locale`, matching iOS `NSLocale` region separation) so non-English UI locales do not skew regional catalog lookups. `ResolverUtils.isMatch` normalizes Unicode accents, diacritics (`é -> e`, `ñ -> n`), stylized leetspeak (`p!nk -> pink`, `ke$ha -> kesha`), and applies guarded phonetic transliteration matching (`ResolverUtils.isTransliterationTokenMatch`, exact-first `+40` vs `+15`, immutable digits/Roman numerals, pure ASCII `'a'..'z'` `Char` predicates per `KotlinNativeRegexGuardTest`) while rejecting tracks with differing titles from the same artist before falling back to search. `ResolverUtils.keepUnicodeAlphanumeric` and `replaceNonAlphanumericKeepSpaces` use native `Char.isLetterOrDigit()` / `Char.isWhitespace()` checks instead of `\p{...}` regex property classes to prevent Kotlin/Native `PatternSyntaxException` crashes on `\p{N}`.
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
1. **Extraction Scrapers & Early Track Capping:** Zero-auth extraction for Deezer API (`/playlist/{id}`), Spotify embed scraper, YouTube Music initial page data (`playlist?list=`, `watch?list=`, `/browse/VL...`), Apple Music meta tags, Tidal OpenAPI v2 (`/v2/playlists/{id}` with cursor pagination), Qobuz Catalog API (`/playlist/get` with ISRC), and SoundCloud sets (`__sc_hydration` + v2 track stub batching). Both source pagination and file imports (`.m3u8`, `.csv`, `.txt`, Apple/iTunes `.xml`, Spotify GDPR `.json`, and `.zip` archives such as `my_spotify_data.zip` via the pure-Kotlin `ZipArchiveReader`) enforce the caller's active track cap (`5` for free previews, up to `200` for Pro) before full extraction while preserving `totalTrackCount` for accurate UI indicators. Reconverting existing `songflip.link/(file-import|p|playlist)/<id>` history entries resolves stored track lists directly for any new target platform without requiring the original file again.
2. **L2 Batch Cache Acceleration:** Evaluates all track URLs simultaneously via a single Firestore batch lookup to reuse previously resolved single-track mappings in `<50ms`.
3. **Parallel Chunk Matching:** Resolves remaining cache misses in concurrent chunks (15 at a time) via ISRC-first catalog lookups, regional storefront fallbacks, and target search scrapers.
4. **Zero-OAuth Queue Generation & Local-First Library Export:**
   - **Apple Music & TIDAL (Direct Library Export, PRO):** Client-direct playlist creation using hardware-encrypted local tokens (`AndroidKeyStore` / `SharedKeychainStore`), native iOS `MusicKit` (`MusicDataRequest`) / Android MusicKit JS v3 Custom-Tab bridge (`/auth/apple-music.html`), and TIDAL OAuth 2.0 PKCE (`POST /v2/playlists` + 20-track item batches).
   - **YouTube Music:** Resolves `www.youtube.com/watch_videos?video_ids=...` via HTTP 303 location redirection into a direct `music.youtube.com/watch?v={id}&list=TLGG...` queue playlist, with intelligent direct-track fallback (`music.youtube.com/watch?v={firstId}`) to prevent automated bot traffic blocks.
   - **Spotify:** Generates `spotify:trackset:{Title}:{id1},{id2}...` URI schemes.
5. **Multi-Chunk Scaling (up to 200 tracks), Deduplication & File Export:** Extended beyond the 50-track limit to handle large playlists with up to 200 songs.
   - **Track Deduplication:** Case- and whitespace-insensitive deduplication removes duplicate titles before matching.
   - **Part Chunking (`PlaylistChunk`):** Automatically segments large playlists into 50-track sub-queues (`Part 1`, `Part 2`...), each playable with a single tap in YouTube Music and Spotify.
   - **Universal File Export:** Generates Extended M3U8 (`audio/x-mpegurl`) and RFC 4180 CSV files directly on-device for desktop media players and cloud libraries. M3U8 exports strip CR/LF control characters from metadata and validate `https://` target URLs (`UrlUtils.isSafeTargetUrl`) before writing track entries.
6. **SSR Web Sharing (`songflip.link/s/...` & `songflip.link/p/...` / `/playlist/...`) & oEmbed 1.0 (`/api/oembed`):** Server-rendered, localized web pages with strict CSP hardening, CDN edge-cache resilient client-device prioritization (synchronous DOM reordering via `navigator.userAgent` on `/s/...` and zero-JS SSR `?target=` platform switching on `/p/...` & `/playlist/...`, ensuring visitors on Android see YouTube Music & Spotify first while iOS/macOS users see Apple Music first), embedded 30-second audio previews (`og:audio` / `og:audio:secure_url`), oEmbed 1.0 JSON discovery (`<link rel="alternate" type="application/json+oembed">`), and built-in scannable QR code generator modals.
7. **30-Day Rolling TTL Lifecycle & Permanent Seed Re-Hydration:** Cache hits across `l2_song_cache`, `l2_podcast_cache`, and `converted_playlists` refresh `lastAccessedAt` and the 30-day `expiresAt` timestamp at most once per 24 hours, cutting redundant Firestore hit-writes by >90% while ensuring heuristic fallbacks never extend `expiresAt`. Minimal, YouTube-free re-hydration seeds (`share_seeds`) preserve canonical source pointers permanently so expired `/s/...` and `/p/...` FlipPages transparently re-resolve live on the next visit instead of returning HTTP 404.
8. **Automatic L2 Song Cache Swarm Warmup:** Every playlist conversion asynchronously writes all successfully resolved tracks into the global Firestore `l2_song_cache` (with canonical 12-char SHA-256 short-hash single-write indexing). This automatically seeds the global cache, guaranteeing sub-30ms instant resolutions for any user subsequently flipping these tracks individually.

---

## 4. Kotlin Multiplatform (KMP) Architecture

The codebase separates platform-specific UI from deterministic platform-agnostic business logic:

```text
├── app/                  # Native Android App (Jetpack Compose, MVVM ViewModels, Material 3, Quick Settings Tile)
├── iosApp/               # Native iOS App (SwiftUI, Share Extension, App Intents)
├── extension/            # Desktop Browser Extension (Chrome, Firefox & Edge Manifest V3: popup, omnibox `sf`, `Alt+Shift+F`, URL & free-text search)
├── shared/               # Kotlin Multiplatform Core (Shared by Android & iOS)
│   ├── src/commonMain/   # Shared URL sanitizers, SQLDelight cache manager, HTTP engine (Ktor), models
│   ├── src/androidMain/  # Android SQLDelight driver, Keystore coupon storage & PackageUtils
│   └── src/iosMain/      # iOS NativeSqliteDriver, Keychain coupon storage & XCFramework export
└── (cloud backend)      # Firebase Cloud Functions (Private service: TypeScript edge proxy, SSR landing pages, Ed25519 vouchers)
```

### Shared Logic Benefits:
- **Unified Engine:** Both Android and iOS run 100% on the identical `SongLinkEngine.shared` and `LinkCache` core. Legacy redundant Android networking and repository layers were completely eliminated.
- **Consistent Resolver Behavior:** Both platforms share identical regex rules and parsing priority. A song resolved on Android resolves identically on iOS.
- **Video Noise Stripping & Version Match-Protection:** `UrlUtils.cleanVideoTitle()` strips bracketed noise (`[Official Video]`, `4K`, `(Audio)`) while strictly preserving legitimate track titles like *"Video Games"*. `ResolverUtils.findBestCandidate()` strictly penalizes unrequested remixes, covers, lofi, and live takes when matching against original studio recordings.
- **Zero-Flicker Threshold Guard:** Both Android (`RedirectActivity`) and iOS (`ShareViewController`) implement a 350ms delay window before drawing progress spinners or overlays, ensuring instantaneous cache hits complete with zero visual flicker.
- **System App-Link Grabber Detection:** Android 12+ (API 31+) domain verification integration queries `DomainVerificationManager.getDomainVerificationUserState()` to detect third-party streaming clients capturing domain links and provides 1-tap navigation to `Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS`.
- **Harmonized Backstack Navigation & Material 3 Styling:** Restored backstack state retention when navigating between settings and system link guides, alongside uniform `containerColor = MaterialTheme.colorScheme.surface` across all bottom sheets.
- **Local-First OAuth PKCE & Library Export (`shared/src/commonMain/kotlin/de/goork/songflip/core/engine/oauth/`):** `OAuthPkceHelper` (backed by platform `secureRandomBytes` CSPRNG and RFC 3986 callback validation), `ConnectedMusicAuthStore` (via hardware-encrypted `AndroidKeyStore` `enc_v1:` / `SharedKeychainStore`), and `PlaylistLibraryWriter` create playlists directly in Apple Music and TIDAL v2 libraries without storing user tokens on external servers, differentiating private library launches (`p.XXXX`) from catalog playlists (`pl.u-...`).
- **Portable Local Backups & History Playlist Bundling (`PortableBackupCodec`, `HistoryPlaylistBundler`):** Schema-v1 `.songflip` JSON export/import across Android, iOS, and Browser Extension with size/URL validation and duplicate-free merging without requiring an account. `HistoryPlaylistBundler` filters non-album tracks, deduplicates `(artist, title)`, isolates 18-hour Offline Club Mode sessions, and maps history items into 1-tap Zero-OAuth queues, `.m3u8`/`.csv` exports, or universal `/p/` playlist shares.
- **Unified Design System & Memory Bounds:** Synchronized dark-first NightSlate/Emerald tokens with WCAG-AA contrast helpers, bundled vector service icons across main apps and share extensions, and bounded Coil image memory caching (`ImageMemoryPolicy` with `TRIM_MEMORY_UI_HIDDEN` eviction).
- **Zero Drift:** Bug fixes, URL parsing rules, and caching invariants only need to be written and unit-tested once in `shared/commonMain`.

### Android Architecture: MVVM & Reactive StateFlow:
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
- **Web Resolve Guard**: Unauthenticated `/resolve` requests from the web converter require both an allowed origin/referer (`songflip.link`) and explicit client headers with dedicated per-IP rate limiting, preventing mobile forks from bypassing PRO checks via `Origin` spoofing.

---

## 5. Privacy & Zero-Tracking Principles

SongFlip is built around strict data minimalism:
1. **No User Accounts:** Users never log in or provide emails.
2. **No Listening Habit Profiling:** Resolved links are never tied to user identities. When a hosted backend is configured, `GET /resolve?url=...` (or `GET /resolve?q=...` for seed-first catalog search returning `previewUrl` and canonical cross-platform links) and `POST /ingest` transmit only the requested music URL or query over HTTPS and store resolved metadata server-side under a truncated SHA-256 hash of the canonical URL.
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

- **Ed25519 Signed Vouchers (`sct_v2_` with Pinned Key Rotation):** Promo codes are signed server-side with asymmetric Ed25519 private keys and verified offline on-device via pinned RFC 8032 public keys bound to the persistent device `installId` and monotonic server timestamps.
- **SSRF Hardening:** Incoming URL inputs on cloud endpoints are unwrapped up to 3 hops, validated recursively on embedded redirect targets against public HTTPS-only rules, verified against per-provider host allowlists, and fetched with strict redirect/payload caps (`maxRedirects: 3`, `5 MiB`) across both primary lookups and secondary OpenGraph subfetches.
- **Role-Based Auth (Custom Claims):** Administrative Firestore access is strictly governed via Firebase Auth Custom Claims (`request.auth.token.admin == true`).

---

## 8. Testing & Quality Assurance Architecture

SongFlip enforces automated test coverage across all client layers to ensure zero regressions in the 0-click redirect pipeline:

### Test Suites & Scopes:

| Test Scope | Location | Framework | What is Covered |
| :--- | :--- | :--- | :--- |
| **Shared KMP Core** | `shared/src/commonTest/` | Kotlin Test, Ktor `MockEngine`, Coroutines Test | URL normalization, entity type & platform detection, SQLDelight L1 cache TTL & eviction, unified `MetadataExtractor` + core resolvers (Spotify, Apple Music, Deezer, Tidal OpenAPI v2, YouTube Music, Qobuz, SoundCloud, SongLink API), Ed25519 signature verification, M3U8/CSV export sanitization, Aptabase analytics client. |
| **Android Client** | `app/src/test/` | JUnit 4, OkHttp `MockWebServer`, Coroutines Test | Domain verification info, quick settings tile states & lockscreen guard, dynamic app shortcuts, coupon redemption & error handling, purchase failure classification & entitlement telemetry (`ProPurchaseTelemetryTest`), App Check configuration & header injection, review prompt rules, L1 hit detection, cross-platform design token, service partitioning, and vector icon parity (`UiDesignParityTest`), 30 in-app languages (`32 values*` locale directories). |
| **Browser Extension** | `extension/test/` | Node.js Test Runner | Manifest V3 schema & store-listing guards, URL parsing & shortlink unwrapping, `.songflip` portable backup validation, cover URL sanitization, and popup/permission security invariants. |
| **Backend Functions** | Cloud Backend (Private Service) | Node.js Test Runner, TypeScript | Automated tests covering SSR crawler rendering, oEmbed 1.0 & `og:audio` social previews, Zero-OAuth playlist generation, Ed25519 signed coupons, promo code rate-limiting, artist resolution, progressive circuit breakers (`Idagio`/`Anghami`/`SoundCloud`) & SoundCloud oEmbed/slug fallback, L2 cache batch candidate lookup, and 24h rolling-TTL write throttling. |

### Deterministic Mocking & Isolation:
- **No Live Network Dependencies:** KMP and Android unit tests mock external endpoints using Ktor's `MockEngine` and OkHttp's `MockWebServer` for instant (< 5s), repeatable execution without flaky upstream API rate limits.
- **Fail-Open Network Safety:** System network manager fallbacks are tested to ensure the app never crashes or hangs when connectivity services are unavailable.

### Automated CI/CD Gates & Abort Triggers:
1. **GitHub Actions CI (`.github/workflows/ci.yml`):** Runs `./gradlew :shared:testDebugUnitTest :app:testDebugUnitTest --no-daemon` (`test-kmp-and-android`) as well as `node --test extension/test/extension.test.mjs` and `python3 scripts/build_extension.py` (`test-extension`) on every `push` to `main` and on every `pull_request`. Any failure immediately blocks merge.
2. **Release Build Pipeline (`.github/workflows/build-apk.yml`):** Executes `./gradlew :shared:testReleaseUnitTest :app:testReleaseUnitTest` as a strict gate before building or signing binaries. A single test failure aborts APK/AAB generation and Play Store upload completely.
