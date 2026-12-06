# Gif2Sticker

A minimal, local-first Android app for converting GIFs, videos, images, and public X post media into WhatsApp-ready animated WebP stickers.

## Current build (0.5.1)

- Import images, GIFs, and videos from Android's system picker.
- Paste a public X post URL to resolve and download supported photos, GIFs and videos through the FxTwitter API.
- Encode looping animated WebP from GIF/video frames.
- Normalize output to 512 × 512, use up to the first 10 seconds, preserve GIF frame timing where possible, and adapt frame sampling/quality to target the 500 KB animated sticker limit.
- Keep a permanent on-device sticker library independent of WhatsApp pack limits.
- Share individual WebP files through Android's share sheet.
- Expose the local library through WhatsApp's documented sticker-pack ContentProvider. Once at least three stickers exist, the user can explicitly add the pack to WhatsApp.
- Custom launcher icon and Android splash screen.

## Known limitations

- X downloads depend on the third-party FxTwitter API and publicly accessible post media. X or FxTwitter can change availability. The current downloader takes the first available media item.
- Video frames use a centered square crop; GIF and still-image inputs are fitted within the square canvas. A manual crop/trim timeline editor is not yet included; up to the first 10 seconds are used automatically.
- The app preserves source transparency where the input decoder provides an alpha channel. It does not perform automatic background removal.
- The WhatsApp pack integration exposes up to 30 animated stickers and requires at least 3, in line with WhatsApp's documented pack rules. The local library can contain more.
- Static and animated stickers are exposed as separate WhatsApp packs; they are not mixed in one pack.

## Requirements and references

WhatsApp's published sticker requirements specify 512 × 512 WebP, animated files up to 500 KB, animation duration up to 10 seconds, and frame durations of at least 8 ms. Official packs contain 3–30 stickers and are imported only after explicit user confirmation.

- [WhatsApp Android sticker integration](https://github.com/WhatsApp/stickers/blob/main/Android/README.md)
- [WhatsApp sticker requirements](https://faq.whatsapp.com/1056840314992666/?cms_platform=android&locale=en_US)
- [FxTwitter API specification](https://github.com/FxEmbed/FxEmbed/blob/main/docs/specs/fxtwitter-openapi.json)

## Build

Requirements: JDK 17, Android SDK Platform 35, Android Build Tools 35.0.0, Gradle 8.9.

```bash
gradle testDebugUnitTest
gradle assembleDebug
```

APK: `app/build/outputs/apk/debug/app-debug.apk`.

## GitHub Actions

Every push to `main` and every pull request runs unit tests and builds a debug APK. The APK is retained as a GitHub Actions artifact for 14 days. Pushes to `main` and manual workflow runs also publish a direct development APK under [GitHub Releases](https://github.com/rahilanw4r/gif2sticker/releases). Release publishing runs in a separate, permission-scoped job; pull requests cannot publish releases.

Signed releases require repository Actions secrets: `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, and `ANDROID_KEY_PASSWORD`. Keep the signing keystore backed up securely.

## Privacy

Media and stickers remain in app-private storage. For X downloads, the post ID is sent to FxTwitter and the media is downloaded from the returned media host. See [PRIVACY.md](PRIVACY.md).

## Third-party components

GIF decoding and animated WebP encoding are provided by the libraries listed in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

Licensed under the [MIT License](LICENSE).
