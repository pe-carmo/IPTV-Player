# IPTV Player

A simple Android IPTV app to stream live TV channels.

## Features
- **M3U & Xtream Codes support** (including automatic Xtream credential extraction from M3U URLs)
- **Multiple playlists** with local **Room** persistence, 15-day cache TTL, offline fallback, and streaming M3U parsing for large playlists
- **Category browsing & relevance-ranked fuzzy search** across both categories and all channels
- **Resilient live playback** with tuned live buffering, behind-live-window recovery, Xtream `.ts`/`.m3u8` auto-detection and automatic fallback, immediate connection cleanup for single-session providers, seamless screen rotation, and rotation lock
- **Cached channel logos** via Coil (memory + disk cache)

## Future Enhancements
- [x] Favorites and recently watched channels
- [x] Player UX polish (aspect ratio toggle, channel zapping, audio/subtitle track picker, PiP)
- [x] VOD & Series support
- [ ] EPG (Electronic Program Guide) support
- [x] Android TV / Chromecast D-pad remote support
- [ ] Google Cast support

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
