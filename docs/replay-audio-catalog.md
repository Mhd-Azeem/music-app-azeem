# Replay soundtrack catalog

AzMusic uses the listening history to identify the ranked recording. The streaming catalog supplies track metadata. The separately curated `app/src/main/assets/replay_audio_catalog.json` supplies the exportable audio.

Each entry is keyed by the exact AzMusic track ID, including its source prefix. Its value has a lowercase hexadecimal `sha256` and an optional public HTTPS `url` for the exact authorized audio file. Add entries only when the provider or rights holder permits clipping the recording into a shareable video. No entries are bundled until such a source is approved. Keep credentials and private license documents out of the asset.

Replay can reuse a matching in-app download when its bytes match the approved digest. Omit the URL for approvals limited to an exact in-app download. Other tracks remain available for normal playback, and Replay can export photos and silent videos.
