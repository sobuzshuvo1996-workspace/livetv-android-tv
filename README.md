# Amar Live TV – Android TV app

Lightweight live TV player for Android TV boxes (e.g. Micom), built with Kotlin, Jetpack Compose and AndroidX Media3 (ExoPlayer). Made for a plain D‑pad remote.

## Get the APK
Every push to `main` builds a signed APK automatically (GitHub Actions). Download it from the **Releases** page of this repository.

## Install on the TV box over Wi‑Fi (ADB)
1. On the TV box: Settings → Device Preferences → About → click **Build** 7 times → Developer options → turn on **USB debugging** / **Network debugging (ADB)**. Note the box's IP (Settings → Network).
2. On your PC (with Android platform-tools installed):
```
adb connect 192.168.0.105:5555
adb devices
adb install -r LiveTV-v1.0.X.apk
```
(replace the IP and file name). Accept the "Allow USB debugging" prompt on the TV the first time.

No PC? Put the APK on a USB stick and open it with a file manager on the box (allow "Install unknown apps").

## Remote control
| Key | Action |
|---|---|
| ◀ / ▶ (also ▲ / ▼, CH− / CH+) | Previous / next channel |
| OK | Channel list + categories over the video |
| Hold OK, MENU or INFO | Favorites, stream info, video quality, screen fit |
| 0–9 | Type a channel number |
| BACK | Close panel; twice in player = channel grid; twice on home = exit |

Phone: tap = channel list, tap right side = info, swipe up/down = change channel.

## Features
- Media3/ExoPlayer tuned for live HLS/DASH: fast start, adaptive bitrate, OkHttp connection reuse, auto-reconnect when the internet drops.
- Dead links are detected in the background and hidden, so you don't land on channels that only spin.
- Favorites, Recent, Search, channel-number jump, quality modes (Auto / Best / Data saver), screen fit (Fit / Stretch / Zoom), opens the last channel on start.

## Playlists
Settings → paste one or more M3U/M3U8 links (separate with a space) → Save & Reload. Quick presets for the public iptv-org Bangladesh/India/Sports/News lists are included. Channels are sorted into All, Bangladeshi, Indian, Sports, News and Entertainment automatically. A JSON list (`[{"name","url","logo","group","country"}]`) also works. With no link, a built-in list of public test streams is used.

## Build it yourself
- Android Studio (Ladybug or newer): File → Open → this folder → Build → Build APK(s).
- Command line (JDK 17 + Android SDK): `gradle assembleRelease` → `app/build/outputs/apk/release/app-release.apk`.

---
Designed & developed by **Sobuz Islam Shuvo** · © 2026
