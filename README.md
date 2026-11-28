# Gif2Sticker

A minimal, local-first Android app for turning GIFs, videos, images, and public X post media into WhatsApp-ready animated WebP stickers.

## Current build (0.3.0)

- Import images, GIFs, and videos from Android's system picker.
- Paste a public X post URL to resolve and download its first available photo/video/GIF media item through the FxTwitter API.
- Convert GIF/video frames into looping animated WebP.
- Normalize output to 512 × 512, trim to the first 10 seconds, and iteratively reduce frame count and quality to target WhatsApp's 500 KB animated sticker limit.
- Keep a permanent local sticker library separate from WhatsApp sticker packs.
- Share generated WebP files through Android's system share sheet.
- Custom launcher icon and Android splash screen.

## Important current limitations

- The X downloader uses the third-party FxTwitter API. X may change access or FxTwitter may become unavailable; private, deleted, age-restricted, or otherwise inaccessible posts cannot be downloaded. The current UI downloads the first media item found in a post.
- The current crop is a centered square crop. A manual crop/trim timeline editor is not yet included.
- The current WebP muxer used for animation does not preserve the source alpha channel. Frames are currently opaque; transparent sticker cutout/background removal is not implemented.
- WhatsApp's official sticker-pack ContentProvider and in-app “Add to WhatsApp” flow are not yet implemented. The app currently shares individual WebP files using Android's share sheet.
- The app stores media and stickers locally. When using X download, the post URL is sent to FxTwitter and the selected media URL is downloaded from its media host. No app account or cloud library is used.

## WhatsApp requirements

WhatsApp's sticker documentation specifies 512 × 512 WebP stickers, animated sticker files no larger than 500 KB, animation duration no longer than 10 seconds, and frame durations of at least 8 ms. Official packs must contain only static or only animated stickers, with 3–30 stickers per pack. The official Android integration is a ContentProvider and explicit user confirmation inside WhatsApp.

References:
- [WhatsApp Android sticker app integration](https://github.com/WhatsApp/stickers/blob/main/Android/README.md)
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

Every push to `main` and every pull request runs Android CI. The workflow uploads the debug APK ZIP under the run's **Artifacts** section (14-day retention).

Signed releases require repository Actions secrets:
- `ANDROID_KEYSTORE_BASE64`
- `ANDROID_KEYSTORE_PASSWORD`
- `ANDROID_KEY_ALIAS`
- `ANDROID_KEY_PASSWORD`

Keep the signing keystore backed up securely. Never commit it or share its passwords.

## Privacy

Source media and converted stickers remain in app-private storage. X URL lookup uses FxTwitter's public API and downloads media from the returned CDN URL. See [PRIVACY.md](PRIVACY.md).

## Third-party code

The animated WebP muxer is adapted from [b4rtaz/android-webp-encoder](https://github.com/b4rtaz/android-webp-encoder), MIT licensed. See [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

Licensed under the [MIT License](LICENSE).
