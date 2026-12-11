# Allegro Music setup

Install JDK 21 and the Android SDK components in the [build instructions](README.md#build). Open the project root in Android Studio, let Gradle sync, and select universalFossDebug. Use a device or emulator running API 26 or newer.

## Optional services

The FOSS build works without a Firebase project. For Google Cast use :app:assembleUniversalGmsDebug. If adding Firebase, provide an app/google-services.json matching the Allegro application IDs.

The build accepts LASTFM_API_KEY, LASTFM_SECRET and DISCORD_APPLICATION_ID through local.properties. Supply credentials only for integrations that you control. Values packaged into an APK are visible to its recipients. Keep confidential client secrets on a backend. The default build has no bundled provider keys for Apple Music artwork, Tidal canvas or Google token services.

Keep local.properties, google-services.json and signing keys out of version control.

## Tests

    ./gradlew :core:testDebugUnitTest :lyrics:testDebugUnitTest :app:testUniversalFossDebugUnitTest
