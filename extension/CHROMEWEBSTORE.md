# Chrome Web Store & Firefox AMO Listing — SongFlip

> Last Updated: 2027-01-02 (v1.0.10)

## Store Listing

**Extension Name**
SongFlip: Music Link Redirector & Converter

**Short Description**
Open shared music, album, and podcast links in your preferred streaming player or copy a universal share link in one click.

**Detailed Description**
SongFlip converts shared music, album, and podcast links between streaming services in one click—free, open-source (GPLv3), and without user accounts or tracking.

Key Features:
- Active-Tab Detection & Free-Text Search: Convert the music link from your current browser tab automatically, or type any song title and artist directly in the popup to find and open it in your preferred player.
- Address Bar Omnibox & Shortcut: Type `sf <song or link>` in the browser address bar or press `Alt+Shift+F` to open SongFlip and jump straight to your track.
- Right-Click Context Menu: Right-click any supported music link or highlighted song title on social media, chat apps, or anywhere on the web to open it directly in your preferred streaming player or open its universal Flippage (songflip.link/s/...).
- Desktop App or Web Player: Optionally convert links to OS-adapted desktop app launch URIs instead of browser tabs, with optional automatic redirect-tab cleanup.
- 0-Click Auto-Redirect: Optionally redirect newly opened streaming tabs and promo/universal smart-links (`lnk.to`, `ffm.to`, `orcd.co`, `bfan.link`, `hyperfollow.com`, `song.link`) automatically to your chosen default player.
- Universal Share Links: Copy a clean Flippage URL (songflip.link) so friends can open the track or album on their own preferred service.
- Local Recent History: Access your last 5 converted tracks locally in the popup for quick re-opening or sharing.
- Mobile Playlist Handoff: Detect playlist URLs automatically and jump to the SongFlip mobile app via QR code for zero-login playlist transfers.

How to Use:
1. Click the SongFlip icon in your browser toolbar while viewing a supported music page, or paste any music link into the popup.
2. Choose your preferred target player (and optionally enable "Open in Desktop App" or "0-Click Auto-Redirect").
3. Click "Open" to play the release in your chosen service, or click "Copy Flippage" to share a universal link.

Privacy & Open Source:
SongFlip requires no account, contains no ads, and does not track your listening habits or browsing history.
Full source code is publicly available under GPLv3 at https://github.com/thefraggle/songflip

Support & Feedback:
https://songflip.link | https://github.com/thefraggle/songflip/issues | https://www.reddit.com/r/SongFlip

**Category**
Productivity

**Single Purpose**
Converts and redirects music, album, and podcast links between streaming platforms into the user's chosen music player or a universal SongFlip share page.

**Primary Language**
English

---

## Graphics & Assets

| Asset | Dimensions | Filename |
|-------|-----------|----------|
| Store Icon | 128×128 PNG | `extension/icons/icon-128.png` |
| Screenshot 1 | 1280×800 PNG (no alpha) | `extension/dist/screenshots/01-instant-track-conversion.png` |
| Screenshot 2 | 1280×800 PNG (no alpha) | `extension/dist/screenshots/02-11-target-players.png` |
| Screenshot 3 | 1280×800 PNG (no alpha) | `extension/dist/screenshots/03-context-menu-flip.png` |
| Screenshot 4 | 1280×800 PNG (no alpha) | `extension/dist/screenshots/04-mobile-app-playlist-qr.png` |
| Small Promo Tile | 440×280 PNG (no alpha) | `extension/dist/screenshots/promo-small-440x280.png` |
| Marquee Promo Tile | 1400×560 PNG (no alpha) | `extension/dist/screenshots/promo-marquee-1400x560.png` |

---

## Permissions Justification

| Permission | Type | Justification |
|------------|------|---------------|
| `storage` | permissions | Syncs the user's preferred target music player and Desktop App preference (`chrome.storage.sync` with `local` fallback), and stores Auto-Redirect and the last 5 converted tracks locally (`chrome.storage.local`). |
| `activeTab` | permissions | Reads the URL of the currently active tab only when the user explicitly clicks the SongFlip toolbar icon or uses a context menu action, so the user does not have to manually copy and paste the music URL. |
| `contextMenus` | permissions | Adds two right-click menu entries ("Open in [Player] (SongFlip)" and "Open Universal Flippage") for links, selected text, and music pages. |
| `alarms` | permissions | Clears the temporary toolbar badge indicator ("✓", "ERR", "APP") after ~3 seconds without keeping the background worker alive continuously. |
| `https://cache.songflip.link/*` | host_permissions | Sends the music URL selected or pasted by the user to SongFlip's public resolution API (`https://cache.songflip.link/resolve`) to look up matching track/album/podcast links across streaming platforms. |
| Streaming, podcast & shortlink origins | optional_host_permissions | Requested only at runtime if the user explicitly enables "0-Click Auto-Redirect", covering supported streaming players, podcast hosts, shortlink domains, and regional Amazon Music storefronts. |

---

## Privacy & Data Use

### Data Collection

**Does the extension collect user data?** Yes (only user-submitted music URLs sent to `https://cache.songflip.link/resolve` on explicit user action or when Auto-Redirect is enabled; no PII, no browsing history collection, no analytics).

| Data Type | Collected? | Transmitted Off-Device? | Purpose | Shared with Third Parties? |
|-----------|-----------|------------------------|---------|---------------------------|
| Personally identifiable info | No | No | — | No |
| Health info | No | No | — | No |
| Financial info | No | No | — | No |
| Authentication info | No | No | — | No |
| Personal communications | No | No | — | No |
| Location | No | No | — | No |
| Web history | No | No | — | No |
| User activity | No | No | — | No |
| Website content (Music URLs only) | Yes (user-triggered) | Yes (to `cache.songflip.link/resolve`) | Resolves the requested music link to equivalent links on other streaming services. | No (only cached track metadata) |

### Data Use Certification
- [x] Data is NOT sold to third parties
- [x] Data is NOT used for purposes unrelated to the extension's core functionality
- [x] Data is NOT used for creditworthiness or lending purposes

---

## Privacy Policy

**Privacy Policy URL**
https://songflip.link/privacy-policy.html

---

## Distribution

**Visibility**: Public
**Regions**: All regions

## Developer Info

**Publisher Name**: Daniel Notthoff / Goork
**Contact Email**: songflip@goork.de
**Support URL**: https://github.com/thefraggle/songflip/issues
**Homepage URL**: https://songflip.link

---

## Firefox Add-ons (AMO) Notes
- Build package: `python3 scripts/build_extension.py` -> `extension/dist/songflip-firefox-v1.0.9.zip`
- Add-on ID: `extension@songflip.link` (`strict_min_version: 140.0`, `data_collection_permissions: { required: ["none"] }`, supports `optional_host_permissions` in MV3).
- No minification or obfuscation is used; reviewers can inspect `background.js`, `popup.js`, and `shared.js` directly inside the XPI/ZIP package.

---

## Version History

| Version | Date | Changes |
|---------|------|---------|
| 1.0.9 | 2027-01-01 | Add OS-aware Apple Music desktop launch URIs (`itms://` on Windows, `music://` on macOS, web fallback on Linux), optional automatic tab cleanup after desktop app launch, and support for promo smart-link hubs (`lnk.to`, `ffm.to`, `orcd.co`, `bfan.link`, `hyperfollow.com`, `song.link`/`odesli.co`). |
| 1.0.8 | 2026-12-23 | Add explicit `spotify-alternate.app.link` host & permission support, fix `amazon.*/music` URL matching, harden MV3 context-menu & auto-redirect race conditions, and enforce HTTPS on `.songflip` backup imports. |
| 1.0.7 | 2026-12-22 | Unwrap Branch.io app-link shortlinks (`spotify.app.link` / `spotify-alternate.app.link`) and guard non-playable catalog navigation routes before lookup. |
| 1.0.6 | 2026-12-17 | Route Qobuz web-player fallback links directly to play.qobuz.com and parse album-embedded ?track= URLs as single tracks. |
| 1.0.5 | 2026-12-17 | Added portable `.songflip` JSON backup export/import for conversion history and target player preference. |
| 1.0.4 | 2026-12-11 | Strict host boundary matching, desktop protocol launch fallback, audiobook context-menu guard, and local history lookup before network calls. |
| 1.0.3 | 2026-12-08 | Expand optional host permissions for shortlinks/podcasts, regional storefront localization, AbortSignal timeout guard, strict host matching, and Firefox desktop protocol fallback. |
| 1.0.2 | 2026-12-01 | Harden cover art error fallback, preserve user-gesture token for optional host permissions in Firefox/Chrome popups, and make Recent Flips items clickable to reload results. |
| 1.0.1 | 2026-11-27 | Fix store keyword-spam rejection by removing third-party brand enumerations from manifest and store description. |
| 1.0.0 | 2026-11-27 | Initial release: active-tab conversion, context menu actions, optional Desktop App URIs, optional Auto-Redirect, Flippage copy, and mobile app QR funnel for playlists. |
