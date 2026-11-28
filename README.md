# Gif2Sticker

An Android application project for turning GIFs and short videos into animated WhatsApp stickers.

> **Status: Early development.** The Android foundation and local media library are implemented. Animated WebP conversion, X post extraction, editing tools, and WhatsApp sticker-pack integration are not implemented yet.

## Current functionality

- Native Android app built with Kotlin and Jetpack Compose.
- Import images and videos through Android's system file picker.
- Copy imported media into app-private storage.
- Persist a local media library across app restarts.
- Share imported media through Android's share sheet.
- Delete imported media from the local library.
- Automated debug APK builds through GitHub Actions.

## Planned features

- Public X post URL media extraction, subject to platform access and availability.
- GIF and video trimming, cropping, and preview.
- Animated WebP sticker conversion and size optimization.
- Permanent sticker library with search and organization.
- WhatsApp-compatible sticker packs using the official integration.
- Individual sticker sharing where supported by Android and WhatsApp.

The local media library is not yet a converted-sticker library. Do not treat the current build as a completed sticker converter.

## Technology

- Kotlin and Jetpack Compose
- Android SDK 35, minimum SDK 24
- Gradle Kotlin DSL
- GitHub Actions for CI and APK artifacts

## Build locally

Requirements: JDK 17, Android SDK Platform 35, Android Build Tools 35.0.0, and Gradle 8.9.

```bash
gradle testDebugUnitTest
gradle assembleDebug
```

Debug APK output:

`app/build/outputs/apk/debug/app-debug.apk`

The debug build uses a separate application ID suffix (`.debug`) so it can coexist with a release installation.

## Download a debug APK

1. Open the repository's [Actions](https://github.com/rahilanw4r/gif2sticker/actions) page.
2. Select the latest successful **Android CI** run.
3. Download the `Gif2Sticker-debug` artifact.
4. Extract the ZIP and install the APK on an Android device.

## GitHub Actions release signing

The release workflow runs when a tag matching `v*` is pushed or when manually dispatched. It requires a signing keystore stored in GitHub Actions Secrets.

Create a dedicated release keystore and keep a secure offline backup. Never commit the keystore or its passwords.

Add these repository secrets under **Settings → Secrets and variables → Actions**:

- `ANDROID_KEYSTORE_BASE64` — Base64-encoded keystore file.
- `ANDROID_KEYSTORE_PASSWORD` — keystore password.
- `ANDROID_KEY_ALIAS` — key alias.
- `ANDROID_KEY_PASSWORD` — key password.

On a trusted computer, encode the keystore as a single-line Base64 value, for example:

```bash
base64 -w 0 release-key.jks
```

Copy the output directly into the `ANDROID_KEYSTORE_BASE64` secret. Do not paste it into source code, issues, or chat.

After configuring all four secrets, create and push a version tag:

```bash
git tag v0.1.0
git push origin v0.1.0
```

The workflow builds and verifies a signed release APK, calculates its SHA-256 checksum, and publishes both to a GitHub Release. Preserve the same keystore for every future update; changing signing keys prevents normal in-place updates for existing installs.

## Privacy

Imported media is copied into the app's private internal storage. The current app does not upload media, require an account, or include analytics or advertising SDKs. X URL extraction is not implemented and will require network access when added.

See [PRIVACY.md](PRIVACY.md).

## WhatsApp integration note

WhatsApp controls how stickers are added to its collection. Third-party apps cannot silently write arbitrary individual stickers into WhatsApp's private sticker library. The project will use supported sharing mechanisms and the [official WhatsApp sticker sample](https://github.com/WhatsApp/stickers).

## Responsible use

Only download, convert, and share media that you have the right to use. Respect creator rights and platform terms. Extraction will not bypass authentication, DRM, or access restrictions.

WhatsApp and X are trademarks of their respective owners. Gif2Sticker is an independent project and is not affiliated with or endorsed by them.

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md). The project is licensed under the [MIT License](LICENSE).
