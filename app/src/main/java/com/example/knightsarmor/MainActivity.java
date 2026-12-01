package com.example.knightsarmor;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.ImageDecoder;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.format.DateUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.activity.SystemBarStyle;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.Lifecycle;

import com.google.android.gms.location.CurrentLocationRequest;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;
import com.google.android.gms.maps.CameraUpdateFactory;
import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.MapView;
import com.google.android.gms.maps.model.BitmapDescriptorFactory;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.MapColorScheme;
import com.google.android.gms.maps.model.Marker;
import com.google.android.gms.maps.model.MarkerOptions;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.snackbar.Snackbar;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class MainActivity extends AppCompatActivity {
    private static final String SCREEN_STATE = "screen";
    private static final String REPORT_DRAFT_STATE = "reportDraft";
    private static final String REPORT_TITLE = "title";
    private static final String REPORT_DESCRIPTION = "description";
    private static final String REPORT_CATEGORY = "category";
    private static final String REPORT_PHOTO = "photo";

    private final WeatherScreen weatherScreen = new WeatherScreen(this);
    private Bundle reportDraft = new Bundle();
    private int currentScreen;

    private static final LatLng UCF_CENTER = new LatLng(28.6024, -81.2001);
    private static final float UCF_ZOOM = 15f;
    private static final float REPORT_ZOOM = 17f;

    // Map on the current screen (null on screens without one)
    private MapView mapView;
    private GoogleMap map;

    private ReportStore store; // this phone's reports: always saved here first
    private final SharedReportFeed feed = new SharedReportFeed(); // everyone's reports
    private Runnable stopFeed;
    private List<Report> sharedReports = Collections.emptyList();
    private final Set<String> sending = new HashSet<>(); // report ids being sent to the server
    private boolean feedErrorShown;
    private boolean askedLocalNetwork;
    private final Set<Category> visibleCategories = EnumSet.allOf(Category.class); // the Categories filter

    private Report selectedReport; // shown on the pin popup
    private Report focusReport;    // just posted; the next map centers on it
    private Report pendingReport;  // validated form waiting for a location (GPS or a tap on the map)
    private Snackbar placePinPrompt;
    private ActivityResultLauncher<String[]> locationPermission;

    private final ActivityResultLauncher<String[]> pickPhoto = registerForActivityResult(
            new ActivityResultContracts.OpenDocument(), uri -> {
                if (uri == null || currentScreen != R.layout.screen_report) return;
                reportDraft.putString(REPORT_PHOTO, uri.toString());
                updatePhotoLabel();
            });

    private final ActivityResultLauncher<String> localNetworkPermission = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(), granted -> {
                if (!granted) showMessage(R.string.error_local_network);
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // Knights Armor is always dark, so keep the system bar icons light
        EdgeToEdge.enable(this, SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT));
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(android.R.id.content), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });
        store = new ReportStore(new File(getFilesDir(), "reports.json"));
        locationPermission = registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), granted -> {
            if (hasPreciseLocation()) {
                fetchLocation();
            } else {
                askToPlacePin(R.string.place_pin_prompt);
            }
        });
        int firstScreen = R.layout.activity_main;
        if (savedInstanceState != null) {
            firstScreen = savedInstanceState.getInt(SCREEN_STATE, firstScreen);
            Bundle savedDraft = savedInstanceState.getBundle(REPORT_DRAFT_STATE);
            if (savedDraft != null) {
                reportDraft = savedDraft;
            }
        }
        showScreen(firstScreen);
    }

    // Rotation is handled in place (configChanges in the manifest), so this only matters
    // when Android closes the app in the background
    @Override
    protected void onSaveInstanceState(Bundle outState) {
        saveReportDraft();
        if (currentScreen == R.layout.screen_weather || currentScreen == R.layout.screen_report) {
            outState.putInt(SCREEN_STATE, currentScreen);
        }
        outState.putBundle(REPORT_DRAFT_STATE, reportDraft);
        super.onSaveInstanceState(outState);
    }

    private void showScreen(int layout) {
        if (placePinPrompt != null) {
            placePinPrompt.dismiss();
            placePinPrompt = null;
        }
        destroyMap();
        saveReportDraft();
        setContentView(layout);
        currentScreen = layout;
        link(R.id.btn_login, R.layout.screen_onboarding);
        link(R.id.btn_continue, R.layout.screen_home);
        link(R.id.btn_filter, R.layout.screen_categories);
        link(R.id.btn_close_categories, R.layout.screen_home);
        link(R.id.btn_close_pin, R.layout.screen_home);
        link(R.id.scrim, R.layout.screen_home);
        link(R.id.nav_map, R.layout.screen_home);
        link(R.id.nav_weather, R.layout.screen_weather);
        link(R.id.nav_report, R.layout.screen_report);
        link(R.id.nav_profile, R.layout.screen_profile);
        addCategoryViews();
        if (layout == R.layout.screen_weather) {
            weatherScreen.show();
        } else if (layout == R.layout.screen_report) {
            EditText title = findViewById(R.id.input_pin_title);
            EditText description = findViewById(R.id.input_pin_description);
            title.setText(reportDraft.getString(REPORT_TITLE));
            description.setText(reportDraft.getString(REPORT_DESCRIPTION));
            updatePhotoLabel();
            findViewById(R.id.photo_picker).setOnClickListener(v -> pickPhoto.launch(new String[]{"image/*"}));
            findViewById(R.id.btn_cancel_report).setOnClickListener(v -> closeReport());
            findViewById(R.id.btn_submit_report).setOnClickListener(v -> submitReport());
        } else if (layout == R.layout.screen_pin_detail && selectedReport != null) {
            showPinDetail(selectedReport);
        }
        showPastReports();
        createMap();
    }

    private void showPinDetail(Report report) {
        int color = getColor(report.category.color);
        ((TextView) findViewById(R.id.pin_detail_title)).setText(report.title);
        TextView description = findViewById(R.id.pin_detail_description);
        description.setText(report.description);
        description.setVisibility(report.description.isEmpty() ? View.GONE : View.VISIBLE);
        ((ImageView) findViewById(R.id.pin_detail_icon)).setImageTintList(ColorStateList.valueOf(color));
        findViewById(R.id.pin_detail_divider).setBackgroundColor(color);

        ImageView photo = findViewById(R.id.pin_detail_photo);
        File local = photoFile(report.id);
        if (local.exists()) {
            photo.setImageBitmap(BitmapFactory.decodeFile(local.getPath()));
            photo.setVisibility(View.VISIBLE);
        } else if (report.hasPhoto) { // posted from another phone: download it
            feed.photo(report.id, bitmap -> {
                if (currentScreen != R.layout.screen_pin_detail || selectedReport != report) return;
                if (bitmap == null) {
                    showMessage(R.string.error_photo_unavailable);
                } else {
                    photo.setImageBitmap(bitmap);
                    photo.setVisibility(View.VISIBLE);
                }
            });
        }
    }

    // shortcut: inflates every row, fine for dozens; switch to RecyclerView if lists get long
    private void showPastReports() {
        ViewGroup list = findViewById(R.id.past_reports_list);
        if (list == null) {
            return;
        }
        List<Report> reports;
        try {
            reports = store.loadAll();
        } catch (IOException e) {
            reports = Collections.emptyList();
            showMessage(R.string.error_load_failed);
        }
        for (Report report : reports) {
            View row = getLayoutInflater().inflate(R.layout.item_past_report, list, false);
            ((ImageView) row.findViewById(R.id.past_report_icon))
                    .setImageTintList(ColorStateList.valueOf(getColor(report.category.color)));
            ((TextView) row.findViewById(R.id.past_report_title)).setText(report.title);
            ((TextView) row.findViewById(R.id.past_report_meta)).setText(getString(R.string.past_report_meta,
                    getString(report.category.label), DateUtils.getRelativeTimeSpanString(report.createdAt)));
            list.addView(row);
        }
        list.setVisibility(reports.isEmpty() ? View.GONE : View.VISIBLE);
        findViewById(R.id.past_reports_empty).setVisibility(reports.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void saveReportDraft() {
        if (currentScreen == R.layout.screen_report) {
            EditText title = findViewById(R.id.input_pin_title);
            EditText description = findViewById(R.id.input_pin_description);
            reportDraft.putString(REPORT_TITLE, title.getText().toString());
            reportDraft.putString(REPORT_DESCRIPTION, description.getText().toString());
            int checkedChip = ((ChipGroup) findViewById(R.id.report_category)).getCheckedChipId();
            reportDraft.putString(REPORT_CATEGORY,
                    checkedChip == View.NO_ID ? null : ((Category) findViewById(checkedChip).getTag()).name());
        }
    }

    private void updatePhotoLabel() {
        ((TextView) findViewById(R.id.photo_label)).setText(
                reportDraft.containsKey(REPORT_PHOTO) ? R.string.photo_attached : R.string.add_photo);
    }

    // Cancel, or a report that was just saved: the form starts empty next time
    private void closeReport() {
        pendingReport = null; // also stops a report still waiting for a location
        showScreen(R.layout.screen_home);
        reportDraft.clear();
    }

    private void link(int viewId, int layout) {
        View view = findViewById(viewId);
        if (view != null) {
            view.setOnClickListener(v -> {
                if (currentScreen != layout) {
                    pendingReport = null; // navigating away cancels a report still waiting for a location
                    showScreen(layout);
                }
            });
        }
    }

    // Fills the Categories filter and the New Report picker from the same Category list
    private void addCategoryViews() {
        LayoutInflater inflater = getLayoutInflater();
        ViewGroup filterList = findViewById(R.id.category_list);
        ViewGroup reportPicker = findViewById(R.id.report_category);
        for (Category category : Category.values()) {
            if (filterList != null) {
                CompoundButton row = (CompoundButton) inflater.inflate(R.layout.item_category_checkbox, filterList, false);
                row.setText(category.label);
                row.setChecked(visibleCategories.contains(category));
                row.setOnCheckedChangeListener((box, checked) -> {
                    if (checked) visibleCategories.add(category);
                    else visibleCategories.remove(category);
                });
                filterList.addView(row);
            }
            if (reportPicker != null) {
                Chip chip = (Chip) inflater.inflate(R.layout.item_category_chip, reportPicker, false);
                chip.setText(category.label);
                chip.setChipStrokeColor(ColorStateList.valueOf(getColor(category.color)));
                chip.setTag(category);
                reportPicker.addView(chip);
                chip.setChecked(category.name().equals(reportDraft.getString(REPORT_CATEGORY)));
            }
        }
    }

    private void submitReport() {
        EditText titleInput = findViewById(R.id.input_pin_title);
        EditText descriptionInput = findViewById(R.id.input_pin_description);
        ChipGroup picker = findViewById(R.id.report_category);
        String title = titleInput.getText().toString().trim();
        if (title.isEmpty()) {
            titleInput.setError(getString(R.string.error_title_required));
            return;
        }
        int checkedChip = picker.getCheckedChipId();
        if (checkedChip == View.NO_ID) {
            showMessage(R.string.error_pick_category);
            return;
        }
        Category category = (Category) findViewById(checkedChip).getTag();
        pendingReport = new Report(UUID.randomUUID().toString(), title, descriptionInput.getText().toString().trim(),
                category, 0, 0, System.currentTimeMillis(), reportDraft.containsKey(REPORT_PHOTO));
        // Blocks a second tap from posting the same report twice
        findViewById(R.id.btn_submit_report).setEnabled(false);
        if (hasPreciseLocation()) {
            fetchLocation();
        } else {
            locationPermission.launch(new String[]{
                    Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION});
        }
    }

    @SuppressLint("MissingPermission") // only called once ACCESS_FINE_LOCATION is granted
    private void fetchLocation() {
        Report waiting = pendingReport;
        CurrentLocationRequest request = new CurrentLocationRequest.Builder()
                .setPriority(Priority.PRIORITY_HIGH_ACCURACY)
                .setDurationMillis(10_000)
                .build();
        LocationServices.getFusedLocationProviderClient(this).getCurrentLocation(request, null)
                .addOnSuccessListener(this, location -> {
                    if (!stillWaitingFor(waiting)) return;
                    if (location == null) {
                        onLocationUnavailable();
                    } else if (!Campus.contains(location.getLatitude(), location.getLongitude())) {
                        askToPlacePin(R.string.place_pin_off_campus);
                    } else {
                        save(location.getLatitude(), location.getLongitude());
                    }
                })
                .addOnFailureListener(this, e -> {
                    if (stillWaitingFor(waiting)) onLocationUnavailable();
                });
    }

    // False once the user cancelled or left the form while the location was loading
    private boolean stillWaitingFor(Report waiting) {
        return waiting != null && waiting == pendingReport && currentScreen == R.layout.screen_report;
    }

    // No usable GPS location (not shared, or off campus): the user drops the pin by tapping the map (onMapReady)
    private void askToPlacePin(int message) {
        if (pendingReport == null || currentScreen != R.layout.screen_report) return;
        showScreen(R.layout.screen_home);
        placePinPrompt = Snackbar.make(findViewById(android.R.id.content), message, Snackbar.LENGTH_INDEFINITE)
                .setAnchorView(R.id.bottom_bar)
                .setAction(R.string.action_cancel, v -> {
                    pendingReport = null;
                    placePinPrompt = null;
                    if (map != null) map.setOnMapClickListener(null);
                });
        placePinPrompt.show();
    }

    private void onLocationUnavailable() {
        enableSubmit();
        showMessage(R.string.error_location_unavailable);
    }

    private void save(double latitude, double longitude) {
        Report p = pendingReport;
        Report report = new Report(p.id, p.title, p.description, p.category, latitude, longitude, p.createdAt, p.hasPhoto);
        String photo = reportDraft.getString(REPORT_PHOTO);
        try {
            if (photo != null) savePhoto(Uri.parse(photo), photoFile(report.id));
        } catch (IOException | RuntimeException e) {
            enableSubmit();
            showMessage(R.string.error_photo_failed);
            return;
        }
        try {
            store.add(report);
        } catch (IOException e) {
            enableSubmit();
            showMessage(R.string.error_save_failed);
            return;
        }
        focusReport = report;
        closeReport();
        showMessage(R.string.report_posted);
        share(report, true);
    }

    // Sends a saved report to the shared server; if it can't, the next successful check retries (shareMissing)
    private void share(Report report, boolean tellUser) {
        if (!sending.add(report.id)) return;
        feed.publish(report, report.hasPhoto ? photoFile(report.id) : null,
                () -> sending.remove(report.id),
                () -> {
                    sending.remove(report.id);
                    if (tellUser) showMessage(R.string.error_share_failed);
                });
    }

    // Reports saved here while the server was unreachable
    private void shareMissing(List<Report> onServer) {
        Set<String> ids = new HashSet<>();
        for (Report r : onServer) ids.add(r.id);
        try {
            for (Report mine : store.loadAll()) {
                // the server only accepts on-campus reports; older off-campus test pins stay on this phone
                if (!ids.contains(mine.id) && Campus.contains(mine.latitude, mine.longitude)) share(mine, false);
            }
        } catch (IOException ignored) {
            // the map already shows "Couldn't load reports" for a broken file
        }
    }

    // Copies the picked photo into app storage as a JPEG of at most ~800px, so it survives and can be uploaded.
    // shortcut: decodes on the main thread when the report is saved; move to a background thread if big photos stutter
    private void savePhoto(Uri uri, File out) throws IOException {
        Bitmap bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(getContentResolver(), uri),
                (decoder, info, source) -> {
                    int largest = Math.max(info.getSize().getWidth(), info.getSize().getHeight());
                    decoder.setTargetSampleSize(Math.max(1, (largest + 799) / 800));
                    decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                });
        File folder = out.getParentFile();
        if (!folder.isDirectory() && !folder.mkdirs()) throw new IOException("Can't create " + folder);
        try (OutputStream stream = new FileOutputStream(out)) {
            bitmap.compress(Bitmap.CompressFormat.JPEG, 80, stream);
        } finally {
            bitmap.recycle();
        }
    }

    private File photoFile(String reportId) {
        return new File(new File(getFilesDir(), "photos"), reportId + ".jpg");
    }

    private void enableSubmit() {
        View submit = findViewById(R.id.btn_submit_report);
        if (submit != null) submit.setEnabled(true);
    }

    private boolean hasPreciseLocation() {
        return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    private void showMessage(int message) {
        Snackbar.make(findViewById(android.R.id.content), message, Snackbar.LENGTH_LONG).show();
    }

    // MapView only draws if it is walked through the activity's lifecycle, so the new
    // screen's map catches up to wherever the activity is now (created, started or resumed)
    private void createMap() {
        mapView = findViewById(R.id.campus_map);
        if (mapView == null) {
            return;
        }
        mapView.onCreate(null);
        Lifecycle.State state = getLifecycle().getCurrentState();
        if (state.isAtLeast(Lifecycle.State.STARTED)) {
            mapView.onStart();
            startFeed();
        }
        if (state.isAtLeast(Lifecycle.State.RESUMED)) {
            mapView.onResume();
        }
        mapView.getMapAsync(this::onMapReady);
    }

    private void destroyMap() {
        stopFeed();
        if (mapView != null) {
            mapView.onPause();
            mapView.onStop();
            mapView.onDestroy();
        }
        mapView = null;
        map = null;
    }

    // Checks the shared server for everyone's reports while a map is on screen
    private void startFeed() {
        if (stopFeed != null) return;
        requestLocalNetworkIfNeeded();
        stopFeed = feed.observe(reports -> {
            feedErrorShown = false;
            sharedReports = reports;
            shareMissing(reports);
            if (map != null) {
                map.clear();
                addMarkers();
            }
        }, () -> {
            // say it once per outage, and never over the "tap the map" prompt
            if (feedErrorShown || placePinPrompt != null) return;
            feedErrorShown = true;
            showMessage(R.string.error_feed_unavailable);
        });
    }

    private void stopFeed() {
        if (stopFeed != null) {
            stopFeed.run();
            stopFeed = null;
        }
    }

    // Android 17 asks before an app talks to devices on the local network, like the debug server
    private void requestLocalNetworkIfNeeded() {
        String permission = "android.permission.ACCESS_LOCAL_NETWORK";
        if (!BuildConfig.DEBUG || askedLocalNetwork || Build.VERSION.SDK_INT < 37
                || checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED) return;
        askedLocalNetwork = true;
        localNetworkPermission.launch(permission);
    }

    @SuppressLint("MissingPermission") // the blue dot is only enabled after hasPreciseLocation()
    private void onMapReady(GoogleMap googleMap) {
        map = googleMap;
        map.setMapColorScheme(MapColorScheme.DARK);
        if (currentScreen == R.layout.screen_pin_detail && selectedReport != null) {
            map.moveCamera(CameraUpdateFactory.newLatLngZoom(positionOf(selectedReport), REPORT_ZOOM));
        } else if (focusReport != null) {
            map.moveCamera(CameraUpdateFactory.newLatLngZoom(positionOf(focusReport), REPORT_ZOOM));
            focusReport = null;
        } else {
            map.moveCamera(CameraUpdateFactory.newLatLngZoom(UCF_CENTER, UCF_ZOOM));
        }
        if (hasPreciseLocation()) {
            map.setMyLocationEnabled(true);
        }
        addMarkers();
        if (pendingReport != null && currentScreen == R.layout.screen_home) {
            map.setOnMapClickListener(latLng -> {
                if (!Campus.contains(latLng.latitude, latLng.longitude)) {
                    if (placePinPrompt != null) placePinPrompt.setText(R.string.error_off_campus_tap);
                    return;
                }
                save(latLng.latitude, latLng.longitude);
            });
        }
        map.setOnMarkerClickListener(marker -> {
            selectedReport = (Report) marker.getTag();
            showScreen(R.layout.screen_pin_detail);
            return true;
        });
    }

    // One pin per report (this phone's and the shared server's), in its category's color,
    // for the categories ticked in the filter
    private void addMarkers() {
        Map<String, Report> all = new LinkedHashMap<>();
        for (Report r : sharedReports) all.put(r.id, r);
        try {
            for (Report r : store.loadAll()) all.put(r.id, r);
        } catch (IOException e) {
            showMessage(R.string.error_load_failed);
        }
        float[] hsv = new float[3];
        for (Report report : all.values()) {
            if (!visibleCategories.contains(report.category)) continue;
            Color.colorToHSV(getColor(report.category.color), hsv);
            Marker marker = map.addMarker(new MarkerOptions()
                    .position(positionOf(report))
                    .title(report.title)
                    .icon(BitmapDescriptorFactory.defaultMarker(hsv[0])));
            if (marker != null) marker.setTag(report);
        }
    }

    private static LatLng positionOf(Report report) {
        return new LatLng(report.latitude, report.longitude);
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (mapView != null) {
            mapView.onStart();
            startFeed();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (mapView != null) mapView.onResume();
    }

    @Override
    protected void onPause() {
        if (mapView != null) mapView.onPause();
        super.onPause();
    }

    @Override
    protected void onStop() {
        stopFeed();
        if (mapView != null) mapView.onStop();
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        weatherScreen.close();
        destroyMap();
        feed.close();
        super.onDestroy();
    }

    @Override
    public void onLowMemory() {
        super.onLowMemory();
        if (mapView != null) mapView.onLowMemory();
    }
}
