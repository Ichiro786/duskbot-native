# DuskBot Native

An unofficial Kotlin and Jetpack Compose Android client for [dusk bot](https://github.com/DuskBotAI/duskbot). It pairs with a compatible DuskBot workspace; the desktop app, server, and original React/Capacitor client are not included.

## Build

Use JDK 21 and Android SDK platform 36, then run:

```sh
./gradlew :app:assembleDebug :protocol:test :app:testDebugUnitTest :app:lintDebug
```

The debug APK is at `app/build/outputs/apk/debug/app-debug.apk`. It keeps the same `bot.dusk.nativeapp.debug` application ID and intentionally public **debug-only** keystore as the fork's test APKs. CI version codes start above the fork's builds so compatible debug builds can update in place. Do not use the debug key for public production releases or distribute a private signing key.

The original monorepo provides the real server-backed emulator fixture and TypeScript vector and art regeneration tools. Those scripts are kept as reference; run the full interop/emulator workflow from the [source fork](https://github.com/Ichiro786/duskbot/tree/7ea3d7dcbce7c487c3d37806ff6052e236314099), not as standalone tests. An app-only APK does not replace the server.

## Provenance and license

Imported from [Ichiro786/duskbot PR #1](https://github.com/Ichiro786/duskbot/pull/1), code at [71ac470](https://github.com/Ichiro786/duskbot/commit/71ac4703675efe6bedec20d87bf5f1f643675e24), screenshots at [7ea3d7d](https://github.com/Ichiro786/duskbot/commit/7ea3d7dcbce7c487c3d37806ff6052e236314099). Original history remains in the fork. See the [native changelog](docs/native-android/CHANGELOG.md) and [architecture](docs/native-android/ARCHITECTURE.md).

The imported work carries the [PolyForm Noncommercial 1.0.0 license and required notice](LICENSE). See also the app's [third-party notices](app/src/main/assets/licenses/third-party.txt).
