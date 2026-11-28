# Gif2Sticker

Turn GIFs and short videos into animated stickers for WhatsApp.

Gif2Sticker is an Android-first project focused on making it easy to bring animations from X posts or local media into WhatsApp. The goal is a simple workflow: import, edit, convert, preview, and share or add the result to WhatsApp.

> **Project status: Early development / planning.** The application is not ready to install yet. Features below describe the intended roadmap, not functionality that is already available.

## Planned features

- Import media from your device (GIF and supported video formats).
- Paste a public X post URL and extract its available media.
- Convert animations to animated WebP.
- Crop and trim animations before conversion.
- Compress output to meet WhatsApp sticker constraints.
- Preview the result before exporting.
- Keep a local library of converted stickers.
- Share individual sticker files through Android's share sheet where supported.
- Create and maintain a WhatsApp sticker pack using WhatsApp's official sticker integration.

## How it is intended to work

1. Import a GIF/video or paste an X post URL.
2. Select the animation and adjust crop or duration.
3. Convert and optimize it as an animated WebP sticker.
4. Preview the result.
5. Share the sticker or add it through a WhatsApp-compatible sticker pack flow.

**Important:** WhatsApp controls how stickers are imported into its collection. A third-party app cannot silently write arbitrary individual stickers into WhatsApp's private sticker library. The app will use supported Android sharing and WhatsApp sticker-pack integration paths; availability can vary by WhatsApp version and device.

## Sticker format

The app will target WhatsApp's published sticker requirements. These requirements can change, so implementation will validate against the current official documentation rather than relying on hard-coded assumptions.

- Sticker canvas: 512 × 512 pixels.
- Animated sticker format: WebP.
- Animated sticker file-size target: no more than 500 KB.
- Animation duration target: no more than 10 seconds.
- WhatsApp sticker packs: 3–30 stickers per pack.

See the [WhatsApp Stickers repository](https://github.com/WhatsApp/stickers) for the official sample implementation and integration guidance.

## Planned technology

- **Kotlin** — Android application development.
- **Jetpack Compose** — user interface.
- **Room** — local sticker library and metadata.
- **FFmpeg / Android media APIs** — media processing, subject to licensing and Android compatibility review.
- **Animated WebP encoding** — sticker output.
- **GitHub Actions** — automated Android builds and release APK artifacts.

The final dependency choices will be documented as implementation progresses.

## Building

The Android project and Gradle build instructions will be added as the application scaffold is implemented. At this planning stage, there is no installable APK.

## Privacy

The intended design is local-first:

- Imported media and converted stickers should remain on the device by default.
- No account or cloud storage should be required for core conversion.
- X URL extraction may contact X or media-hosting infrastructure to retrieve publicly accessible media.
- The app should clearly explain any network requests and request only the permissions it needs.

## Copyright and responsible use

Only download, convert, and share media that you have the right to use. Respect the original creator's rights and the terms of the platforms where content is hosted. X media extraction will be limited to publicly accessible content and may not work for protected, deleted, age-restricted, or otherwise inaccessible posts.

WhatsApp is a trademark of WhatsApp LLC. X is a trademark of X Corp. Gif2Sticker is an independent project and is not affiliated with, endorsed by, or sponsored by either company.

## Contributing

Contributions, bug reports, and feature suggestions are welcome. Please open an issue before starting substantial changes so the proposed approach can be discussed.

## License

This project is licensed under the [MIT License](LICENSE).
