# Security Policy

## Supported Versions

Only the latest release on the `main` branch receives security updates.

| Version | Supported |
| ------- | --------- |
| `0.6.x` | Yes       |
| `< 0.6` | No        |

## Reporting a Vulnerability

If you discover a security issue in Gif2Sticker (for example, path traversal, unsafe intent/ContentProvider exposure, or unexpected network behavior), please **do not** open a public issue with exploit details.

Instead, report it privately via one of the following:

- **GitHub Security Advisories:** Use the **Report a vulnerability** button under the repository's **Security** tab (preferred).
- **Telegram:** Message [@RahilAnw4r](https://t.me/RahilAnw4r) directly.

Please include:
1. A short description of the issue and its impact.
2. Steps to reproduce (or a minimal proof of concept).
3. Your Android version and Gif2Sticker version.

You can expect an acknowledgment as soon as possible and a fix released promptly once confirmed.

## Scope & Privacy

- Gif2Sticker is a local-first Android app with no developer-operated backend.
- X link resolution uses third-party public APIs (`api.fxtwitter.com` / `api.vxtwitter.com`). Issues specific to those services should be reported to their respective maintainers.
- Official APKs are published exclusively on [GitHub Releases](https://github.com/rahilanw4r/gif2sticker/releases). Always verify checksums (`.sha256`) if installing manually.
