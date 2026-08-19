# Snapper

A Material 3 Android photography habit app. Snapper gives one daily photo challenge, lets the user choose a photo taken today or take one, scores the original/cropped image before editing, and stores the edited final image.

## Included

- 56 daily challenges: 40 object classes + 16 color challenges.
- Color scoring using on-device HSV pixel analysis.
- Snapper-specific TFLite model adapter for exactly 40 object classes.
- Safe ML Kit fallback until the custom model weights are trained.
- Today-only gallery selection.
- Camera capture.
- Material 3 editor with monochrome/vivid/soft controls, square crop and precise blur-line UI.
- History and scores.
- Glance home-screen widget: today's challenge, or the completed final photo + score.
- `tools/train_snapper_model.py` for training/exporting the 40-class Snapper model.

## Custom model

The app expects a quantized or float TFLite classifier at:
`app/src/main/assets/snapper_objects.tflite`

The model must accept `[1,224,224,3]` float RGB input and return `[1,40]` class probabilities in the order in `app/src/main/assets/snapper_labels.txt`.

The repository cannot truthfully include *trained* Snapper weights without a labeled dataset. Put your labeled photos under `dataset/<class>/`, then run the training script and copy the exported model into the assets folder. The APK integration is already wired for it.

## Build

Open the project in Android Studio and run the `app` configuration, or build from the command line with the bundled Gradle wrapper:

```bash
./gradlew assembleDebug
```

Because the app bundles MapLibre Native, TensorFlow Lite and ML Kit, the debug build is split per ABI (`arm64-v8a`, `armeabi-v7a`, `x86_64`) so each APK stays under the 100 MB single-file limit. The generated APKs land in `app/build/outputs/apk/debug/`.

A prebuilt `arm64-v8a` debug APK (installable on most physical devices) is committed at `dist/snapper-arm64-v8a-debug.apk`.

### Unlimited color challenges
Color challenges are now generated from arbitrary RGB/HSV targets rather than a fixed color-name list. Each generated task has an exact target swatch, a human-readable description such as “muted teal” or “vivid violet”, and is scored by continuous color distance against the original photo. This means Snapper can challenge users with essentially any distinguishable color.

## Map + themes
- MapLibre Native provides the Map section and offline world-region download.
- Photo entries store latitude/longitude when available from EXIF or the device's last known location.
- The map displays a heatmap of stored photo locations.
- The offline world map uses OpenFreeMap's Liberty style by default and downloads zoom 0-8. Actual storage varies by provider and zoom; the UI treats ~2 GB as the target budget rather than guaranteeing an exact size.
- OpenStreetMap/OpenFreeMap attribution should remain visible in production.
- Themes: Google, Apple, Frutiger Aero, Cyberpunk, Brutalist, Painting, Paper, Blueprint.
