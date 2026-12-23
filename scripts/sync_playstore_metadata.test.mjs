import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import {
  playApi,
  uploadImageGroup,
  readLocalPlayListings,
  utf16Len,
  collectLocaleScreenshotGroups,
} from './sync_playstore_metadata.mjs';

function mockResponse(status, body = '', headers = {}) {
  return {
    ok: status >= 200 && status < 300,
    status,
    headers: {
      get(name) {
        const key = Object.keys(headers).find((k) => k.toLowerCase() === name.toLowerCase());
        return key ? headers[key] : null;
      },
    },
    async text() {
      return typeof body === 'string' ? body : JSON.stringify(body);
    },
  };
}

test('playApi retries transient 503/429 responses and succeeds', async () => {
  let calls = 0;
  const fetchImpl = async () => {
    calls += 1;
    if (calls === 1) return mockResponse(503, 'Service Unavailable');
    if (calls === 2) return mockResponse(429, 'Rate Limited', { 'Retry-After': '0' });
    return mockResponse(200, { language: 'ru-RU' });
  };

  const result = await playApi('tok', 'PUT', 'https://example.invalid/listings/ru-RU', {
    body: { language: 'ru-RU' },
    maxRetries: 3,
    baseDelayMs: 1,
    fetchImpl,
  });

  assert.deepEqual(result, { language: 'ru-RU' });
  assert.equal(calls, 3);
});

test('playApi does not retry permanent 404 errors', async () => {
  let calls = 0;
  const fetchImpl = async () => {
    calls += 1;
    return mockResponse(404, 'Not Found');
  };

  await assert.rejects(
    () =>
      playApi('tok', 'PUT', 'https://example.invalid/listings/xx-XX', {
        body: { language: 'xx-XX' },
        maxRetries: 4,
        baseDelayMs: 1,
        fetchImpl,
      }),
    (err) => err.status === 404,
  );
  assert.equal(calls, 1);
});

test('playApi throws after exhausting retries on persistent 503', async () => {
  let calls = 0;
  const fetchImpl = async () => {
    calls += 1;
    return mockResponse(503, 'Backend Down');
  };

  await assert.rejects(
    () =>
      playApi('tok', 'PUT', 'https://example.invalid/listings/ru-RU', {
        body: { language: 'ru-RU' },
        maxRetries: 2,
        baseDelayMs: 1,
        fetchImpl,
      }),
    (err) => err.status === 503,
  );
  assert.equal(calls, 3);
});

test('uploadImageGroup retries atomically from DELETE on transient 503 mid-batch', async () => {
  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'sf-play-test-'));
  const f1 = path.join(tmpDir, 'screen_1.png');
  const f2 = path.join(tmpDir, 'screen_2.png');
  fs.writeFileSync(f1, Buffer.from('png1'));
  fs.writeFileSync(f2, Buffer.from('png2'));

  const sequence = [];
  let postCount = 0;
  const fetchImpl = async (url, init) => {
    sequence.push(`${init.method}:${url.includes('uploadType=media') ? 'POST_IMG' : 'DELETE'}`);
    if (init.method === 'DELETE') {
      return mockResponse(200, '');
    }
    postCount += 1;
    // Fail on the 2nd image of the first batch
    if (postCount === 2) {
      return mockResponse(503, 'Transient Upload Error');
    }
    return mockResponse(200, { image: { id: `img-${postCount}` } });
  };

  try {
    await uploadImageGroup(
      'tok',
      'https://androidpublisher.googleapis.com/androidpublisher/v3/applications/de.goork.songflip',
      'edit-1',
      'ru-RU',
      'phoneScreenshots',
      [f1, f2],
      { maxGroupRetries: 2, baseDelayMs: 1, fetchImpl },
    );

    assert.deepEqual(sequence, [
      'DELETE:DELETE',
      'POST:POST_IMG',
      'POST:POST_IMG', // 503 here -> triggers full group restart
      'DELETE:DELETE',
      'POST:POST_IMG',
      'POST:POST_IMG',
    ]);
  } finally {
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
});

test('fastlane Android listings satisfy UTF-16 limits and ASO invariants for JP, PL, FR, IT, ES', () => {
  const listings = readLocalPlayListings();

  const ja = listings['ja-JP'];
  assert.ok(ja, 'ja-JP listing must exist');
  assert.ok(utf16Len(ja.title) >= 24, `ja-JP title too short: ${utf16Len(ja.title)}`);
  assert.ok(utf16Len(ja.shortDescription) >= 60, `ja-JP shortDescription too short: ${utf16Len(ja.shortDescription)}`);
  assert.ok((ja.fullDescription.match(/移行/g) || []).length >= 3, 'ja-JP fullDescription must contain 移行 >= 3x');
  assert.ok((ja.fullDescription.match(/リンク/g) || []).length <= 10, 'ja-JP fullDescription must reduce リンク <= 10x');
  assert.ok(!ja.fullDescription.includes('Anghami、Anghami'), 'ja-JP fullDescription must not duplicate Anghami');

  const pl = listings['pl-PL'];
  assert.ok(pl, 'pl-PL listing must exist');
  assert.ok(pl.title.includes('Linki') && !pl.title.includes('Linków'), 'pl-PL title must use Linki instead of Linków');
  assert.ok((pl.fullDescription.match(/qobuz/gi) || []).length >= 3, 'pl-PL fullDescription must mention Qobuz >= 3x');
  assert.ok(!pl.fullDescription.includes('wybór gracza') && !pl.fullDescription.includes('audycje:'), 'pl-PL grammar fixes required');

  const fr = listings['fr-FR'];
  assert.ok(fr, 'fr-FR listing must exist');
  assert.ok(fr.shortDescription.includes('Qobuz'), 'fr-FR shortDescription must include Qobuz');
  assert.ok(!fr.shortDescription.toLowerCase().includes('liens'), 'fr-FR shortDescription must not duplicate liens');
  assert.ok((fr.fullDescription.match(/qobuz/gi) || []).length >= 3, 'fr-FR fullDescription must mention Qobuz >= 3x');
  assert.ok(!fr.fullDescription.includes('Matériel Vous'), 'fr-FR fullDescription must use Material You');

  const it = listings['it-IT'];
  assert.ok(it, 'it-IT listing must exist');
  assert.ok(it.shortDescription.includes('Qobuz'), 'it-IT shortDescription must include Qobuz');
  assert.ok(!it.shortDescription.toLowerCase().includes('link'), 'it-IT shortDescription must not duplicate link');
  assert.ok((it.fullDescription.match(/qobuz/gi) || []).length >= 3, 'it-IT fullDescription must mention Qobuz >= 3x');
  assert.ok(!it.fullDescription.includes('Materiale Tu'), 'it-IT fullDescription must use Material You');

  for (const loc of ['es-ES', 'es-419']) {
    const es = listings[loc];
    assert.ok(es, `${loc} listing must exist`);
    const esCombined = `${es.title} ${es.shortDescription}`.toLowerCase();
    assert.ok(esCombined.includes('álbumes'), `${loc} title/shortDescription must include álbumes`);
    assert.ok(/\bplaylist\b/i.test(esCombined), `${loc} title/shortDescription must include singular playlist`);
    assert.ok(!es.shortDescription.toLowerCase().includes('música'), `${loc} shortDescription must not duplicate música`);
  }
});

test('collectLocaleScreenshotGroups separates phoneScreenshots (max 8) and tablet slots', () => {
  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'sf-shots-test-'));
  try {
    for (let i = 1; i <= 9; i++) {
      fs.writeFileSync(path.join(tmpDir, `screen_${i}.png`), Buffer.from(`s${i}`));
    }
    for (let i = 1; i <= 4; i++) {
      fs.writeFileSync(path.join(tmpDir, `tablet_${i}.png`), Buffer.from(`t${i}`));
    }
    const groups = collectLocaleScreenshotGroups(tmpDir);
    assert.equal(groups.phoneScreenshots.length, 8);
    assert.ok(groups.phoneScreenshots.every((p) => path.basename(p).startsWith('screen_')));
    assert.ok(!groups.phoneScreenshots.some((p) => path.basename(p) === 'screen_9.png'));
    assert.equal(groups.sevenInchScreenshots.length, 4);
    assert.equal(groups.tenInchScreenshots.length, 4);
    assert.ok(groups.sevenInchScreenshots.every((p) => path.basename(p).startsWith('tablet_')));
  } finally {
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
});

test('mobile localization files have no dead test-studio keys and no Odesli in test_converting', () => {
  const rootDir = path.resolve(path.dirname(new URL(import.meta.url).pathname), '..');
  const resDir = path.join(rootDir, 'app', 'src', 'main', 'res');
  const deadKeys = [
    'nav_test_studio',
    'test_section_title',
    'test_subtitle',
    'test_placeholder',
    'test_button',
    'test_result',
    'test_error',
  ];

  const valueDirs = fs.readdirSync(resDir).filter((d) => d === 'values' || d.startsWith('values-'));
  for (const d of valueDirs) {
    const xmlPath = path.join(resDir, d, 'strings.xml');
    if (!fs.existsSync(xmlPath)) continue;
    const xml = fs.readFileSync(xmlPath, 'utf8');
    for (const k of deadKeys) {
      assert.equal(xml.includes(`name="${k}"`), false, `${d}/strings.xml still contains dead key ${k}`);
    }
    const convMatch = xml.match(/<string name="test_converting">(.*?)<\/string>/);
    if (convMatch) {
      assert.equal(/odesli/i.test(convMatch[1]), false, `${d}/strings.xml test_converting still mentions Odesli`);
    }
  }

  const xcPath = path.join(rootDir, 'iosApp', 'SongFlip', 'SongFlip', 'Localizable.xcstrings');
  const xc = JSON.parse(fs.readFileSync(xcPath, 'utf8'));
  for (const k of deadKeys) {
    assert.equal(Object.hasOwn(xc.strings, k), false, `Localizable.xcstrings still contains dead key ${k}`);
  }
  assert.ok(xc.strings.test_converting, 'Localizable.xcstrings must keep test_converting');
  for (const [loc, entry] of Object.entries(xc.strings.test_converting.localizations || {})) {
    const val = entry?.stringUnit?.value || '';
    assert.equal(/odesli/i.test(val), false, `Localizable.xcstrings test_converting.${loc} still mentions Odesli`);
  }
});
