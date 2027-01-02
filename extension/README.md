# SongFlip Browser Extension (Manifest V3)

Official open-source browser extension (GPLv3) for **Chrome, Brave, Edge, Vivaldi, Opera, Arc**, and **Firefox** — live on the [Chrome Web Store](https://chromewebstore.google.com/detail/nloohflhncnpknknfnmehflaeoihpkmg), [Firefox Add-ons](https://addons.mozilla.org/addon/songflip/), and [Microsoft Edge Add-ons](https://microsoftedge.microsoft.com/addons/detail/songflip-music-link-redi/fkcmdipeifnpnehleanndcmhjdeedklg).

## Features
- **Instant Active-Tab & Free-Text Search Conversion:** Click the toolbar icon (or press `Alt+Shift+F`) on any supported music or podcast page—or type any song title and artist directly in the popup—to open it in your preferred player.
- **Address-Bar Omnibox (`sf`):** Type `sf <song or link>` in the browser address bar to search or flip straight into your target player (or choose `!share` for a universal Flippage).
- **Right-Click Context Menu:** Right-click any music link or highlighted song title on Reddit, Discord Web, or anywhere on the web to open it in your target player or open a universal Flippage (`https://songflip.link/s/...`).
- **Desktop App or Webplayer:** Optionally convert resolved links to OS-aware native desktop URIs (`spotify:`, `deezer://`, `tidal://`, `music://` / `itms://`, `qobuzapp://`, `amznmp3://`) with optional automatic redirect-tab cleanup.
- **Optional Auto-Redirect:** Automatically redirect incoming music links to your chosen player (requests streaming host permissions only when toggled on).
- **Playlist Handoff:** Detects playlist links and provides a QR code + store links to convert playlists in the SongFlip mobile app.

## Load Locally (Development)
- **Chrome / Brave / Edge:** Open `chrome://extensions`, enable **Developer mode**, click **Load unpacked**, and select the `extension/` folder.
- **Firefox:** Open `about:debugging#/runtime/this-firefox`, click **Load Temporary Add-on...**, and select `extension/manifest.firefox.json` (or build the packaged ZIP below).

## Build & Test
```bash
node --test extension/test/extension.test.mjs
python3 scripts/build_extension.py
```
Packaged ZIPs are written to `extension/dist/` (gitignored):
- `extension/dist/songflip-chrome-v1.0.10.zip`
- `extension/dist/songflip-firefox-v1.0.10.zip`
