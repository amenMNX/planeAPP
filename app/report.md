# planeAPP: Complete beginner-friendly project report

## 1. What this project is

`planeAPP` is an Android application about airplanes. It has three main things to do:

1. Look at 3D airplane models.
2. Draw an imaginary flight route between supported countries on a world map.
3. See simple progress statistics based on the routes saved in the app.

The app does **not** connect to a company flight system, does not track a real airplane, does not use an account, and does not have a server or database. It stores its small amount of data inside the phone.

The word “live” in “Live Map” means the map is interactive and the plane icon moves. It does not mean that the app receives live aircraft positions.

## 2. Project shape: the big picture

The repository is an Android Studio Gradle project. The important folders are:

```text
plane app/
├── settings.gradle.kts          Project name and enabled modules
├── build.gradle.kts             Top-level Gradle plugin setup
├── gradle.properties            General Gradle/Android settings
├── gradle/libs.versions.toml    Central dependency versions
├── gradlew / gradlew.bat        Gradle command wrappers
├── README.md                    Existing project documentation
└── app/
    ├── build.gradle.kts         Android app configuration and dependencies
    ├── proguard-rules.pro       Release shrinking/obfuscation rules
    └── src/
        ├── main/
        │   ├── AndroidManifest.xml
        │   ├── java/com/example/plane/
        │   ├── res/
        │   └── assets/
        ├── test/                Local JVM tests
        └── androidTest/         Device/emulator tests
```

This report is stored in the `app` module beside `build.gradle.kts` because that is the workspace being analysed.

## 3. How Android starts the app

The application ID is `com.example.plane`. The minimum Android version is API 24, Android 7.0. The project compiles against and targets API 36.

Android reads `AndroidManifest.xml`. It sees `MainActivity` marked as the launcher activity, so `MainActivity` is the first Java class opened when the user taps the app icon.

`MainActivity` loads `activity_main.xml`. That layout contains:

- a `FrameLayout` named `fragment_container`, where a screen is placed;
- a `BottomNavigationView` named `bottom_nav`, which is the three-button menu at the bottom.

When the app first opens, the model viewer fragment is inserted. When the user taps another bottom-menu item, `MainActivity` replaces the current fragment with a new one.

The navigation is simple and works, but it does not preserve each tab's scroll/map state. Switching tabs creates a new fragment instance, so the screen can reload its data and redraw its content.

## 4. Technology used

| Part | Technology | Purpose |
|---|---|---|
| Language | Java for app code, Kotlin test templates | Main Android behavior and tests |
| Build | Gradle, Android Gradle Plugin 8.13.2 | Compiles and packages the app |
| UI | Android XML views, AndroidX, Material 3 | Screens, buttons, cards, navigation |
| Navigation | `BottomNavigationView` | Switches between the three main screens |
| Map | osmdroid 6.1.20 | Displays a zoomable map and overlays |
| Map tiles | OpenTopoMap | Supplies map images over HTTPS |
| 3D display | WebView + Google `<model-viewer>` | Displays `.glb` files interactively |
| WebView asset access | AndroidX WebKit `WebViewAssetLoader` | Serves bundled files through a safe app asset URL |
| Storage | JSON files in internal storage | Saves routes and custom model links |
| Background work | `ExecutorService` and `Handler` | Reads/writes files without blocking the UI |

The app uses view-based XML layouts rather than Jetpack Compose. There is no ViewModel, LiveData, Room database, dependency injection framework, or network API of its own.

## 5. Main Java files

### `MainActivity.java`

This is the app's shell. Its job is small:

1. Call `setContentView(R.layout.activity_main)`.
2. Show `ModelViewerFragment` when there is no restored screen state.
3. Listen to bottom navigation selections.
4. Replace `fragment_container` with `ModelViewerFragment`, `LiveMapFragment`, or `ProgressFragment`.

The `switchFragment` helper uses AndroidX `FragmentManager` and a `FragmentTransaction` with `replace()` and `commit()`.

### `ModelViewerFragment.java`

This screen manages the 3D viewer and the list of models.

There are five built-in labels and matching files:

| Label shown to the user | Asset file |
|---|---|
| Aeroplane | `Aeroplane.glb` |
| Jet | `Jet.glb` |
| Airplane (detailed) | `Airplane1.glb` |
| Airplane (simple) | `Airplane2.glb` |
| Spaceship | `Spaceship.glb` |

The class keeps two parallel in-memory lists: one list for labels and one list for file names or URLs. The item at position 0 in one list belongs to position 0 in the other list.

The screen contains:

- a `Spinner` (`modelSpinner`) for choosing a model;
- a `WebView` (`modelWebView`) for rendering the model;
- a floating plus button (`fabAddModel`) for adding a custom model.

The WebView enables JavaScript and DOM storage, then loads `assets/model_viewer.html` through:

```text
https://appassets.androidplatform.net/assets/model_viewer.html
```

`WebViewAssetLoader` intercepts requests for local assets. This gives local files an HTTPS-like origin instead of loading them with the older `file://` approach. The HTML page uses the `<model-viewer>` web component, which is downloaded from `unpkg.com`.

When the page finishes loading, `pageReady` becomes true. If the spinner was used before that moment, `pendingModel` remembers the requested model. The Java code then runs JavaScript that changes the HTML element's `src` value.

Custom models are persisted in a private file named `custom_models.json`. The file is an array such as:

```json
[
  {"label":"My Jet","url":"https://example.com/jet.glb"}
]
```

The file is read on a single background thread. The results are posted back to the main thread before changing the spinner. Adding a custom model updates the screen immediately and then appends it to the JSON file.

### `AddModelActivity.java`

This is a separate full-screen form. It receives two user values:

- a display name;
- a direct HTTPS URL to a GLB file.

The confirm button hides the keyboard, validates the values, and returns them with an Android `Intent`. The cancel button and the Android back button return `RESULT_CANCELED`.

Validation rules are:

1. The name cannot be empty.
2. The URL cannot be empty.
3. The URL must start with `https://`.
4. The URL must end in `.glb`, ignoring a query string such as `?version=2`.

This validation checks the shape of the text only. It does not download the URL first, verify that the server really returns a GLB file, or check that the file is safe and compatible with model-viewer.

The result keys are `model_label` and `model_url`. `ModelViewerFragment` reads these same keys in `onActivityResult`.

### `LiveMapFragment.java`

This screen displays the map and manages routes.

At startup it configures osmdroid, chooses OpenTopoMap tiles, enables multitouch, zooms to level 3, and centers around latitude 30, longitude 10. It also configures osmdroid's tile cache.

The app has 20 hardcoded countries. Each country name is connected to one coordinate, usually the country's capital:

France, United States, United Kingdom, Germany, Spain, Italy, Japan, China, India, Brazil, Canada, Australia, Egypt, Tunisia, Morocco, Turkey, Russia, South Africa, Mexico, and UAE.

Tapping the map's plus button opens `dialog_add_route.xml`. The user chooses:

- a plane model;
- an origin country;
- a destination country.

The destination initially selects the second country when possible. The app refuses to add a route if origin and destination are the same.

For a new route, `drawRoute()` adds four things to the map:

1. A blue `Polyline` from origin to destination.
2. An origin marker.
3. A destination marker.
4. A plane marker using `ic_plane`.

The plane marker is rotated according to the bearing from the origin to the destination. `animateAlongLine()` moves it for 6 seconds, updating approximately every 30 milliseconds on the main thread. The movement is a simple straight latitude/longitude interpolation, not a true curved flight path around the Earth.

Routes are saved to `routes.json` in internal storage. A route object looks like this:

```json
{
  "model":"Jet",
  "originName":"Tunisia",
  "originLat":36.8065,
  "originLng":10.1815,
  "destName":"Japan",
  "destLat":35.6762,
  "destLng":139.6503,
  "createdAt":1795452000000
}
```

The whole file is an array. Saving reads the old array, appends the new object, and writes the complete array again. Loading reads the array on a background thread and redraws every saved route on the UI thread.

The fragment forwards `onResume()` and `onPause()` to the osmdroid map. When its view is destroyed, it removes animation callbacks and shuts down its file-I/O executor.

### `ProgressFragment.java`

This screen reads the same `routes.json` file and calculates friendly statistics. It never claims that a real flight happened.

It calculates:

- saved route count: number of objects in the JSON array;
- country count: unique origin and destination names;
- country list: those names in first-seen order;
- First route badge: unlocked at 1 route;
- Route collector badge: unlocked at 5 routes;
- Country explorer badge: unlocked at 5 unique countries;
- daily challenge: complete if any `createdAt` timestamp falls between today's local midnight and tomorrow's local midnight.

File reading happens on a background executor. The UI is updated through the main thread's `Handler`. If reading or parsing fails, the hidden `progressError` view becomes visible.

## 6. HTML and 3D models

`assets/model_viewer.html` is a very small web page. It:

- sets the page to fill the WebView;
- uses a dark background;
- loads `@google/model-viewer` as a JavaScript module from `https://unpkg.com`;
- displays a `<model-viewer id="viewer">` element;
- enables camera controls and automatic rotation;
- starts with `Aeroplane.glb`.

The five `.glb` files are binary 3D assets bundled inside the APK. A bundled model does not need a separate download. A custom model does need internet access because only its URL is saved, not its bytes.

## 7. Android resources

### Layouts

- `activity_main.xml`: main container and bottom navigation.
- `activity_add_model.xml`: scrollable dark form for a custom model name and URL.
- `fragment_model_viewer.xml`: model spinner, WebView, and add-model FAB.
- `fragment_live_map.xml`: full-screen osmdroid map and add-route FAB.
- `dialog_add_route.xml`: three spinners for model, origin, and destination.
- `fragment_progress.xml`: hero header, statistic cards, country explorer, daily challenge, badges, and progress bars.

### Values and visual resources

- `strings.xml`: most progress-screen text and achievement messages.
- `colors.xml`: black, white, aviation navy, aviation blue, and header text colors.
- `themes.xml` and `values-night/themes.xml`: Material 3 day/night no-action-bar theme.
- `bg_input_field.xml`: rounded dark background and border for text fields.
- `ic_plane.xml` and `plane_icon.png`: airplane imagery used by the app.
- launcher resources: app icon backgrounds, foregrounds, and density-specific launcher images.
- `backup_rules.xml` and `data_extraction_rules.xml`: Android backup/data-extraction configuration.

Some visible text is still written directly inside XML or Java instead of being placed in `strings.xml`. This makes translation and consistent editing harder.

## 8. Permissions and outside services

The manifest requests:

- `INTERNET`: map tiles, the model-viewer JavaScript module, and custom model URLs;
- `ACCESS_NETWORK_STATE`: lets libraries check connectivity;
- `ACCESS_COARSE_LOCATION`: declared for map-library compatibility, although this app does not use the phone's GPS position.

The app depends on two external network sources:

1. OpenTopoMap tile servers for map pictures.
2. `unpkg.com` for the model-viewer JavaScript module.

There is no API key. The app may show an empty or partially cached map without internet. A custom model also fails if its URL is unavailable, blocked, requires authentication, or is not a valid GLB.

## 9. Complete user flows

### Opening the app

`MainActivity` opens, loads the main XML layout, and inserts the model viewer. The viewer loads its HTML and starts with the first bundled airplane.

### Choosing a bundled model

The user opens the spinner, selects a name, and the fragment changes the WebView's model `src`. The model-viewer component loads the selected local asset and allows orbiting, zooming, and auto-rotation.

### Adding a custom model

The user taps plus, enters a name and HTTPS `.glb` URL, and taps Add Model. If validation succeeds, the activity returns the values, the spinner receives a new item, the viewer opens it, and the values are saved in `custom_models.json`.

### Adding a route

The user taps the map plus button, chooses a model and two different countries, and taps Add. The map draws the route and animates a plane. The route is saved in `routes.json` so it can be redrawn later.

### Viewing progress

The user taps Progress. The fragment reads all saved route objects and displays counts and badges. These are planning-game statistics, not real-world aviation statistics.

## 10. What is good about the implementation

- The project is small enough for a beginner to follow.
- The screen responsibilities are separated into different fragments/classes.
- File I/O is moved away from the UI thread.
- Bundled models work without downloading each model.
- User input has basic validation before it is persisted.
- Routes and custom models survive normal app restarts.
- The app uses internal storage, so its JSON files are not exposed as public files to other apps.
- The progress wording correctly explains that routes do not prove real visits or flights.
- The map lifecycle methods are present, and animation callbacks are removed when the view is destroyed.

## 11. Important issues and limitations

### High priority

1. **Custom models are not available in the route dialog.** `ModelViewerFragment` can load custom model URLs, but `LiveMapFragment` has its own fixed five-item model list. A custom model therefore cannot be selected when creating a route.
2. **External JavaScript is a runtime dependency.** If `unpkg.com` is unavailable, the local HTML page may open but the 3D viewer will not function. Pinning a specific model-viewer version or bundling it would make releases more predictable.
3. **The map is not truly live.** It uses static country points and locally animated markers. There is no GPS, aircraft feed, route API, or real-time update source.
4. **No delete/edit function exists.** Route data and custom model data only grow until the app is cleared or uninstalled.

### Medium priority

5. **Route drawing is geographically approximate.** Long routes should normally follow a great-circle arc. Linear interpolation in latitude/longitude can look incorrect, especially near the date line or over long distances.
6. **Duplicate routes are allowed.** The same model and countries can be added repeatedly, and every copy increases progress.
7. **File writes are read-then-rewrite operations.** This is acceptable for a tiny educational app, but an interruption during the rewrite could leave incomplete JSON. Atomic writes or Room would be safer.
8. **Error handling is mostly logging.** Corrupt JSON is printed with `printStackTrace()` and the user is not told exactly what failed on the model/map screens.
9. **Lifecycle edge cases need testing.** A background task may finish after a fragment view has been destroyed. The progress screen guards its view update; the model and map screens would benefit from equivalent lifecycle checks and cancellation.
10. **URL validation is basic.** It checks text prefixes/suffixes, not URL parsing, content type, file size, redirects, authentication, or GLB validity.

### Lower priority / quality improvements

11. Visible labels are split between resources and hardcoded strings, which hurts localization.
12. Accessibility descriptions and large-text behavior should be tested on real devices.
13. The app's release ProGuard file contains no project-specific rules. This is not automatically wrong, but WebView and third-party-library behavior should be checked in a minified release build.
14. The README at the repository root contains unresolved Git conflict markers. It currently has two merged documentation versions separated by `<<<<<<< HEAD`, `=======`, and `>>>>>>>`. That should be resolved before publishing the repository.
15. The test suite contains only template tests. It does not test route saving, JSON parsing, progress calculations, URL validation, navigation, or model loading.

## 12. Testing status

The repository has:

- `ExampleUnitTest.kt`: only checks that `2 + 2` equals 4;
- `ExampleInstrumentedTest.kt`: only checks the package name.

These prove that the test framework templates exist, but they do not prove that the application's real features work. Useful next tests would cover:

- empty name, invalid URL, query-string URL, and valid URL cases;
- reading valid, empty, missing, and corrupt `routes.json`;
- progress counts and daily challenge boundaries;
- adding a route with the same origin and destination;
- saving and reloading a custom model;
- rotation/backgrounding while a file operation is running.

The documented build commands are:

```powershell
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:testDebugUnitTest
```

This analysis was source-based; it did not claim a successful emulator run. A real verification pass should build the debug APK and manually test all three screens with and without internet.

## 13. Recommended improvement order

If this project is being developed further, a sensible order is:

1. Resolve the README conflict markers.
2. Add real unit tests around validation, JSON, and progress calculations.
3. Add user-visible error messages and safe/atomic file writes.
4. Create one shared model catalog so custom models can also appear in the route dialog.
5. Add route/model deletion and duplicate handling.
6. Move all user-facing text to `strings.xml`.
7. Pin or bundle the model-viewer dependency and review WebView security settings.
8. Improve map routes with great-circle geometry and distance/bearing details.
9. Add a real data source only if “live flights” is truly required; that would require an API, credentials, privacy rules, and a backend/network error strategy.

## 14. Final simple summary

Think of the app as three toys sharing one little box of saved notes:

- the 3D toy shows airplane files;
- the map toy draws and animates pretend journeys;
- the progress toy counts the notes made by the map toy.

`MainActivity` chooses which toy is visible. XML files describe what each toy looks like. Java files describe what each toy does. `.glb` files are the airplane shapes. JSON files are the saved notes. Internet is needed for map pictures, the WebView library, and remote custom models. The project is a good educational prototype, but it needs stronger tests, better error handling, shared model data, and cleanup of the conflicted README before it should be treated as production-ready.
