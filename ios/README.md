# AzMusic for iOS

Open `AzMusic.xcodeproj` in Xcode 16 or later. This native SwiftUI app imports audio from Files, stores it in the app's Documents directory, and plays it with AVFoundation. The GitHub workflow builds a simulator app and an unsigned device IPA. The IPA needs signing by an Apple development team before installation on a physical device. The workflow uses a public repository's standard hosted macOS runner and adds no signing credentials.

The current iOS implementation includes Home, Search, Library, favorites, playlists, recents, a compact centered navigation bar, mini player, queue, seek, shuffle, repeat, background audio, lock screen controls, and activation request, sign in, refresh, and sign out. Activation controls online playback with the Android app's seven day verification grace and expiry checks. iOS uses its own device identifier, so an existing Android activation may require an administrator to reset the device binding.

Online catalog discovery, radio, lyrics, replay statistics, admin activation management, and manual download transfer UI are not implemented. No bundled music or external protected stream is used. Import only audio you own or are authorized to use.

The More panel records Replay listening sessions, accepts a user supplied HTTPS download URL with progress and Retry, and shows the playback queue. The Now Playing screen can import a user supplied UTF-8 plain text lyrics file for the current song. Transfers are user initiated. Completed files persist in the library. Incomplete transfers do not resume automatically after app restart.

The catalog search field accepts a user configured HTTPS endpoint returning a JSON array of objects with `id`, `title`, `artist`, and `audioUrl`. Radio accepts a user supplied HTTPS audio URL. Both require active online access. The app does not include a provider endpoint or station directory. The admin activation interface is not available on iOS; approvals and device resets remain server side. The CI workflow runs focused simulator tests for library persistence, Replay totals, URL validation, and activation logout.

The Admin access screen uses the existing activation server login and bearer authorized request endpoints. The password and session token remain in memory and are cleared on sign out or app restart. Server authorization governs every list and decision request. Admin actions require confirmation.

Interrupted transfers persist as failed entries after restart and can be retried by the user. The app restarts the HTTPS transfer from the beginning because the source server may not support range requests. It does not automatically continue or download on Wi-Fi changes.
