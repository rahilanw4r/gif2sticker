# Privacy

Gif2Sticker is designed for local media processing.

## Local files
- Imported media and converted stickers are stored in the app's private internal storage.
- The app does not require an account.
- The app does not include advertising or analytics SDKs.
- Local media is not uploaded to a Gif2Sticker-operated server.

## X post downloader
When you paste an X post URL:
- The post ID is requested from the public FxTwitter API at `api.fxtwitter.com`.
- The app downloads the media URL returned by that service directly to your device.
- The third-party API and media host receive the network request and may process standard connection metadata such as IP address and user-agent.
- The app currently downloads the first media item it can resolve from the post.

FxTwitter is a third-party service and is not operated by Gif2Sticker. Its availability, policies, and API behavior may change. Do not use the downloader to violate copyright, privacy, or platform terms.

## Permissions
- Internet: required only for public X post lookup and media download.
- Media access: the Android system picker grants access only to media the user selects.

## Data deletion
Delete imported items or stickers in the app to remove their local files. Uninstalling the app removes its private app data.

