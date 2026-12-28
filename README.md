# StudyVoice

**A hands-free voice study companion for students.**

StudyVoice lets a student ask a learning question aloud without typing or switching to a chat screen. Sign in once with an existing ELDZIT account, enable the floating shortcut, then double-tap it to start a spoken conversation. The app detects when speech ends, sends the recording to the voice service, plays the spoken answer, and automatically listens for a follow-up.

## The student problem

When a student gets stuck while reading or revising, switching apps, typing a prompt, and reading a long response can interrupt the learning flow. StudyVoice provides a voice-first way to ask a question and continue with short follow-ups.

## Demo flow

1. Continue using an existing ELDZIT email/password, or create an account by entering a new email and a password of at least 10 characters. The server signs in an existing account or creates a new one. The access token is encrypted locally with Android Keystore.
2. Open StudyVoice and enable the floating dot.
3. Double-tap the dot to start a voice conversation.
4. Ask a study question aloud.
5. The app detects the end of speech and sends the WAV recording to the ELDZIT voice API.
6. The API streams spoken answer segments; the app plays them in order and confirms delivery.
7. StudyVoice returns to listening for the next turn. Double-tap again or use the ongoing notification to end the conversation.

Use the app during an appropriate, stationary study session. It is not designed for use while driving, crossing roads, or doing another activity that needs full attention.

## Features

### Android client

- Minimal account screen: existing ELDZIT users sign in; a new email creates an account through the existing `/v1/auth/continue` endpoint. No separate registration server, profile, or dashboard.
- Floating shortcut that remains available over other apps.
- Double-tap to start or stop a hands-free conversation.
- Runtime microphone, overlay, and notification permission handling.
- 16 kHz mono PCM16 microphone capture using Android `AudioRecord`.
- Energy-based voice activity detection (VAD) to identify speech and pauses.
- Streamed speech playback and automatic listening for the next turn.
- Ongoing foreground notification with an End action.
- Access token encrypted at rest using an Android Keystore AES-GCM key.

### Active backend integration

The Android app is configured to use the existing ELDZIT API at `https://eldzit-full-code.onrender.com`. This repository does not provision a second Render service or a separate database. The active voice path is:

```text
POST /v1/auth/continue
  -> signs in an existing account, or creates a new account
     (new account password: at least 10 characters)
  -> client access token

POST /v1/conversations
  -> create a conversation context

POST /v1/recordings/announce
  -> register each recording with the server control layer

POST /v1/voice/stream?recordingId=...&conversationId=...
  -> authenticated NDJSON stream
     -> speech-to-text
     -> response generation
     -> text-to-speech segments

POST /v1/recordings/:id/delivered
  -> acknowledge that playback completed

POST /v1/conversations/:id/end
  -> end the conversation and request history deletion
```

The ELDZIT service validates the access token, owns the conversation lifecycle, and uses its already-configured provider and database connections. Provider credentials, database connection strings, and signing secrets are never included in this Android repository or APK. The actual data handling is governed by the active ELDZIT service and its configured providers.

### Backend source included in this repository

`backend/` contains a separate, self-contained Node.js API implementation with its own provider pipeline and tests. It is retained as an alternative implementation/reference for local development. **It is not the active backend used by the Android build in this repository.** The Android app currently speaks the ELDZIT API contract above; the optional backend uses a different `/api/sessions` contract and must not be presented as the running service unless it is deliberately adapted and deployed.

## Project structure

```text
StudyVoice/
├── android/                  # Native Kotlin Android client
├── backend/                  # Optional standalone Node.js API and tests
├── .github/workflows/        # CI: backend tests + Android debug APK
├── DEMO_CHECKLIST.md         # Physical-device verification checklist
├── DEMO_SCRIPT_BN.md         # Bengali 2–3 minute demo outline
├── EVENT_DISCLOSURE.md       # Prior-work and AI-tool disclosure
├── EVENT_NOTES_BN.md         # Event dates and submission notes
└── TEST_REPORT.md            # CI results and remaining test limitations
```

## Build the Android APK

Requirements: Android SDK Platform 36, JDK 17, and Gradle 8.11.1. The default API URL points to the existing ELDZIT service, so no new server URL or provider secret is required for the Android build.

From the repository root:

```bash
gradle -p android :app:assembleDebug
```

The APK is created at:

```text
android/app/build/outputs/apk/debug/app-debug.apk
```

The GitHub Actions workflow runs on pushes and pull requests to `main`, runs the optional backend tests, builds the Android debug APK, and uploads it as the `studyvoice-debug-apk` workflow artifact. It can also be started manually from the Actions tab.

To use a different compatible ELDZIT API origin for a local build, pass `-PVOICE_API_BASE_URL=https://your-eldzit-api.example`. Do not add passwords, access tokens, provider API keys, database URLs, or signing secrets to source files or commit history.

## Data and privacy notes

- No separate StudyVoice account system or database is created. Sign-in uses the existing ELDZIT account endpoint.
- The access token is encrypted at rest using Android Keystore. The password is not saved by the app.
- The Android client sends microphone audio to the configured ELDZIT service. The service and its providers process the audio, transcript, response, and speech output.
- Conversation context is managed by the ELDZIT backend. When the user ends the conversation, the client asks the service to delete that conversation history. The server's actual retention behavior and provider policies still apply.
- The optional `backend/` implementation keeps its sessions in process memory and is not used by the default Android build.
- This is a demonstration prototype, not a production privacy or security product. Do not use identifying, confidential, or sensitive information in the demo.

## Current verification status

The latest checked GitHub Actions run, [#52235620489](https://github.com/eldzit/Study-voice-/actions/runs/52235620489), passed both jobs on 28 December 2026. The optional backend's automated tests passed 7/7, and Gradle successfully built the Android debug APK. The `studyvoice-debug-apk` artifact was uploaded by that run.

This is a **debug APK**, not a release-signed Play Store build. A successful CI build proves source compilation and the listed automated tests; it does not replace installation and microphone/overlay testing on the actual Android phone, nor does it guarantee that the live ELDZIT service or provider integrations are currently available. See [`TEST_REPORT.md`](TEST_REPORT.md) and [`DEMO_CHECKLIST.md`](DEMO_CHECKLIST.md).

## Project history and event disclosure

The floating-dot hands-free interaction had been explored in an earlier personal prototype. This repository presents a reduced-scope StudyVoice client and student study workflow. The prior-work relationship and the specific work represented here are summarized in [`EVENT_DISCLOSURE.md`](EVENT_DISCLOSURE.md); the project does not claim that the underlying interaction was invented for the first time during the event.

AI assistance was used during development to help draft and review code, tests, and documentation. The submitter should review and understand the implementation and disclose AI-tool use as required by the event.

## Useful project notes

- [`DEMO_SCRIPT_BN.md`](DEMO_SCRIPT_BN.md) — Bengali 2–3 minute demo outline.
- [`DEMO_CHECKLIST.md`](DEMO_CHECKLIST.md) — build, sign-in, permissions, conversation, and privacy checks.
- [`EVENT_NOTES_BN.md`](EVENT_NOTES_BN.md) — event requirements and submission reminders.
- [`TEST_REPORT.md`](TEST_REPORT.md) — passed checks and items not yet verified.
