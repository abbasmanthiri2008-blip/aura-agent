# AURA — Personal Android AI Agent

A 100% free, native Android personal AI assistant built with **Kotlin & Jetpack Compose** — no API key required.

## Download APK
- **Releases Page:** https://github.com/abbasmanthiri2008-blip/aura-agent/releases/tag/v1.0.0
- **Direct APK Link:** https://github.com/abbasmanthiri2008-blip/aura-agent/releases/download/v1.0.0/aura-agent-debug.apk

## Features
- **Glowing Hologram AI Avatar**: Real-time animated face with blinking eyes, subtle gaze drift, orbital telemetry rings, scanning beam, mood colors (`IDLE`, `LISTENING`, `THINKING`, `SPEAKING`, `EXECUTING`), and voice-reactive lip-sync mouth bars.
- **Voice Conversation (Free, On-Device)**: Android `SpeechRecognizer` (with live partial transcript & mic RMS meter) + `TextToSpeech` (with tunable speed, pitch, and optional hands-free auto-listen).
- **Phone App Access & Full Control**:
  - Scans and launches installed apps (`"open WhatsApp"`, `"launch YouTube"`, `"open Camera"`, plus the Apps tab).
  - **Accessibility Service (`AURA Phone Control`)**: read screen content, tap buttons by label, type text into focused inputs, scroll/swipe in any direction, Home/Back/Recents, Notification Shade, Quick Settings, Lock Screen, and Screenshot (Android 9+).
  - **Notification Listener (`AURA Notification Reader`)**: read aloud and clear active notifications on-device.
  - **Device Controls**: flashlight toggle, media/ring volume, mute/vibrate, media play/pause/next/previous, alarms & timers, battery/storage/network/time/date status.
  - **Communication & Deep Links**: call contacts or numbers, SMS drafts, WhatsApp messages, Maps navigation, YouTube search.
  - **Local Memory & Math**: saved notes (`"remember ..."`, `"show notes"`) and quick arithmetic.
- **Free Live Web Search & Weather (No API Key)**:
  - DuckDuckGo Instant Answer API + DuckDuckGo Lite HTML results
  - Wikipedia REST Summary API
  - Open-Meteo geocoding & live weather forecasts

## Installing on Your Android Phone
1. Transfer `app/build/outputs/apk/debug/app-debug.apk` to your Android phone and tap it to install (enable *Install unknown apps* if prompted).
2. Open **AURA Agent** → **Control** tab:
   - Tap **Grant Standard Permissions** (Microphone, Contacts, Calls).
   - Tap **Accessibility Control** and enable *AURA Phone Control* to let AURA read screens, tap buttons, type, and navigate apps.
   - Tap **Notification Reader** and enable *AURA Notification Reader* to read/clear notifications.

> **Android 13+ note:** For sideloaded apps, Android may gray out Accessibility until you open **App Info → ⋮ (three dots) → Allow restricted settings**, then return to Accessibility Settings.

## Build Locally or in GitHub Actions
- Local build: `gradle assembleDebug` (or open the `aura-agent` folder in Android Studio).
- CI build: Pushing to GitHub triggers `.github/workflows/build-apk.yml` and publishes `aura-agent-debug-apk` as a downloadable artifact.
