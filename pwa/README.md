# AZ Music PWA

This is the installable browser version of AZ Music. It is a static site and can be hosted under
`/pwa/` on GitHub Pages or any HTTPS static host. Serve it over HTTPS (or `localhost`) so that
service workers and installation are enabled.

## Included

- Song search and streaming through the same JioSaavn API deployment used by the Android app.
- Sri Lankan FM streams from the Android radio station catalog.
- Persistent favorites, recently played songs, playlists, and browser-local listening Replay.
- Responsive mobile and desktop AZ Music layouts with the Android app’s navy and electric-blue
  theme, persistent mini-player, and browser lock-screen/media
  controls where the browser supports the Media Session API.
- Offline app shell caching and install prompts. Music search and streams still need a connection.

The default API endpoint matches the Android build. Use the AZ profile button inside the app to set
a different API base URL if needed. A custom endpoint must allow CORS requests from the site's host.

## Browser limits

Browser storage is separate from Android app storage and is not synchronized between devices.
The web platform does not provide the Android app's MediaStore library scan, platform equalizer,
or native background-download manager. Station streams and audio may be unavailable in browsers
that block a provider's format or cross-origin playback.
