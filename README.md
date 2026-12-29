# Snapper

A Material 3 Android photography habit app. Snapper gives one daily photo challenge, lets the user choose a photo taken today or take one, scores the photo as taken, explains the score, and stores the edited final image.

## Included

- 61 daily challenges: 40 object classes + 21 everyday colors.
- Color scoring using on-device CIELAB color distance.
- Bundled on-device object model: MobileNet v1 (ImageNet, quantized TFLite) mapped to the 40 Snapper classes, with a Google ML Kit image-labeling model as a parallel scorer. The higher confidence of the two is used.
- Today-only gallery selection (asks for photo access).
- In-app live camera (CameraX): full-screen preview, a zoom button for each lens the phone exposes plus 2x of each, pinch to zoom, and front/back switch.
- Photo editor: nine filters; brightness, contrast, saturation, warmth, vignette and auto enhance; crop shapes, rotate, mirror, straighten, zoom and pan; blur brush.
- A score breakdown for every photo, with a tip, and history of past scores.
- A local profile with streaks, XP and levels.
- Daily reminders, with a last call when a streak is about to end.
- Glance home-screen widget: today's challenge, or the completed final photo + score.
- `tools/train_snapper_model.py` for training/exporting a custom 40-class Snapper model.

## Object model

The app ships a real, small on-device classifier at `app/src/main/assets/snapper_objects.tflite`
— MobileNet v1 1.0 224 (quantized, ~4 MB), trained on ImageNet (1001 classes), with its label list
at `app/src/main/assets/imagenet_labels.txt`. The input is a `[1,224,224,3]` **uint8** tensor fed
raw 0–255 RGB bytes (the model's input quantization normalizes them internally); the output is a
`[1,1001]` uint8 tensor dequantized by `1/256`.

Object scoring works in two ways and takes the higher result:

1. **Bundled ImageNet model** — `ObjectClassifier.kt` maps distinctive ImageNet classes to the 40
   Snapper classes (e.g. *acoustic/electric guitar → guitar*, *school bus/minibus/trolleybus → bus*,
   *laptop/notebook → laptop*) via `imageNetTerms`, and sums the probability mass of all matching
   classes. This gives fine-grained coverage for objects ImageNet knows well.
2. **ML Kit image labeling** — Google's on-device labeler covers broad everyday categories ImageNet
   does not name cleanly (tree, flower, dog, cat, door, window, headphones, fork, suitcase).

### Training your own 40-class model (optional)
To replace the ImageNet model with one that outputs exactly the 40 Snapper classes, put labeled
photos under `dataset/<class>/`, run `tools/train_snapper_model.py`, and drop the exported
`[1,224,224,3] → [1,40]` TFLite model in as `snapper_objects.tflite`. You would then adjust the
adapter in `ObjectClassifier.kt` to read the model's own 40-class output directly instead of mapping.

## Build

Open the project in Android Studio and run the `app` configuration, or build from the command line with the bundled Gradle wrapper:

```bash
./gradlew assembleDebug
./gradlew testDebugUnitTest   # logic tests (Robolectric)
```

Because the app bundles MapLibre Native, TensorFlow Lite, ML Kit and CameraX, the debug build is split per ABI (`arm64-v8a`, `armeabi-v7a`, `x86_64`) to keep each APK near/under the 100 MB single-file limit. The generated APKs land in `app/build/outputs/apk/debug/`.

The APK committed at `dist/snapper-arm64-v8a-debug.apk` is an older build and does not have the current features. Build from source for those.

## Scoring

Every photo is scored out of 100 on the unedited original, in named parts that each say why.

| Color challenge | Points | Object challenge | Points |
|---|---|---|---|
| Color coverage: share of the frame near the target | 60 | Found it: how sure the recognizer is | 70 |
| Shade match: how true that color is | 30 | Focus | 15 |
| In the middle: coverage of the center | 10 | Lighting | 15 |

Focus and lighting count in full only once the recognizer is at least 35% sure. Shade counts in full once a quarter of the frame matches. See `Scoring.kt`.

Color targets are a curated list of colors you can actually find (tomato red, denim blue, sand beige, ...), each with a hint about where to look; see `REAL_COLORS` in `DailyTask.kt`. Matching is done in CIELAB space, with lightness weighted less so shade and lighting matter less than hue.

## Streaks, XP and levels

Each day you play earns your best photo's score as XP, plus 5 XP for every day of the current streak (up to 50). Level 1 takes 100 XP, and each level after takes 50 more than the last. A streak ends once a whole day is missed; XP is never taken away.

The profile (`Profile.kt`) stores a random ID, a name and the best score of each day. Streak, XP and level are worked out from those, so there are no running totals to drift. Nothing is sent anywhere; the ID and daily scores are what an online account could upload later.

## Reminders

Off until you turn them on. One nudge a day at a time you pick (6 PM by default), and a last call at 9:30 PM if a streak is at risk. After a week without a photo it says it is stopping and goes quiet until you play again. Alarms are inexact, so Android may deliver them a little late. See `Reminders.kt`.

## Map and appearance
- MapLibre Native provides the Map section and offline world-region download.
- Photo entries store latitude/longitude when available from EXIF or the device's last known location.
- The map displays a heatmap of stored photo locations.
- The offline world map uses OpenFreeMap's Liberty style by default and downloads zoom 0-8. Actual storage varies by provider and zoom; the UI treats ~2 GB as the target budget rather than guaranteeing an exact size.
- OpenStreetMap/OpenFreeMap attribution should remain visible in production.
- Light and dark, following the phone's setting, both built on the brand color `#CBAEFE`; see `Theme.kt`.
- The retro camera icon is original vector art (`res/drawable/ic_launcher_*.xml`). The wordmark is [Shrikhand](https://fonts.google.com/specimen/Shrikhand) by Jonny Pinhorn, SIL Open Font License (`assets/licenses/`).
