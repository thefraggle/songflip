import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import {
  TARGET_PLATFORMS,
  OPTIONAL_MUSIC_ORIGINS,
  extractMusicUrl,
  detectPlatformFromUrl,
  isSupportedMusicUrl,
  isPlaylistUrl,
  isPodcastUrl,
  isAudiobookUrl,
  toDesktopNativeUri,
  getTargetUrlFromResult,
  buildSearchFallbackUrl,
  isSearchFallbackUrl,
  isNativeDesktopSchemeUrl,
  determineTabCleanupAction,
  sanitizeCoverUrl,
  resolveMusicUrl
} from '../shared.js';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const EXT_DIR = path.resolve(__dirname, '..');

test('TARGET_PLATFORMS includes strictly the 11 supported music targets', () => {
  assert.equal(Object.keys(TARGET_PLATFORMS).length, 11);
  assert.ok(TARGET_PLATFORMS.spotify);
  assert.ok(TARGET_PLATFORMS.appleMusic);
  assert.ok(TARGET_PLATFORMS.youtubeMusic);
  assert.ok(TARGET_PLATFORMS.tidal);
  assert.ok(TARGET_PLATFORMS.deezer);
  assert.ok(TARGET_PLATFORMS.qobuz);
  assert.ok(TARGET_PLATFORMS.amazonMusic);
  assert.ok(TARGET_PLATFORMS.soundcloud);
  assert.ok(TARGET_PLATFORMS.audiomack);
  assert.ok(TARGET_PLATFORMS.idagio);
  assert.ok(TARGET_PLATFORMS.anghami);
  assert.equal(TARGET_PLATFORMS.pocketCasts, undefined);
  assert.ok(OPTIONAL_MUSIC_ORIGINS.length >= 15);
});

test('extractMusicUrl extracts URLs from chat text and unwraps social redirects', () => {
  assert.equal(
    extractMusicUrl('Check this out: https://open.spotify.com/track/4cOdK2wGLETKBW3PvgPWqT?si=abc123!'),
    'https://open.spotify.com/track/4cOdK2wGLETKBW3PvgPWqT'
  );
  assert.equal(
    extractMusicUrl('https://www.youtube.com/redirect?q=https%3A%2F%2Fopen.spotify.com%2Ftrack%2F12345&event=video_description'),
    'https://open.spotify.com/track/12345'
  );
  assert.equal(
    extractMusicUrl('https://l.facebook.com/l.php?u=https%3A%2F%2Fmusic.apple.com%2Fus%2Falbum%2Ftest%2F123'),
    'https://music.apple.com/us/album/test/123'
  );
  assert.equal(
    extractMusicUrl('https://www.youtube.com/watch?v=UHyKsfFpil8&list=RDUHyKsfFpil8&start_radio=1'),
    'https://www.youtube.com/watch?v=UHyKsfFpil8'
  );
  assert.equal(extractMusicUrl('just random text without link'), null);
});

test('detectPlatformFromUrl and isSupportedMusicUrl identify all supported services', () => {
  assert.equal(detectPlatformFromUrl('https://open.spotify.com/track/abc'), 'spotify');
  assert.equal(detectPlatformFromUrl('https://music.apple.com/de/album/test/123?i=456'), 'appleMusic');
  assert.equal(detectPlatformFromUrl('https://music.youtube.com/watch?v=dQw4w9WgXcQ'), 'youtubeMusic');
  assert.equal(detectPlatformFromUrl('https://www.youtube.com/shorts/abc123'), 'youtubeMusic');
  assert.equal(detectPlatformFromUrl('https://listen.tidal.com/track/12345'), 'tidal');
  assert.equal(detectPlatformFromUrl('https://www.deezer.com/track/12345'), 'deezer');
  assert.equal(detectPlatformFromUrl('https://open.qobuz.com/track/12345'), 'qobuz');
  assert.equal(detectPlatformFromUrl('https://www.last.fm/music/Daft+Punk/_/Get+Lucky'), 'lastfm');
  assert.equal(detectPlatformFromUrl('https://www.last.fm/music/+noredirect/Daft+Punk/_/Get+Lucky'), 'lastfm');
  assert.equal(detectPlatformFromUrl('https://artist.bandcamp.com/track/song'), 'bandcamp');
  assert.equal(detectPlatformFromUrl('https://www.beatport.com/track/one-more-time/123'), 'beatport');
  assert.equal(detectPlatformFromUrl('https://app.idagio.com/recordings/123'), 'idagio');
  assert.equal(detectPlatformFromUrl('https://play.anghami.com/song/123'), 'anghami');
  assert.equal(isSupportedMusicUrl('https://open.spotify.com/track/abc'), true);
  assert.equal(isSupportedMusicUrl('https://songflip.link/s/rickroll'), false);
  assert.equal(isSupportedMusicUrl('https://example.com/article'), false);
});

test('isPlaylistUrl distinguishes playlists from YouTube/BitChord albums', () => {
  assert.equal(isPlaylistUrl('https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M'), true);
  assert.equal(isPlaylistUrl('https://music.apple.com/us/playlist/favorites/pl.123'), true);
  assert.equal(isPlaylistUrl('https://music.youtube.com/playlist?list=PL123456'), true);
  assert.equal(isPlaylistUrl('https://www.youtube.com/playlist?list=PL123456'), true);
  assert.equal(isPlaylistUrl('https://www.youtube.com/watch?v=UHyKsfFpil8&list=RDUHyKsfFpil8&start_radio=1'), false);
  assert.equal(isPlaylistUrl('https://www.deezer.com/us/playlist/908622995'), true);
  assert.equal(isPlaylistUrl('https://tidal.com/browse/playlist/abc-def'), true);
  // Albums must NOT be treated as playlists
  assert.equal(isPlaylistUrl('https://music.youtube.com/playlist?list=OLAK5uy_abc123'), false);
  assert.equal(isPlaylistUrl('https://music.youtube.com/browse/MPREb_xyz123'), false);
  assert.equal(isPlaylistUrl('https://open.spotify.com/track/4cOdK2wGLETKBW3PvgPWqT'), false);
});

test('isPodcastUrl and isAudiobookUrl detect podcasts and audiobooks accurately', () => {
  assert.equal(isPodcastUrl('https://open.spotify.com/episode/abc123'), true);
  assert.equal(isPodcastUrl('https://open.spotify.com/show/abc123'), true);
  assert.equal(isPodcastUrl('https://podcasts.apple.com/us/podcast/show/id123'), true);
  assert.equal(isPodcastUrl('https://pca.st/abc123'), true);
  assert.equal(isAudiobookUrl('https://www.audible.com/pd/Test/B00123'), true);
  assert.equal(isAudiobookUrl('https://open.spotify.com/audiobook/abc123'), true);
  assert.equal(isPodcastUrl('https://open.spotify.com/track/abc123'), false);
});

test('toDesktopNativeUri converts web URLs to native desktop protocol URIs', () => {
  assert.equal(
    toDesktopNativeUri('spotify', 'https://open.spotify.com/track/4cOdK2wGLETKBW3PvgPWqT'),
    'spotify:track:4cOdK2wGLETKBW3PvgPWqT'
  );
  assert.equal(
    toDesktopNativeUri('spotify', 'https://open.spotify.com/album/12345'),
    'spotify:album:12345'
  );
  assert.equal(
    toDesktopNativeUri('deezer', 'https://www.deezer.com/track/3135556'),
    'deezer://www.deezer.com/track/3135556'
  );
  assert.equal(
    toDesktopNativeUri('tidal', 'https://listen.tidal.com/track/77610756'),
    'tidal://track/77610756'
  );
  assert.equal(
    toDesktopNativeUri('appleMusic', 'https://music.apple.com/us/album/test/123?i=456'),
    'music://music.apple.com/us/album/test/123?i=456'
  );
  assert.equal(
    toDesktopNativeUri('qobuz', 'https://open.qobuz.com/track/123456'),
    'qobuzapp://track/123456'
  );
  // Search fallbacks should remain https:// URLs
  assert.equal(
    toDesktopNativeUri('deezer', 'https://www.deezer.com/search/rick%20astley'),
    'https://www.deezer.com/search/rick%20astley'
  );
});

test('buildSearchFallbackUrl and isSearchFallbackUrl match backend conventions', () => {
  const qobuzSearch = buildSearchFallbackUrl('qobuz', 'Never Gonna Give You Up', 'Rick Astley');
  assert.equal(qobuzSearch.startsWith('https://play.qobuz.com/search?q='), true);
  assert.equal(isSearchFallbackUrl(qobuzSearch), true);
  assert.equal(isSearchFallbackUrl('https://open.qobuz.com/track/12345'), false);
});

test('resolveMusicUrl queries cache.songflip.link/resolve directly', async () => {
  const calls = [];
  const mockFetch = async (url) => {
    calls.push(url);
    return {
      ok: true,
      status: 200,
      headers: { get: () => 'application/json' },
      json: async () => ({
        status: 'success',
        hash: 'rick1234',
        item: {
          id: 'rick1234',
          title: 'Never Gonna Give You Up',
          artist: 'Rick Astley',
          album: 'Whenever You Need Somebody',
          thumbnailUrl: 'https://example.com/cover.jpg',
          links: {
            spotify: 'https://open.spotify.com/track/4cOdK2wGLETKBW3PvgPWqT',
            deezer: 'https://www.deezer.com/track/3135556'
          }
        }
      })
    };
  };

  const result = await resolveMusicUrl('https://open.spotify.com/track/4cOdK2wGLETKBW3PvgPWqT', mockFetch);
  assert.equal(calls.length, 1);
  assert.equal(calls[0].startsWith('https://cache.songflip.link/resolve?url='), true);
  assert.equal(result.status, 'success');
  assert.equal(result.title, 'Never Gonna Give You Up');
  assert.equal(result.artist, 'Rick Astley');
  assert.equal(result.smartUrl, 'https://songflip.link/s/rick1234');
  assert.equal(result.links.deezer, 'https://www.deezer.com/track/3135556');
});

test('manifest and store listing descriptions avoid CWS Yellow Argon brand keyword lists', () => {
  const bannedBrandPattern = /spotify|apple music|youtube|tidal|deezer|qobuz|last\.fm|soundcloud|bandcamp|amazon music/i;

  for (const file of ['manifest.json', 'manifest.firefox.json']) {
    const manifest = JSON.parse(fs.readFileSync(path.join(EXT_DIR, file), 'utf8'));
    assert.equal(manifest.version, '1.0.10');
    assert.ok(manifest.description.length > 20 && manifest.description.length <= 132);
    assert.equal(bannedBrandPattern.test(manifest.description), false, `${file} description contains brand keyword spam`);
  }

  const cwsDoc = fs.readFileSync(path.join(EXT_DIR, 'CHROMEWEBSTORE.md'), 'utf8');
  const storeListingSection = cwsDoc.split('---')[0];
  assert.equal(
    bannedBrandPattern.test(storeListingSection),
    false,
    'CHROMEWEBSTORE.md Store Listing section contains third-party brand names that trigger Yellow Argon'
  );

  const ffManifest = JSON.parse(fs.readFileSync(path.join(EXT_DIR, 'manifest.firefox.json'), 'utf8'));
  assert.equal(ffManifest.browser_specific_settings?.gecko?.strict_min_version, '140.0');
  assert.deepEqual(
    ffManifest.browser_specific_settings?.gecko?.data_collection_permissions,
    { required: ['none'] }
  );
});

test('sanitizeCoverUrl allows only https URLs and falls back to extension icon', () => {
  assert.equal(
    sanitizeCoverUrl('https://is1-ssl.mzstatic.com/image/thumb/cover.jpg'),
    'https://is1-ssl.mzstatic.com/image/thumb/cover.jpg'
  );
  assert.equal(sanitizeCoverUrl(null), 'icons/icon-128.png');
  assert.equal(sanitizeCoverUrl(''), 'icons/icon-128.png');
  assert.equal(sanitizeCoverUrl('http://example.com/cover.jpg'), 'icons/icon-128.png');
  assert.equal(sanitizeCoverUrl('javascript:alert(1)'), 'icons/icon-128.png');
  assert.equal(sanitizeCoverUrl('not-a-valid-url'), 'icons/icon-128.png');
});

test('popup.html and popup.js harden cover fallback, Firefox permission gesture, and history reload', () => {
  const popupHtml = fs.readFileSync(path.join(EXT_DIR, 'popup.html'), 'utf8');
  assert.match(popupHtml, /<img\b[^>]*id="result-cover"[^>]*\balt=""/);

  const popupJs = fs.readFileSync(path.join(EXT_DIR, 'popup.js'), 'utf8');
  assert.match(popupJs, /resultCover\.addEventListener\(\s*['"]error['"]/);
  assert.match(popupJs, /sanitizeCoverUrl\(/);
  assert.match(popupJs, /chrome\.permissions\??\.request/);
  assert.match(popupJs, /history-select-btn/);
  assert.match(popupJs, /renderResolvedTrack\(item\)/);
});

test('v1.0.3: expanded optional_host_permissions, regional Amazon localization, and timeout guard', () => {
  const expectedOrigins = [
    '*://podcasts.apple.com/*',
    '*://itunes.apple.com/*',
    '*://*.pocketcasts.com/*',
    '*://pca.st/*',
    '*://*.shazam.com/*',
    '*://youtu.be/*',
    '*://m.youtube.com/*',
    '*://spotify.link/*',
    '*://spoti.fi/*',
    '*://on.soundcloud.com/*',
    '*://music.amazon.fr/*',
    '*://music.amazon.it/*',
    '*://music.amazon.es/*',
    '*://music.amazon.co.jp/*',
    '*://music.amazon.ca/*',
    '*://music.amazon.in/*',
    '*://music.amazon.com.br/*',
    '*://music.amazon.com.mx/*',
    '*://music.amazon.com.au/*'
  ];

  for (const origin of expectedOrigins) {
    assert.ok(OPTIONAL_MUSIC_ORIGINS.includes(origin), `OPTIONAL_MUSIC_ORIGINS missing ${origin}`);
  }

  for (const file of ['manifest.json', 'manifest.firefox.json']) {
    const manifest = JSON.parse(fs.readFileSync(path.join(EXT_DIR, file), 'utf8'));
    assert.deepEqual(manifest.optional_host_permissions, OPTIONAL_MUSIC_ORIGINS, `${file} optional_host_permissions out of sync`);
  }

  // Regional Amazon domain localization
  assert.equal(
    toDesktopNativeUri('amazonMusic', 'https://music.amazon.fr/tracks/B00123'),
    'amznmp3://music.amazon.fr/tracks/B00123'
  );
  assert.equal(
    buildSearchFallbackUrl('amazonMusic', 'Test', 'Artist', 'fr'),
    'https://music.amazon.fr/search/Test%20Artist'
  );
  assert.equal(
    buildSearchFallbackUrl('amazonMusic', 'Test', 'Artist', 'de'),
    'https://music.amazon.de/search/Test%20Artist'
  );
  assert.equal(
    buildSearchFallbackUrl('amazonMusic', 'Test', 'Artist', 'ja'),
    'https://music.amazon.co.jp/search/Test%20Artist'
  );
});

test('v1.0.3: resolveMusicUrl attaches AbortSignal timeout and background/popup stay Pro-free', async () => {
  let capturedOptions = null;
  const mockFetch = async (_url, options) => {
    capturedOptions = options;
    return {
      ok: true,
      status: 200,
      headers: { get: () => 'application/json' },
      json: async () => ({
        status: 'success',
        hash: 'abc123',
        item: {
          title: 'Track',
          artist: 'Artist',
          links: { spotify: 'https://open.spotify.com/track/1' }
        }
      })
    };
  };

  await resolveMusicUrl('https://open.spotify.com/track/1', mockFetch);
  assert.ok(capturedOptions?.signal, 'resolveMusicUrl must pass AbortSignal timeout');

  const backgroundJs = fs.readFileSync(path.join(EXT_DIR, 'background.js'), 'utf8');
  assert.equal(backgroundJs.includes('/#apps'), false, 'broken /#apps anchor must be removed');
  assert.match(backgroundJs, /converter\.html\?url=/);
  assert.match(backgroundJs, /isAlbum:\s*Boolean\(resolved\.isAlbum\)/);
  assert.match(backgroundJs, /isPodcast:\s*Boolean\(resolved\.isPodcast\)/);

  const popupHtml = fs.readFileSync(path.join(EXT_DIR, 'popup.html'), 'utf8');
  assert.match(popupHtml, /type="text"[\s\S]*?id="url-input"/);
  assert.match(popupHtml, /id="btn-toggle-apps"[^>]*aria-expanded="false"/);
});

test('Audit Paket C: strict host matching, podcast applePodcasts target, search fallbacks, and audiobook guard', () => {
  assert.equal(detectPlatformFromUrl('https://evil-spotify.com/track/123'), 'unknown');
  assert.equal(detectPlatformFromUrl('https://podcasts.apple.com/us/podcast/test/id123'), 'applePodcasts');
  assert.equal(detectPlatformFromUrl('https://spotify-alternate.app.link/abc123'), 'spotify');
  assert.equal(isSupportedMusicUrl('https://spotify.app.link/abc123'), true);
  assert.equal(isSupportedMusicUrl('https://spotify-alternate.app.link/abc123'), true);
  assert.equal(isSupportedMusicUrl('https://amazon.de/music/player/tracks/B00123'), true);
  assert.equal(isSupportedMusicUrl('https://www.youtube.com/@daftpunk'), true);

  const podTarget = getTargetUrlFromResult(
    {
      isPodcast: true,
      title: 'Episode',
      artist: 'Show',
      links: { applePodcasts: 'https://podcasts.apple.com/us/podcast/id123' }
    },
    'appleMusic',
    false
  );
  assert.equal(podTarget, 'https://podcasts.apple.com/us/podcast/id123');

  assert.equal(buildSearchFallbackUrl('idagio', 'Clair de Lune', 'Debussy'), 'https://app.idagio.com/search?q=Clair%20de%20Lune%20Debussy');
  assert.equal(buildSearchFallbackUrl('anghami', 'Track', 'Artist'), 'https://play.anghami.com/search?query=Track%20Artist');
  assert.equal(buildSearchFallbackUrl('pocketCasts', 'Show', ''), 'https://play.pocketcasts.com/podcasts/search?q=Show');

  const backgroundJs = fs.readFileSync(path.join(EXT_DIR, 'background.js'), 'utf8');
  assert.match(backgroundJs, /isAudiobookUrl\(/);
  assert.match(backgroundJs, /isAudiobook/);
});

test('v1.16.3: rejects bare roots and non-media catalog paths while keeping user-slug hosts', () => {
  assert.equal(isSupportedMusicUrl('https://open.spotify.com/download'), false);
  assert.equal(isSupportedMusicUrl('https://open.spotify.com/intl-de/download'), false);
  assert.equal(isSupportedMusicUrl('https://open.spotify.com/'), false);
  assert.equal(isSupportedMusicUrl('https://open.spotify.com/intl-de'), false);
  assert.equal(isSupportedMusicUrl('https://soundcloud.com/download'), true);
  assert.equal(isSupportedMusicUrl('https://www.qobuz.com/us-en/interpreter/massive-attack-1/53293'), true);
});

test('Qobuz web player routing and ?track= extraction', () => {
  assert.equal(
    extractMusicUrl('https://play.qobuz.com/album/aidvdgb4vd4u9?track=463624949'),
    'https://play.qobuz.com/track/463624949'
  );
  assert.equal(
    extractMusicUrl('https://play.qobuz.com/album/aidvdgb4vd4u9'),
    'https://play.qobuz.com/album/aidvdgb4vd4u9'
  );
  assert.equal(
    getTargetUrlFromResult({ links: { qobuz: 'https://open.qobuz.com/track/463624949' } }, 'qobuz', false),
    'https://play.qobuz.com/track/463624949'
  );
  assert.equal(
    getTargetUrlFromResult({ links: { qobuz: 'https://open.qobuz.com/album/aidvdgb4vd4u9' } }, 'qobuz', false),
    'https://play.qobuz.com/album/aidvdgb4vd4u9'
  );
  assert.equal(
    getTargetUrlFromResult({ links: { qobuz: 'https://play.qobuz.com/track/463624949' } }, 'qobuz', true),
    'qobuzapp://track/463624949'
  );
  assert.equal(
    toDesktopNativeUri('qobuz', 'https://play.qobuz.com/album/aidvdgb4vd4u9?track=463624949'),
    'qobuzapp://track/463624949'
  );
});

test('unwraps Branch spotify.app.link URLs in extractMusicUrl', () => {
  assert.equal(
    extractMusicUrl('https://spotify.app.link/?product=open&%24full_url=https%3A%2F%2Fopen.spotify.com%2Ftrack%2F4PTG3Z6ehGkBFwjybzWkR8&si=xyz'),
    'https://open.spotify.com/track/4PTG3Z6ehGkBFwjybzWkR8'
  );
});

test('v1.0.9: OS-aware Apple Music URIs, tab cleanup action, and smart-link hubs', () => {
  // Backwards-compatible default without osHint
  assert.equal(
    toDesktopNativeUri('appleMusic', 'https://music.apple.com/us/album/test/123?i=456'),
    'music://music.apple.com/us/album/test/123?i=456'
  );
  // OS-aware Apple Music launch schemes
  assert.equal(
    toDesktopNativeUri('appleMusic', 'https://music.apple.com/us/album/test/123?i=456', 'win'),
    'itms://music.apple.com/us/album/test/123?i=456&app=music'
  );
  assert.equal(
    toDesktopNativeUri('appleMusic', 'https://music.apple.com/us/album/test/123', 'win'),
    'itms://music.apple.com/us/album/test/123?app=music'
  );
  assert.equal(
    toDesktopNativeUri('appleMusic', 'https://music.apple.com/us/album/test/123?i=456', 'mac'),
    'music://music.apple.com/us/album/test/123?i=456&app=music'
  );
  assert.equal(
    toDesktopNativeUri('appleMusic', 'https://music.apple.com/us/album/test/123?i=456', 'linux'),
    'https://music.apple.com/us/album/test/123?i=456'
  );

  assert.equal(isNativeDesktopSchemeUrl('spotify:track:123'), true);
  assert.equal(isNativeDesktopSchemeUrl('itms://music.apple.com/us/album/test/123?app=music'), true);
  assert.equal(isNativeDesktopSchemeUrl('music://music.apple.com/us/album/test/123?app=music'), true);
  assert.equal(isNativeDesktopSchemeUrl('https://open.spotify.com/track/123'), false);

  assert.equal(
    determineTabCleanupAction({
      preferDesktopApp: true,
      closeTabAfterAppLaunch: true,
      destinationUrl: 'itms://music.apple.com/us/album/test/123?app=music',
      previousTabUrl: ''
    }),
    'close'
  );
  assert.equal(
    determineTabCleanupAction({
      preferDesktopApp: true,
      closeTabAfterAppLaunch: true,
      destinationUrl: 'spotify:track:123',
      previousTabUrl: 'https://news.ycombinator.com/item?id=1'
    }),
    'back'
  );
  assert.equal(
    determineTabCleanupAction({
      preferDesktopApp: true,
      closeTabAfterAppLaunch: false,
      destinationUrl: 'spotify:track:123',
      previousTabUrl: ''
    }),
    'none'
  );
  assert.equal(
    determineTabCleanupAction({
      preferDesktopApp: true,
      closeTabAfterAppLaunch: true,
      destinationUrl: 'https://open.spotify.com/track/123',
      previousTabUrl: ''
    }),
    'none'
  );

  for (const hubUrl of [
    'https://lnk.to/abc',
    'https://umg.lnk.to/abc',
    'https://ffm.to/abc',
    'https://orcd.co/abc',
    'https://bfan.link/abc',
    'https://hyperfollow.com/abc',
    'https://song.link/s/123',
    'https://odesli.co/s/123'
  ]) {
    assert.equal(isSupportedMusicUrl(hubUrl), true, `Expected supported hub URL: ${hubUrl}`);
    assert.equal(detectPlatformFromUrl(hubUrl), 'smartLink', `Expected smartLink platform for: ${hubUrl}`);
  }
});

test('popup header brand-icon provides 1x and 2x HiDPI srcset', () => {
  const popupHtml = fs.readFileSync(path.join(EXT_DIR, 'popup.html'), 'utf8');
  assert.match(popupHtml, /src="icons\/icon-32\.png"[^>]*srcset="icons\/icon-32\.png 1x,\s*icons\/icon-48\.png 2x"/);
});

test('classifyFlipInput and resolveMusicInput handle URLs and free-text search queries (#300)', async () => {
  const shared = await import('../shared.js');
  assert.deepEqual(
    shared.classifyFlipInput('https://open.spotify.com/track/4cOdK2wGLETKBW3PvgPWqT?si=abc'),
    { kind: 'url', value: 'https://open.spotify.com/track/4cOdK2wGLETKBW3PvgPWqT' }
  );
  assert.deepEqual(
    shared.classifyFlipInput('https://example.com/some-article'),
    { kind: 'unsupported_url', value: 'https://example.com/some-article' }
  );
  assert.deepEqual(
    shared.classifyFlipInput('  Daft Punk - One More Time  '),
    { kind: 'query', value: 'Daft Punk - One More Time' }
  );
  assert.deepEqual(shared.classifyFlipInput('a'), { kind: 'invalid', value: '' });

  let requestedUrl = '';
  const mockFetch = async (url) => {
    requestedUrl = url;
    return {
      ok: true,
      headers: { get: () => 'application/json' },
      json: async () => ({
        status: 'success',
        matchedBySearch: true,
        item: {
          title: 'One More Time',
          artist: 'Daft Punk',
          sourcePlatform: 'appleMusic',
          hash: 'abc123456789',
          links: { spotify: 'https://open.spotify.com/track/0DiWol3AO6WpXZgp0goxAV' }
        }
      })
    };
  };
  const res = await shared.resolveMusicInput('Daft Punk One More Time', mockFetch);
  assert.match(requestedUrl, /^https:\/\/cache\.songflip\.link\/resolve\?q=Daft%20Punk%20One%20More%20Time$/);
  assert.equal(res.status, 'success');
  assert.equal(res.title, 'One More Time');
  assert.equal(res.smartUrl, 'https://songflip.link/s/abc123456789');
});

test('manifests v1.0.10 declare omnibox sf, Alt+Shift+F command, and zero extra host_permissions (#300)', () => {
  for (const mf of ['manifest.json', 'manifest.firefox.json']) {
    const data = JSON.parse(fs.readFileSync(path.join(EXT_DIR, mf), 'utf8'));
    assert.equal(data.version, '1.0.10', `${mf} must be bumped to 1.0.10`);
    assert.equal(data.omnibox?.keyword, 'sf', `${mf} must declare omnibox keyword sf`);
    assert.equal(data.commands?._execute_action?.suggested_key?.default, 'Alt+Shift+F', `${mf} must declare Alt+Shift+F`);
    assert.deepEqual(data.host_permissions, ['https://cache.songflip.link/*'], `${mf} must not add extra host_permissions`);
  }
});

test('formatOmniboxDescription escapes XML characters for Chrome while leaving Firefox plain text (#300)', async () => {
  const shared = await import('../shared.js');
  assert.equal(
    shared.formatOmniboxDescription('Simon & Garfunkel <Live> "1981"', false),
    'Simon &amp; Garfunkel &lt;Live&gt; &quot;1981&quot;'
  );
  assert.equal(
    shared.formatOmniboxDescription('Simon & Garfunkel <Live>', true),
    'Simon & Garfunkel <Live>'
  );
});
