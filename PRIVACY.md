# Privacy

Gif2Sticker is designed to keep imported media on the user's device.

## Current implementation
- Media selected through Android's system picker is copied into the app's private internal storage.
- The app does not upload imported files.
- The app does not require an account.
- The app does not include analytics or advertising SDKs.
- The app stores local media filenames, MIME types, paths, and file sizes.

## Planned network features
X post media extraction is not implemented yet. When introduced, it will require network access to retrieve publicly accessible media. The app must disclose network behavior and must not bypass authentication, DRM, or access restrictions.

## Data control
Users can delete imported media from the in-app library. Uninstalling the app removes its private application data under normal Android behavior.

This document describes the current development build and will be updated as features are added.
