# Gif2Sticker

A clean, local-first Android app for converting X GIFs, videos, and photos into smooth WhatsApp-ready animated WebP stickers — free, open-source, with no accounts, ads, or tracking.

- **Download latest APK**: [GitHub Releases](https://github.com/rahilanw4r/gif2sticker/releases)
- **Website & Privacy Policy**: [rahilanw4r.github.io/gif2sticker](https://rahilanw4r.github.io/gif2sticker/) · [Privacy Policy](https://rahilanw4r.github.io/gif2sticker/privacy.html)
- **Official Announcements**: [t.me/BootScreenLabs](https://t.me/BootScreenLabs)
- **Suggestions & Feedback**: [t.me/BootScreenLabsChat](https://t.me/BootScreenLabsChat)
- **Developer / Bug Reports**: [t.me/RahilAnw4r](https://t.me/RahilAnw4r)
- **Support**: [Buy me a coffee](https://buymeacoffee.com/rahilanwar)

## Features (v0.6.0)

- **X & Direct URL Downloader**: Paste any public X post link (resolved via FxTwitter with VXTwitter fallback) or a direct `.gif`, `.mp4`, `.webm`, `.png`, `.jpg`, or `.webp` URL.
- **Built-in MP4 Demuxer**: Pure-Kotlin ISO BMFF demuxer fallback (`Mp4Demuxer`) ensures X GIF MP4s decode smoothly even on Android devices where `MediaExtractor` or `MediaMetadataRetriever` fail to expose tracks.
- **Save Original GIFs & Clips**: Tap the download icon on any queued item to save the original GIF/MP4/image straight to your phone's Files or Downloads.
- **Smooth Animated WebP Engine**: Normalizes output to 512 × 512 (up to 10 seconds, 24 fps target), uses delta compression (`minimizeSize`), sorts frames by timestamp, and adaptively fits WhatsApp's 500 KB limit.
- **Async Cached Thumbnails**: Real frame thumbnails for queued X GIFs, videos, GIFs, and WebP stickers decoded off the main thread.
- **WhatsApp Sticker Packs**: Separate animated and static packs exposed through WhatsApp's `ContentProvider` (3–30 stickers per pack), with one-tap **Add to WhatsApp** pinned at the top of **Library**.
- **Sticker Inspector**: Tap any sticker in **Library** to preview live looping WebP over Checker / Dark / Light backdrops, inspect dimensions/size/frame count, share, save WebP, or delete.
- **Modern Dark UI**: Graphite obsidian aesthetic, floating pill navigation (**Studio**, **Library**, **Settings**), custom vector icons, and a clean folded-sticker launcher/splash icon.

## How to use

1. **Paste a link or import** — Drop any public X post link, direct `.gif` URL, or tap **Import** to pick media from your device.
2. **Save or convert** — Tap the download icon to save the original GIF/media to Files, or tap **Make** (**Convert all** for multiple items) to create a WhatsApp sticker.
3. **Collect 3 or more** — WhatsApp packs require at least 3 animated or 3 static stickers (up to 30 per pack).
4. **Add to WhatsApp** — Open **Library** and tap **Add animated pack to WhatsApp** (or **Add photo pack to WhatsApp**) at the top.

## Known limitations

- X downloads rely on third-party public metadata providers (FxTwitter / VXTwitter), which can change availability or rate-limit requests.
- Video inputs are center-cropped to 512 × 512; GIFs and still images are fitted within the square canvas with transparency preserved when present. Automatic background removal is not included.
- Static and animated stickers are exposed as separate WhatsApp packs (WhatsApp does not allow mixing them in a single pack).

## Build & test

Requirements: JDK 17+, Android SDK Platform 35, Android Build Tools 35.0.0, Gradle 8.9.

```bash
gradle testDebugUnitTest
gradle assembleDebug
```

Debug APK output: `app/build/outputs/apk/debug/app-debug.apk`.

## GitHub Actions & Releases

- Every push to `main` and every pull request runs unit tests and builds a debug APK (retained for 14 days).
- Pushes to `main` also publish a prerelease APK under [GitHub Releases](https://github.com/rahilanw4r/gif2sticker/releases).
- Pushing a `v*` tag triggers a signed release build (requires `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, and `ANDROID_KEY_PASSWORD` secrets) and attaches the signed APK plus SHA-256 checksum.

## Privacy & License

Media stays in app-private storage; conversion runs entirely offline on your device. See the [Privacy Policy](https://rahilanw4r.github.io/gif2sticker/privacy.html) or [`PRIVACY.md`](PRIVACY.md) for details.

Third-party libraries are listed in [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md). Licensed under the [MIT License](LICENSE).
