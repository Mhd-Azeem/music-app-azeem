# AZ Music Replay 3.0 — Cinematic Experience

Open **Listening Statistics → Replay → Play cinematic Replay**. The existing classic summary, poster formats and saved media are still available. Replay uses the device timezone when you select a period. Calendar years and months start at local midnight and end at the next period's midnight. The current year is labeled year to date. **Last 30 days** is a separate calendar-day window including today.

### What the recap measures

- A play is an existing AZ Music play-history event. Track rankings use the app track ID and artist rankings use eligible credits. A collaboration can credit several distinct artists once each per play. Play-start counts power the listening clock and music timeline.
- Listening time measures active playback. Duration is tracked separately from starts and is available only for recorded dates. Existing lifetime duration is retained even when older daily detail is unavailable. Dates with recorded duration and dates with recorded play starts can differ.
- Prior builds capped play history at 5,000 entries and pruned daily listening time after about 60 days. The archive rebuilds from retained records. It creates no cached analytics snapshots and cannot restore previously removed records. An open story and its exports share one frozen in-memory snapshot.
- Language comes from track metadata captured on play events. Percentages use only known records, and unknown records are counted separately.
- The listening personality requires at least 10 starts across three calendar days. The rules prioritize at least half of starts from midnight to 4:59 AM, then at least one third of starts on the top track, then at least one distinct track per two starts. The qualifying rule is shown with the label.
- A recorded play qualifies a day for music streaks. Milestones recognize at least three consecutive recorded days, five distinct tracks or one recorded hour. Only a recorded play can bridge successive streak dates.
- Radio recording starts with this upgrade. It uses the radio player's active-playback time, grouped by station and UTC minute, then displayed in the selected local timezone. It is shown separately from music so overlapping playback cannot inflate a combined total.
- Birthday Replay covers the 12 months before the most recent birthday. February 29 uses February 28 in common years. The month and day are optional, can be deleted in Replay settings, and are excluded from Android cloud backup and device transfer.

### Artwork, playlists and exports

Music stories can be generated offline with cached artwork. Verified artist portrait downloads are optional. Replay playlists use the available top tracks and open in the existing playlist screen. Playlists created offline can contain only locally available tracks. Once created, a repeat save opens the same playlist.

Individual stories export at 1080×1920 PNG. Video export renders the story sequence at 1080×1920 and targets 30 fps, with 15- and 30-second options. Android 10 and newer save videos to MediaStore. Older versions let users share or save the exported file through the system document picker. The classic poster uses its existing save/share flow.

Replay checks the top song and then the top artist's ranked track against the [approved audio catalog](replay-audio-catalog.md). Playback preview and export use only validated copies. The catalog currently contains no entries, so exports are silent. If an approved recording supports analysis, its detected audio onsets drive motion using the player clock. Other visuals use generic motion. Reduced motion disables depth animation and export camera motion.

### Validation

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
./gradlew :app:assembleDebugAndroidTest :app:connectedDebugAndroidTest
```

Device tests cover an additive Room 8 → 9 upgrade, full-size PNG decoding, and silent MP4 decoding for both clip lengths. Run against Android 10 or newer for the MediaStore assertions. Test authorized audio using an explicitly approved catalog entry. Check on-device controls, playback focus, activation, updater, and performance before publishing a stable release.
