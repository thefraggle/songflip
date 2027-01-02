import {
  DEFAULT_SETTINGS,
  GITHUB_REPO_URL,
  OPTIONAL_MUSIC_ORIGINS,
  PLAY_STORE_URL,
  SONGFLIP_WEB_BASE,
  TARGET_PLATFORMS,
  TESTFLIGHT_URL,
  classifyFlipInput,
  extractMusicUrl,
  getTargetUrlFromResult,
  isAudiobookUrl,
  isPlaylistUrl,
  isSearchFallbackUrl,
  isSupportedMusicUrl,
  resolveMusicInput,
  resolveMusicUrl,
  sanitizeCoverUrl
} from './shared.js';

const elements = {
  targetSelect: document.getElementById('target-select'),
  toggleDesktopApp: document.getElementById('toggle-desktop-app'),
  toggleAutoRedirect: document.getElementById('toggle-auto-redirect'),
  toggleCloseTab: document.getElementById('toggle-close-tab'),
  toggleAppsBtn: document.getElementById('btn-toggle-apps'),
  form: document.getElementById('convert-form'),
  urlInput: document.getElementById('url-input'),
  pasteBtn: document.getElementById('btn-paste'),
  convertBtn: document.getElementById('btn-convert'),
  statusBanner: document.getElementById('status-banner'),
  resultCard: document.getElementById('result-card'),
  resultCover: document.getElementById('result-cover'),
  resultSource: document.getElementById('result-source'),
  resultType: document.getElementById('result-type'),
  resultTitle: document.getElementById('result-title'),
  resultArtist: document.getElementById('result-artist'),
  fallbackNotice: document.getElementById('fallback-notice'),
  openTargetBtn: document.getElementById('btn-open-target'),
  copyFlippageBtn: document.getElementById('btn-copy-flippage'),
  playlistCard: document.getElementById('playlist-card'),
  funnelKicker: document.getElementById('funnel-kicker'),
  playStoreBtn: document.getElementById('btn-playstore'),
  testFlightBtn: document.getElementById('btn-testflight'),
  historySection: document.getElementById('history-section'),
  historyList: document.getElementById('history-list'),
  clearHistoryBtn: document.getElementById('btn-clear-history'),
  exportBackupBtn: document.getElementById('btn-export-backup'),
  importBackupBtn: document.getElementById('btn-import-backup'),
  importBackupInput: document.getElementById('input-import-backup'),
  openWebBtn: document.getElementById('btn-open-web'),
  openGithubBtn: document.getElementById('btn-open-github')
};

let currentResolved = null;
let currentCtaTarget = DEFAULT_SETTINGS.targetPlatform;
let currentSettings = { ...DEFAULT_SETTINGS };

async function saveSyncedSetting(patch) {
  await chrome.storage.local.set(patch);
  try {
    if (chrome.storage?.sync) {
      await chrome.storage.sync.set(patch);
    }
  } catch {
    // Fallback to local-only when browser sync is unavailable
  }
}

function getEffectiveTargetPlatform(resolved, preferredTarget) {
  if (!resolved || resolved.sourcePlatform !== preferredTarget) {
    return preferredTarget;
  }
  const links = resolved.links || {};
  for (const key of Object.keys(TARGET_PLATFORMS)) {
    if (key !== resolved.sourcePlatform && links[TARGET_PLATFORMS[key].linkKey]) {
      return key;
    }
  }
  return preferredTarget === 'spotify' ? 'appleMusic' : 'spotify';
}

function findHistoryMatch(cleanUrl) {
  if (!cleanUrl || !Array.isArray(currentSettings.recentHistory)) return null;
  return currentSettings.recentHistory.find((item) => {
    if (!item) return false;
    if (item.smartUrl === cleanUrl || item.sourceUrl === cleanUrl) return true;
    const links = item.links || {};
    return Object.values(links).some((u) => typeof u === 'string' && u === cleanUrl);
  }) || null;
}

function showStatus(text, type = 'info') {
  elements.statusBanner.textContent = text;
  elements.statusBanner.className = 'status-banner';
  if (type === 'error') elements.statusBanner.classList.add('is-error');
  if (type === 'loading') elements.statusBanner.classList.add('is-loading');
  elements.statusBanner.classList.remove('hidden');
}

function hideStatus() {
  elements.statusBanner.classList.add('hidden');
}

function setFormBusy(busy) {
  elements.urlInput.disabled = busy;
  elements.pasteBtn.disabled = busy;
  elements.convertBtn.disabled = busy;
  elements.convertBtn.textContent = busy ? 'Resolving...' : 'Flip';
  elements.historyList.querySelectorAll('.history-select-btn, .history-btn').forEach((btn) => {
    btn.disabled = busy;
  });
}

function formatSourceLabel(platformKey) {
  if (!platformKey || platformKey === 'unknown') return 'Music';
  if (platformKey === 'applePodcasts') return 'Apple Podcasts';
  if (platformKey === 'pocketCasts') return 'Pocket Casts';
  if (platformKey === 'lastfm') return 'Last.fm';
  if (platformKey === 'bandcamp') return 'Bandcamp';
  if (platformKey === 'beatport') return 'Beatport';
  if (platformKey === 'shazam') return 'Shazam';
  return TARGET_PLATFORMS[platformKey]?.name || platformKey;
}

async function openTabWithFallback(preferredUrl, webFallbackUrl) {
  try {
    await chrome.tabs.create({ url: preferredUrl });
  } catch {
    if (webFallbackUrl && webFallbackUrl !== preferredUrl) {
      await chrome.tabs.create({ url: webFallbackUrl });
    }
  }
}

function showAppFunnel(kickerText = 'SongFlip Mobile App') {
  elements.resultCard.classList.add('hidden');
  elements.funnelKicker.textContent = kickerText;
  elements.playlistCard.classList.remove('hidden');
  elements.toggleAppsBtn.classList.add('active');
  elements.toggleAppsBtn.setAttribute('aria-expanded', 'true');
}

function hideAppFunnel() {
  elements.playlistCard.classList.add('hidden');
  elements.toggleAppsBtn.classList.remove('active');
  elements.toggleAppsBtn.setAttribute('aria-expanded', 'false');
}

function renderResolvedTrack(resolved) {
  currentResolved = resolved;
  hideAppFunnel();

  currentCtaTarget = getEffectiveTargetPlatform(resolved, currentSettings.targetPlatform);
  const targetMeta = TARGET_PLATFORMS[currentCtaTarget] || TARGET_PLATFORMS.spotify;
  const targetWebUrl = getTargetUrlFromResult(resolved, currentCtaTarget, false);
  const isFallback = isSearchFallbackUrl(targetWebUrl);

  elements.resultCover.src = sanitizeCoverUrl(resolved.coverUrl);
  elements.resultSource.textContent = formatSourceLabel(resolved.sourcePlatform);
  elements.resultTitle.textContent = resolved.title || 'Unknown Track';
  elements.resultArtist.textContent = resolved.artist || '';

  if (resolved.isPodcast) {
    elements.resultType.textContent = 'Podcast';
    elements.resultType.classList.remove('hidden');
  } else if (resolved.isAlbum) {
    elements.resultType.textContent = 'Album';
    elements.resultType.classList.remove('hidden');
  } else {
    elements.resultType.classList.add('hidden');
  }

  if (isFallback) {
    elements.fallbackNotice.classList.remove('hidden');
    elements.openTargetBtn.textContent = `Search on ${targetMeta.name} ↗`;
  } else {
    elements.fallbackNotice.classList.add('hidden');
    elements.openTargetBtn.textContent = `Open in ${targetMeta.name} ↗`;
  }

  elements.copyFlippageBtn.disabled = !resolved.smartUrl;
  elements.copyFlippageBtn.textContent = resolved.smartUrl
    ? `Copy Flippage (${resolved.smartUrl.replace('https://', '')})`
    : 'Flippage unavailable';
  elements.resultCard.classList.remove('hidden');
}

function renderHistory(items) {
  elements.historyList.textContent = '';
  if (!Array.isArray(items) || items.length === 0) {
    elements.historySection.classList.add('hidden');
    return;
  }

  for (const item of items) {
    const li = document.createElement('li');
    li.className = 'history-item';

    const info = document.createElement('button');
    info.type = 'button';
    info.className = 'history-select-btn';
    info.title = 'Show in converter';
    info.addEventListener('click', () => {
      hideStatus();
      renderResolvedTrack(item);
    });

    const title = document.createElement('span');
    title.className = 'history-title';
    title.textContent = item.title || 'Track';

    const artist = document.createElement('span');
    artist.className = 'history-artist';
    artist.textContent = item.artist || formatSourceLabel(item.sourcePlatform);

    info.append(title, artist);

    const actions = document.createElement('div');
    actions.className = 'history-actions';

    const openBtn = document.createElement('button');
    openBtn.type = 'button';
    openBtn.className = 'history-btn';
    openBtn.textContent = 'Open';
    openBtn.addEventListener('click', async () => {
      const dest = getTargetUrlFromResult(item, currentSettings.targetPlatform, currentSettings.preferDesktopApp);
      const fallback = getTargetUrlFromResult(item, currentSettings.targetPlatform, false);
      await openTabWithFallback(dest, fallback);
    });

    const copyBtn = document.createElement('button');
    copyBtn.type = 'button';
    copyBtn.className = 'history-btn';
    copyBtn.textContent = 'Link';
    copyBtn.addEventListener('click', async () => {
      try {
        await navigator.clipboard.writeText(item.smartUrl);
        copyBtn.textContent = '✓';
        setTimeout(() => {
          copyBtn.textContent = 'Link';
        }, 1500);
      } catch {
        showStatus('Clipboard permission denied.', 'error');
      }
    });

    actions.append(openBtn, copyBtn);
    li.append(info, actions);
    elements.historyList.append(li);
  }

  elements.historySection.classList.remove('hidden');
}

async function resolveAndDisplay(rawInput) {
  const classified = classifyFlipInput(rawInput);
  if (classified.kind === 'invalid' || classified.kind === 'unsupported_url') {
    showStatus('Paste a supported music link or enter a song title & artist.', 'error');
    return;
  }

  const cleanInput = classified.value;
  if (classified.kind === 'url') {
    if (isPlaylistUrl(cleanInput)) {
      hideStatus();
      showAppFunnel('Playlist Detected');
      return;
    }

    if (isAudiobookUrl(cleanInput)) {
      hideStatus();
      showAppFunnel('Audiobook Detected');
      return;
    }

    const cachedMatch = findHistoryMatch(cleanInput);
    if (cachedMatch) {
      hideStatus();
      renderResolvedTrack(cachedMatch);
      return;
    }
  }

  setFormBusy(true);
  showStatus(
    classified.kind === 'query'
      ? 'Searching catalog & matching streaming links...'
      : 'Resolving link across streaming catalogs...',
    'loading'
  );

  try {
    const resolved = await resolveMusicInput(cleanInput);
    hideStatus();

    if (resolved.isPlaylist) {
      showAppFunnel('Playlist Detected');
      return;
    }
    if (resolved.isAudiobook) {
      showAppFunnel('Audiobook Detected');
      return;
    }

    renderResolvedTrack(resolved);

    const entry = {
      title: resolved.title,
      artist: resolved.artist,
      coverUrl: resolved.coverUrl,
      sourcePlatform: resolved.sourcePlatform,
      sourceUrl: classified.kind === 'url' ? cleanInput : resolved.smartUrl,
      isAlbum: Boolean(resolved.isAlbum),
      isPodcast: Boolean(resolved.isPodcast),
      smartUrl: resolved.smartUrl,
      links: resolved.links,
      timestamp: Date.now()
    };
    await chrome.runtime.sendMessage({ type: 'SAVE_HISTORY_ENTRY', entry });
    const stored = await chrome.storage.local.get({ recentHistory: [] });
    currentSettings.recentHistory = stored.recentHistory;
    renderHistory(currentSettings.recentHistory);
  if (elements.urlInput) {
    elements.urlInput.focus();
    elements.urlInput.select();
  }
  } catch (err) {
    showStatus(err?.message || 'Could not resolve this music link or search query.', 'error');
  } finally {
    setFormBusy(false);
  }
}

async function init() {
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
    // Ignore sync read errors
  }

  const stored = await chrome.storage.local.get(DEFAULT_SETTINGS);
  let autoRedirect = Boolean(stored.autoRedirect);
  if (autoRedirect && chrome.permissions?.contains) {
    try {
      const hasPermissions = await chrome.permissions.contains({ origins: OPTIONAL_MUSIC_ORIGINS });
      if (!hasPermissions) {
        autoRedirect = false;
        await chrome.storage.local.set({ autoRedirect: false });
      }
    } catch {
      // Ignore permission query failures
    }
  }

  currentSettings = {
    targetPlatform: syncStored.targetPlatform || stored.targetPlatform || DEFAULT_SETTINGS.targetPlatform,
    preferDesktopApp: typeof syncStored.preferDesktopApp === 'boolean'
      ? syncStored.preferDesktopApp
      : Boolean(stored.preferDesktopApp),
    closeTabAfterAppLaunch: typeof syncStored.closeTabAfterAppLaunch === 'boolean'
      ? syncStored.closeTabAfterAppLaunch
      : (typeof stored.closeTabAfterAppLaunch === 'boolean' ? stored.closeTabAfterAppLaunch : DEFAULT_SETTINGS.closeTabAfterAppLaunch),
    autoRedirect,
    recentHistory: Array.isArray(stored.recentHistory) ? stored.recentHistory : []
  };

  elements.targetSelect.value = currentSettings.targetPlatform;
  elements.toggleDesktopApp.checked = currentSettings.preferDesktopApp;
  elements.toggleAutoRedirect.checked = currentSettings.autoRedirect;
  if (elements.toggleCloseTab) {
    elements.toggleCloseTab.checked = currentSettings.closeTabAfterAppLaunch;
    elements.toggleCloseTab.disabled = !currentSettings.preferDesktopApp;
  }
  renderHistory(currentSettings.recentHistory);
  if (elements.urlInput) {
    elements.urlInput.focus();
    elements.urlInput.select();
  }

  elements.resultCover.addEventListener('error', () => {
    if (!elements.resultCover.getAttribute('src')?.endsWith('icons/icon-128.png')) {
      elements.resultCover.src = 'icons/icon-128.png';
    }
  });

  elements.targetSelect.addEventListener('change', async () => {
    currentSettings.targetPlatform = elements.targetSelect.value;
    await saveSyncedSetting({ targetPlatform: currentSettings.targetPlatform });
    if (currentResolved) {
      renderResolvedTrack(currentResolved);
    }
  });

  elements.toggleDesktopApp.addEventListener('change', async () => {
    currentSettings.preferDesktopApp = elements.toggleDesktopApp.checked;
    if (elements.toggleCloseTab) {
      elements.toggleCloseTab.disabled = !currentSettings.preferDesktopApp;
    }
    await saveSyncedSetting({ preferDesktopApp: currentSettings.preferDesktopApp });
  });

  if (elements.toggleCloseTab) {
    elements.toggleCloseTab.addEventListener('change', async () => {
      currentSettings.closeTabAfterAppLaunch = elements.toggleCloseTab.checked;
      await saveSyncedSetting({ closeTabAfterAppLaunch: currentSettings.closeTabAfterAppLaunch });
    });
  }

  elements.toggleAutoRedirect.addEventListener('change', async () => {
    const wantsEnable = elements.toggleAutoRedirect.checked;
    if (!wantsEnable) {
      currentSettings.autoRedirect = false;
      await chrome.storage.local.set({ autoRedirect: false });
      hideStatus();
      return;
    }

    // Call chrome.permissions.request synchronously on the user gesture so Firefox 140+ & Chrome retain the gesture token
    const grantPromise = chrome.permissions?.request
      ? chrome.permissions.request({ origins: OPTIONAL_MUSIC_ORIGINS })
      : chrome.runtime
          .sendMessage({ type: 'REQUEST_AUTO_REDIRECT_PERMISSION' })
          .then((r) => Boolean(r?.granted));

    let granted = false;
    try {
      granted = Boolean(await grantPromise);
    } catch {
      granted = false;
    }

    if (granted) {
      currentSettings.autoRedirect = true;
      await chrome.storage.local.set({ autoRedirect: true });
      showStatus('Auto-redirect enabled for supported music links.', 'info');
    } else {
      elements.toggleAutoRedirect.checked = false;
      currentSettings.autoRedirect = false;
      await chrome.storage.local.set({ autoRedirect: false });
      showStatus('Host permission is required for automatic tab redirects.', 'error');
    }
  });

  elements.toggleAppsBtn.addEventListener('click', () => {
    if (elements.playlistCard.classList.contains('hidden')) {
      showAppFunnel('SongFlip Mobile App');
    } else {
      hideAppFunnel();
      if (currentResolved) {
        elements.resultCard.classList.remove('hidden');
      }
    }
  });

  document.addEventListener('keydown', (event) => {
    if (event.key === 'Escape' && !elements.playlistCard.classList.contains('hidden')) {
      event.preventDefault();
      hideAppFunnel();
      if (currentResolved) {
        elements.resultCard.classList.remove('hidden');
      }
    }
  });

  elements.form.addEventListener('submit', async (event) => {
    event.preventDefault();
    await resolveAndDisplay(elements.urlInput.value);
  });

  elements.pasteBtn.addEventListener('click', async () => {
    try {
      const clipText = await navigator.clipboard.readText();
      if (clipText) {
        elements.urlInput.value = clipText.trim();
        await resolveAndDisplay(elements.urlInput.value);
      }
    } catch {
      elements.urlInput.focus();
    }
  });

  elements.openTargetBtn.addEventListener('click', async () => {
    if (!currentResolved) return;
    const dest = getTargetUrlFromResult(
      currentResolved,
      currentCtaTarget,
      currentSettings.preferDesktopApp
    );
    const fallback = getTargetUrlFromResult(currentResolved, currentCtaTarget, false);
    await openTabWithFallback(dest, fallback);
  });

  elements.copyFlippageBtn.addEventListener('click', async () => {
    if (!currentResolved?.smartUrl) return;
    try {
      await navigator.clipboard.writeText(currentResolved.smartUrl);
      const original = elements.copyFlippageBtn.textContent;
      elements.copyFlippageBtn.textContent = 'Copied! ✓';
      setTimeout(() => {
        elements.copyFlippageBtn.textContent = original;
      }, 1800);
    } catch {
      showStatus('Clipboard permission denied.', 'error');
    }
  });

  elements.playStoreBtn.addEventListener('click', async () => {
    await chrome.tabs.create({ url: PLAY_STORE_URL });
  });

  elements.testFlightBtn.addEventListener('click', async () => {
    await chrome.tabs.create({ url: TESTFLIGHT_URL });
  });

  elements.clearHistoryBtn.addEventListener('click', async () => {
    currentSettings.recentHistory = [];
    await chrome.storage.local.set({ recentHistory: [] });
    renderHistory([]);
  });

  elements.openWebBtn.addEventListener('click', async () => {
    await chrome.tabs.create({ url: SONGFLIP_WEB_BASE });
  });

  elements.openGithubBtn.addEventListener('click', async () => {
    await chrome.tabs.create({ url: GITHUB_REPO_URL });
  });

  elements.exportBackupBtn?.addEventListener('click', async () => {
    const historyEntries = (Array.isArray(currentSettings.recentHistory) ? currentSettings.recentHistory : []).map((item) => ({
      canonicalUrl: item.sourceUrl || item.canonicalUrl || '',
      targetPlatform: currentSettings.targetPlatform,
      targetUrl: getTargetUrlFromResult(item, currentSettings.targetPlatform, false) || item.sourceUrl || '',
      title: item.title || null,
      artist: item.artist || null,
      isAlbum: Boolean(item.isAlbum),
      thumbnailUrl: item.thumbnailUrl || null,
      isFavorite: false,
      timestampMs: Number(item.timestamp) || Date.now()
    })).filter((e) => /^https?:\/\//i.test(e.canonicalUrl) && /^https?:\/\//i.test(e.targetUrl));

    const payload = {
      schemaVersion: 1,
      exportedAtMs: Date.now(),
      targetPlatform: currentSettings.targetPlatform,
      preferredPlayers: {},
      history: historyEntries
    };
    const blob = new Blob([JSON.stringify(payload, null, 2)], { type: 'application/json' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = 'songflip-backup.songflip';
    a.click();
    URL.revokeObjectURL(url);
  });

  elements.importBackupBtn?.addEventListener('click', () => {
    elements.importBackupInput?.click();
  });

  elements.importBackupInput?.addEventListener('change', async (e) => {
    const file = e.target.files?.[0];
    e.target.value = '';
    if (!file) return;
    if (file.size > 2 * 1024 * 1024) {
      showStatus('Backup file exceeds 2 MB limit.', 'error');
      return;
    }
    try {
      const parsed = JSON.parse(await file.text());
      if (!parsed || parsed.schemaVersion !== 1 || !Array.isArray(parsed.history) || parsed.history.length > 1000) {
        throw new Error('Invalid backup schema');
      }
      if (parsed.targetPlatform && elements.targetSelect.querySelector(`option[value="${parsed.targetPlatform}"]`)) {
        currentSettings.targetPlatform = parsed.targetPlatform;
        elements.targetSelect.value = parsed.targetPlatform;
        await saveSyncedSetting({ targetPlatform: parsed.targetPlatform });
      }
      const existing = Array.isArray(currentSettings.recentHistory) ? [...currentSettings.recentHistory] : [];
      const seen = new Set(existing.map((it) => it.sourceUrl || it.canonicalUrl));
      let added = 0;
      for (const entry of parsed.history) {
        const src = String(entry.canonicalUrl || '');
        const dst = String(entry.targetUrl || '');
        if (!/^https:\/\//i.test(src) || !/^https:\/\//i.test(dst) || seen.has(src)) continue;
        seen.add(src);
        existing.unshift({
          sourceUrl: src,
          title: entry.title || src,
          artist: entry.artist || '',
          isAlbum: Boolean(entry.isAlbum),
          thumbnailUrl: /^https:\/\//i.test(entry.thumbnailUrl || '') ? entry.thumbnailUrl : '',
          links: { [entry.targetPlatform || currentSettings.targetPlatform]: dst },
          timestamp: Number(entry.timestampMs) || Date.now()
        });
        added += 1;
      }
      currentSettings.recentHistory = existing.slice(0, 50);
      await chrome.storage.local.set({ recentHistory: currentSettings.recentHistory });
      renderHistory(currentSettings.recentHistory);
  if (elements.urlInput) {
    elements.urlInput.focus();
    elements.urlInput.select();
  }
      showStatus(`Imported ${added} entries from .songflip backup.`, 'info');
    } catch {
      showStatus('Invalid .songflip backup file.', 'error');
    }
  });

  // Inspect active tab on popup open using activeTab permission
  try {
    const [activeTab] = await chrome.tabs.query({ active: true, currentWindow: true });
    if (activeTab?.url) {
      const extracted = extractMusicUrl(activeTab.url);
      if (extracted && isSupportedMusicUrl(extracted)) {
        elements.urlInput.value = extracted;
        await resolveAndDisplay(extracted);
      }
    }
  } catch {
    // Ignore restricted tabs (chrome://, about:blank)
  }
}

init();
