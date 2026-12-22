# Changelog

## 0.6.0
- Fixed X GIF downloads by accepting `image/gif` responses, deduplicating overlapping API media entries, following HTTP redirects, and validating across both FxTwitter endpoints before falling back to VXTwitter.
- Added a pure-Kotlin ISO BMFF `Mp4Demuxer` fallback so X GIF MP4s decode and generate thumbnails reliably even when Android's `MediaExtractor` or `MediaMetadataRetriever` fail on specific devices.
- Improved animated WebP smoothness with delta compression (`minimizeSize`), `method = 4`, 24 fps target sampling, timestamp sorting, and gentler adaptive frame budgets to keep motion fluid within WhatsApp's 500 KB limit.
- Added direct **Save** (`CreateDocument`) support on queued GIFs/videos/images and generated WebP stickers so originals can be saved straight to Files/Downloads.
- Redesigned the UI with a graphite dark theme, custom vector icons, floating pill bottom navigation (**Studio**, **Library**, **Settings**), a pinned **Add to WhatsApp** pack CTA at the top of **Library**, a 2-column visual sticker grid, and a sticker preview inspector with Checker/Dark/Light backdrops.
- Replaced the launcher and Android 12+ splash icons with a clean, properly padded folded-sticker vector mark.
- Added a dedicated **Settings** tab with a collapsible How to use guide, Buy me a coffee, Telegram community links (`@BootScreenLabs`, `@BootScreenLabsChat`, `@RahilAnw4r`), GitHub Releases share action, and hosted Privacy Policy page (`docs/`).
- Modularized the codebase (`data/`, `ui/`, `ui/theme/`), fixed `ftyp` HEIC/AVIF MIME detection, switched `StickerContentProvider` to streaming WebP chunk parsing, and replaced deprecated `onActivityResult` with `ActivityResultContracts`.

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
