# LordOfTheEPGs

A guide-first IPTV player for Google TV, Android TV and Fire OS (Fire TV sticks running Fire OS).
Open source under GPL-3.0.

- The TV Guide is the home screen, built for the remote.
- Works from raw provider playlists: Xtream Codes login, or M3U playlist with XMLTV EPG.
- EPG Wizard cleans up the lineup and matches guide data on the device.
- Live TV and Catch-up, with honest gaps when listings are missing.

**Status:** M0 (foundations). The app shows the TV Guide on a synthetic fixture lineup. No real
playlists or playback yet.

## Build

```
./gradlew -PjvmOnly=true :core:model:test :core:testing:test   # core logic, no Android SDK needed
./gradlew assembleDebug                                         # APK in app/build/outputs/apk/debug
```

Install on a TV box with `adb install app/build/outputs/apk/debug/app-debug.apk`, or download the
APK from the latest CI run.

## Contributing

Working rules, module layout and acceptance-test naming: `CONTRIBUTING.md`.
