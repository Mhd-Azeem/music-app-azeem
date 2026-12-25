import { test } from 'node:test';
import assert from 'node:assert/strict';
import { createHmac } from 'node:crypto';
import { readFile } from 'node:fs/promises';
const source = await readFile(new URL('./worker.js', import.meta.url), 'utf8');
const { default: worker } = await import('data:text/javascript;base64,' + Buffer.from(source).toString('base64'));
const req = (path, init) => new Request('https://example.test'+path, init);
const env = { ADMIN_EMAIL: 'admin@example.test', ADMIN_PASSWORD: 'test-only-password', SESSION_SECRET: 'test-only-not-production-secret' };
test('unknown routes and preflight avoid database', async () => {
  assert.equal((await worker.fetch(req('/unknown'), {})).status, 404);
  assert.equal((await worker.fetch(req('/activation/status', {method:'OPTIONS'}), {})).status, 204);
});
test('oversized requests rejected before database', async () => {
  assert.equal((await worker.fetch(req('/admin/login', {method:'POST', headers:{'content-length':'8193'}, body:'{}'}), {})).status, 413);
});
test('rate limiter rejects before database', async () => {
  const result = await worker.fetch(req('/activation/status'), {API_LIMITER:{limit:async()=>({success:false})}});
  assert.equal(result.status,429);
  assert.equal(result.headers.get('retry-after'),'60');
});
test('admin login expires within 24 hours and is not cacheable', async () => {
  const result = await worker.fetch(req('/admin/login',{method:'POST',body:JSON.stringify({email:env.ADMIN_EMAIL,password:env.ADMIN_PASSWORD})}),env);
  assert.equal(result.status,200);
  const body = await result.json();
  assert.ok(body.expiresAt > Date.now() && body.expiresAt <= Date.now()+86400000);
  assert.equal(result.headers.get('cache-control'),'no-store');
});
test('wrong admin password rejected', async () => {
  assert.equal((await worker.fetch(req('/admin/login',{method:'POST',body:JSON.stringify({email:env.ADMIN_EMAIL,password:'wrong'})}),env)).status,401);
});

test('oversized streamed JSON returns 413 and cancels the body', async () => {
  let cancelled = false;
  const body = new ReadableStream({
    start(controller) {
      controller.enqueue(new Uint8Array(8192));
      controller.enqueue(new Uint8Array(1));
    },
    cancel() { cancelled = true; }
  });
  const result = await worker.fetch(req('/admin/login', { method: 'POST', body, duplex: 'half' }), env);
  assert.equal(result.status, 413);
  assert.equal(cancelled, true);
});

test('malformed JSON returns 400', async () => {
  const result = await worker.fetch(req('/admin/login', { method: 'POST', body: '{' }), env);
  assert.equal(result.status, 400);
});

test('unauthenticated admin requests return 401 without D1 access', async () => {
  const result = await worker.fetch(req('/admin/requests'), env);
  assert.equal(result.status, 401);
});

test('allowed origins can send bearer authorization', async () => {
  const origin = 'https://mhd-azeem.github.io';
  const result = await worker.fetch(req('/admin/requests', { method: 'OPTIONS', headers: { Origin: origin } }), env);
  assert.equal(result.status, 204);
  assert.equal(result.headers.get('access-control-allow-origin'), origin);
  assert.match(result.headers.get('access-control-allow-headers'), /Authorization/i);
});

test('expired, legacy, wrong-identity and tampered sessions are rejected before D1', async () => {
  const signFixture = (payload) => {
    const signature = createHmac('sha256', env.SESSION_SECRET).update(payload).digest('base64url');
    return `${Buffer.from(payload).toString('base64url')}.${signature}`;
  };
  const now = Date.now();
  const validPayload = `${env.ADMIN_EMAIL}|${now + 60_000}`;
  const validToken = signFixture(validPayload);
  const [, signature] = validToken.split('.');
  const tampered = `${Buffer.from(`${env.ADMIN_EMAIL}|${now + 120_000}`).toString('base64url')}.${signature}`;
  const cases = [
    ['expired', signFixture(`${env.ADMIN_EMAIL}|${now - 1}`)],
    ['legacy', signFixture(env.ADMIN_EMAIL)],
    ['wrong identity', signFixture(`other@example.test|${now + 60_000}`)],
    ['tampered', tampered]
  ];
  for (const [label, token] of cases) {
    const response = await worker.fetch(req('/admin/requests', {
      headers: { Authorization: `Bearer ${token}` }
    }), env);
    assert.equal(response.status, 401, label);
  }
});

test('usage reports require integer deltas and an active bound device', async () => {
  let deviceId = null;
  const writes = [];
  const db = {
    prepare(sql) {
      return {
        run: async () => {},
        bind: (...values) => ({
          first: async () => {
            assert.match(sql, /SELECT status, expiration_date, device_id/);
            return { status: 'ACTIVE', expiration_date: null, device_id: deviceId };
          },
          run: async () => {
            assert.match(sql, /INSERT INTO user_stats/);
            writes.push(values);
          }
        })
      };
    }
  };
  const identity = { email: 'listener@example.test', deviceId: 'test-device' };
  const report = (fields) => worker.fetch(req('/usage/report', {
    method: 'POST',
    body: JSON.stringify({ ...identity, ...fields })
  }), { DB: db });
  for (const playCountDelta of ['2', true, null, -1, 0.5, 101]) {
    assert.equal((await report({ playCountDelta })).status, 400);
  }
  assert.equal((await report({ playCountDelta: 2 })).status, 409);
  assert.equal(writes.length, 0);
  deviceId = identity.deviceId;
  assert.equal((await report({ playCountDelta: 2, listenedMsDelta: 5000 })).status, 200);
  assert.equal(writes.length, 1);
  assert.deepEqual(writes[0].slice(0, 3), [identity.email, 2, 5000]);
});
