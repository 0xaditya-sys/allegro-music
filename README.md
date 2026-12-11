# Allegro Music

An independent Android fork of [Echo Music](https://github.com/EchoMusicApp/Echo-Music/tree/1be767ce012f9d166781c2588d337c43dc2604d8) for Android 8.0 and later. The source includes local playback, library management, online providers, synchronized lyrics, listening rooms, audio effects, widgets, and device handoff.

## Build

Use JDK 21, Android SDK Platform 37.0, Build Tools 36.0.0 and NDK 28.2.13676358. Set ANDROID_HOME or sdk.dir in local.properties.

    ./gradlew :app:assembleUniversalFossDebug

On Windows, use gradlew.bat in place of ./gradlew. Find the APK under app/build/outputs/apk/. The [Android workflow](https://github.com/0xaditya-sys/allegro-music/actions/workflows/android.yml) builds the same debug variant. Each clean runner generates a temporary signing key.

## Fork changes · 12 December 2026

Allegro has a new launcher, Android application ID (io.github.adityasys.allegromusic, with .debug for debug builds), shortcut and widget actions, project links, and release feed. The Kotlin namespace and native interfaces retain their upstream names for compatibility.

The default build omits upstream Firebase configuration and bundled service credentials. Some online integrations need separate authorization and may be unavailable. See [setup](SETUP.md). This project is independent of Echo Music and third-party services.

## Licence

The fork is distributed under [GPLv3](LICENSE). Original copyright notices and third-party licences apply. Music and third-party service access require their own permissions.

## Special Thanks

| Project                                                                                                                   | Description                                         |
| :------------------------------------------------------------------------------------------------------------------------ | :-------------------------------------------------- |
| **[Echo Music](https://github.com/EchoMusicApp/Echo-Music)** | Android source, Compose screens, player, audio processing, integrations, translations, and assets adapted directly from v1.4.11. |
| **[Metrolist](https://github.com/MetrolistGroup/Metrolist)**                                                                | Foundational inspiration and architecture reference |
| **[Vivi Music](https://github.com/vivizzz007/vivi-music)**                                                                | Spotify authentication architecture, nuance recovery mechanism, and token implementation |
| **[ArchiveTune](https://github.com/koiverse/ArchiveTune)**                                                                | Material You UI inspiration                         |
| **[Better Lyrics](https://better-lyrics.boidu.dev/)**                                                                     | Lyrics enhancement and synchronization              |
| **[SimpMusic](https://github.com/maxrave-dev/SimpMusic)**                                                                 | Lyrics implementation reference                     |
| **[Music Recognizer](https://github.com/aleksey-saenko/MusicRecognizer)**                                                 | Audio recognition (Echo Find)                       |
| **[BravePipe](https://github.com/bravepipeproject/BravePipe)**                                                            | Decryption handling and backup playback engine      |
