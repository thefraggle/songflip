import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { playApi, uploadImageGroup } from './sync_playstore_metadata.mjs';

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
