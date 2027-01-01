import {
  DEFAULT_SETTINGS,
  OPTIONAL_MUSIC_ORIGINS,
  SONGFLIP_WEB_BASE,
  TARGET_PLATFORMS,
  detectPlatformFromUrl,
  determineTabCleanupAction,
  extractMusicUrl,
  findHistoryMatch,
  getTargetUrlFromResult,
  isAudiobookUrl,
  isPlaylistUrl,
  isSupportedMusicUrl,
  resolveMusicUrl
} from './shared.js';

const MENU_OPEN_TARGET = 'songflip-open-target';
const MENU_OPEN_FLIPPAGE = 'songflip-open-flippage';
const ALARM_CLEAR_BADGE = 'songflip-clear-badge';
const MAX_HISTORY_ITEMS = 5;

let badgeClearTimer = null;
let cachedPlatformOs = '';

async function getPlatformOs() {
  if (cachedPlatformOs) return cachedPlatformOs;
  try {
    const info = await chrome.runtime.getPlatformInfo();
    cachedPlatformOs = info?.os || '';
  } catch {
    cachedPlatformOs = '';
  }
  return cachedPlatformOs;
}

async function getSettings() {
  let syncStored = {};
  try {
    if (chrome.storage?.sync) {
      syncStored = await chrome.storage.sync.get({
        targetPlatform: DEFAULT_SETTINGS.targetPlatform,
        preferDesktopApp: DEFAULT_SETTINGS.preferDesktopApp,
        closeTabAfterAppLaunch: DEFAULT_SETTINGS.closeTabAfterAppLaunch
      });
    }
  } catch {
    // Fallback to local storage if sync is unavailable
  }
  const stored = await chrome.storage.local.get(DEFAULT_SETTINGS);
  return {
    targetPlatform: syncStored.targetPlatform || stored.targetPlatform || DEFAULT_SETTINGS.targetPlatform,
    preferDesktopApp: typeof syncStored.preferDesktopApp === 'boolean'
      ? syncStored.preferDesktopApp
      : Boolean(stored.preferDesktopApp),
    closeTabAfterAppLaunch: typeof syncStored.closeTabAfterAppLaunch === 'boolean'
      ? syncStored.closeTabAfterAppLaunch
      : (typeof stored.closeTabAfterAppLaunch === 'boolean' ? stored.closeTabAfterAppLaunch : DEFAULT_SETTINGS.closeTabAfterAppLaunch),
    autoRedirect: Boolean(stored.autoRedirect),
    recentHistory: Array.isArray(stored.recentHistory) ? stored.recentHistory : []
  };
}

async function saveHistoryEntry(entry) {
  const { recentHistory } = await getSettings();
  const deduped = recentHistory.filter((item) => item.smartUrl !== entry.smartUrl);
  const updated = [entry, ...deduped].slice(0, MAX_HISTORY_ITEMS);
  await chrome.storage.local.set({ recentHistory: updated });
}

async function flashBadge(text, color = '#10B981') {
  try {
    if (badgeClearTimer) {
      clearTimeout(badgeClearTimer);
      badgeClearTimer = null;
    }
    await chrome.action.setBadgeBackgroundColor({ color });
    await chrome.action.setBadgeText({ text });
    badgeClearTimer = setTimeout(() => {
      chrome.action.setBadgeText({ text: '' }).catch(() => {});
      badgeClearTimer = null;
    }, 2800);
    await chrome.alarms.create(ALARM_CLEAR_BADGE, { delayInMinutes: 0.5 });
  } catch {
    // Ignore badge errors on unsupported contexts
  }
}

let contextMenuSetupChain = Promise.resolve();

function setupContextMenus() {
  contextMenuSetupChain = contextMenuSetupChain.then(async () => {
    const { targetPlatform } = await getSettings();
    const targetMeta = TARGET_PLATFORMS[targetPlatform] || TARGET_PLATFORMS.spotify;

    try {
      await chrome.contextMenus.removeAll();
    } catch {
      // Ignore if empty
    }

    chrome.contextMenus.create({
      id: MENU_OPEN_TARGET,
      title: `Open in ${targetMeta.name} (SongFlip)`,
      contexts: ['link', 'selection', 'page']
    });

    chrome.contextMenus.create({
      id: MENU_OPEN_FLIPPAGE,
      title: 'Open Universal Flippage (songflip.link)',
      contexts: ['link', 'selection', 'page']
    });
  }).catch(() => {});
  return contextMenuSetupChain;
}

chrome.runtime.onInstalled.addListener(async () => {
  await setupContextMenus();
});

chrome.storage.onChanged.addListener(async (changes, areaName) => {
  if ((areaName === 'local' || areaName === 'sync') && changes.targetPlatform) {
    await setupContextMenus();
  }
});

chrome.alarms.onAlarm.addListener(async (alarm) => {
  if (alarm.name === ALARM_CLEAR_BADGE) {
    try {
      await chrome.action.setBadgeText({ text: '' });
    } catch {
      // Ignore
    }
  }
});

// Rule #20: Call chrome.permissions.request synchronously before any await
chrome.runtime.onMessage.addListener((message, _sender, sendResponse) => {
  if (message?.type === 'REQUEST_AUTO_REDIRECT_PERMISSION') {
    (async () => {
      try {
        const granted = await chrome.permissions.request({ origins: OPTIONAL_MUSIC_ORIGINS });
        sendResponse({ granted: Boolean(granted) });
      } catch (err) {
        sendResponse({ granted: false, error: err?.message || 'Permission request failed' });
      }
    })();
    return true;
  }

  if (message?.type === 'SAVE_HISTORY_ENTRY' && message.entry) {
    (async () => {
      try {
        await saveHistoryEntry(message.entry);
        sendResponse({ ok: true });
      } catch (err) {
        sendResponse({ ok: false, error: err?.message || 'Failed to save history' });
      }
    })();
    return true;
  }

  return false;
});

async function getHistoryList() {
  try {
    const { recentHistory = [] } = await chrome.storage.local.get({ recentHistory: [] });
    return Array.isArray(recentHistory) ? recentHistory : [];
  } catch {
    return [];
  }
}

async function openTabWithFallback(preferredUrl, webFallbackUrl, tabId = null) {
  const openFn = (url) => (tabId !== null ? chrome.tabs.update(tabId, { url }) : chrome.tabs.create({ url }));
  try {
    await openFn(preferredUrl);
  } catch {
    if (webFallbackUrl && webFallbackUrl !== preferredUrl) {
      await openFn(webFallbackUrl);
    }
  }
}

const tabAutoRedirectGuard = new Map();
const tabLastNonMusicUrl = new Map();

chrome.tabs.onRemoved.addListener((tabId) => {
  tabAutoRedirectGuard.delete(tabId);
  tabLastNonMusicUrl.delete(tabId);
});

chrome.contextMenus.onClicked.addListener(async (info, tab) => {
  const rawCandidate = info.linkUrl || info.selectionText || info.pageUrl || tab?.url || '';
  const extractedUrl = extractMusicUrl(rawCandidate);

  if (!extractedUrl || !isSupportedMusicUrl(extractedUrl)) {
    await flashBadge('!', '#F59E0B');
    return;
  }

  if (isPlaylistUrl(extractedUrl) || isAudiobookUrl(extractedUrl)) {
    await chrome.tabs.create({ url: `${SONGFLIP_WEB_BASE}/converter.html?url=${encodeURIComponent(extractedUrl)}` });
    await flashBadge('APP', '#3B82F6');
    return;
  }

  try {
    await flashBadge('...', '#334155');
    const settings = await getSettings();
    const history = await getHistoryList();
    let resolved = findHistoryMatch(history, extractedUrl);
    if (!resolved) {
      resolved = await resolveMusicUrl(extractedUrl);
      if (resolved.isPlaylist || resolved.isAudiobook || resolved.status === 'audiobook_detected') {
        await chrome.tabs.create({ url: `${SONGFLIP_WEB_BASE}/converter.html?url=${encodeURIComponent(extractedUrl)}` });
        await flashBadge('APP', '#3B82F6');
        return;
      }

      await saveHistoryEntry({
        title: resolved.title,
        artist: resolved.artist,
        coverUrl: resolved.coverUrl,
        sourcePlatform: resolved.sourcePlatform,
        sourceUrl: extractedUrl,
        isAlbum: Boolean(resolved.isAlbum),
        isPodcast: Boolean(resolved.isPodcast),
        smartUrl: resolved.smartUrl,
        links: resolved.links,
        timestamp: Date.now()
      });
    }

    if (info.menuItemId === MENU_OPEN_FLIPPAGE) {
      await chrome.tabs.create({ url: resolved.smartUrl });
      await flashBadge('✓', '#10B981');
      return;
    }

    const osHint = await getPlatformOs();
    const destinationUrl = getTargetUrlFromResult(
      resolved,
      settings.targetPlatform,
      settings.preferDesktopApp,
      osHint
    );
    const webFallbackUrl = getTargetUrlFromResult(resolved, settings.targetPlatform, false);
    await openTabWithFallback(destinationUrl, webFallbackUrl);
    await flashBadge('✓', '#10B981');
  } catch {
    await flashBadge('ERR', '#EF4444');
  }
});

async function wasRecentlyRedirected(url) {
  try {
    if (!chrome.storage.session) return false;
    const { recentRedirects = {} } = await chrome.storage.session.get('recentRedirects');
    const ts = recentRedirects[url];
    return typeof ts === 'number' && Date.now() - ts < 15000;
  } catch {
    return false;
  }
}

async function markRecentlyRedirected(url) {
  try {
    if (!chrome.storage.session) return;
    const { recentRedirects = {} } = await chrome.storage.session.get('recentRedirects');
    const now = Date.now();
    const cleaned = {};
    for (const [k, v] of Object.entries(recentRedirects)) {
      if (now - v < 30000) cleaned[k] = v;
    }
    cleaned[url] = now;
    await chrome.storage.session.set({ recentRedirects: cleaned });
  } catch {
    // Ignore session storage errors
  }
}

chrome.tabs.onUpdated.addListener(async (tabId, changeInfo, tab) => {
  const candidateUrl = changeInfo.url || (changeInfo.status === 'loading' ? tab?.url : null);
  if (candidateUrl && !isSupportedMusicUrl(candidateUrl) && /^https?:\/\//i.test(candidateUrl)) {
    tabLastNonMusicUrl.set(tabId, candidateUrl);
    return;
  }
  if (!candidateUrl || !isSupportedMusicUrl(candidateUrl) || isPlaylistUrl(candidateUrl)) {
    return;
  }

  const tabGuard = tabAutoRedirectGuard.get(tabId);
  if (tabGuard && tabGuard.url === candidateUrl && Date.now() - tabGuard.ts < 5000) {
    return;
  }
  tabAutoRedirectGuard.set(tabId, { url: candidateUrl, ts: Date.now() });

  const settings = await getSettings();
  if (!settings.autoRedirect) {
    tabAutoRedirectGuard.delete(tabId);
    return;
  }

  const sourcePlatform = detectPlatformFromUrl(candidateUrl);
  if (sourcePlatform === 'unknown' || sourcePlatform === settings.targetPlatform) {
    return;
  }

  if (await wasRecentlyRedirected(candidateUrl)) {
    return;
  }

  try {
    await markRecentlyRedirected(candidateUrl);
    const history = await getHistoryList();
    let resolved = findHistoryMatch(history, candidateUrl);
    const fromHistory = Boolean(resolved);
    if (!resolved) {
      resolved = await resolveMusicUrl(candidateUrl);
    }
    if (resolved.isPlaylist || resolved.isAudiobook || resolved.status === 'audiobook_detected') return;

    const osHint = await getPlatformOs();
    const preferredUrl = getTargetUrlFromResult(
      resolved,
      settings.targetPlatform,
      settings.preferDesktopApp,
      osHint
    );
    const webFallbackUrl = getTargetUrlFromResult(resolved, settings.targetPlatform, false);
    const destinationUrl = settings.preferDesktopApp ? preferredUrl : (/^https?:\/\//i.test(preferredUrl) ? preferredUrl : webFallbackUrl);
    if (!destinationUrl || destinationUrl === candidateUrl) return;

    await markRecentlyRedirected(destinationUrl);
    if (!fromHistory) {
      await saveHistoryEntry({
        title: resolved.title,
        artist: resolved.artist,
        coverUrl: resolved.coverUrl,
        sourcePlatform: resolved.sourcePlatform,
        sourceUrl: candidateUrl,
        isAlbum: Boolean(resolved.isAlbum),
        isPodcast: Boolean(resolved.isPodcast),
        smartUrl: resolved.smartUrl,
        links: resolved.links,
        timestamp: Date.now()
      });
    }
    const previousTabUrl = tabLastNonMusicUrl.get(tabId) || '';
    await openTabWithFallback(destinationUrl, webFallbackUrl, tabId);
    await flashBadge('✓', '#10B981');

    const cleanupAction = determineTabCleanupAction({
      preferDesktopApp: settings.preferDesktopApp,
      closeTabAfterAppLaunch: settings.closeTabAfterAppLaunch,
      destinationUrl,
      previousTabUrl
    });
    if (cleanupAction === 'close') {
      setTimeout(() => {
        chrome.tabs.remove(tabId).catch(() => {});
      }, 1200);
    } else if (cleanupAction === 'back') {
      setTimeout(() => {
        chrome.tabs.goBack(tabId).catch(() => {});
      }, 1200);
    }
  } catch {
    // Keep original tab untouched on transient failure
  }
});
