# Changelog

## 0.5.1
- Fixed Twitter/X GIF downloads by resolving animated `tweet_video` loops instead of static thumbnail JPEGs.
- Added dual API resolution fallback (v2 and v1 status endpoints) with support for `videos`, `all`, and `photos` media arrays.
- Enhanced `AnimatedStickerEngine` video frame decoder with safe timestamp clamping to prevent seeking past EOF and crashing.
- Added graceful fallback for videos/GIFs lacking duration metadata headers.
- Added support for single-frame GIFs in `AnimatedStickerEngine` to create valid 2-frame animated WebP stickers.
- Added 4-tier progressive WebP compression ladder (68f, 54f, 40f, 28f) to reliably satisfy WhatsApp's 500 KB limit.
- Added unit tests for URL parsing, thumbnail rewriting, and timestamp bounds.

## 0.3.0
- Added animated WebP frame encoding for GIFs, videos, and still images.
- Added a 512 × 512 normalization pipeline, 10-second duration cap, and iterative compression targeting 500 KB.
- Added X post URL lookup and first-media download using FxTwitter.
- Added a dynamic WhatsApp animated sticker-pack ContentProvider and explicit Add to WhatsApp action (minimum three stickers, up to 30 per pack).
- Fixed FileProvider access to the generated sticker directory.
- Added Internet permission and documented X downloader data handling.
- Added third-party MIT attribution for the animated WebP muxer.

## 0.2.0
- Added native Compose home screen, local media import/library, static WebP export, launcher logo, and splash screen.
