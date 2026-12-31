# VisionLab — Universal Computer Vision Android App

VisionLab is a native **Kotlin + Jetpack Compose + Material 3** Android workbench for learning, experimenting with, and deploying computer vision pipelines.

## Architecture

VisionLab separates responsibilities cleanly into pluggable layers:

```
app/src/main/java/com/example/
├── core/                  # Manual DI container, App Check init, permissions, Bitmap utilities
├── data/
│   ├── local/             # Room database (AnalysisEntity, DAO, Repository) & DataStore settings
│   └── security/          # Android Keystore AES-256-GCM encrypted BiometricVault
├── domain/
│   ├── interfaces/        # Swappable engine interfaces (ImageProcessor, ObjectDetector, etc.)
│   └── model/             # Domain output models, UI states, model specs & download states
├── vision/
│   ├── processing/        # OpenCV-compatible Kotlin pixel kernel engine (all 8 Module C ops)
│   ├── tracking/          # SORT-inspired multi-object tracker (IoU + velocity centroid)
│   ├── mlkit/             # On-device ML Kit engines (Labeling, Detection, Face, OCR, Pose, Segmentation)
│   ├── models/            # ModelRegistry, automatic HTTPS downloader, TFL3 validator, OpenDocument importer
│   └── ai/                # Firebase AI Logic Gemini Vision repository (streaming + failover)
└── ui/
    ├── theme/             # Precision Optical Lab dark/light M3 theme & bundled fonts
    ├── components/        # Reusable telemetry badges, overlays, split slider, pickers
    ├── navigation/        # Compose Navigation routes & top-level bar
    └── screens/           # Modules A–N
```

## Implemented Modules (A–N)

| Module | Screen | Engine / Backend |
|---|---|---|
| A | Home Dashboard | Live Room KPIs, optical hero banner, camera status, live model download banner, module launcher |
| B | Live Camera | CameraX 1.5 Preview, ImageAnalysis, VideoCapture, front/rear lens, FPS HUD |
| C | Image Processing | Grayscale, Gaussian Blur, Median Filter, Canny Edge, Binary/Otsu Threshold, Histogram Eq, Contours, Morphology (side-by-side & split slider) |
| D | Image Classification | Google ML Kit Image Labeling + auto-downloaded EfficientNet-Lite0 (`.tflite`) |
| E | Object Detection | Google ML Kit Object Detector + auto-downloaded EfficientDet-Lite0 (`.tflite`) + custom YOLO11n slot |
| F | Face Analysis | ML Kit Face Detection, landmarks, contours, Euler angles, consent-gated Keystore AES-256-GCM vault + auto-downloaded Face Landmarker (`.task`) |
| G | Object Tracking | Live CameraX + SORT IoU/velocity centroid tracker with ID persistence & trajectories |
| H | OCR Text Scanner | ML Kit Text Recognition (Latin), block overlay, copy & export |
| I | Pose & Gesture | ML Kit Pose Detection (33 keypoints + joint cues) + auto-downloaded Pose Lite & Hand Landmarker (`.task`) |
| J | Image Segmentation | ML Kit Selfie Segmentation mask + foreground/background area % + auto-downloaded DeepLabv3 (`.tflite`) |
| K | Gemini AI Assistant | Firebase AI Logic (`gemini-4-hydrogen` → `gemini-3.5-flash-lite` failover) multimodal streaming chat |
| L | Model Management | Automatic model downloads, per-model progress & retry, auto-download toggle, OpenDocument import & validation |
| M | Analytics | Reactive Room metrics + Jetpack Compose Canvas latency charts |
| N | Database & History | Room 2.7 local history with search, filter chips, inspection dialog & deletion |

## Automatic Model Downloads

VisionLab automatically downloads official Google MediaPipe & LiteRT vision models (~28.8 MB total) into app-private `filesDir/models/` on launch (controllable via the **Auto-download all models** toggle in **Model Management**):

| Model | Task | File | Approx. Size |
|---|---|---|---|
| EfficientNet-Lite0 | Image Classification | `efficientnet_lite0.tflite` | 5.2 MB |
| EfficientDet-Lite0 | Object Detection | `efficientdet_lite0.tflite` | 4.4 MB |
| MediaPipe Face Landmarker | Face Analysis | `face_landmarker.task` | 3.6 MB |
| MediaPipe Pose Landmarker Lite | Pose & Gesture | `pose_landmarker_lite.task` | 5.5 MB |
| MediaPipe Hand Landmarker | Pose & Gesture | `hand_landmarker.task` | 7.5 MB |
| DeepLabv3 Semantic | Segmentation | `deeplab_v3.tflite` | 2.7 MB |

Every download streams to a temporary file, validates extension/size (and `TFL3` FlatBuffer header for `.tflite`), and moves atomically into place. You can also import custom `.tflite`, `.task`, `.onnx`, or `.ptl` files (such as `yolo11n.tflite`) via **Model Management → Import Custom Model**.

Unavailable custom slots are explicitly marked **Not Installed** — VisionLab never generates fake AI predictions.

## Security & Privacy

- **Gemini AI Logic**: Uses Firebase App Check attestation (`configureAppCheck(this, intent)` in `MainActivity.onCreate()`). Zero API keys are embedded in the APK.
- **Media Selection**: Uses the zero-permission Android Photo Picker (`PickVisualMedia`) and `OpenDocument`.
- **Biometrics**: Face verification templates require explicit user consent and are encrypted at rest using Android Keystore `AES/GCM/NoPadding`. Raw face images are never written to the vault.

## Building & Testing (Android CLI & Gradle 9.9.4)

The project uses **Gradle 9.9.4** and supports **Android CLI** (`android`):

```bash
# Run unit & Robolectric tests
android --no-metrics build :app:testDebugUnitTest -- --no-daemon

# Build debug APK
android --no-metrics build :app@debug -- --no-daemon

# Analyze built APK
android --no-metrics analyze release/VisionLab-debug.apk
```

Or directly via the Gradle wrapper:

```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
```

## Release Artifacts & GitHub CI/CD

- Compiled artifacts and checksums are placed in `release/` (see [`release/README.md`](release/README.md)).
- `.gitattributes` configures **Git LFS** for `release/*.apk` and `release/*.aab` because the universal debug APK (~230 MB) exceeds GitHub's 100 MB standard push limit.
- `.github/workflows/android-ci.yml` uses the latest GitHub Actions (`checkout@v7`, `setup-java@v6`, `setup-gradle@v6`, `upload-artifact@v7`, `action-gh-release@v3`) and **Android CLI** to:
  1. Run unit & Robolectric tests on every push and pull request.
  2. Build and analyze `VisionLab-debug.apk`.
  3. Build signed release APK & AAB when `KEYSTORE_BASE64`, `STORE_PASSWORD`, and `KEY_PASSWORD` secrets are configured.
  4. Generate `SHA256SUMS.txt` and upload the `release/` folder artifact.
  5. Publish a **GitHub Release** automatically on version tags (`v*`) or manual `workflow_dispatch`.
