# IPTV Player

A simple Android IPTV app to stream live TV channels.

## Features
- **M3U & Xtream Codes support** (Live TV, VOD Movies, and Series/Episodes)
- **Multiple playlists** with local Room persistence and playback resume
- **Favorites, Recently Watched, & Fuzzy Search** across categories and channels
- **In-player controls** including Channels List overlay, aspect ratio toggle, audio/subtitle track picker, and Picture-in-Picture (PiP)
- **Android TV / Chromecast D-pad remote** & **Google Cast** support

## Future Enhancements
- [x] Favorites and recently watched channels
- [x] Player UX polish (aspect ratio toggle, channel zapping, audio/subtitle track picker, PiP)
- [x] VOD & Series support
- [x] EPG (Electronic Program Guide) support
- [x] Android TV / Chromecast D-pad remote support
- [x] Google Cast support

## Tech Stack
- Kotlin 2.0 + Coroutines & Flow
- Jetpack Compose + Material 3
- AndroidX Lifecycle ViewModel
- AndroidX Room + KSP
- AndroidX Media3 (ExoPlayer, HLS, OkHttp DataSource)
- Retrofit 2 + Gson + OkHttp
- Coil
- ktlint + JUnit 4 + Robolectric + GitHub Actions CI

## Requirements
- JDK 21 (Gradle Wrapper 8.13)
- `compileSdk` 36, `targetSdk` 36, `minSdk` 26

## Building & Testing
```bash
# Lint, run unit & Room database tests, and assemble debug APK
./gradlew ktlintCheck testDebugUnitTest assembleDebug
```

## License
This project is for educational purposes. Ensure you have rights to any IPTV content you stream.
