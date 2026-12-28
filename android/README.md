# StudyVoice Android client

Native Kotlin Android application using the existing ELDZIT API.

## Requirements

- Android SDK Platform 36
- JDK 17
- Gradle 8.11.1
- Internet access to the existing ELDZIT API

## Build

The default API origin is `https://eldzit-full-code.onrender.com`. From the repository root:

```bash
gradle -p android :app:assembleDebug
```

To override the URL for a compatible ELDZIT API instance:

```bash
gradle -p android :app:assembleDebug -PVOICE_API_BASE_URL=https://your-eldzit-api.example
```

No provider keys, database credentials, signing keys, or ELDZIT account credentials are required to compile the APK. Continue inside the app at runtime using an existing ELDZIT account, or create an account with a new email and a password of at least 10 characters. The access token is encrypted using Android Keystore and the password is not persisted.

The app uses the authenticated `/v1/auth/continue`, `/v1/conversations`, `/v1/recordings/announce`, `/v1/voice/stream`, `/v1/recordings/:id/delivered`, and `/v1/conversations/:id/end` endpoints. The Android client does not use the optional `backend/` API in this repository.

## Permissions and interaction

The app requests microphone, overlay, and notification permissions as applicable. After sign-in, enable the floating shortcut. Double-tap the dot to begin or stop a conversation. While the microphone service is active, Android displays an ongoing foreground notification with an End action.
