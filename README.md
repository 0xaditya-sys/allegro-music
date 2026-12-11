# Allegro Music

An Android music player maintained by [@0xaditya-sys](https://github.com/0xaditya-sys).

Play music from your device, organize playlists, follow word-by-word lyrics and fine-tune the sound with the equalizer. Allegro also supports listening rooms, crossfade, home-screen widgets and playback handoff.

## Install on Android

Allegro Music runs on Android 8.0 and later. Open the [Android builds](https://github.com/0xaditya-sys/allegro-music/actions/workflows/android.yml), select a successful run and download **Allegro-Music-universal-debug**. Extract the ZIP and open the APK on your device.

GitHub signs each clean debug build with a temporary key. Installing an update over an existing copy requires a matching signing key.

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
