# Dual Sight Pro (`pixel-dualsight`)

A concurrent dual-camera (rear + front) photography app for Android built with CameraX, Material 3 dark styling, and real-time split color grading.

## Features
- **Concurrent Dual-Camera Layouts**: PiP Card (draggable with magnetic edge snap, pinch-to-resize, double-tap to swap), Circle Bubble, 70/30 Split, 50/50 Split, Left/Right, and Polaroid Duo with customizable caption and real EXIF optics stamp.
- **Independent Split Color Grading**: Apply separate live looks (`Natural`, `Vivid Pop`, `Golden Hour`, `Cyber Teal`, `Leica Mono`, `Vintage`) to the rear camera, front camera, or both.
- **Capture Modes**: Standard Photo, Freeze Booth (hold main frame and compose the second half), and Burst 4x (2×2 collage grid), plus optional 3x Save (composite + separate rear & front JPEGs).
- **Pro Tools**: Tap-to-focus & per-camera Exposure (EV) slider, rotation-aware electronic horizon spirit level, rule-of-thirds grid, low-overhead live luminance histogram, rear torch & front screen ring-light, cancellable self-timer, and volume-key shutter.
- **Reliable Storage**: Atomic `MediaStore` (`IS_PENDING`) writes with EXIF metadata (`ExifInterface`), quick-review drawer with share/open/delete, and persistent `SharedPreferences` settings.

## Project Structure
- `app/src/main/java/com/pixel11/dualsight/MainActivity.kt` — Activity coordinator, edge-to-edge layout, popovers, and capture UX.
- `app/src/main/java/com/pixel11/dualsight/camera/` — `DualCameraController` and `HardwareProfileDiscovery`.
- `app/src/main/java/com/pixel11/dualsight/imaging/` — `DualPhotoCompositor` (background center-crop compositing and burst grid renderer).
- `app/src/main/java/com/pixel11/dualsight/data/` — `GalleryStore` (MediaStore + EXIF) and `SettingsStore`.
- `app/src/main/java/com/pixel11/dualsight/ui/` — `StageGestureController`, `OverlayViews`, and `DrawableFactory`.
- `app/src/main/java/com/pixel11/dualsight/model/` — Typed enums and immutable capture models.

## Build & Test
```bash
gradle testDebugUnitTest
gradle lintDebug
gradle assembleDebug
```