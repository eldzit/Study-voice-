# StudyVoice — ২–৩ মিনিটের demo ভিডিওর খসড়া

**রেকর্ড করার আগে:** CI build পাস, APK install এবং আসল ফোনে `DEMO_CHECKLIST.md`-এর test সম্পন্ন করতে হবে। বাস্তবে কাজ না করা কোনো feature-কে working হিসেবে দেখাবে না।

## 0:00–0:25 — সমস্যা ও সমাধান

“পড়াশোনার সময় কোনো বিষয় বুঝতে অসুবিধা হলে অনেক সময় পড়া থামিয়ে অন্য app খুলতে হয়, প্রশ্ন লিখতে হয়, তারপর উত্তর পড়ে আবার আগের কাজে ফিরতে হয়। StudyVoice হলো শিক্ষার্থীদের জন্য একটি voice-first study companion। Floating dot double-tap করে কথা বলেই পড়ার প্রশ্ন করা যায়।”

## 0:25–0:50 — Sign-in ও চালু করা

নিজের বিদ্যমান ELDZIT account দিয়ে sign in করো। তারপর **Enable floating dot** চাপো এবং প্রয়োজনীয় Android permission grant দেখাও। অন্য app-এ গিয়ে floating dot double-tap করো। Listening indicator এবং foreground notification দেখাও।

## 0:50–1:25 — প্রথম প্রশ্ন

উদাহরণ: “Explain Newton’s first law in simple language and give me an everyday example.”

কথা বলা শেষ করে থামো। VAD speech শেষ শনাক্ত করে backend-এ audio পাঠাবে; উত্তর তৈরি হলে app সেটি voice-এ শোনাবে।

## 1:25–1:55 — Follow-up context

উদাহরণ: “Now connect that example to what happens when a bus suddenly stops.”

দেখাও যে দ্বিতীয় প্রশ্নটি আগের কথোপকথনের context ব্যবহার করে।

## 1:55–2:20 — বন্ধ করা ও প্রযুক্তি

Dot-এ double-tap করে বা notification থেকে **End conversation** চাপো। সংক্ষেপে architecture বলো: Android microphone + VAD, existing ELDZIT authenticated voice API, streamed speech output এবং conversation context।

## 2:20–2:50 — Project disclosure

“এই repository-তে StudyVoice-এর জন্য আলাদা Android client ও student-focused workflow তৈরি করেছি, যা বিদ্যমান ELDZIT voice API ব্যবহার করে। Floating-dot hands-free interaction নিয়ে আমার আগে একটি personal prototype-এ কাজ করা ছিল; prior work এবং এই repository-র অবদান disclosure note-এ উল্লেখ আছে। Development-এর সময় ChatGPT-ও code, tests এবং documentation তৈরিতে সহায়তা করেছে।”

ভিডিও ২–৩ মিনিটের মধ্যে রাখবে এবং Devpost submission-এর আগে তাদের বর্তমান demo ও AI-use requirements মিলিয়ে নেবে।
