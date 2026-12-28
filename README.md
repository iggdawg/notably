# Notably — Google Goggles Background Photo Discovery for Android

**Notably** (`com.vibes.notably`) is a modern Android application inspired by the classic **Google Goggles** background photo discovery feature. Whenever you take a new picture on your phone, **Notably** quietly inspects the image in the background and—if a notable **person**, **place**, or **thing** is in the frame—pops up a rich Android notification with the photo, a glowing Google Goggles target reticle around the subject, and encyclopedia-grade details.

---

## Highlights & Features

### 1. Automatic Background Camera Roll Monitoring (New Photos Only)
- **High-Water Mark Timestamp ([NotablyRepository.kt](app/src/main/kotlin/com/vibes/notably/data/NotablyRepository.kt))**: Records a high-water mark Unix timestamp (`watermark_epoch_sec_v1`) on install and permission grant (`DATE_ADDED >= watermark`). **Notably only checks new pictures you take from that moment forward**—it never walks backward through your existing photo roll.
- **WorkManager `ContentUriTrigger` ([PhotoScanWorker.kt](app/src/main/kotlin/com/vibes/notably/worker/PhotoScanWorker.kt))**: Registers a `Constraints.Builder().addContentUriTrigger(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true)` worker that Android wakes up automatically whenever new photos are saved to the device gallery—even when the app is closed—and re-arms itself after each scan.
- **Instant In-Process Observer ([MediaStoreWatcher.kt](app/src/main/kotlin/com/vibes/notably/worker/MediaStoreWatcher.kt))**: Uses a debounced `ContentObserver` on `MediaStore.Images.Media.EXTERNAL_CONTENT_URI` to detect new camera shots within ~1.2 seconds while the app is open or cached.
- **Reboot Persistence ([BootCompletedReceiver.kt](app/src/main/kotlin/com/vibes/notably/worker/BootCompletedReceiver.kt))**: Listens for `ACTION_BOOT_COMPLETED` to re-schedule the background `MediaStore` watcher after device restarts.
- **Photo Picker & Share Sheet Support ([MainActivity.kt](app/src/main/kotlin/com/vibes/notably/MainActivity.kt))**: Analyze any individual photo on demand via the Android Photo Picker (`PickVisualMedia`) or by sharing an image from Google Photos (`Intent.ACTION_SEND`). Chosen photos are cached locally in `filesDir/scanned_photos/{recordId}.jpg` so thumbnails persist across app restarts and reboots.

### 2. Multimodal AI + Wikipedia Recognition Engine with 429/503 Failover
- **Gemini Interactions API ([NotableAnalyzer.kt](app/src/main/kotlin/com/vibes/notably/data/NotableAnalyzer.kt))**:
  - Uses the Gemini Interactions API (`POST https://generativelanguage.googleapis.com/v1beta/interactions` with `Api-Revision: 2026-05-20`).
  - Defaults to **`gemini-3.5-flash-lite`** (configurable in-app to `gemini-3.8-flash`, `gemini-helium`, or `gemini-4-neon` with `thinking_level: "medium"`).
  - Enforces a strict **JSON Schema (`response_format`)** returning:
    - `is_notable`: `true` only when a genuinely notable subject is present (avoiding notification fatigue on everyday photos like receipts, desks, or blurry floors).
    - `category`: `PERSON` (👤), `PLACE` (🏛️), `THING` (🎨), or `NONE` (📷).
    - `notability_score`: `0–100` confidence and cultural/historical significance rating.
    - `ymin, xmin, ymax, xmax`: Normalized `0..1000` bounding box coordinates tightly framing the notable subject.
    - `title`, `subtitle`, `summary`, `fun_facts`, and `wikipedia_query`.
- **Automatic HTTP `429` / `503` Model Failover & Retry Queue**:
  - If the selected model returns HTTP `429` (Rate Limit / Quota Exhausted) or `503` (High Demand), `callGeminiWithRetryAndFallback()` automatically cascades through **`gemini-3.5-flash-lite` → `gemini-3.1-flash-lite` → `gemini-3.8-flash` → `gemini-2.5-flash`** so each fallback uses a separate model quota pool.
  - **Full Off-Grid Backlog Sync**: If you take dozens of photos while out of cell coverage (`TransientApiException`), **Notably** fast-fails offline checks without wasting battery on socket timeouts, preserves the high-water mark, and queues a dedicated `NetworkType.CONNECTED` catch-up job (`notably_pending_offline_sync`) + live `ConnectivityManager.NetworkCallback`. As soon as signal returns, it drains the entire queued backlog in chronological oldest-first (`DATE_ADDED ASC`) batches, saving the high-water mark after each photo so no off-grid shot is ever dropped.
- **EXIF GPS + Wikipedia REST & GeoSearch Enrichment**:
  - Reads EXIF GPS coordinates via `androidx.exifinterface` to provide geographic context for landmarks and architecture.
  - Queries the **Wikipedia REST API** (`/api/rest_v1/page/summary/{title}`) and **Wikipedia GeoSearch API** to attach verified encyclopedia extracts and direct article links.

### 3. Google Goggles Rich Heads-Up Notifications
- **`BigPictureStyle` with Target Reticle Overlay ([GogglesNotificationHelper.kt](app/src/main/kotlin/com/vibes/notably/notifications/GogglesNotificationHelper.kt))**:
  - Draws the signature Google Goggles glowing corner-bracket reticle and subject pill directly onto the notification's expanded photo (`drawGogglesReticleOverlay`).
  - Crops the detected bounding box into a close-up thumbnail for the notification's `LargeIcon`.
  - Includes quick actions right on the notification banner:
    1. **Explore Details** — Deep-links into the app's full discovery sheet for that photo.
    2. **Wikipedia** — Opens the Wikipedia article for the person, place, or thing.
    3. **Share** — Shares the discovery summary and link.

### 4. Goggles Lab (One-Tap On-Device Simulator)
- **[DemoPhotoGenerator.kt](app/src/main/kotlin/com/vibes/notably/data/DemoPhotoGenerator.kt)** includes 6 built-in test scenes that can be saved into Android's `MediaStore` (`DCIM/Camera`) with EXIF GPS metadata in a single tap so you can test the entire background detection and notification pipeline immediately on any device or emulator:
  - 🏛️ **Eiffel Tower** (*Place — Paris, France*)
  - 👤 **Albert Einstein** (*Person — Theoretical Physicist & Nobel Laureate*)
  - 🎨 **Mona Lisa** (*Thing — Renaissance Masterpiece at the Louvre*)
  - 🏛️ **Golden Gate Bridge** (*Place — San Francisco, California*)
  - 🎨 **NASA Saturn V Rocket** (*Thing — Apollo Lunar Launch Vehicle*)
  - 📷 **Everyday Coffee Mug & Notebook** (*Mundane Control — verifies that ordinary photos are quietly skipped without notification spam*)

### 5. Material Design 3 Adaptive Icon & Animated Splash Screen
- **Adaptive Launcher Icon**:
  - **[ic_launcher_background.xml](app/src/main/res/drawable/ic_launcher_background.xml)**: Deep optical twilight gradient (`#081226` → `#11254A`) with radial cyan lens glow and Material keyline rings.
  - **[ic_launcher_foreground.xml](app/src/main/res/drawable/ic_launcher_foreground.xml)**: Dual-lens Goggles viewfinder framed by neon-cyan corner brackets (`#00E5FF`), a landmark prism in the left lens, and a golden discovery star (`#FFAB40`) in the right lens—designed strictly within the `66dp × 66dp` Material Design safe zone.
  - **[ic_launcher_monochrome.xml](app/src/main/res/drawable/ic_launcher_monochrome.xml)**: Full Android 13+ Material You themed icon support.
- **Animated Splash Screen ([ic_splash_animated.xml](app/src/main/res/drawable/ic_splash_animated.xml) & [themes.xml](app/src/main/res/values/themes.xml))**:
  - Built on `androidx.core:core-splashscreen` (`Theme.Notably.Splash`).
  - Animates the Goggles viewfinder brackets locking inward onto the lens while the golden discovery sparkle rotates into focus, followed by a smooth zoom-fade exit transition in [MainActivity.kt](app/src/main/kotlin/com/vibes/notably/MainActivity.kt).

---

## Architecture Overview

```mermaid
flowchart LR
    A["Camera / Gallery\n(MediaStore)"] --> B["MediaStoreWatcher\n& PhotoScanWorker"]
    B --> C["NotablyRepository\n(Watermark + Photo Cache)"]
    C --> D["NotableAnalyzer\n(Retry & Model Failover)"]
    D --> E["Gemini Interactions API\n(gemini-3.5-flash-lite default)"]
    D --> F["Wikipedia REST &\nGeoSearch API"]
    C --> G["GogglesNotificationHelper\n(BigPicture + Reticle)"]
    C --> H["Jetpack Compose UI\n(Discoveries / Lab / Settings)"]
```

---

## Project Structure

| File | Responsibility |
| :--- | :--- |
| [MainActivity.kt](app/src/main/kotlin/com/vibes/notably/MainActivity.kt) | Installs Material 3 splash screen, starts `MediaStoreWatcher`, schedules `PhotoScanWorker`, and handles notification deep links & shared images |
| [NotableModels.kt](app/src/main/kotlin/com/vibes/notably/model/NotableModels.kt) | Serializable data models (`NotableCategory`, `NormalizedBoundingBox`, `NotableAnalysisResult`, `ScannedPhotoRecord`, `AppSettings`) |
| [NotableAnalyzer.kt](app/src/main/kotlin/com/vibes/notably/data/NotableAnalyzer.kt) | EXIF GPS extraction, Bitmap downscaling, Gemini Interactions API multimodal structured-output client with 429/503 model failover, and Wikipedia REST/GeoSearch enrichment |
| [DemoPhotoGenerator.kt](app/src/main/kotlin/com/vibes/notably/data/DemoPhotoGenerator.kt) | Procedural sample photo renderer, Google Goggles bounding-box reticle painter, and `MediaStore` camera simulation |
| [NotablyRepository.kt](app/src/main/kotlin/com/vibes/notably/data/NotablyRepository.kt) | State management, persistent history (`notably_records_v1.json`), local photo thumbnail cache (`filesDir/scanned_photos/`), high-water mark `MediaStore` delta queries, and notification dispatch |
| [GogglesNotificationHelper.kt](app/src/main/kotlin/com/vibes/notably/notifications/GogglesNotificationHelper.kt) | High-importance notification channel, `BigPictureStyle` reticle rendering, cropped subject `LargeIcon`, and action intents |
| [PhotoScanWorker.kt](app/src/main/kotlin/com/vibes/notably/worker/PhotoScanWorker.kt) | Background `CoroutineWorker` triggered by `MediaStore.Images.Media.EXTERNAL_CONTENT_URI` updates |
| [MediaStoreWatcher.kt](app/src/main/kotlin/com/vibes/notably/worker/MediaStoreWatcher.kt) | Live `ContentObserver` for near-instant detection of newly taken photos |
| [MainScreen.kt](app/src/main/kotlin/com/vibes/notably/ui/main/MainScreen.kt) | Jetpack Compose Material 3 UI (**Discoveries**, **Goggles Lab**, **Settings**, and **Discovery Detail Modal Sheet**) |

---

## Setup & Configuration

### 1. Configure Your Gemini API Key
You can provide a free Gemini API key from [Google AI Studio](https://aistudio.google.com/app/apikey) in either of two ways:

- **Option A — In-App Settings (Recommended)**:
  Open **Notably** → **Settings** tab → paste your API key into **Gemini API Key** → tap **Save API Key** (or tap **Test API** to save and verify live connectivity against your chosen model). You can also switch between `gemini-3.5-flash-lite` (default), `gemini-3.8-flash`, `gemini-helium`, and `gemini-4-neon` (both configured with `medium` thinking depth).
- **Option B — `local.properties` / Environment Variable at Build Time**:
  Add `GEMINI_API_KEY=your_api_key_here` to `local.properties` (or set the `GEMINI_API_KEY` environment variable) before building.

> [!TIP]
> Even before entering an API key, you can test the entire background detection and rich notification flow using the **Goggles Lab** tab or **Instant Test** chips, as well as geotagged photos via Wikipedia GeoSearch.

### 2. Install Pre-Built APK or Build from Source

A compiled APK is available directly in the project root:
- **[Notably.apk](Notably.apk)** (also saved as **[Notably-debug.apk](Notably-debug.apk)**)

To install directly via `adb`:
```bash
adb install -r Notably.apk
```

**Or build from source on Windows PowerShell:**
```powershell
.\gradlew.bat assembleDebug testDebugUnitTest --project-cache-dir "$env:LOCALAPPDATA\notably-gradle-cache"
```

**On macOS / Linux:**
```bash
./gradlew assembleDebug testDebugUnitTest
```

**Deploy & launch with Android CLI:**
```bash
android run
```

---

## Permissions Used

| Permission | Purpose |
| :--- | :--- |
| `POST_NOTIFICATIONS` | Pops up rich `BigPictureStyle` discovery alerts when a notable person, place, or thing is found |
| `READ_MEDIA_IMAGES` / `READ_EXTERNAL_STORAGE` | Allows `PhotoScanWorker` and `MediaStoreWatcher` to read newly taken camera photos |
| `ACCESS_MEDIA_LOCATION` | Allows `ExifInterface` to read GPS coordinates from photos to help identify landmarks and places |
| `INTERNET` | Connects to the Gemini Interactions API and Wikipedia REST API |
| `RECEIVE_BOOT_COMPLETED` | Re-arms the WorkManager `ContentUriTrigger` after a device reboot |
