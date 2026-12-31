<h1 align="center"><img src=".github/assets/header.svg" width="100%" alt="Gif2Sticker: GIFs and videos into stickers" /></h1>

<div align="center">


**Turn X GIFs, videos & photos into smooth WhatsApp stickers.**

Free, open-source, local-first Android app — no accounts, no ads, no tracking.

[![Android CI](https://github.com/rahilanw4r/gif2sticker/actions/workflows/android-ci.yml/badge.svg)](https://github.com/rahilanw4r/gif2sticker/actions/workflows/android-ci.yml)
[![Latest Release](https://img.shields.io/github/v/release/rahilanw4r/gif2sticker?label=release&color=10b981)](https://github.com/rahilanw4r/gif2sticker/releases/latest)
[![License: MIT](https://img.shields.io/badge/license-MIT-blue.svg)](LICENSE)
![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-Compose-7F52FF?logo=kotlin&logoColor=white)

**[Download APK](https://github.com/rahilanw4r/gif2sticker/releases/latest)** · **[Website](https://rahilanw4r.github.io/gif2sticker/)** · **[Privacy Policy](https://rahilanw4r.github.io/gif2sticker/privacy.html)** · **[WhatsApp Channel](https://whatsapp.com/channel/0029VbEV7ekADTOF6Zf64j1L)**

</div>

---

## Start here

**Use it**

1. Download the APK from the [latest release](https://github.com/rahilanw4r/gif2sticker/releases/latest).
2. Open it and allow installs from your browser if Android asks.
3. Pick a GIF, video or photo and add the sticker pack to WhatsApp.

**Get the code**

```bash
git clone https://github.com/rahilanw4r/gif2sticker.git
cd gif2sticker
./gradlew assembleDebug   # on Windows: gradlew.bat assembleDebug
```

## Features

- **X & Direct URL Downloader** — Paste any public X (Twitter) post link (resolved via FxTwitter with VXTwitter fallback) or a direct `.gif`, `.mp4`, `.webm`, `.png`, `.jpg`, or `.webp` URL.
- **Built-in MP4 Demuxer** — Pure-Kotlin ISO BMFF demuxer (`Mp4Demuxer`) with `ctts` B-frame PTS ordering so X GIF MP4s decode and animate smoothly even on devices where Android's `MediaExtractor` struggles.
- **Save Original GIFs & Clips** — Tap the download icon on any queued item to save the original GIF, video, or image straight to your phone's Files / Downloads.
- **Fast, Smooth Animated WebP Engine** — Normalizes output to 512 × 512 (up to 10 s, 20 fps target for video) using a fast adaptive size-ratio pass plan (`method = 2`) that fits WhatsApp's 500 KB sticker limit without choppy playback.
- **One-Tap WhatsApp Sticker Packs** — Separate animated and photo packs exposed via WhatsApp's `ContentProvider` (3–30 stickers per pack), with a live **1 · 2 · 3** readiness bar at the top of **Library**.
- **Sticker Inspector** — Tap any sticker to preview live looping WebP over Checker, Dark, or Light backdrops, inspect dimensions/size/frame count, share, save, or delete.
- **Light & Dark Mode** — Persisted theme toggle right in the **Studio**, **Library**, and **Settings** screens.
- **Cancel Anytime** — Stop running downloads, imports, or sticker conversions cleanly with one tap.
- **100% On-Device** — Media stays in app-private storage; conversion runs completely offline with zero ads, accounts, or analytics.

---

## Download & Install

1. Grab the latest APK from **[GitHub Releases](https://github.com/rahilanw4r/gif2sticker/releases/latest)**.
2. Open the downloaded `.apk` on Android 8.0+ (allow *Install unknown apps* for your browser/file manager if prompted).
3. Launch **Gif2Sticker** — optional SHA-256 checksums are attached to every release for verification.

> **Note:** Official builds are published only from [this repository's Releases page](https://github.com/rahilanw4r/gif2sticker/releases).

---

## How to Use

1. **Paste a link or import** — Drop a public X post link or direct media URL into **Studio**, or tap **Import** to pick a GIF, video, or photo from your device.
2. **Save or convert** — Tap the download icon to save the original media to Files, or tap **Make** (**Convert all** for multiple items) to create a WhatsApp sticker. Tap **Cancel** anytime to stop.
3. **Collect 3 or more** — WhatsApp requires at least 3 animated or 3 static stickers per pack (up to 30). Track progress with the **1 · 2 · 3** bar in **Library**.
4. **Add to WhatsApp** — Open **Library**, choose your filter (**Animated** or **Static**), and tap **Add animated pack to WhatsApp** or **Add photo pack to WhatsApp**.

---

## Project Structure

```text
app/src/main/java/com/rahilanwar/gif2sticker/
├── AnimatedStickerEngine.kt     # GIF/video/photo → 512×512 WebP encoder
├── MainActivity.kt              # Edge-to-edge host, file picker, theme state
├── StickerContentProvider.kt    # WhatsApp sticker pack ContentProvider
├── XMediaResolver.kt            # FxTwitter / VXTwitter URL resolver
├── data/
│   ├── LibraryModels.kt         # Media/sticker index & preferences store
│   ├── MediaInspector.kt        # MIME detection, size formatting, metadata
│   ├── Mp4Demuxer.kt            # Pure-Kotlin ISO BMFF demuxer with ctts support
│   └── XMediaDownloader.kt      # Resilient HTTP downloader & validator
└── ui/
    ├── Components.kt            # Shared cards, status banner, cancel action
    ├── Gif2StickerApp.kt        # Studio, Library & navigation shell
    ├── Icons.kt                 # Custom vector icons
    ├── SettingsScreen.kt        # Theme switch, guide, community & links
    ├── StickerPreviewDialog.kt  # Live WebP inspector with backdrops
    └── theme/Theme.kt           # Dynamic Dark & Light color palettes
```

---

## Build & Test

**Requirements:** JDK 17+, Android SDK Platform 35, Build Tools 35.0.0, Gradle 8.9.

```bash
git clone https://github.com/rahilanw4r/gif2sticker.git
cd gif2sticker
gradle testDebugUnitTest
gradle assembleDebug
```

Debug APK output: `app/build/outputs/apk/debug/app-debug.apk`.

### CI & Releases

- Every push to `main` and every pull request runs unit tests and builds a debug APK via [Android CI](.github/workflows/android-ci.yml).
- Pushes to `main` automatically update the single-APK [`latest` GitHub Release](https://github.com/rahilanw4r/gif2sticker/releases/latest) along with its `.sha256` checksum.
- Pushing a `v*` tag triggers a signed release build via [Android Release](.github/workflows/android-release.yml) when repository signing secrets (`ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`) are configured.

---

## Known Limitations

- X downloads rely on third-party public metadata providers (FxTwitter / VXTwitter), which can change availability or rate-limit requests. Private, deleted, or restricted posts are not supported.
- Video inputs are center-cropped to 512 × 512; GIFs and still images fit inside the square canvas preserving transparency when present. Automatic background removal is not included.
- WhatsApp does not allow mixing animated and static stickers in the same pack, so they are exposed as separate packs.

---

## Privacy & Security

- **Privacy Policy:** [rahilanw4r.github.io/gif2sticker/privacy.html](https://rahilanw4r.github.io/gif2sticker/privacy.html) (source in [`PRIVACY.md`](PRIVACY.md))
- **Security:** See [`SECURITY.md`](SECURITY.md) for reporting vulnerabilities privately.
- **No servers, ads, or analytics:** Local media never leaves your device unless you explicitly share a sticker or add it to WhatsApp.

---

## Community & Support

- **WhatsApp Stickers Channel:** [Join channel](https://whatsapp.com/channel/0029VbEV7ekADTOF6Zf64j1L)
- **Official Announcements:** [t.me/BootScreenLabs](https://t.me/BootScreenLabs)
- **Suggestions & Feedback:** [t.me/BootScreenLabsChat](https://t.me/BootScreenLabsChat)
- **Developer / Bug Reports:** [t.me/RahilAnw4r](https://t.me/RahilAnw4r) or [GitHub Issues](https://github.com/rahilanw4r/gif2sticker/issues)
- **Support the project:** [Buy me a coffee](https://buymeacoffee.com/rahilanwar)

---

## Contributing & License

Contributions are welcome — see [`CONTRIBUTING.md`](CONTRIBUTING.md).

Third-party libraries are credited in [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md).  
Licensed under the [MIT License](LICENSE).

<p align="center"><img src=".github/assets/footer.svg" width="100%" alt="Made by Rahil Anwar" /></p>
