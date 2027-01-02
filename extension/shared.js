/**
 * SongFlip Browser Extension – Shared Platform & Resolution Core (MV3 ES Module)
 * Zero runtime dependencies. Mirrors SongFlip Web & KMP Core URL rules.
 */

export const SONGFLIP_WEB_BASE = 'https://songflip.link';
export const SONGFLIP_CACHE_BASE = 'https://cache.songflip.link';
export const PLAY_STORE_URL = 'https://play.google.com/store/apps/details?id=de.goork.songflip';
export const TESTFLIGHT_URL = 'https://testflight.apple.com/join/c2ceF8ZK';
export const GITHUB_REPO_URL = 'https://github.com/thefraggle/songflip';

export const DEFAULT_SETTINGS = {
  targetPlatform: 'spotify',
  preferDesktopApp: false,
  closeTabAfterAppLaunch: true,
  autoRedirect: false,
  recentHistory: []
};

export const TARGET_PLATFORMS = {
  spotify: { key: 'spotify', name: 'Spotify', linkKey: 'spotify', color: '#1DB954' },
  appleMusic: { key: 'appleMusic', name: 'Apple Music', linkKey: 'appleMusic', color: '#FA243C' },
  youtubeMusic: { key: 'youtubeMusic', name: 'YouTube Music', linkKey: 'youtubeMusic', color: '#FF0000' },
  tidal: { key: 'tidal', name: 'Tidal', linkKey: 'tidal', color: '#00FFFF' },
  deezer: { key: 'deezer', name: 'Deezer', linkKey: 'deezer', color: '#A238FF' },
  qobuz: { key: 'qobuz', name: 'Qobuz', linkKey: 'qobuz', color: '#0073D1' },
  amazonMusic: { key: 'amazonMusic', name: 'Amazon Music', linkKey: 'amazonMusic', color: '#25D1DA' },
  soundcloud: { key: 'soundcloud', name: 'SoundCloud', linkKey: 'soundcloud', color: '#FF5500' },
  audiomack: { key: 'audiomack', name: 'Audiomack', linkKey: 'audiomack', color: '#FFA200' },
  idagio: { key: 'idagio', name: 'Idagio', linkKey: 'idagio', color: '#4B82C4' },
  anghami: { key: 'anghami', name: 'Anghami', linkKey: 'anghami', color: '#9429D4' }
};

export const OPTIONAL_MUSIC_ORIGINS = [
  '*://open.spotify.com/*',
  '*://spotify.link/*',
  '*://spotify.app.link/*',
  '*://spotify-alternate.app.link/*',
  '*://spoti.fi/*',
  '*://music.apple.com/*',
  '*://geo.music.apple.com/*',
  '*://podcasts.apple.com/*',
  '*://itunes.apple.com/*',
  '*://music.youtube.com/*',
  '*://www.youtube.com/*',
  '*://m.youtube.com/*',
  '*://youtu.be/*',
  '*://listen.tidal.com/*',
  '*://tidal.com/*',
  '*://tidal.link/*',
  '*://www.deezer.com/*',
  '*://deezer.page.link/*',
  '*://link.deezer.com/*',
  '*://open.qobuz.com/*',
  '*://play.qobuz.com/*',
  '*://music.amazon.com/*',
  '*://music.amazon.de/*',
  '*://music.amazon.co.uk/*',
  '*://music.amazon.fr/*',
  '*://music.amazon.it/*',
  '*://music.amazon.es/*',
  '*://music.amazon.co.jp/*',
  '*://music.amazon.ca/*',
  '*://music.amazon.in/*',
  '*://music.amazon.com.br/*',
  '*://music.amazon.com.mx/*',
  '*://music.amazon.com.au/*',
  '*://soundcloud.com/*',
  '*://m.soundcloud.com/*',
  '*://on.soundcloud.com/*',
  '*://*.bandcamp.com/*',
  '*://www.beatport.com/*',
  '*://audiomack.com/*',
  '*://app.idagio.com/*',
  '*://play.anghami.com/*',
  '*://www.last.fm/*',
  '*://*.pocketcasts.com/*',
  '*://pca.st/*',
  '*://*.shazam.com/*',
  '*://song.link/*',
  '*://album.link/*',
  '*://pods.link/*',
  '*://artist.link/*',
  '*://odesli.co/*',
  '*://lnk.to/*',
  '*://*.lnk.to/*',
  '*://ffm.to/*',
  '*://orcd.co/*',
  '*://bfan.link/*',
  '*://hyperfollow.com/*'
];

const SUPPORTED_DOMAIN_PATTERNS = [
  /(^|\.)spotify\.com$/i,
  /^spotify\.link$/i,
  /^spotify\.app\.link$/i,
  /^spotify-alternate\.app\.link$/i,
  /^spoti\.fi$/i,
  /^music\.apple\.com$/i,
  /^geo\.music\.apple\.com$/i,
  /^podcasts\.apple\.com$/i,
  /^itunes\.apple\.com$/i,
  /^apple\.co$/i,
  /^itun\.es$/i,
  /^music\.youtube\.com$/i,
  /(^|\.)youtube\.com$/i,
  /^youtu\.be$/i,
  /(^|\.)tidal\.com$/i,
  /^tidal\.link$/i,
  /(^|\.)deezer\.com$/i,
  /^dzr\.page\.link$/i,
  /^deezer\.page\.link$/i,
  /^link\.deezer\.com$/i,
  /^music\.amazon\.[a-z.]+$/i,
  /^amzn\.(?:to|eu|asia)$/i,
  /^a\.co$/i,
  /(^|\.)soundcloud\.com$/i,
  /^on\.soundcloud\.com$/i,
  /(^|\.)bandcamp\.com$/i,
  /(^|\.)qobuz\.com$/i,
  /(^|\.)beatport\.com$/i,
  /(^|\.)audiomack\.com$/i,
  /(^|\.)idagio\.com$/i,
  /(^|\.)anghami\.com$/i,
  /(^|\.)last\.fm$/i,
  /^pca\.st$/i,
  /(^|\.)pocketcasts\.com$/i,
  /^castbox\.fm$/i,
  /^overcast\.fm$/i,
  /(^|\.)shazam\.com$/i,
  /^song\.link$/i,
  /^album\.link$/i,
  /^pods\.link$/i,
  /^artist\.link$/i,
  /^odesli\.co$/i,
  /(^|\.)lnk\.to$/i,
  /^(?:www\.)?ffm\.to$/i,
  /^(?:www\.)?orcd\.co$/i,
  /^(?:www\.)?bfan\.link$/i,
  /^(?:www\.)?hyperfollow\.com$/i
];

/**
 * Unwraps YouTube/Facebook/Instagram outbound redirect URLs.
 */
export function unwrapSocialRedirectUrl(rawUrl) {
  if (!rawUrl || typeof rawUrl !== 'string') return rawUrl;
  try {
    const parsed = new URL(rawUrl);
    const host = parsed.hostname.toLowerCase();
    if (host.includes('youtube.com') && parsed.pathname === '/redirect') {
      const q = parsed.searchParams.get('q');
      if (q && /^https?:\/\//i.test(q)) return q;
    }
    if ((host === 'l.facebook.com' || host === 'lm.facebook.com' || host === 'l.instagram.com') && parsed.pathname === '/l.php') {
      const u = parsed.searchParams.get('u');
      if (u && /^https?:\/\//i.test(u)) return u;
    }
    if (host.endsWith('.app.link') || host === 'spotify.link') {
      const keys = ['$full_url', '$canonical_url', '$desktop_url', '$fallback_url', '$android_url', '$ios_url', 'link'];
      for (const key of keys) {
        const val = (parsed.searchParams.get(key) || '').trim();
        if (/^https?:\/\//i.test(val)) {
          try {
            const h = new URL(val).hostname.toLowerCase();
            if (h !== 'play.google.com' && h !== 'apps.apple.com' && h !== 'itunes.apple.com' && !h.endsWith('microsoft.com') && !h.endsWith('.app.link')) {
              return val;
            }
          } catch { /* ignore */ }
        }
      }
      const dp = (parsed.searchParams.get('$deeplink_path') || '').trim();
      const dpMatch = dp.match(/(?:spotify:|(?:^|\/)?)(track|album|artist|playlist|show|episode|prerelease)[:/]([a-zA-Z0-9]+)/i);
      if (dpMatch) {
        return `https://open.spotify.com/${dpMatch[1].toLowerCase()}/${dpMatch[2]}`;
      }
    }
  } catch {
    // Ignore invalid URL
  }
  return rawUrl;
}

/**
 * Extracts and cleans the first music URL from raw text or a shared string.
 */
export function extractMusicUrl(rawText) {
  if (!rawText || typeof rawText !== 'string') return null;
  const match = rawText.match(/https?:\/\/[^\s<>"'{}|\\^`\[\]]+/i);
  if (!match) return null;

  let candidate = match[0].replace(/[),.!?;:]+$/, '');
  candidate = unwrapSocialRedirectUrl(candidate);

  try {
    const parsed = new URL(candidate);
    const host = parsed.hostname.toLowerCase();
    if (host.includes('spotify.com')) {
      parsed.searchParams.delete('si');
      parsed.searchParams.delete('context');
      parsed.searchParams.delete('nd');
    }
    if ((host.includes('youtube.com') || host === 'youtu.be') && parsed.searchParams.has('v')) {
      parsed.searchParams.delete('list');
      parsed.searchParams.delete('start_radio');
      parsed.searchParams.delete('index');
      parsed.searchParams.delete('pp');
      parsed.searchParams.delete('si');
      parsed.searchParams.delete('feature');
    }
    if (hostMatches(host, 'qobuz.com') && parsed.searchParams.has('track')) {
      const trackId = parsed.searchParams.get('track');
      if (trackId && /^\d+$/.test(trackId)) {
        return `https://play.qobuz.com/track/${trackId}`;
      }
    }
    return parsed.toString();
  } catch {
    return candidate;
  }
}

function hostMatches(host, domain) {
  return host === domain || host.endsWith('.' + domain);
}

export function findHistoryMatch(historyList, cleanUrl) {
  if (!cleanUrl || !Array.isArray(historyList)) return null;
  return historyList.find((item) => {
    if (!item) return false;
    if (item.smartUrl === cleanUrl || item.sourceUrl === cleanUrl) return true;
    const links = item.links || {};
    return Object.values(links).some((u) => typeof u === 'string' && u === cleanUrl);
  }) || null;
}

export function detectPlatformFromUrl(url) {
  if (!url || typeof url !== 'string') return 'unknown';
  try {
    const parsed = new URL(url);
    const host = parsed.hostname.toLowerCase();
    const path = parsed.pathname.toLowerCase();

    if (hostMatches(host, 'spotify.com') || host === 'spotify.link' || host === 'spotify.app.link' || host === 'spotify-alternate.app.link' || host === 'spoti.fi') return 'spotify';
    if (host === 'podcasts.apple.com') return 'applePodcasts';
    if (host === 'pca.st' || hostMatches(host, 'pocketcasts.com') || host === 'castbox.fm' || host === 'overcast.fm') return 'pocketCasts';
    if (hostMatches(host, 'apple.com') || host === 'apple.co' || host === 'itun.es') return 'appleMusic';
    if (hostMatches(host, 'youtube.com') || host === 'youtu.be') return 'youtubeMusic';
    if (hostMatches(host, 'tidal.com') || host === 'tidal.link') return 'tidal';
    if (hostMatches(host, 'deezer.com') || host === 'dzr.page.link' || host === 'deezer.page.link' || host === 'link.deezer.com') return 'deezer';
    if (hostMatches(host, 'qobuz.com')) return 'qobuz';
    if (host.startsWith('music.amazon.') || (hostMatches(host, 'amazon.com') && path.includes('/music')) || /^amazon\.[a-z.]+$/.test(host) && path.includes('/music') || host === 'amzn.to' || host === 'a.co') return 'amazonMusic';
    if (hostMatches(host, 'soundcloud.com')) return 'soundcloud';
    if (hostMatches(host, 'bandcamp.com')) return 'bandcamp';
    if (hostMatches(host, 'beatport.com')) return 'beatport';
    if (hostMatches(host, 'audiomack.com')) return 'audiomack';
    if (hostMatches(host, 'idagio.com')) return 'idagio';
    if (hostMatches(host, 'anghami.com')) return 'anghami';
    if (hostMatches(host, 'last.fm')) return 'lastfm';
    if (hostMatches(host, 'shazam.com')) return 'shazam';
    if (
      host === 'song.link' ||
      host === 'album.link' ||
      host === 'pods.link' ||
      host === 'artist.link' ||
      host === 'odesli.co' ||
      hostMatches(host, 'lnk.to') ||
      hostMatches(host, 'ffm.to') ||
      hostMatches(host, 'orcd.co') ||
      hostMatches(host, 'bfan.link') ||
      hostMatches(host, 'hyperfollow.com')
    ) {
      return 'smartLink';
    }
  } catch {
    return 'unknown';
  }
  return 'unknown';
}

const TYPED_CATALOG_HOST_PATTERNS = [
  /^(?:open\.)?spotify\.com$/i,
  /^(?:(?:geo\.|music\.|itunes\.)?apple\.com)$/i,
  /^(?:(?:www\.|m\.)?deezer\.com)$/i,
  /^(?:(?:www\.|listen\.)?tidal\.com)$/i,
  /^(?:(?:www\.|open\.|play\.)?qobuz\.com)$/i,
  /^(?:music\.)?amazon\.[a-z.]+$/i,
  /^(?:(?:www\.|m\.|music\.)?youtube\.com)$/i,
];

export function isNonMediaCatalogPath(host, pathname, search = '') {
  if (!TYPED_CATALOG_HOST_PATTERNS.some((p) => p.test(host || ''))) return false;
  try {
    const params = new URLSearchParams(search || '');
    for (const [k] of params) {
      const kl = k.toLowerCase();
      if (kl === 'v' || kl === 'list' || kl === 'i' || kl === 'trackasin' || kl === 'track') return false;
    }
  } catch {
    // ignore
  }
  const norm = (pathname || '/').toLowerCase();
  if (/^\/(?:intl-[a-z]{2}(?:-[a-z0-9]+)?|[a-z]{2}(?:-[a-z]{2})?)\/?$/.test(norm)) return true;
  if (/^(?:\/(?:intl-[a-z]{2}(?:-[a-z0-9]+)?|[a-z]{2}(?:-[a-z]{2})?))?\/(?:download|downloads|account|preferences|settings|notifications|content-feed|login|signup|premium|plans|legal|privacy|about)\/?$/.test(norm)) return true;
  return false;
}

export function isSupportedMusicUrl(url) {
  if (!url || typeof url !== 'string') return false;
  try {
    const parsed = new URL(url);
    if (parsed.protocol !== 'http:' && parsed.protocol !== 'https:') return false;
    const host = parsed.hostname.toLowerCase();
    if (host === 'songflip.link' || host.endsWith('.songflip.link') || host === 'songflip-web.web.app') {
      return false;
    }
    if ((!parsed.pathname || parsed.pathname === '/' || parsed.pathname.length <= 1) && !parsed.search) {
      return false;
    }
    if (isNonMediaCatalogPath(host, parsed.pathname, parsed.search)) {
      return false;
    }
    if (hostMatches(host, 'youtube.com')) {
      const path = parsed.pathname.toLowerCase();
      return path.startsWith('/watch') || path.startsWith('/shorts/') || path.startsWith('/playlist') || path.startsWith('/browse/') || path.startsWith('/@') || path.startsWith('/channel/');
    }
    if (/^amazon\.[a-z.]+$/i.test(host) && parsed.pathname.toLowerCase().includes('/music')) {
      return true;
    }
    return SUPPORTED_DOMAIN_PATTERNS.some((pattern) => pattern.test(host));
  } catch {
    return false;
  }
}

export function isPlaylistUrl(url) {
  if (!url || typeof url !== 'string') return false;
  try {
    const parsed = new URL(url);
    const host = parsed.hostname.toLowerCase();
    const path = parsed.pathname.toLowerCase();
    const listParam = parsed.searchParams.get('list') || '';

    // Exclude YouTube/BitChord albums (OLAK5uy_ and MPREb_)
    if (listParam.startsWith('OLAK5uy_') || path.includes('/browse/mpreb_')) {
      return false;
    }
    if (host.includes('youtube.com') || host === 'youtu.be') {
      // YouTube watch?v=... or youtu.be/<id> URLs are individual videos/songs even with &list= (e.g. Radio Mix)
      if ((path.startsWith('/watch') && parsed.searchParams.has('v')) || host === 'youtu.be') {
        return false;
      }
      return Boolean(listParam) || path.startsWith('/playlist') || path.startsWith('/browse/vl');
    }
    if (host.includes('spotify.com')) return path.includes('/playlist/');
    if (host.includes('apple.com')) return path.includes('/playlist/');
    if (host.includes('deezer.com')) return path.includes('/playlist/');
    if (host.includes('tidal.com')) return path.includes('/playlist/');
    if (host.includes('qobuz.com')) return !parsed.searchParams.has('track') && path.includes('/playlist/');
    if (host.includes('amazon.')) return path.includes('/playlists/') || path.includes('/user-playlists/');
    if (host.includes('soundcloud.com')) return path.includes('/sets/');
    if (host.includes('anghami.com')) return path.includes('/playlist/');
    if (host.includes('audiomack.com')) return path.includes('/playlist/');
  } catch {
    return false;
  }
  return false;
}

export function isPodcastUrl(url) {
  if (!url || typeof url !== 'string') return false;
  const lower = url.toLowerCase();
  return (
    lower.includes('podcasts.apple.com') ||
    lower.includes('pca.st') ||
    lower.includes('pocketcasts.com') ||
    lower.includes('open.spotify.com/episode/') ||
    lower.includes('open.spotify.com/show/')
  );
}

export function isAudiobookUrl(url) {
  if (!url || typeof url !== 'string') return false;
  const lower = url.toLowerCase();
  return (
    lower.includes('audible.') ||
    lower.includes('open.spotify.com/audiobook/') ||
    lower.includes('audiobooks.apple.com')
  );
}

export function isSearchFallbackUrl(url) {
  if (!url || typeof url !== 'string') return true;
  const lower = url.toLowerCase();
  return (
    lower.includes('/search') ||
    lower.includes('results?search_query=') ||
    lower.includes('search?term=') ||
    lower.includes('search?q=') ||
    lower.includes('search.html')
  );
}

function getRegionalAmazonDomain(localeHint) {
  const raw = (
    localeHint ||
    (typeof chrome !== 'undefined' && chrome.i18n?.getUILanguage?.()) ||
    (typeof navigator !== 'undefined' && navigator.language) ||
    'en-US'
  ).toLowerCase();
  if (raw.startsWith('de') || raw.includes('-de') || raw.includes('-at') || raw.includes('-ch')) return 'music.amazon.de';
  if (raw.includes('-gb') || raw.includes('-uk')) return 'music.amazon.co.uk';
  if (raw.startsWith('fr') || raw.includes('-fr')) return 'music.amazon.fr';
  if (raw.startsWith('it') || raw.includes('-it')) return 'music.amazon.it';
  if (raw === 'es-mx' || raw.includes('-mx')) return 'music.amazon.com.mx';
  if (raw.startsWith('es') || raw.includes('-es')) return 'music.amazon.es';
  if (raw.startsWith('ja') || raw.includes('-jp')) return 'music.amazon.co.jp';
  if (raw.includes('-ca')) return 'music.amazon.ca';
  if (raw.startsWith('hi') || raw.includes('-in')) return 'music.amazon.in';
  if (raw.includes('-br')) return 'music.amazon.com.br';
  if (raw.includes('-au')) return 'music.amazon.com.au';
  return 'music.amazon.com';
}

export function buildSearchFallbackUrl(targetKey, title = '', artist = '', localeHint = '') {
  const q = encodeURIComponent(`${title || ''} ${artist || ''}`.trim() || 'Music');
  switch (targetKey) {
    case 'spotify':
      return `https://open.spotify.com/search/${q}`;
    case 'appleMusic':
      return `https://music.apple.com/search?term=${q}`;
    case 'youtubeMusic':
      return `https://music.youtube.com/search?q=${q}`;
    case 'tidal':
      return `https://listen.tidal.com/search?q=${q}`;
    case 'deezer':
      return `https://www.deezer.com/search/${q}`;
    case 'qobuz':
      return `https://play.qobuz.com/search?q=${q}`;
    case 'amazonMusic':
      return `https://${getRegionalAmazonDomain(localeHint)}/search/${q}`;
    case 'soundcloud':
      return `https://soundcloud.com/search?q=${q}`;
    case 'audiomack':
      return `https://audiomack.com/search?q=${q}`;
    case 'idagio':
      return `https://app.idagio.com/search?q=${q}`;
    case 'anghami':
      return `https://play.anghami.com/search?query=${q}`;
    case 'pocketCasts':
      return `https://play.pocketcasts.com/podcasts/search?q=${q}`;
    default:
      return `https://open.spotify.com/search/${q}`;
  }
}

function appendAppMusicParam(search) {
  const params = new URLSearchParams(search || '');
  if (!params.has('app')) {
    params.set('app', 'music');
  }
  const serialized = params.toString();
  return serialized ? `?${serialized}` : '';
}

/**
 * Converts a resolved HTTPS player URL into a desktop protocol URI when preferDesktopApp is enabled.
 * Search fallbacks and unsupported schemes stay HTTPS.
 */
export function toDesktopNativeUri(targetKey, webUrl, osHint = '') {
  if (!webUrl || typeof webUrl !== 'string' || isSearchFallbackUrl(webUrl)) {
    return webUrl;
  }
  try {
    const parsed = new URL(webUrl);
    const path = parsed.pathname;

    if (targetKey === 'spotify') {
      const m = path.match(/\/(track|album|artist|episode|show)\/([a-zA-Z0-9]+)/i);
      if (m) return `spotify:${m[1].toLowerCase()}:${m[2]}`;
    }
    if (targetKey === 'deezer') {
      return `deezer://${parsed.host}${parsed.pathname}${parsed.search}`;
    }
    if (targetKey === 'tidal') {
      const m = path.match(/\/(track|album|artist)\/([0-9]+)/i);
      if (m) return `tidal://${m[1].toLowerCase()}/${m[2]}`;
    }
    if (targetKey === 'appleMusic') {
      const normOs = (osHint || '').toLowerCase();
      if (!normOs) {
        return `music://${parsed.host}${parsed.pathname}${parsed.search}`;
      }
      if (normOs === 'win') {
        return `itms://${parsed.host}${parsed.pathname}${appendAppMusicParam(parsed.search)}`;
      }
      if (normOs === 'mac') {
        return `music://${parsed.host}${parsed.pathname}${appendAppMusicParam(parsed.search)}`;
      }
      return webUrl;
    }
    if (targetKey === 'qobuz') {
      const trackParam = parsed.searchParams.get('track');
      if (trackParam && /^\d+$/.test(trackParam)) return `qobuzapp://track/${trackParam}`;
      const m = path.match(/\/(track|album|artist|interpreter|playlist)\/(?:[a-zA-Z0-9_-]+\/)?([a-zA-Z0-9]+)/i);
      if (m) {
        const type = m[1].toLowerCase() === 'interpreter' ? 'artist' : m[1].toLowerCase();
        return `qobuzapp://${type}/${m[2]}`;
      }
    }
    if (targetKey === 'amazonMusic') {
      return `amznmp3://${parsed.host}${parsed.pathname}${parsed.search}`;
    }
  } catch {
    return webUrl;
  }
  return webUrl;
}

export function isNativeDesktopSchemeUrl(url) {
  if (!url || typeof url !== 'string') return false;
  return /^(?:spotify:|music:\/\/|itms:\/\/|tidal:\/\/|deezer:\/\/|qobuzapp:\/\/|amznmp3:\/\/)/i.test(url.trim());
}

export function determineTabCleanupAction({
  preferDesktopApp,
  closeTabAfterAppLaunch,
  destinationUrl,
  previousTabUrl = ''
}) {
  if (!preferDesktopApp || !closeTabAfterAppLaunch) return 'none';
  if (!isNativeDesktopSchemeUrl(destinationUrl)) return 'none';
  const prev = (previousTabUrl || '').trim().toLowerCase();
  if (!prev || prev === 'about:blank' || prev.startsWith('chrome://newtab') || prev.startsWith('about:newtab') || prev.startsWith('edge://newtab')) {
    return 'close';
  }
  return 'back';
}

export function toQobuzWebPlayerUrl(webUrl) {
  if (!webUrl || typeof webUrl !== 'string') return webUrl;
  const trimmed = webUrl.trim();
  if (!/qobuz\.com/i.test(trimmed)) return webUrl;
  if (isSearchFallbackUrl(trimmed)) {
    const qMatch = trimmed.match(/[?&]q=([^&#]+)/i);
    if (qMatch && qMatch[1]) return `https://play.qobuz.com/search?q=${qMatch[1]}`;
    const slugMatch = trimmed.match(/qobuz\.com\/(?:[a-z]{2}(?:-[a-z]{2})?\/)?search\/([^/?#]+)/i);
    if (slugMatch && slugMatch[1]) return `https://play.qobuz.com/search?q=${slugMatch[1]}`;
    return trimmed;
  }
  const trackParam = trimmed.match(/[?&]track=(\d+)/i);
  if (trackParam && trackParam[1]) {
    return `https://play.qobuz.com/track/${trackParam[1]}`;
  }
  const clean = trimmed.split(/[?#]/)[0];
  const m = clean.match(/(?:open|play|www)\.qobuz\.com\/(?:[a-z]{2}(?:-[a-z]{2})?\/)?(track|album|artist|interpreter|playlist)\/(?:[a-zA-Z0-9_-]+\/)?([0-9a-zA-Z]+)/i);
  if (m && m[1] && m[2]) {
    const type = m[1].toLowerCase() === 'interpreter' ? 'artist' : m[1].toLowerCase();
    return `https://play.qobuz.com/${type}/${m[2]}`;
  }
  return webUrl;
}

export function getTargetUrlFromResult(resolved, targetKey, preferDesktopApp = false, osHint = '') {
  const meta = TARGET_PLATFORMS[targetKey] || TARGET_PLATFORMS.spotify;
  const links = resolved?.links || {};
  const isPodcast = Boolean(resolved?.isPodcast || resolved?.entityType === 'podcast');
  const direct = (isPodcast && targetKey === 'appleMusic' && links.applePodcasts)
    ? links.applePodcasts
    : (links[meta.linkKey] || links[targetKey]);
  const webUrl = direct || buildSearchFallbackUrl(targetKey, resolved?.title, resolved?.artist);
  if (preferDesktopApp) {
    return toDesktopNativeUri(targetKey, webUrl, osHint);
  }
  if (targetKey === 'qobuz') {
    return toQobuzWebPlayerUrl(webUrl);
  }
  return webUrl;
}

export function formatOmniboxDescription(text, isFirefox = false) {
  const str = String(text ?? '');
  if (isFirefox) return str;
  return str
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;');
}

export function classifyFlipInput(rawText) {
  if (!rawText || typeof rawText !== 'string') {
    return { kind: 'invalid', value: '' };
  }
  const trimmed = rawText.replace(/[\u0000-\u001F\u007F]+/g, ' ').replace(/\s+/g, ' ').trim();
  if (!trimmed) {
    return { kind: 'invalid', value: '' };
  }

  const extractedUrl = extractMusicUrl(trimmed);
  if (extractedUrl) {
    if (isSupportedMusicUrl(extractedUrl)) {
      return { kind: 'url', value: extractedUrl };
    }
    return { kind: 'unsupported_url', value: extractedUrl };
  }

  if (/^spotify:(episode|show):[a-zA-Z0-9]+$/i.test(trimmed)) {
    return { kind: 'url', value: trimmed };
  }

  if (trimmed.length >= 2) {
    return { kind: 'query', value: trimmed.slice(0, 120) };
  }

  return { kind: 'invalid', value: '' };
}

/**
 * Resolves a music, album, podcast URL or free-text search query via
 * cache.songflip.link/resolve (#300).
 */
export async function resolveMusicInput(rawInput, fetchImpl = globalThis.fetch) {
  const classified = classifyFlipInput(rawInput);
  if (classified.kind === 'invalid' || classified.kind === 'unsupported_url') {
    throw new Error('No valid music URL or song query provided.');
  }

  const param = classified.kind === 'query'
    ? `q=${encodeURIComponent(classified.value)}`
    : `url=${encodeURIComponent(classified.value)}`;
  const cleanUrl = classified.kind === 'url' ? classified.value : '';

  const headers = {
    'X-Web-Client': 'songflip-extension',
    'Accept': 'application/json'
  };

  const res = await fetchImpl(`${SONGFLIP_CACHE_BASE}/resolve?${param}`, {
    method: 'GET',
    headers,
    signal: typeof AbortSignal !== 'undefined' && AbortSignal.timeout ? AbortSignal.timeout(10000) : undefined
  }).catch(() => null);

  let data = null;
  if (res) {
    const ct = res.headers?.get?.('content-type') || '';
    if (ct.includes('application/json')) {
      data = await res.json().catch(() => null);
    }
  }

  if (!data) {
    throw new Error('SongFlip service is currently unreachable.');
  }

  if (data.error === 'UNSUPPORTED_MUSIC_SERVICE') {
    throw new Error(data.message || 'This music service is not supported yet.');
  }

  if (data.isPlaylist === true || data.status === 'playlist_detected') {
    return {
      status: 'playlist_detected',
      isPlaylist: true,
      isAudiobook: false,
      isPodcast: false,
      platform: data.platform || (cleanUrl ? detectPlatformFromUrl(cleanUrl) : 'unknown'),
      originalUrl: data.originalUrl || cleanUrl
    };
  }

  if (data.isAudiobook === true) {
    return {
      status: 'audiobook_detected',
      isPlaylist: false,
      isAudiobook: true,
      isPodcast: false,
      platform: data.platform || (cleanUrl ? detectPlatformFromUrl(cleanUrl) : 'unknown'),
      originalUrl: data.originalUrl || cleanUrl
    };
  }

  if ((data.isPodcast === true || data.entityType === 'podcast') && data.item) {
    const pItem = data.item;
    const hash = pItem.id || data.hash || 'podcast';
    return {
      status: 'success',
      isPlaylist: false,
      isAudiobook: false,
      isPodcast: true,
      sourcePlatform: pItem.sourcePlatform || (cleanUrl ? detectPlatformFromUrl(cleanUrl) : 'podcast'),
      title: pItem.episodeTitle || pItem.showTitle || 'Podcast Episode',
      artist: pItem.showTitle || 'Podcast',
      album: '',
      coverUrl: pItem.thumbnailUrl || '',
      smartHash: hash,
      smartUrl: `${SONGFLIP_WEB_BASE}/s/${hash}`,
      links: pItem.links || {}
    };
  }

  if (data.status === 'success' && data.item) {
    const item = data.item;
    const hash = item.hash || data.hash || item.id || 'track';
    return {
      status: 'success',
      isPlaylist: false,
      isAudiobook: false,
      isPodcast: false,
      isAlbum: Boolean(item.isAlbum),
      matchedBySearch: Boolean(data.matchedBySearch || classified.kind === 'query'),
      sourcePlatform: item.sourcePlatform || (cleanUrl ? detectPlatformFromUrl(cleanUrl) : 'appleMusic'),
      title: item.title || 'Unknown Track',
      artist: (item.artist || '').replace(/ - Topic$/i, ''),
      album: item.isAlbum ? '' : (item.album || ''),
      coverUrl: item.thumbnailUrl || '',
      previewUrl: item.previewUrl || '',
      smartHash: hash,
      smartUrl: `${SONGFLIP_WEB_BASE}/s/${hash}`,
      links: item.links || {}
    };
  }

  throw new Error(data.message || data.error || 'Could not resolve this music link or search query.');
}

/**
 * Resolves a music, album, or podcast URL directly via SongFlip's public
 * cache.songflip.link/resolve endpoint.
 */
export async function resolveMusicUrl(rawUrl, fetchImpl = globalThis.fetch) {
  return resolveMusicInput(rawUrl, fetchImpl);
}

/**
 * Allows only valid HTTPS cover URLs and falls back to the extension icon.
 */
export function sanitizeCoverUrl(rawUrl, fallback = 'icons/icon-128.png') {
  if (!rawUrl || typeof rawUrl !== 'string') return fallback;
  try {
    const parsed = new URL(rawUrl.trim());
    return parsed.protocol === 'https:' ? parsed.toString() : fallback;
  } catch {
    return fallback;
  }
}
