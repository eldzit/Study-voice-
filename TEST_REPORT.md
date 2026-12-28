# Test report — 28 December 2026

## Local checks from the original source package

- The optional Node.js backend previously passed 7/7 isolated tests with mocked provider requests.
- Standalone Kotlin/VAD parsing and smoke checks were previously completed.
- Those earlier checks predate the current ELDZIT API integration and are not a substitute for CI.

## Required CI checks

The GitHub Actions workflow now runs on pushes and pull requests to `main`. It performs:

1. Node.js syntax validation and automated tests for the optional backend.
2. Android debug APK compilation using JDK 17, Android SDK 36, and Gradle 8.11.1.
3. APK upload as the `studyvoice-debug-apk` workflow artifact.

The first CI run must be reviewed and any errors fixed before calling the APK build verified.

## Not verified by a successful source build alone

- Installation and foreground microphone/overlay behavior on the actual Android phone.
- Sign-in with a real ELDZIT account.
- Availability of the existing Render service during the test window.
- Live STT, LLM, and TTS provider response, streamed playback, and conversation deletion.

A green CI run proves that the backend tests passed and Android source compiled. It does not prove live end-to-end service behavior. Complete [`DEMO_CHECKLIST.md`](DEMO_CHECKLIST.md) before recording the demo.
