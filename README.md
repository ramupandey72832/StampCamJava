# StampCam (Java Android App)

A complete Android camera app written in **Java** using **CameraX 1.6.0** (`camera-core`, `camera-camera2`, `camera-lifecycle`, `camera-video`, `camera-view`, `camera-effects`) and **Material 3**.

## Features
- **Video Recording & Photo Capture**: Switch seamlessly between `VIDEO` and `PHOTO` modes, saving directly to `Movies/StampCam` and `Pictures/StampCam` via `MediaStore`.
- **Camera Switching**: Toggle between Front and Back cameras.
- **Configurable Video Parameters**:
  - **Resolution**: `SD (480p)`, `HD (720p)`, `FHD (1080p)`, `QHD (2K)`, `UHD (4K)`
  - **Frame Rate (FPS)**: `Auto`, `24 fps`, `30 fps`, `60 fps`
  - **Codec**: `H.264 (AVC)`, `H.265 (HEVC)`, `Auto`
  - **Bitrate**: `Auto`, `2 Mbps`, `5 Mbps`, `10 Mbps`, `20 Mbps`, `50 Mbps`
  - **Orientation**: `Auto (Sensor)`, `Portrait`, `Landscape`
- **Countdown Timer**: `Off`, `3s`, `5s`, `10s` with on-screen countdown and cancel button.
- **Live & Baked-In Video/Photo Stamp**:
  - **GPS Coordinates & Location Address**: Live `LocationManager` + `Geocoder` reverse-geocoding.
  - **Date & Time**: Multiple format presets (`yyyy-MM-dd HH:mm:ss`, `dd/MM/yyyy hh:mm a`, `EEE, MMM dd yyyy HH:mm:ss`).
  - **Custom Text**: Add any short note/tag.
  - **Stamp Styling**: Font size slider (`12sp`–`36sp`), font color swatches (`White`, `Yellow`, `Cyan`, `Green`, `Orange`, `Red`), text style (`Normal`, `Bold`, `Italic`, `Bold Italic`), font family (`Sans Serif`, `Monospace`, `Serif`), position (`Bottom Left`, `Bottom Right`, `Top Left`, `Top Right`), and optional semi-transparent backdrop.

## Opening in Android Studio
1. Extract `StampCamJava.zip`.
2. Open **Android Studio** -> **Open** -> select the `StampCamJava` folder.
3. Let Gradle sync (requires JDK 17 and Android SDK 35).
4. Run on a physical Android device (API 24+) to test camera, GPS, and hardware video encoders.
