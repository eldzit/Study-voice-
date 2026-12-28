import express from 'express';
import cors from 'cors';
import helmet from 'helmet';
import rateLimit from 'express-rate-limit';
import { SessionStore } from './session-store.js';
import { processVoiceTurn } from './providers.js';
import { validatePcmWav } from './audio-validation.js';

const app = express();
const port = Number.parseInt(process.env.PORT || '10000', 10);
const maxAudioBytes = Number.parseInt(process.env.MAX_AUDIO_BYTES || '2097152', 10);
const maxAudioSeconds = Number.parseInt(process.env.MAX_AUDIO_SECONDS || '30', 10);
const idleTtlMs = Number.parseInt(process.env.SESSION_IDLE_TTL_MS || String(30 * 60_000), 10);
const store = new SessionStore({ idleTtlMs });

app.disable('x-powered-by');
const trustProxyHops = Number.parseInt(process.env.TRUST_PROXY_HOPS || '0', 10);
app.set('trust proxy', Number.isSafeInteger(trustProxyHops) && trustProxyHops >= 0 ? trustProxyHops : 0);
app.use(helmet({ crossOriginResourcePolicy: { policy: 'cross-origin' } }));
app.use(cors({ origin: false }));
app.use(express.json({ limit: '16kb' }));

const generalLimiter = rateLimit({ windowMs: 60_000, limit: 30, standardHeaders: true, legacyHeaders: false });
const turnLimiter = rateLimit({ windowMs: 60_000, limit: 8, standardHeaders: true, legacyHeaders: false });
app.use(generalLimiter);



app.get('/health', (_req, res) => res.json({ status: 'ok', service: 'studyvoice-api' }));

app.post('/api/sessions', (_req, res) => {
  res.setHeader('Cache-Control', 'no-store');
  const sessionId = store.create();
  res.status(201).json({ sessionId, expiresAfterMs: idleTtlMs });
});

app.post('/api/sessions/:id/turn', turnLimiter, express.raw({ type: ['audio/wav', 'audio/x-wav'], limit: maxAudioBytes }), async (req, res, next) => {
  res.setHeader('Cache-Control', 'no-store');
  const session = store.get(req.params.id);
  if (!session) {
    if (Buffer.isBuffer(req.body)) req.body.fill(0);
    return res.status(404).json({ error: 'Conversation expired. Start a new one.' });
  }
  if (session.busy) {
    if (Buffer.isBuffer(req.body)) req.body.fill(0);
    return res.status(409).json({ error: 'A voice turn is already processing.' });
  }
  try {
    validatePcmWav(req.body, { maxAudioBytes, maxAudioSeconds });
    session.busy = true;
    const result = await processVoiceTurn({ wav: req.body, history: session.messages.slice() });
    store.appendPair(req.params.id, result.transcript, result.reply);
    res.setHeader('Cache-Control', 'no-store');
    res.json(result);
  } catch (error) {
    next(error);
  } finally {
    session.busy = false;
    if (Buffer.isBuffer(req.body)) req.body.fill(0);
  }
});

app.delete('/api/sessions/:id', (req, res) => {
  res.setHeader('Cache-Control', 'no-store');
  const deleted = store.delete(req.params.id);
  res.json({ ok: true, deleted });
});

app.use((error, _req, res, _next) => {
  const status = Number.isInteger(error.status) ? error.status : 502;
  const message = status >= 500 ? (error.message || 'Voice request failed. Please try again.') : error.message;
  res.status(status).json({ error: message });
});

const sweepTimer = setInterval(() => store.sweep(), 60_000);
sweepTimer.unref?.();

if (process.env.NODE_ENV !== 'test') {
  app.listen(port, '0.0.0.0', () => {
    console.log(`StudyVoice API listening on ${port}`);
  });
}

export { app, store };
