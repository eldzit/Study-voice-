# StudyVoice — কাজের বর্তমান অবস্থা

StudyVoice হলো শিক্ষার্থীদের জন্য একটি hands-free voice study companion। এর Android client বিদ্যমান ELDZIT backend-এর authenticated voice API ব্যবহার করে; আলাদা Render service বা database তৈরি করতে হয় না।

## App flow

- প্রথমবার app খুলে নিজের বিদ্যমান ELDZIT account দিয়ে sign-in করতে হয়। আলাদা registration বা profile নেই।
- Sign-in token Android Keystore দিয়ে AES-GCM encrypted অবস্থায় সংরক্ষিত হয়; password রাখা হয় না।
- Enable floating dot চাপলে প্রয়োজনীয় permission নিয়ে floating dot চালু হয়।
- Dot double-tap করলে voice conversation শুরু হয়; আবার double-tap করলে বন্ধ হয়। Ongoing notification থেকেও End করা যায়।
- Android `AudioRecord` 16 kHz mono PCM audio নেয়। Energy-based VAD কথা থামা শনাক্ত করে WAV backend-এ পাঠায়।
- বিদ্যমান ELDZIT backend authenticated conversation, recording guard, voice pipeline, STT, LLM, TTS এবং conversation context পরিচালনা করে।
- উত্তর audio segment আকারে stream হয়; app সেগুলো ক্রমানুসারে play করে এবং delivery acknowledgement পাঠায়।
- End করলে app conversation close করে এবং history deletion request পাঠায়; প্রকৃত retention policy backend-এর ওপর নির্ভরশীল।

## Backend source

`backend/` folder-এ নতুন standalone Node.js API ও tests রাখা হয়েছে। এটি optional reference implementation; বর্তমান Android build এই API চালায় না। Android app-এর active target হলো `https://eldzit-full-code.onrender.com`।

## Verification

- CI workflow backend tests চালায় এবং Android debug APK build করে।
- GitHub Actions-এর সফল build না দেখা পর্যন্ত APK-কে build-verified বলা যাবে না।
- CI pass করলেও আসল ফোনে install, microphone, overlay permission, double-tap, continuous listening, audio playback এবং conversation cleanup পরীক্ষা করতে হবে।
- Live Render/provider availability আলাদা করে যাচাই করতে হবে।

## প্রতিযোগিতার disclosure

Hands-free floating-dot interaction-এর একটি পূর্ববর্তী personal prototype ছিল। এই repository-তে StudyVoice-এর reduced-scope Android client, authenticated ELDZIT API integration, stream handling এবং student-focused presentation রাখা হয়েছে। Prior work ও AI-tool use সংক্ষেপে `EVENT_DISCLOSURE.md`-এ বলা আছে।
