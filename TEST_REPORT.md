# Test report — 28 December 2026

## Successful GitHub Actions run

The latest checked run is [#52235620489](https://github.com/eldzit/Study-voice-/actions/runs/52235620489), on the `main` branch at commit `860aee5800461fd66efd6d3deb569f71c734c5d6`. The overall workflow completed successfully.

### Backend job

- Node.js 22 dependency installation succeeded.
- Syntax checks passed for `src/server.js`, `src/providers.js`, `src/session-store.js`, and `src/audio-validation.js`.
- **7/7 automated tests passed**, with 0 failures.
- The voice-provider test uses mocked AssemblyAI, OpenRouter, and ElevenLabs responses. It does not make live provider calls.

### Android job

- JDK 17 setup succeeded.
- Android SDK Platform 36 and Build Tools 36.0.0 installed successfully.
- Gradle 8.11.1 configured successfully.
- `gradle -p android --no-daemon :app:assembleDebug` succeeded.
- The `studyvoice-debug-apk` workflow artifact uploaded successfully.
- Extracted APK size: 2,965,466 bytes.
- Extracted APK SHA-256: `118f43034733ccb68822e264cba6cfe3b3dbcb3d2fcae17033d2156757db945d`.

The APK is the Android **debug** variant (application ID `com.studyvoice.app.debug`, version `0.1.0-debug`). It is not a release-signed distribution build.

## Earlier source checks

The original standalone source package had also passed local Kotlin parsing/VAD smoke checks. These are supplementary; the successful GitHub Actions compile above is the authoritative Android build check.

## Not yet verified

- Installing and running the APK on the actual Android phone.
- Signing in with a real ELDZIT account from the app.
- Live availability of the existing Render service during a real test.
- Real STT, LLM, and TTS provider response and streamed audio playback.
- Conversation cleanup/deletion as observed in the live ELDZIT service.
- Foreground microphone and overlay behavior across the target Android device/OS version.

A green CI run proves that the optional backend tests passed and the Android source compiled into a debug APK. It does **not** prove live end-to-end service behavior or physical-device usability. Complete [`DEMO_CHECKLIST.md`](DEMO_CHECKLIST.md) before recording the final demo.
