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
