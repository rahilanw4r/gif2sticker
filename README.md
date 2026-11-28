# Gif2Sticker

A minimal, local-first Android app for converting GIFs, videos, images, and public X post media into WhatsApp-ready animated WebP stickers.

## Current build (0.3.0)

- Import images, GIFs, and videos from Android's system picker.
- Paste a public X post URL to resolve and download the first available media item through the FxTwitter API.
- Encode looping animated WebP from GIF/video frames.
- Normalize output to 512 × 512, use the first 10 seconds, and reduce frame count/quality to target the 500 KB animated sticker limit.
- Keep a permanent on-device sticker library independent of WhatsApp pack limits.
- Share individual WebP files through Android's share sheet.
- Expose the local library through WhatsApp's documented sticker-pack ContentProvider. Once at least three stickers exist, the user can explicitly add the pack to WhatsApp.
- Custom launcher icon and Android splash screen.

## Known limitations

- X downloads depend on the third-party FxTwitter API and publicly accessible post media. X or FxTwitter can change availability. The current downloader takes the first available media item.
- Crop is currently a centered square crop. A manual crop/trim timeline editor is not yet included; the first 10 seconds are used automatically.
- The current animation muxer does not preserve source alpha/transparency. Converted frames are opaque; background removal is not implemented.
- The WhatsApp pack integration exposes up to 30 animated stickers and requires at least 3, in line with WhatsApp's documented pack rules. The local library can contain more.
- The current pack is animated-only. Static and animated stickers cannot be mixed in one WhatsApp pack.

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

Every push to `main` and every pull request runs Android CI. The workflow uploads a debug APK ZIP under the run's **Artifacts** section (14-day retention).

Signed releases require repository Actions secrets: `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, and `ANDROID_KEY_PASSWORD`. Keep the signing keystore backed up securely.

## Privacy

Media and stickers remain in app-private storage. For X downloads, the post ID is sent to FxTwitter and the media is downloaded from the returned media host. See [PRIVACY.md](PRIVACY.md).

## Third-party code

The animated WebP muxer is adapted from [b4rtaz/android-webp-encoder](https://github.com/b4rtaz/android-webp-encoder), MIT licensed. See [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

Licensed under the [MIT License](LICENSE).
