# Changelog

## 0.6.0
### Added
- **Light & Dark mode** with a persisted theme toggle in **Studio**, **Library**, and **Settings**, synced to Android system bars.
- **Cancel button** in the status banner to cleanly stop running downloads, imports, or sticker conversions (removing partial output files).
- **Single smart WhatsApp pack readiness bar** in **Library** with a `1 · 2 · 3` unlock indicator and live counts on filter pills (`All`, `Animated`, `Static`).
- **Live top bar status** in **Studio** that displays active progress / sticker count and taps straight through to **Library**.
- **Direct Save** (`CreateDocument`) on queued GIFs, videos, images, and generated WebP stickers so originals can be saved to Files / Downloads.
- **Pure-Kotlin ISO BMFF `Mp4Demuxer`** fallback so X GIF MP4s decode and generate thumbnails reliably even when Android's `MediaExtractor` or `MediaMetadataRetriever` fail.
- **Dedicated Settings tab** with a collapsible How to use guide, Buy me a coffee, Telegram community links (`@BootScreenLabs`, `@BootScreenLabsChat`, `@RahilAnw4r`), GitHub Releases share action, and hosted Privacy Policy site (`docs/`).
- Public repository docs: `SECURITY.md`, issue templates, and PR template.

### Improved
- **Faster, smoother animated WebP engine**: adaptive max-5-pass size-ratio encoding (`method = 2`, `minimizeSize = false`, `20 fps` target for video) with bulk YUV plane reads.
- **Fixed laggy/stucky playback**: added `ctts` (v0/v1) composition-time offset parsing and min-PTS normalization in `Mp4Demuxer`, stopped dropping out-of-order B-frames during decode, and fixed loop-end freeze timing.
- **Tighter Studio & Library layouts**: replaced redundant pack cards and large empty gaps with focused, compact sections.
- **Clean folded-sticker launcher and Android 12+ splash icons**.
- **Single APK per release**: updated `android-ci.yml` to publish one non-prerelease `latest` APK (`Gif2Sticker-v<version>.apk`) and its `.sha256`, pruning older APK assets automatically.

### Fixed
- Fixed X GIF downloads by accepting `image/gif` responses, deduplicating overlapping API media entries, following HTTP redirects, and validating across both FxTwitter endpoints before falling back to VXTwitter.
- Fixed `ftyp` HEIC/AVIF MIME detection, switched `StickerContentProvider` to streaming WebP chunk parsing, and replaced deprecated `onActivityResult` with `ActivityResultContracts`.

## 0.5.1
- Fixed Twitter/X GIF downloads by resolving animated `tweet_video` loops instead of static thumbnail JPEGs.
- Added dual API resolution fallback (v2 and v1 status endpoints) with support for `videos`, `all`, and `photos` media arrays.
- Enhanced `AnimatedStickerEngine` video frame decoder with safe timestamp clamping.
- Added single-frame GIF support and 4-tier progressive WebP compression ladder.
- Added unit tests for URL parsing, thumbnail rewriting, and timestamp bounds.

## 0.3.0
- Added animated WebP frame encoding, 512 × 512 normalization, 10-second duration cap, and X post lookup via FxTwitter.
- Added dynamic WhatsApp sticker-pack `ContentProvider` and FileProvider sharing.

## 0.2.0
- Initial native Compose home screen, local media import/library, static WebP export, launcher logo, and splash screen.
