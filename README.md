# Gif2Sticker

A minimal, local-first Android app for turning media on your phone into WhatsApp-ready sticker images.

## Current build

The app now has a native Compose interface, a custom launcher logo, Android splash screen, local media import, a permanent on-device sticker library, 512 × 512 WebP export, size optimization, and sharing through Android's system share sheet.

**Important format limitation:** this first conversion implementation exports a still WebP made from the first frame of a GIF or video. It does not yet encode animated WebP. Video trimming, GIF timeline editing, X post media extraction, and the official WhatsApp sticker-pack ContentProvider are not yet implemented.

## App behavior

- Import images, GIFs, and videos with Android's system file picker.
- Keep source media and converted sticker files in app-private storage.
- Convert a still frame to a 512 × 512 WebP image and reduce quality until it is at most 500 KB.
- Keep a permanent sticker library separate from WhatsApp's pack limits.
- Share saved WebP files through Android's share sheet.
- Delete source files and converted stickers independently.
- No account, advertising SDK, analytics SDK, or cloud upload is required for local conversion.

## WhatsApp compatibility

WhatsApp's published animated-sticker requirements include 512 × 512 pixels, animated WebP, a maximum of 500 KB per sticker, and a maximum animation duration of 10 seconds. Static and animated packs cannot be mixed; official packs contain 3–30 stickers. This build creates **static WebP images only**, so it is not yet an animated-sticker pack generator.

References:
- [WhatsApp sticker requirements](https://faq.whatsapp.com/1056840314992666/?cms_platform=android&locale=en_US)
- [Official WhatsApp Android sticker sample](https://github.com/WhatsApp/stickers/blob/main/Android/README.md)

Third-party apps cannot silently write arbitrary stickers into WhatsApp's private sticker library. Official pack import requires the documented sticker ContentProvider and an explicit user action in WhatsApp.

## Planned product work

- Animated WebP encoding for GIF and video sources.
- Timeline trimming, crop positioning, and animation preview.
- Reliable X post media extraction where the post is publicly accessible and platform access permits it.
- Official WhatsApp sticker-pack ContentProvider, including pack validation and tray icon generation.
- Better local library search, preview, and multi-select pack management.

## Build

Requirements: JDK 17, Android SDK Platform 35, Android Build Tools 35.0.0, Gradle 8.9.

```bash
gradle testDebugUnitTest
gradle assembleDebug
```

Debug APK: `app/build/outputs/apk/debug/app-debug.apk`.

## GitHub Actions

Every push to `main` and every pull request runs Android CI. The successful workflow uploads a debug APK ZIP under the run's **Artifacts** section. The artifact currently expires after 14 days.

The signed release workflow requires repository Actions secrets:
- `ANDROID_KEYSTORE_BASE64`
- `ANDROID_KEYSTORE_PASSWORD`
- `ANDROID_KEY_ALIAS`
- `ANDROID_KEY_PASSWORD`

Keep the signing keystore backed up securely. Never commit it or share its passwords.

## Privacy

Source media and stickers are stored in the app's private internal storage. The current build does not upload media or include analytics or advertising SDKs. X URL extraction is not included yet.

See [PRIVACY.md](PRIVACY.md). The project is licensed under the [MIT License](LICENSE).
