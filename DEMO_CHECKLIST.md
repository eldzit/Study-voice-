# Demo test checklist

Complete every item on the actual Android phone before recording or presenting.

## Build and sign-in

- [ ] GitHub Actions backend tests pass.
- [ ] GitHub Actions Android debug APK build succeeds and the artifact is available.
- [ ] APK installs and opens on the Android phone.
- [ ] Existing ELDZIT account sign-in succeeds over HTTPS.
- [ ] Access token remains available after closing and reopening the app; password is not saved.
- [ ] Microphone permission is requested and granted.
- [ ] Display-over-other-apps permission is requested and granted.
- [ ] Notification permission is requested on Android 13+.

## Conversation lifecycle

- [ ] Floating dot appears over another app and remains visible after leaving StudyVoice.
- [ ] Single tap does not start a conversation.
- [ ] Double-tap starts the conversation and changes the dot state to listening.
- [ ] A short spoken study question is captured without touching the phone again.
- [ ] Silence/end-of-speech is detected reliably in the demo environment.
- [ ] The existing ELDZIT API accepts the recording and streams answer audio.
- [ ] Audio segments play in order and the app acknowledges delivery.
- [ ] After playback, the app returns to listening automatically.
- [ ] A follow-up question uses the previous turn as context.
- [ ] Double-tap ends the conversation.
- [ ] Notification End action also ends the conversation.
- [ ] A new conversation does not inherit the previous conversation's history after End.

## Failure and privacy checks

- [ ] Network loss produces a visible error and does not leave the microphone running indefinitely.
- [ ] An expired/invalid ELDZIT token produces a sign-in error.
- [ ] A server/provider failure ends the session cleanly.
- [ ] Microphone use has a visible foreground notification while active.
- [ ] No account password, access token, provider key, database URL, or signing key is committed or embedded as a source literal.
- [ ] Only generic school questions are spoken during the public demo; no personal or sensitive details.
- [ ] Check the Render cold-start path and ensure the API has woken before the final live demo.
