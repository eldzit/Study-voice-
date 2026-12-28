import test from 'node:test';
import assert from 'node:assert/strict';
import { SessionStore } from '../src/session-store.js';

test('creates an opaque session and stores bounded conversation pairs', () => {
  let now = 1_000_000;
  const store = new SessionStore({ idleTtlMs: 60_000, now: () => now });
  const id = store.create();
  assert.match(id, /^[0-9a-f-]{36}$/i);
  const session = store.get(id);
  assert.ok(session);
  for (let i = 0; i < 12; i++) store.appendPair(id, `u${i}`, `a${i}`);
  assert.equal(store.get(id).messages.length, 16);
  assert.equal(store.get(id).messages[0].content, 'u4');
});

test('expires idle sessions and supports explicit deletion', () => {
  let now = 10_000;
  const store = new SessionStore({ idleTtlMs: 60_000, now: () => now });
  const id = store.create();
  now += 60_001;
  assert.equal(store.get(id), null);
  const second = store.create();
  assert.equal(store.delete(second), true);
  assert.equal(store.get(second), null);
});

test('rejects unsafe TTL configuration', () => {
  assert.throws(() => new SessionStore({ idleTtlMs: 1000 }), /at least 60 seconds/);
});
