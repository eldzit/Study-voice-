import { randomUUID } from 'node:crypto';

const MAX_TURNS = 8;
const MAX_TEXT_CHARS = 1800;

export class SessionStore {
  #sessions = new Map();

  constructor({ idleTtlMs = 30 * 60_000, now = () => Date.now() } = {}) {
    if (!Number.isSafeInteger(idleTtlMs) || idleTtlMs < 60_000) {
      throw new TypeError('idleTtlMs must be an integer of at least 60 seconds');
    }
    this.idleTtlMs = idleTtlMs;
    this.now = now;
  }

  create() {
    this.sweep();
    const id = randomUUID();
    this.#sessions.set(id, {
      messages: [],
      createdAt: this.now(),
      lastActiveAt: this.now(),
      busy: false,
    });
    return id;
  }

  get(id) {
    const session = this.#sessions.get(id);
    if (!session) return null;
    if (this.now() - session.lastActiveAt > this.idleTtlMs) {
      this.#sessions.delete(id);
      return null;
    }
    session.lastActiveAt = this.now();
    return session;
  }

  appendPair(id, userText, assistantText) {
    const session = this.get(id);
    if (!session) return false;
    session.messages.push(
      { role: 'user', content: String(userText).slice(0, MAX_TEXT_CHARS) },
      { role: 'assistant', content: String(assistantText).slice(0, MAX_TEXT_CHARS) },
    );
    session.messages = session.messages.slice(-MAX_TURNS * 2);
    session.lastActiveAt = this.now();
    return true;
  }

  delete(id) {
    return this.#sessions.delete(id);
  }

  sweep() {
    const now = this.now();
    for (const [id, session] of this.#sessions) {
      if (now - session.lastActiveAt > this.idleTtlMs) this.#sessions.delete(id);
    }
  }

  get size() { return this.#sessions.size; }
}
