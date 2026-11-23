<<<<<<< HEAD
# ✈️ Plane App

An Android application with two features: a **3D aircraft model viewer** and a **live animated flight-route map**. No backend, no API key, no database — entirely self-contained.

---

## 📱 Screenshots

| 3D Model Viewer | Live Flight Map | Add Custom Model |
|---|---|---|
| Spinner + interactive 3D viewer | World map with animated routes | Full-screen form for custom GLB URLs |

---

## ✨ Features

### 3D Model Viewer
- View 5 bundled aircraft models in full interactive 3D
- Pinch to zoom, drag to orbit, auto-rotation
- Switch models instantly from a dropdown spinner
- Add any custom model by pasting a `.glb` URL via the **+** button

### Live Flight Map
- Interactive topographic world map (OpenTopoMap)
- Add flight routes between 20 countries
- Animated plane icon flies from origin to destination over 6 seconds
- Routes are saved locally and replayed on every launch

---

## 🗂️ Project Structure

```
plane app/
├── app/src/main/
│   ├── AndroidManifest.xml
│   ├── assets/
│   │   ├── model_viewer.html          # HTML page rendered inside the WebView
│   │   ├── Aeroplane.glb
│   │   ├── Airplane1.glb
│   │   ├── Airplane2.glb
│   │   ├── Jet.glb
│   │   └── Spaceship.glb
│   ├── java/com/example/plane/
│   │   ├── MainActivity.java          # App shell — bottom nav + fragment swapping
│   │   ├── ModelViewerFragment.java   # 3D viewer screen
│   │   ├── AddModelActivity.java      # Full-screen form for adding custom models
│   │   └── LiveMapFragment.java       # Map screen — routes, animation, persistence
│   └── res/
│       ├── layout/
│       │   ├── activity_main.xml
│       │   ├── activity_add_model.xml
│       │   ├── fragment_model_viewer.xml
│       │   ├── fragment_live_map.xml
│       │   └── dialog_add_route.xml
│       ├── drawable/
│       │   ├── ic_plane.xml
│       │   └── bg_input_field.xml
│       └── menu/
│           └── bottom_nav_menu.xml
└── gradle/
    └── libs.versions.toml
```

---

## 🛠️ Tech Stack

| Layer | Library / Tool | Version |
|---|---|---|
| Language | Java | — |
| Build system | Gradle + AGP | 8.13.2 |
| UI framework | AndroidX Views + XML | — |
| Navigation | Material `BottomNavigationView` | 1.14.0 |
| Map | osmdroid (OpenStreetMap) | — |
| Map tiles | OpenTopoMap | — |
| 3D rendering | Google `<model-viewer>` web component | CDN |
| WebView bridge | `WebViewAssetLoader` (androidx.webkit) | — |
| Persistence | JSON file on internal storage | — |
| Background I/O | `ExecutorService` (single-thread) | — |

---

## 🏗️ Architecture

The app uses a **single-Activity + multiple-Fragments** pattern.

```
MainActivity
 ├── FrameLayout  (fragment container)
 │    ├── ModelViewerFragment   ← tab 1
 │    └── LiveMapFragment       ← tab 2
 └── BottomNavigationView
```

- `MainActivity` is a shell. It owns the bottom nav and swaps one fragment at a time into a `FrameLayout`.
- `ModelViewerFragment` and `LiveMapFragment` are fully independent screens with their own layouts and lifecycles.
- `AddModelActivity` is a standalone full-screen form launched from the 3D viewer via `startActivityForResult`.

There is no ViewModel, no LiveData, and no dependency injection — state lives in fragment fields or is persisted directly to disk.

---

## ⚙️ How it Works

### 3D Model Viewer

The viewer uses Google's `<model-viewer>` web component, which is loaded inside a `WebView`. Because `<model-viewer>` is an ES module script, it refuses to load from a `file://` origin due to CORS rules. The app works around this using `WebViewAssetLoader`, which serves local asset files under a fake HTTPS origin:

```
https://appassets.androidplatform.net/assets/
```

Switching models fires one line of JavaScript into the page:

```java
webView.evaluateJavascript("document.getElementById('viewer').src = 'Jet.glb';", null);
```

A `pageReady` boolean guards against calling JavaScript before the page has finished loading.

### Live Map

- **Map tiles:** osmdroid with OpenTopoMap (topographic style, no API key needed)
- **Adding a route:** tap the **+** FAB → pick a model, origin country, and destination → confirm
- **Animation:** the plane marker moves from origin to destination over 6 seconds using linear interpolation, updated every 30 ms on the main thread via a `Handler`
- **Persistence:** routes are saved as a JSON array to `routes.json` in the app's internal files directory and reloaded on every launch

### Custom Model Form

Tapping **+** on the 3D viewer screen opens `AddModelActivity` — a full-screen form with:
- A **Model Name** field
- A **GLB File URL** field with inline validation

Validation rules:
- Name must not be empty
- URL must start with `https://`
- URL must end with `.glb`

On confirmation, the model is appended to the spinner and loaded immediately.

---

## 🌍 Available Countries (Live Map)

France, United States, United Kingdom, Germany, Spain, Italy, Japan, China, India, Brazil, Canada, Australia, Egypt, Tunisia, Morocco, Turkey, Russia, South Africa, Mexico, UAE

---

## 🤿 Bundled 3D Models

| Display Name | File | Size |
|---|---|---|
| Aeroplane | `Aeroplane.glb` | ~315 KB |
| Jet | `Jet.glb` | ~1.7 MB |
| Airplane (detailed) | `Airplane1.glb` | ~189 KB |
| Airplane (simple) | `Airplane2.glb` | ~231 KB |
| Spaceship | `Spaceship.glb` | ~22 KB |

---

## 🔐 Permissions

| Permission | Reason |
|---|---|
| `INTERNET` | Fetch OpenTopoMap tiles and load the `<model-viewer>` CDN script |
| `ACCESS_NETWORK_STATE` | osmdroid checks connectivity before fetching tiles |
| `ACCESS_COARSE_LOCATION` | Required by osmdroid's merged manifest (the app itself does not use GPS) |

---

## 🚀 Getting Started

### Requirements

- Android Studio Hedgehog (2023.1.1) or newer
- Android SDK API 26 (Android 8.0) or higher
- An internet connection (for map tiles and the `<model-viewer>` CDN script on first load)

### Steps

1. Clone or unzip the project
2. Open the `plane app/` folder in Android Studio
3. Wait for Gradle sync to complete — no API key or extra setup needed
4. Connect a physical device or start an emulator (API 26+)
5. Click **Run ▶**

### Running Offline

- The 3D models are bundled locally and work without internet
- The `<model-viewer>` script is cached by the WebView after the first load
- The map will show cached tiles only — blank grey grid in areas not yet visited

---

## 📁 Data Storage

Routes are stored as a plain JSON array in the app's private internal storage:

```
/data/data/com.example.plane/files/routes.json
```

Each route object:

```json
{
  "model":      "Jet",
  "originName": "Tunisia",
  "originLat":  36.8065,
  "originLng":  10.1815,
  "destName":   "Japan",
  "destLat":    35.6762,
  "destLng":    139.6503
}
```

This file is private to the app and is never accessible to other apps or the user without root access.

---

## 🔭 Known Limitations

- Routes cannot be deleted — the JSON file only grows
- Routes re-animate from origin on every app launch (animation state is not persisted)
- The country list is hardcoded — adding a new country requires a code change
- The plane animation uses linear interpolation, not a geodesic arc — looks slightly off for very long routes
- `WebContentsDebuggingEnabled` is currently `true` in the original source — wrap in `BuildConfig.DEBUG` before releasing

---

## 🗺️ Roadmap / Potential Improvements

- [ ] Route history screen with delete and filter
- [ ] Persist custom models across sessions (SharedPreferences or Room)
- [ ] Real geodesic arc animation instead of straight-line lerp
- [ ] Search/add custom countries by coordinates
- [ ] Dark/light theme toggle
- [ ] Export routes as a shareable file
- [ ] Route details bottom sheet (distance, bearing, model used)

---

## 📄 License

This project is for educational and personal use. The bundled 3D models (`.glb` files) retain their original licenses. OpenTopoMap tiles are © OpenTopoMap contributors under CC-BY-SA.
=======
# planeAPP: Beginner Project Guide

planeAPP is an Android app for viewing 3D aircraft models, drawing sample flight routes on a map, and tracking local route-planning progress.

> **Important:** Progress counts saved routes and the countries named in those routes. It does not confirm that a flight happened or that a country was actually visited.

## What the app does

- **3D Models:** Browse the bundled aircraft models and add a custom GLB model from an HTTPS URL.
- **Live Map:** Select a model, origin, and destination. The app draws the route and animates a plane marker.
- **Progress:** See saved-route and country totals, a country list, achievement progress, and whether a route was added today.

The app has no account or backend. Route and custom-model data are stored locally on the device.

## Project structure

The Android app is in the `app` module:

```text
app/
  src/main/
    java/com/example/plane/       Java app behavior
    res/layout/                   Screen and dialog layouts (XML)
    res/menu/                     Bottom navigation items
    res/values/                   Text, colors, and themes
    assets/                       3D viewer HTML and bundled GLB models
```

### Main code files

| File | Purpose |
| --- | --- |
| [MainActivity.java](app/src/main/java/com/example/plane/MainActivity.java) | Hosts the app and switches between the three bottom-navigation screens. |
| [ModelViewerFragment.java](app/src/main/java/com/example/plane/ModelViewerFragment.java) | Shows the 3D viewer, built-in/custom model selector, and Add Model button. |
| [AddModelActivity.java](app/src/main/java/com/example/plane/AddModelActivity.java) | Validates a model name and HTTPS `.glb` URL, then returns them to the viewer. |
| [LiveMapFragment.java](app/src/main/java/com/example/plane/LiveMapFragment.java) | Displays the map, adds routes, animates plane markers, and saves route data. |
| [ProgressFragment.java](app/src/main/java/com/example/plane/ProgressFragment.java) | Reads saved routes and presents counts, countries, badges, and the daily challenge. |

### Activities, fragments, and layouts

- An **Activity** is an Android screen container. `MainActivity` is the launcher activity and contains the bottom navigation.
- A **Fragment** is a reusable screen area. `MainActivity` places one of the three main fragments in its content area.
- A **layout XML** describes the views shown on screen. Java code finds those views by their `R.id` values and updates them.

## How each feature works

### 1. 3D Models

`ModelViewerFragment` loads [model_viewer.html](app/src/main/assets/model_viewer.html) in a `WebView`. That HTML page uses Google's `<model-viewer>` web component to display the GLB file with camera controls and auto-rotation.

Five models are bundled in `app/src/main/assets/`:

- `Aeroplane.glb`
- `Jet.glb`
- `Airplane1.glb`
- `Airplane2.glb`
- `Spaceship.glb`

The Add Model button opens `AddModelActivity`. The form requires a non-empty name and a URL that starts with `https://` and ends with `.glb`. On success, the values are sent back to `ModelViewerFragment`, added to the selector, and saved in `custom_models.json`.

### 2. Live Map and routes

`LiveMapFragment` uses OSMDroid with OpenTopoMap tiles. Its country list maps each supported country name to a latitude/longitude point.

When the user adds a route:

1. They choose an aircraft model, origin, and destination.
2. The app draws the route line and origin/destination markers.
3. A plane marker animates along the line.
4. The route is appended to `routes.json` on a background I/O thread.

Saved routes contain the model name, origin and destination names and coordinates, and a `createdAt` timestamp in milliseconds. Timestamps let Progress determine whether a route was added during the device's current local day. Older saved routes without `createdAt` still count toward totals, but not toward today's challenge.

### 3. Progress dashboard

`ProgressFragment` reads `routes.json` on a background thread so file I/O does not block the interface. It then posts the results to the main/UI thread.

- **Saved routes:** Number of route entries in the file.
- **Countries:** Unique origin and destination names, kept in first-seen order.
- **Achievements:** First route (1+ route), Route collector (5+ routes), and Country explorer (5+ unique countries).
- **Daily challenge:** Complete when at least one route timestamp falls within today's local calendar-day range.

The dashboard deliberately calls these **countries on saved routes**, not visited countries. The app does not track real flights or actual visits.

## Layout and design guide

| Layout | What it contains |
| --- | --- |
| [activity_main.xml](app/src/main/res/layout/activity_main.xml) | A `ConstraintLayout` with the fragment container above the bottom navigation. |
| [fragment_model_viewer.xml](app/src/main/res/layout/fragment_model_viewer.xml) | A model selector and full-size `WebView`, with a floating Add Model button. |
| [activity_add_model.xml](app/src/main/res/layout/activity_add_model.xml) | A scrollable vertical form for a custom model name and GLB URL. |
| [fragment_live_map.xml](app/src/main/res/layout/fragment_live_map.xml) | The OSMDroid map with a floating Add Route button. |
| [dialog_add_route.xml](app/src/main/res/layout/dialog_add_route.xml) | The aircraft, origin, and destination selectors shown when adding a route. |
| [fragment_progress.xml](app/src/main/res/layout/fragment_progress.xml) | The aviation-style progress dashboard: navy hero, statistic cards, explorer and challenge cards, and achievement cards with progress bars. |

Shared text belongs in [strings.xml](app/src/main/res/values/strings.xml); the aviation dashboard colors are in [colors.xml](app/src/main/res/values/colors.xml). Use theme attributes such as `colorSurface` and `colorOnSurfaceVariant` for cards and text that should adapt to light or dark mode.

## Data storage

Files are stored in the app's private internal files directory (`Context.getFilesDir()`); they are not uploaded to a server.

### `routes.json`

An array of route objects. Example:

```json
[
  {
    "model": "Jet",
    "originName": "France",
    "originLat": 48.8566,
    "originLng": 2.3522,
    "destName": "Japan",
    "destLat": 35.6762,
    "destLng": 139.6503,
    "createdAt": 1795452000000
  }
]
```

### `custom_models.json`

An array of custom model entries:

```json
[
  {
    "label": "My aircraft",
    "url": "https://example.com/aircraft.glb"
  }
]
```

Uninstalling the app normally removes these local files.

## Build and run

1. Open the repository root (`plane app`) in Android Studio and allow Gradle sync to finish.
2. Select an emulator or connect an Android device. The app's minimum SDK is 24; the project compiles against SDK 36.
3. Run the `app` configuration from Android Studio.

To build from PowerShell at the repository root:

```powershell
.\gradlew.bat :app:assembleDebug
```

To run the local unit tests:

```powershell
.\gradlew.bat :app:testDebugUnitTest
```

## Beginner development workflow

1. **Find the behavior** in the relevant Java class under `app/src/main/java/com/example/plane/`.
2. **Find the screen structure** in the matching XML file under `app/src/main/res/layout/`.
3. **Use string resources** for visible text and color resources/theme attributes for styling.
4. **Build** with `.\gradlew.bat :app:assembleDebug`.
5. **Run on an emulator/device** and test the user flow, not only whether the project compiles.

For example, to change how the Progress screen looks, edit `fragment_progress.xml`; to change how saved routes are counted, edit `ProgressFragment.java`.

## Network requirements

- Map tiles are downloaded from OpenTopoMap, so the map needs internet access.
- The 3D viewer loads the `<model-viewer>` JavaScript module from `unpkg.com`.
- Custom model URLs are HTTPS and need to be reachable by the device.
>>>>>>> f626317 (design and gamification)
