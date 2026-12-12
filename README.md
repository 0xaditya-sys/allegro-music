# Allegro Music

An Android music player maintained by [@0xaditya-sys](https://github.com/0xaditya-sys).

**[Download the Android APK · v1.6.0](https://github.com/0xaditya-sys/allegro-music/releases/download/v1.6.0/Allegro-Music-1.6.0-debug.apk)** · [Release notes](https://github.com/0xaditya-sys/allegro-music/releases/tag/v1.6.0)

Play music from your device, organize playlists, follow word-by-word lyrics and fine-tune the sound with the equalizer. Allegro also supports listening rooms, crossfade, home-screen widgets and playback handoff.

## Explore Allegro

Tap **Explore Allegro** on Home or the spark icon in Library. These features use your on-device catalog and listening history. Playback still needs access to the original songs.

| Mode | How to use it |
| --- | --- |
| Blend | Choose up to four playlists, groups or languages. Adjust weights, artist spacing, familiarity and tempo when BPM measurements exist. Save a blend to reuse it. Discovery favors tracks in your catalog with no recorded plays. Language hints come from metadata and writing systems and may be incomplete. |
| Pulse | Open **Pulse visualizer** in the player menu. Switch between spectrum bars and a ring, adjust intensity, enable the black OLED background or tap the artwork to hide controls. Uses decoded PCM audio while visible. Casting, offload and direct USB output can bypass that audio path. |
| Rewind | Pick a month, revisit this date in earlier years or rediscover favorites untouched for 60 days. Use the plus button to add a private note. Notes are stored separately from history. Clear the note and save to delete it. |
| Rush | Hear a one, three or five second clip, then choose the song. A round uses up to ten distinct titles. Your best score stays on this device. |
| Journey | Pick 1–360 minutes. Allegro first tries whole songs and can trim the final song to fit. Duration is an estimate at normal speed with no buffering or pauses. |
| DNA | Review and optionally send a code representing up to 20 top artists. Paste a friend's code to see the overlap and play shared artists. Fingerprints can be matched against known artist names. |
| Flashback | Try “last Friday night”, “yesterday morning”, a month and year, or an artist plus words from your notes. Search uses local history and English time expressions. |
| Surprise | Listen without seeing the title or cover, then like or pass to reveal the song. Tracks with fewer plays come first. |

Rush and Surprise temporarily play clips on this device. Android media notifications may reveal track details. Leaving the game restores the previous queue unless you started other playback.

## Moments and Director

Open **Moments & Director** from either player menu while a song is playing on this device.

- In **Capture**, drag the handles or tap **Set start** and **Set end** at the playhead. A section must last at least one second. **Loop selection** continues when you close the panel. Reopen it and tap **Stop loop** to finish.
- Name the section and its collection, then tap **Save Moment**. Open **Library → Moments** to play individual sections or a whole collection. Use the arrows to rearrange it and the pencil to rename a Moment or change its collection.
- **Share** sends the title and time range. YouTube tracks include a link to the start time. Local tracks share text only. No audio is copied.
- In **Director**, set the playback range to skip the intro or outro. Choose how many times to play a section in total, select a saved Moment or adjust the handles, and pick a song-specific EQ preset. Tap **Save Director**. **Reset** restores ordinary playback and the global EQ without deleting saved Moments.

Moments and Director settings live on this device. Playback needs access to the original track. A temporary loop takes priority over a queued Moment, and a queued Moment takes priority over Director timing. Start the full song to hear its arrangement. Timing controls are for seekable music on this device and are suspended during casting and listening rooms.

## Install on Android

On Android 8.0 or later, [download Allegro-Music-1.6.0-debug.apk](https://github.com/0xaditya-sys/allegro-music/releases/download/v1.6.0/Allegro-Music-1.6.0-debug.apk) and open the file to install Allegro Music.

This universal debug build uses a temporary GitHub Actions signing key. Android requires matching keys for an in-place update. Back up your data before uninstalling a copy signed with a different key.

## Build from source

Use JDK 21, Android SDK Platform 37.0, Build Tools 36.0.0 and NDK 28.2.13676358. Set `ANDROID_HOME` or add `sdk.dir` to `local.properties`.

```sh
./gradlew :app:assembleUniversalFossDebug
```

On Windows, use `gradlew.bat`. Gradle writes the APK to `app/build/outputs/apk/universalFoss/debug/`. Some services require separate authorization. See [setup and tests](SETUP.md).

[Report an issue](https://github.com/0xaditya-sys/allegro-music/issues)

## Licence and modifications

Allegro Music is distributed under the [GNU General Public License v3](LICENSE), without warranty. Original copyright notices and third-party licences apply.

Modified by the Allegro Music project on 12 December 2026. Changes include a separate Android application ID, launcher artwork, project links, update feed, localized labels, widget actions, build configuration and onboarding. The Android code and assets are adapted from Echo Music v1.4.11.

## Special Thanks

| Project | Contribution |
| --- | --- |
| **[Echo Music](https://github.com/EchoMusicApp/Echo-Music/tree/1be767ce012f9d166781c2588d337c43dc2604d8)** | Android source, Compose screens, player, audio processing, integrations, translations, and assets adapted directly from v1.4.11. |
| **[Metrolist](https://github.com/MetrolistGroup/Metrolist)** | Foundational inspiration and architecture reference |
| **[Vivi Music](https://github.com/vivizzz007/vivi-music)** | Spotify authentication architecture, nuance recovery mechanism, and token implementation |
| **[ArchiveTune](https://github.com/koiverse/ArchiveTune)** | Material You UI inspiration |
| **[Better Lyrics](https://better-lyrics.boidu.dev/)** | Lyrics enhancement and synchronization |
| **[SimpMusic](https://github.com/maxrave-dev/SimpMusic)** | Lyrics implementation reference |
| **[Music Recognizer](https://github.com/aleksey-saenko/MusicRecognizer)** | Audio recognition (Echo Find) |
| **[BravePipe](https://github.com/bravepipeproject/BravePipe)** | Decryption handling and backup playback engine |
