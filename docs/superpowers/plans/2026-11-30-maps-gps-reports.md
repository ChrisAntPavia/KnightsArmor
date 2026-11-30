# Knights Armor: Maps, GPS, Report Categories & Past Reports — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace the drawn campus map with a real Google Map of UCF, pin new reports at the user's GPS location, add a category picker to the report form that shares one category list with the filter, and list submitted reports on the profile.

**Architecture:** Keep the current single-activity design (`MainActivity.showScreen()` swaps layouts). The map becomes a `MapView` inside the shared `include_campus_map.xml`, so the home, categories and pin-detail screens all get it at once. A `Category` enum is the single source of truth for categories. Reports are saved on the device in one JSON file by a small `ReportStore` class, the only place that knows about storage, so a later move to Supabase touches one file.

**Tech Stack:** Java 11, Android SDK 36/37, AGP 9.4.1, ConstraintLayout, Material3, `play-services-maps` 20.1.0, `play-services-location` 21.4.0, `org.json` (built into Android; `org.json:json:20260814` for JVM tests only).

**Spec:** The user's request of 2026-11-30 (four features: Google Map of UCF, GPS pinning, category picker on the report form, past reports on the profile), plus `ProjectPlan (1).pdf` and the ERD in `Knights Armor - Mockups and ERD-1.pdf`.

## Codebase Review (what exists today)

| Area | Current state | Touched by |
|---|---|---|
| `MainActivity.java` | One activity. `showScreen(layout)` calls `setContentView` and wires clicks with `link()` / `linkPin()`. `selectedPinColor` tints the pin popup. No data, no lifecycle overrides. | All tasks |
| `include_campus_map.xml` | A `View` with the drawn rings (`bg_campus_map`), plus 4 hard-coded `ImageView` pins (`pin_events`, `pin_water`, `pin_alerts`, `pin_events_2`). Included by home, categories and pin detail. | Task 1 |
| `screen_categories.xml` | 3 hard-coded `MaterialCheckBox`es (`cb_category_*`), UI only. They don't filter anything. | Task 2 |
| `screen_report.xml` | Photo box (does nothing), title, description, cancel/submit. Submit just goes home. | Tasks 2, 4 |
| `screen_pin_detail.xml` | Title/description are fixed strings (`@string/pin_title`, `@string/pin_description`) with no ids. Photo placeholder. | Task 4 |
| `screen_profile.xml` | Static "No reports yet" empty state (`past_reports_empty`). | Task 5 |
| `colors.xml` / `strings.xml` | `pin_events/alerts/water` colors and `category_events/alerts/water` strings already exist. | Task 2 |
| Build | `app/build.gradle.kts` and `gradle/libs.versions.toml`, no Play services yet. `local.properties` is already gitignored. | Task 1 |
| Data model | None. The ERD's **Incident Report** (ReportID, Title, Description, Location, Status, CreatedAt; exactly one Category; one User) is the target. | Task 3 |
| Tests | Only the template `ExampleUnitTest` / `ExampleInstrumentedTest`. | Task 3 |
| Emulator | `Pixel_10` uses a `google_apis_playstore` image, so Google Play services (needed by Maps) is present. | Verification |

## Global Constraints

- Language stays Java; no Kotlin sources. Keep the `showScreen()`/`link()` navigation pattern.
- The API key never goes into git. It lives in `local.properties` (already in `.gitignore`).
- UCF campus center: `28.6024, -81.2001`, initial zoom `15f`.
- Categories, in this order: Events (`pin_events` #43A047), Alerts (`pin_alerts` #E53935), Water (`pin_water` #FDD835).
- A report has exactly one category (ERD business rule).
- Main campus only (project plan, Out of Scope).
- Commit steps are suggestions. Nothing is committed or pushed without the owner's OK.

## Decisions Needed Before Starting

Each one has a recommended default. The plan below assumes the defaults.

| # | Decision | Recommended default | Why it matters |
|---|---|---|---|
| D1 | **Where reports are stored** | **On the device** (JSON file) for now; Supabase in a later plan | Local means **other phones won't see your pins**. Shared pins need a backend *and* real login, because "a user's past reports" needs a user id. That's a separate project. |
| D2 | **Location denied, or approximate only** | Let the user **tap the map to drop the pin** (Task 6) | The project plan's privacy section promises "approximate location sharing and manual pin dropping". Without Task 6, a user who says no can't post at all. Approximate location (~1–2 km) is too coarse for a campus, so it's treated like "denied". |
| D3 | **Google Cloud owner and API key** | You create one Cloud project and one key, add every teammate's debug SHA-1, and share the key privately (not in git) | Google requires a billing account on the project even though Android map loads currently cost nothing. A key restricted to your package plus SHA-1s is useless to anyone else. |
| D4 | **The 4 fake demo pins** | Remove them; the map starts empty | Fake pins would show up as "your" past reports under D1. |
| D5 | **Photo box on the pin popup** | Hide it while a report has no photo (photo upload isn't built yet) | Otherwise every popup says "Photo attached to this report" when none is. |
| D6 | **Required fields on the report form** | Title and category required; description optional | Matches the ERD (Category is mandatory). |
| D7 | **Make the category filter actually hide pins** | Not in this plan; about 10 lines once markers are data-driven | Not asked for, but the project plan lists it ("filterable by category"). |
| D8 | **Uncommitted UI work** | Commit the 5 modified files and `docs/` from the last UI change first, then branch `feature/maps-gps-reports` | Keeps this work reviewable apart from the checkpoint changes. |

## Order and Dependencies

```
Task 1  Google Map ─────────────┐
Task 2  Category enum ─► Task 3 Report + ReportStore ─┼─► Task 4 GPS + submit + markers ─► Task 6 manual pin (D2)
                                └─► Task 5 Past reports
```

Task 1 and Tasks 2→3 don't depend on each other and could run in parallel. Task 4 needs all three. Task 5 needs Task 3 (and Task 4 to have real data to show).

## Review Focus

1. **Cancel or double-tap while location is loading.** Tapping X must not post anyway, and tapping ✓ twice must not post twice. Covered in Task 4 (button disabled; result ignored if the screen changed), verified in Task 4 Step 6.
2. **Permission permanently denied** ("Don't ask again"). The user must not be stuck: the message offers **Settings** (Task 4), plus the manual pin from Task 6.
3. **Location services off or no fix.** `getCurrentLocation` returns `null`; show a message, keep the form, don't crash. Verified in Task 4 Step 6.
4. **Corrupt or missing reports file.** A missing file means an empty list. A corrupt file must **not** be silently overwritten (that would destroy every report). Tested in Task 3.
5. **Missing or bad API key** (a teammate's fresh clone). The app must still build and run; the map is just blank, and logcat says why. Verified in Task 1 Step 7.

---

### Task 1: Google Map of UCF on the home, categories and pin screens

**Files:**
- Modify: `gradle/libs.versions.toml`, `app/build.gradle.kts`, `app/src/main/AndroidManifest.xml`
- Modify: `app/src/main/res/layout/include_campus_map.xml` (replace the `View` + 4 pins with one `MapView`)
- Delete: `app/src/main/res/drawable/bg_campus_map.xml` (orphaned)
- Modify: `app/src/main/java/com/example/knightsarmor/MainActivity.java`
- Local only (never committed): `local.properties`

**Interfaces:**
- Produces: `R.id.campus_map` is a `com.google.android.gms.maps.MapView`. `MainActivity` gains `private MapView mapView` (the map on the current screen, or null), `private GoogleMap map` (set in `onMapReady`), and `private void onMapReady(GoogleMap googleMap)`, which Task 4 extends to draw markers.

- [ ] **Step 1: API key setup (manual, owner does this, D3)**
  1. In Google Cloud Console, create a project, attach billing, and enable **Maps SDK for Android**.
  2. Get the debug SHA-1: `.\gradlew.bat signingReport` (variant `debug`, line `SHA1:`).
  3. Create an API key and restrict it. **Application restriction:** Android apps, package `com.example.knightsarmor` plus each teammate's SHA-1. **API restriction:** Maps SDK for Android only.
  4. Set a budget alert on the billing account.
  5. Add `MAPS_API_KEY=<key>` to `local.properties`.

- [ ] **Step 2: Add dependencies**
  - `libs.versions.toml`: `playServicesMaps = "20.1.0"` → `play-services-maps = { group = "com.google.android.gms", name = "play-services-maps", version.ref = "playServicesMaps" }`, and `playServicesLocation = "21.4.0"` → `play-services-location` likewise (used in Task 4; added now so the build file changes once).
  - `app/build.gradle.kts`: `implementation(libs.play.services.maps)` and `implementation(libs.play.services.location)`.

- [ ] **Step 3: Inject the key without committing it**
  In `app/build.gradle.kts`, read `MAPS_API_KEY` from `rootProject.file("local.properties")` with `java.util.Properties` (default `""` when the file or key is missing, so teammates without a key still build). Set `defaultConfig { manifestPlaceholders["MAPS_API_KEY"] = key }`. In the manifest's `<application>`, add `<meta-data android:name="com.google.android.geo.API_KEY" android:value="${MAPS_API_KEY}" />`.

- [ ] **Step 4: Swap the drawn map for a `MapView`**
  `include_campus_map.xml` becomes a single `com.google.android.gms.maps.MapView` with `android:id="@+id/campus_map"` filling its parent. Drop the 1:1 ratio, because a real map should use the whole area. Delete the 4 pin `ImageView`s and `bg_campus_map.xml`. In `MainActivity`, delete `linkPin()`, its 4 calls and `selectedPinColor`. Leave the pin-detail tint block for Task 4 to rewrite.

- [ ] **Step 5: Forward the lifecycle to the `MapView`**
  `MapView` only draws if it gets the activity's lifecycle calls.
  - In `showScreen()`, **before** `setContentView`: if `mapView != null`, call `onPause()`, `onStop()` and `onDestroy()`, then null both `mapView` and `map`.
  - **After** `setContentView`: `mapView = findViewById(R.id.campus_map)`. If it's non-null, call `onCreate(null)`, then `onStart()` if `getLifecycle().getCurrentState().isAtLeast(STARTED)`, and `onResume()` if at least `RESUMED`. Then call `getMapAsync(this::onMapReady)`. The state checks stop the first screen from being resumed twice.
  - Override `onStart`, `onResume`, `onPause`, `onStop`, `onDestroy` and `onLowMemory` to forward to `mapView` when it's non-null.

- [ ] **Step 6: Center on UCF, dark style**
  `onMapReady(GoogleMap googleMap)`: store it in `map`, call `map.setMapColorScheme(MapColorScheme.DARK)` to match the app's dark theme, and `map.moveCamera(CameraUpdateFactory.newLatLngZoom(new LatLng(28.6024, -81.2001), 15f))`.

- [ ] **Step 7: Verify**
  - `.\gradlew.bat assembleDebug` → `BUILD SUCCESSFUL`. Install and open Home: the UCF main campus (Memorial Mall / Student Union near the center) shows in dark style, and pinch and drag work.
  - Open Categories: the map is behind the panel. Go back and forth between screens 5 times with no crash, and `adb logcat | findstr /i "AndroidRuntime"` shows nothing.
  - **Review Focus 5:** blank out `MAPS_API_KEY` and rebuild. The app runs, the map is blank, and logcat shows `Authorization failure`. Then restore the key.

- [ ] **Step 8: Commit** (if approved): `feat: show Google Map of UCF on campus map screens`

---

### Task 2: One category list for the filter and the report form

**Files:**
- Create: `app/src/main/java/com/example/knightsarmor/Category.java`
- Create: `app/src/main/res/layout/item_category_checkbox.xml`, `app/src/main/res/layout/item_category_chip.xml`
- Modify: `screen_categories.xml` (3 checkboxes → empty `LinearLayout` `@+id/category_list`), `screen_report.xml` (add `ChipGroup` `@+id/report_category` between title and description), `strings.xml`, `MainActivity.java`

**Interfaces:**
- Produces: `public enum Category { EVENTS(R.string.category_events, R.color.pin_events), ALERTS(R.string.category_alerts, R.color.pin_alerts), WATER(R.string.category_water, R.color.pin_water); public final @StringRes int label; public final @ColorRes int color; }`. Stored and parsed by `name()` / `valueOf()`. Each report-form chip carries its `Category` as the view tag.

- [ ] **Step 1: Create `Category.java`** exactly as in the Interfaces block. This enum is the only place categories are listed. Adding one later means adding one constant (plus its string and color).

- [ ] **Step 2: Build the filter from the enum**
  `item_category_checkbox.xml` holds one `MaterialCheckBox` with `style="@style/KA.CategoryRow"` and `android:checked="true"`. In `showScreen()`, when `R.id.category_list` exists, inflate one row per `Category.values()` and set its text from `label`. The screen should look exactly like today's.

- [ ] **Step 3: Category picker on the report form**
  - `screen_report.xml`: add `com.google.android.material.chip.ChipGroup` with id `report_category`, `app:singleSelection="true"`, `app:selectionRequired="true"` and 16dp top margin, placed under `input_pin_title`. Re-point `input_pin_description`'s top constraint to it. Put a `TextView` label "Category" (`ka_text_secondary`, 14sp) directly above it.
  - `item_category_chip.xml`: one `Chip` with `style="@style/Widget.Material3.Chip.Filter"`.
  - In `showScreen()`, when `R.id.report_category` exists, inflate one chip per category, with text from `label`, chip stroke set to the category `color`, and `setTag(category)`. **No chip is pre-selected (D6).**
  - New string: `category_label` "Category".

- [ ] **Step 4: Verify**
  Build and install. The Categories panel shows Events, Alerts, Water, all checked, toggleable, no pin icons (unchanged from today). The report form shows 3 chips in the same order, and only one can be selected at a time.
  **Consistency check:** temporarily add a 4th enum constant (reuse the `pin_events` color) and confirm it shows in **both** places. Then remove it.

- [ ] **Step 5: Commit** (if approved): `feat: share one Category enum between filter and report form`

---

### Task 3: Report model and on-device storage

**Files:**
- Create: `app/src/main/java/com/example/knightsarmor/Report.java`, `app/src/main/java/com/example/knightsarmor/ReportStore.java`
- Create: `app/src/test/java/com/example/knightsarmor/ReportStoreTest.java`
- Modify: `gradle/libs.versions.toml` + `app/build.gradle.kts` (`testImplementation("org.json:json:20260814")`, because Android's `org.json` is stubbed in JVM unit tests)

**Interfaces:**
- Consumes: `Category` (Task 2).
- Produces:
  - `public final class Report { public final String id; public final String title; public final String description; public final Category category; public final double latitude; public final double longitude; public final long createdAt; }`, with an all-fields constructor, `JSONObject toJson()` and `static Report fromJson(JSONObject o) throws JSONException`. Field names follow the ERD's Incident Report, so a later Supabase table maps 1:1. `id` is a `UUID.randomUUID().toString()` and `createdAt` is epoch millis.
  - `public final class ReportStore { public ReportStore(File file); public List<Report> loadAll() throws IOException; public void add(Report report) throws IOException; }`. `loadAll()` returns newest first. `MainActivity` builds it as `new ReportStore(new File(getFilesDir(), "reports.json"))`.
  - **Left out on purpose** (no feature uses them yet): `userId` (no real login; under D1 every stored report is yours), `status` (moderation), `building`, and media.

- [ ] **Step 1: Write the failing tests** (`ReportStoreTest`, JUnit4 + `TemporaryFolder`)
  ```java
  @Test public void missingFile_loadsEmpty()            // new ReportStore(new File(tmp, "none.json")).loadAll().isEmpty()
  @Test public void add_thenLoad_roundTripsAllFields()  // every field equal after add → new ReportStore(sameFile).loadAll().get(0)
  @Test public void loadAll_isNewestFirst()             // add createdAt=1000 then 2000 → ids in order [2000's, 1000's]
  @Test public void corruptFile_addThrows_fileUntouched() // write "not json"; assertThrows(IOException, () -> store.add(r)); file content still "not json"
  ```

- [ ] **Step 2: Run them and see them fail**
  `.\gradlew.bat testDebugUnitTest --tests "*ReportStoreTest"` → compile failure (classes missing).

- [ ] **Step 3: Implement `Report` and `ReportStore`**
  - The file holds a JSON array.
  - `loadAll()`: a missing file → empty list. Wrap `JSONException` in `IOException` so the caller sees one error type. Sort by `createdAt` descending.
  - `add()`: `loadAll()`, append, then write to `reports.json.tmp` and `Files.move(tmp, file, REPLACE_EXISTING, ATOMIC_MOVE)`, so a crash mid-write can't corrupt the file.
  - Add the comment `// shortcut: rewrites the whole file per save on the main thread, fine for hundreds of reports; replace with Supabase (D1) or Room when reports are shared or numerous`.

- [ ] **Step 4: Run tests** → 4 passed.

- [ ] **Step 5: Commit** (if approved): `feat: add Report model and on-device ReportStore`

---

### Task 4: GPS location, posting a report, and pins on the map

**Files:**
- Modify: `AndroidManifest.xml` (add `ACCESS_FINE_LOCATION` and `ACCESS_COARSE_LOCATION`. Android 12+ requires asking for both together. `INTERNET` comes in automatically with the Maps library.)
- Modify: `screen_pin_detail.xml` (add ids `pin_detail_title` and `pin_detail_description` to the two `TextView`s)
- Modify: `strings.xml`, `MainActivity.java`

**Interfaces:**
- Consumes: `map` / `onMapReady` (Task 1), `Category` and the chip tags (Task 2), `Report` and `ReportStore` (Task 3).
- Produces: `private ReportStore store` (created in `onCreate` as `new ReportStore(new File(getFilesDir(), "reports.json"))`, also used by Task 5), `private Report selectedReport` (the report shown on the pin popup; replaces `selectedPinColor`), `private Report focusReport` (where the camera centers after posting), and `private int currentLayout` (set in `showScreen`). The permission launcher `registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), ...)` is registered in `onCreate`.

- [ ] **Step 1: Submit flow (replace `link(R.id.btn_submit_report, ...)` with a real handler)**
  1. Validate. If the trimmed title is empty → `input_pin_title.setError(...)`. If no chip is checked → Snackbar "Pick a category". Either way, stop.
  2. Capture title, description and category **now**, then disable `btn_submit_report` (**Review Focus 1**).
  3. If `ACCESS_FINE_LOCATION` is granted → Step 2. Otherwise launch the permission request for both permissions. The result callback continues only if FINE was granted. If only COARSE or nothing was granted (D2) → re-enable submit and show Snackbar "Precise location is needed to pin your report", with a **Settings** action that opens `Settings.ACTION_APPLICATION_DETAILS_SETTINGS` for this package (**Review Focus 2**). If Task 6 is approved, this branch goes to manual placement instead.

- [ ] **Step 2: Get the current location**
  Call `LocationServices.getFusedLocationProviderClient(this).getCurrentLocation(new CurrentLocationRequest.Builder().setPriority(Priority.PRIORITY_HIGH_ACCURACY).setDurationMillis(10_000).build(), null)`.
  - **On success:** if `currentLayout != R.layout.screen_report`, ignore it (the user cancelled, **Review Focus 1**). If the location is `null` → re-enable submit and show Snackbar "Couldn't get your location. Make sure location is on, then try again." (**Review Focus 3**). Otherwise → Step 3.
  - **On failure:** same message as `null`.

- [ ] **Step 3: Save and show it**
  Build `new Report(UUID, title, description, category, lat, lng, System.currentTimeMillis())` and call `store.add(...)`. On `IOException` → Snackbar "Couldn't save your report", re-enable submit, and keep the form. Otherwise set `focusReport = report` and `showScreen(R.layout.screen_home)`.

- [ ] **Step 4: Markers and the user's position on every map**
  Extend `onMapReady`:
  - For each `store.loadAll()` report, add a marker with `addMarker(new MarkerOptions().position(...).title(report.title).icon(BitmapDescriptorFactory.defaultMarker(hue)))` and `marker.setTag(report)`. Get `hue` from `Color.colorToHSV(getColor(category.color), hsv); hsv[0]`, so pins match the category colors. If `loadAll` throws → Snackbar "Couldn't load reports" and no markers.
  - **Camera:** on the pin-detail screen, center on `selectedReport`. If `focusReport != null`, center on it at zoom 17 and clear it. Otherwise use the UCF center from Task 1.
  - If FINE is granted → `map.setMyLocationEnabled(true)` (the blue dot).
  - `map.setOnMarkerClickListener(m -> { selectedReport = (Report) m.getTag(); showScreen(R.layout.screen_pin_detail); return true; })`.

- [ ] **Step 5: Fill the pin popup from the report**
  Replace the `selectedPinColor` block in `showScreen()`. When `R.id.pin_detail_icon` exists and `selectedReport != null`, set the title and description text, tint the icon and divider with `selectedReport.category.color`, and set `pin_detail_photo` to `GONE` (D5).

- [ ] **Step 6: Verify on the emulator**
  - Set the location to campus: `adb emu geo fix -81.2001 28.6024` (longitude first). Post "Test alert" / Alerts. You land on Home, centered on a **red** pin at the Student Union, next to the blue dot. Tap it: the popup shows "Test alert", a red icon and divider, and no photo box.
  - Post one Events (green) and one Water (yellow) report. Each pin has its category color.
  - Force-stop and reopen the app: all 3 pins are still there.
  - **Denied:** `adb shell pm revoke com.example.knightsarmor android.permission.ACCESS_FINE_LOCATION`, then post and pick "Don't allow". You get the Snackbar with **Settings**, and the form keeps its text. Then `pm grant` it back.
  - **Location off:** `adb shell cmd location set-location-enabled false` → post → you get the "Couldn't get your location" message and nothing is posted. Then set it back to `true`.
  - **Double tap / cancel:** turn location off, tap ✓ twice quickly, then X. Turn location back on. `adb shell run-as com.example.knightsarmor cat files/reports.json` shows the same number of reports as before.
  - **Validation:** a blank title or no category is blocked with a message.

- [ ] **Step 7: Commit** (if approved): `feat: pin new reports at the user's GPS location`

---

### Task 5: Past reports on the profile

**Files:**
- Create: `app/src/main/res/layout/item_past_report.xml` (a row: `ic_pin` tinted with the category color, the title, and "Category · 5 min ago")
- Modify: `screen_profile.xml` (add a `ScrollView` → `LinearLayout` with id `past_reports_list` in the same space as `past_reports_empty`), `MainActivity.java`

**Interfaces:**
- Consumes: `ReportStore.loadAll()` (Task 3), `Category.label/color` (Task 2).

- [ ] **Step 1: Fill the list**
  In `showScreen()`, when `R.id.past_reports_list` exists, call `store.loadAll()`.
  - **Empty** → show `past_reports_empty` and hide the list.
  - **Otherwise** → hide the empty state and inflate one `item_past_report` per report, newest first. The time comes from `DateUtils.getRelativeTimeSpanString(report.createdAt)`.
  - On `IOException` → show the empty state plus Snackbar "Couldn't load reports".
  - Add the comment `// shortcut: inflates every row, fine for dozens; switch to RecyclerView if lists get long`.

- [ ] **Step 2: Verify**
  - A fresh install (`adb shell pm clear com.example.knightsarmor`) → Profile shows "No reports yet".
  - Post 2 reports → Profile lists both, newest first, with the right colors and "Just now" / "1 minute ago".
  - The list survives a force-stop.

- [ ] **Step 3: Commit** (if approved): `feat: show submitted reports on profile`

---

### Task 6 (only if D2 = manual pin): Drop the pin by hand when GPS isn't allowed

**Files:** Modify `MainActivity.java`, `strings.xml`

**Interfaces:**
- Consumes: the Task 4 submit flow and `map`.
- Produces: `private Report pendingReport`, a validated report waiting for a position.

- [ ] **Step 1: Ask the user to tap the map**
  In Task 4 Step 1's denied/coarse branch: store title, description and category in `pendingReport` (with `0, 0` coordinates), call `showScreen(R.layout.screen_home)`, and show an indefinite Snackbar "Tap the map where this is happening", with **Cancel**.
  - In `onMapReady`, when `pendingReport != null`, set `map.setOnMapClickListener(latLng -> save(pendingReport with latLng))`. That save reuses Task 4 Step 3's logic, extracted into `private void save(String title, String description, Category category, double lat, double lng)`, and then clears `pendingReport`.
  - **Cancel** clears `pendingReport`.

- [ ] **Step 2: Verify**
  Revoke the permission → post → land on Home with the prompt → tap near the Library → the pin appears there with the right color and is listed on Profile. If you cancel instead, nothing is saved.

- [ ] **Step 3: Commit** (if approved): `feat: manual pin placement when location is not shared`

---

## Risks

- **API key in the APK.** Android Maps keys are always readable from the app. The protection is the package + SHA-1 restriction and the API restriction from Task 1 Step 1, not secrecy. Never put it in git: Google scans public repos and will flag it.
- **Billing.** A billing account (card) is required. Android map loads are currently free, but confirm on Google's pricing page when you set it up, and keep the budget alert.
- **Navigation resets.** Today's design rebuilds the screen on rotation or when Android kills the app in the background (for example, while you're in Settings granting permission). The app reopens at the Welcome screen and a half-typed report is lost. This already happens now; it isn't fixed in this plan.
- **Local storage (D1).** Reports exist on one phone only, and uninstalling deletes them. Shared, real-time pins need the Supabase backend and login from the project plan.
- **Emulator location.** The emulator defaults to Mountain View, CA. Always run `adb emu geo fix -81.2001 28.6024` before testing, or reports land in California.

## Not in This Plan (named so nothing is silently dropped)

Photo upload for reports, a working category filter (D7), keeping the camera inside campus bounds, tapping a past report to open it, report status/moderation, and real UCF login.
