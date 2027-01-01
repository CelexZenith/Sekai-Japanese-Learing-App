# Sekai (世) — Japanese Learning App

Native **Kotlin + Jetpack Compose** Android study companion for **BAJAP101 (Japanese Level I)**, synced offline-first with **CZs4DCache**.

## Download APK
- Latest signed release: [`releases/sekai-v2.4.0.apk`](releases/sekai-v2.4.0.apk) (`19.4 MB`, Android 7.0+ / API 24–35)
- Direct download (always-latest Google Drive link): [Download Sekai APK](https://drive.google.com/uc?export=download&id=1eoyDpoo-ff6zOKowJPtl_wMzPJ14NSGL)

> Note: If upgrading from an older debug APK, export a JSON backup inside **Progress** first and uninstall the debug build once before installing the signed release APK.

## Features
- **Sekai Splash & Welcome Choice** — Animated `世` brush-stroke opener leading to a choice to **Use Locally on This Device** (100% offline, persisted) or sign in via Google OAuth (PKCE) / Email OTP (**Have an account?**).
- **In-App Update Checker** — Checks for newer versions against Google Drive and GitHub via **⋯ Studio Controls**, opening the permanent direct download link.
- **Roadmap** — Hiragana, Katakana, and **626 N5–N3 kanji** (with smart N5 base building-block progression!) featuring spaced-repetition mastery bars, decay tracking, look-alike **Mix-Up Duels**, and full-screen interactive lessons.
- **Kanji Studio (`漢 Kanji`)** — 45 KanjiVG radical family trees (22 guided & narrated with **127 bundled offline studio voiceover MP3s**), double-beveled radical-highlighted vector cards, family mini-quizzes, **plus** the full Writing Studio (789 KanjiVG stroke-order glyphs, Watch / Trace / Hint / Blank, 10-char drills, audio-to-writing quizzes), adapting smoothly across all 6 themes.
- **Flashcards** — SM-2 spaced repetition across Words, Kanji, Verbs, Mine, and Weak decks (`JP ↔ EN`), linked directly with Smart furigana.
- **Practice** — Particle cloze, Sentence Builder, Listening, Match Pairs, and live Romaji → Kana **Typing IME**, with pinned Easy/Med/Hard and tap-sound controls.
- **Codex Reader, Dict, Ref & Trials** — Clean inline tappable Japanese prose with `<ruby>` okurigana furigana, 5,638-word dictionary, 31 reference tables, 1,303 MCQs, 9 mock exams, 87 workbook exercises, 11 past papers, and 26-week progress heatmap.
- **6 Live Themes** — Sumi (Dark), Washi (Light), Butter, Ember, Forest, and Plum, using static Noto Sans/Serif JP fonts (`400/500/600/700`).
- **Offline-First Cloud Sync (`CZs4DCache`)** — Caches `feature_events` (`book_id = "bajap101"`) and dirty `user_data` keys locally while offline, and syncs two-way when online or reopened.

## Tech Stack
- Kotlin 2.0.21, Jetpack Compose (BOM `2024.11.00`), Material 3
- Gradle 8.10.2, AGP 8.7.3, `minSdk 24`, `compileSdk 35`, `targetSdk 35`
- Bundled offline BAJAP101 JSON data (`app/src/main/assets/bajap101/`) + Android `TextToSpeech` (`ja-JP`)
- Pure `HttpURLConnection` + `org.json` Supabase client (publishable key only; RLS-protected)

## Building Release Locally
1. Create your own signing keystore (signing secrets are excluded via `.gitignore`):
   - `keystore/sekai-release.jks`
   - `keystore.properties` (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`)
2. Run Gradle:
   ```powershell
   gradle assembleRelease bundleRelease
   ```

## Credits & Licenses
- Stroke data: **KanjiVG** © Ulrich Apel and contributors (**CC BY-SA 3.0**) — https://kanjivg.tagaini.net/
- Fonts: **Noto Sans JP** & **Noto Serif JP** (**SIL Open Font License 1.1**)
