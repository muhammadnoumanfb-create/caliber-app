# Caliber — Creator, Media & Privacy Studio for Android

[![Latest Release](https://img.shields.io/github/v/release/muhammadnoumanfb-create/caliber-app?label=Download%20APK&color=047857&style=for-the-badge)](https://github.com/muhammadnoumanfb-create/caliber-app/releases/latest)
[![Build](https://img.shields.io/github/actions/workflow/status/muhammadnoumanfb-create/caliber-app/build.yml?branch=main&style=for-the-badge)](https://github.com/muhammadnoumanfb-create/caliber-app/actions)
[![Platform](https://img.shields.io/badge/Android-7.0%2B%20(arm64--v8a)-1F2421?style=for-the-badge)](https://github.com/muhammadnoumanfb-create/caliber-app/releases/latest)

**Caliber** is a fast, zero-tracking, **84-tool** offline Android studio combining a **turbo media downloader** with **on-device creator, audio, video, PDF, wallpaper, and privacy tools** — crafted in Kotlin, Jetpack Compose, Material 3, Room, and bundled FFmpeg / yt-dlp / aria2c.

---

## Download Latest APK
Grab the newest signed `arm64-v8a` build straight from GitHub Releases:

**→ [Download Caliber v11.1 APK](https://github.com/muhammadnoumanfb-create/caliber-app/releases/latest)**

> All future releases install **in-place** with zero data loss thanks to persistent signing.

---

## Screenshots

| Home (`84 Tools`) | Media Link Studio | Auto Captions Studio | Audio Pro & Remover |
| :---: | :---: | :---: | :---: |
| <img src="screenshots/home_studio.png" width="210" alt="Caliber Home Screen" /> | <img src="screenshots/media_studio.png" width="210" alt="Media Link Studio" /> | <img src="screenshots/auto_captions.png" width="210" alt="Auto Captions Studio" /> | <img src="screenshots/audio_pro.png" width="210" alt="Audio Pro & Remover" /> |

---

## Flagship Features

### Turbo Media Downloader (`Media Link Studio`)
- **yt-dlp Nightly + FFmpeg + aria2c (16-connection turbo)** with up to 3 parallel downloads & **2+ MB/s** speeds
- **In-App YouTube Login → Auto `cookies.txt`** (private on-device WebView — zero PC needed!)
- **Whole-Account & Playlist Downloader** (`10` / `25` / `50` / `All videos` + **Only New** archive skip)
- **Instant YouTube Thumbnails** (<2.5s direct HTTP fetch)
- **Save Subtitles / Transcript Only** (`.srt` + clean plain-text `.txt`!)
- **Quick Share** (`Download with Caliber`) with **1-tap presets** (*WhatsApp 480p*, *Podcast M4A*, *Cinema + Subs*)
- **Home Screen 4×1 Widget**, **Quick Settings Tile**, **Launcher App Shortcuts**, **Download Scheduler** (`2AM` / `In 1 Hour`), **Auto-Retry on Reconnect**, **Search & Filter History**, **PIN-Locked Private Vault**, and **JSON Backup & Restore**
- **7-day silent engine auto-update** + **24-hour GitHub Release update notifier**

### Creator, Video, Photo & Audio Studio (100% Offline)
| Tool | What it does |
| --- | --- |
| **Auto Captions Studio** | Multi-language Mic Dictate (`EN`/`UR`/`HI`/`AR`/`ES`/`FR`/`TR`), `.SRT` import, **12 CapCut-style presets**, RTL Urdu/Arabic/Emoji PNG overlay burn-in into MP4 + `.SRT` export |
| **Audio Pro & Remover** | Lossless Video→Audio (`M4A`/`FLAC`/`WAV`/`320k MP3`) + DSP **Noise Remover**, **Vocal Remover (Karaoke)** & **Music Remover (Voice Only)** |
| **Video Compressor** | Shrink any video to an exact target MB (`5`–`50 MB` or custom) for WhatsApp/Discord |
| **Boomerang & Slow-Mo** | Boomerang loops, Reverse clips & `0.25×`–`4×` speed with pitch-preserved audio |
| **Clip Joiner & Watermark** | Merge 2–6 clips into one MP4 or burn custom RTL/Emoji text watermarks |
| **4K Video Frame Grabber** | Frame-by-frame `-1`/`+1` stepping, PNG/JPG export, Set as Wallpaper & direct **4K Frame** handoff |
| **Document Scanner** | Magic B&W / Sharp Color multi-page A4 PDF scanner |
| **Photo Privacy Blur** | Drag boxes to pixelate or blackout faces, numbers & addresses |
| **Photo Metadata & EXIF** | Full EXIF inspection (`ACCESS_MEDIA_LOCATION` + `setRequireOriginal`, date shot, camera, lens, ISO, GPS + reverse **Geocoder** address → **Open in Maps**) + **Strip EXIF** |
| **Storage & Duplicates** | Caliber folder size breakdown, SHA-256 duplicate cleaner & temp cache wipe |
| **FFmpeg Quick Actions** | WhatsApp `Status 30s` splitter, `Video → GIF`, lossless `ID3 Tag Editor`, `MP3 ↔ M4A` |

Plus **Photo Enhancer**, **Photo Text Editor (OCR)**, **Vibe & Ringtone Studio**, **Waveform Audio Lab**, **Beat & Lo-Fi Maker**, **Voice Studio & FX**, **Wallpaper Factory / Mesh / Hub**, **QR & Wi-Fi QR**, **Link Tracker Cleaner**, **Ad-Shield DNS**, **TOTP 2FA**, **AES-256 Encrypt**, **Focus Timer**, **Spin Wheel**, **Hardware Lab**, **Speaker Cleaner**, and **Custom Accent Themes** (`Orange`, `Emerald`, `Cobalt`, `Rose`, `Amber` + Light / Espresso / Pure Black OLED)!

---

## Build in Cloud (GitHub Actions)
Push to `main` — [`.github/workflows/build.yml`](.github/workflows/build.yml) compiles a compact `arm64-v8a` APK automatically (`./gradlew assembleDebug -PonlyArm64=true`).

Developed & designed by **M Nouman**.
