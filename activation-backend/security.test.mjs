import { test } from 'node:test';
import assert from 'node:assert/strict';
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
test('oversized streamed JSON rejected', async () => {
  const result=await worker.fetch(req('/admin/login',{method:'POST',body:JSON.stringify({email:env.ADMIN_EMAIL,password:'x'.repeat(9000)})}),env);
  assert.equal(result.status,401);
});
