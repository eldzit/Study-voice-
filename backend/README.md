# Optional StudyVoice API implementation

This directory contains a standalone Node.js API implementation for short-lived voice study conversations. It is included as an alternative/reference implementation with isolated tests. **It is not the active backend used by the Android app in this repository.** The Android app currently connects to the existing ELDZIT API and uses its authenticated `/v1/...` endpoints.

## Local setup

Requirements: Node.js 22+.

```bash
cp .env.example .env
npm install
npm test
npm start
```

Configure the provider keys in `.env` only when deliberately running this optional API. Never commit `.env` or provider credentials.

## Optional API endpoints

| Method | Path | Purpose |
|---|---|---|
| `GET` | `/health` | Health check |
| `POST` | `/api/sessions` | Create a temporary conversation session |
| `POST` | `/api/sessions/:id/turn` | Submit a WAV recording and receive transcript, reply, and speech audio |
| `DELETE` | `/api/sessions/:id` | Delete the in-memory session |

Voice turns accept mono 16 kHz PCM16 WAV audio (`audio/wav`). The JSON response contains `transcript`, `reply`, and `audioBase64`.

## Session behaviour

The optional API keeps at most the latest eight user/assistant turn pairs in process memory and expires a session after 30 minutes of inactivity by default. A restart or redeploy clears active sessions. Run one server instance for a predictable local demonstration; this is not a distributed session store.

## Security notice

This optional demo API does not implement user accounts or a full authentication layer. It includes request limits and input validation, but it is not suitable for unrestricted public production use. Do not expose it publicly without authentication, abuse controls, provider cost limits, monitoring, and a security review. Do not send personal or sensitive information through it.
