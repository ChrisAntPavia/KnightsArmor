package com.example.knightsarmor;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Bundle;
import android.text.format.DateUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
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
import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

public class MainActivity extends AppCompatActivity {
    private static final String SCREEN_STATE = "screen";
    private static final String REPORT_DRAFT_STATE = "reportDraft";
    private static final String REPORT_TITLE = "title";
    private static final String REPORT_DESCRIPTION = "description";

    private final WeatherScreen weatherScreen = new WeatherScreen(this);
    private Bundle reportDraft = new Bundle();
    private int currentScreen;

    private static final LatLng UCF_CENTER = new LatLng(28.6024, -81.2001);
    private static final float UCF_ZOOM = 15f;
    private static final float REPORT_ZOOM = 17f;

    // Map on the current screen (null on screens without one)
    private MapView mapView;
    private GoogleMap map;

    private ReportStore store;
    private Report selectedReport; // shown on the pin popup
    private Report focusReport;    // just posted; the next map centers on it
    private Report pendingReport;  // validated form waiting for a location (GPS or a tap on the map)
    private Snackbar placePinPrompt;
    private ActivityResultLauncher<String[]> locationPermission;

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
                onLocationDenied();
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
            findViewById(R.id.btn_cancel_report).setOnClickListener(v -> closeReport());
            findViewById(R.id.btn_submit_report).setOnClickListener(v -> submitReport());
        }

        ImageView detailIcon = findViewById(R.id.pin_detail_icon);
        if (detailIcon != null && selectedReport != null) {
            int color = getColor(selectedReport.category.color);
            ((TextView) findViewById(R.id.pin_detail_title)).setText(selectedReport.title);
            ((TextView) findViewById(R.id.pin_detail_description)).setText(selectedReport.description);
            detailIcon.setImageTintList(ColorStateList.valueOf(color));
            findViewById(R.id.pin_detail_divider).setBackgroundColor(color);
            // Photo upload isn't built yet, so no report has a photo to show
            findViewById(R.id.pin_detail_photo).setVisibility(View.GONE);
        }
        showPastReports();
        createMap();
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
        findViewById(R.id.past_reports_scroll).setVisibility(reports.isEmpty() ? View.GONE : View.VISIBLE);
        findViewById(R.id.past_reports_empty).setVisibility(reports.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void saveReportDraft() {
        if (currentScreen == R.layout.screen_report) {
            EditText title = findViewById(R.id.input_pin_title);
            EditText description = findViewById(R.id.input_pin_description);
            reportDraft.putString(REPORT_TITLE, title.getText().toString());
            reportDraft.putString(REPORT_DESCRIPTION, description.getText().toString());
        }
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
                TextView row = (TextView) inflater.inflate(R.layout.item_category_checkbox, filterList, false);
                row.setText(category.label);
                filterList.addView(row);
            }
            if (reportPicker != null) {
                Chip chip = (Chip) inflater.inflate(R.layout.item_category_chip, reportPicker, false);
                chip.setText(category.label);
                chip.setChipStrokeColor(ColorStateList.valueOf(getColor(category.color)));
                chip.setTag(category);
                reportPicker.addView(chip);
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
        pendingReport = new Report(UUID.randomUUID().toString(), title,
                descriptionInput.getText().toString().trim(), category, 0, 0, System.currentTimeMillis());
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

    // No precise location shared: the user drops the pin by tapping the map instead (onMapReady)
    private void onLocationDenied() {
        if (pendingReport == null || currentScreen != R.layout.screen_report) return;
        showScreen(R.layout.screen_home);
        placePinPrompt = Snackbar.make(findViewById(android.R.id.content), R.string.place_pin_prompt, Snackbar.LENGTH_INDEFINITE)
                .setAnchorView(R.id.bottom_bar)
                .setAction(R.string.action_cancel, v -> {
                    pendingReport = null;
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
        Report report = new Report(p.id, p.title, p.description, p.category, latitude, longitude, p.createdAt);
        try {
            store.add(report);
        } catch (IOException e) {
            enableSubmit();
            showMessage(R.string.error_save_failed);
            return;
        }
        focusReport = report;
        closeReport();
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
        }
        if (state.isAtLeast(Lifecycle.State.RESUMED)) {
            mapView.onResume();
        }
        mapView.getMapAsync(this::onMapReady);
    }

    private void destroyMap() {
        if (mapView != null) {
            mapView.onPause();
            mapView.onStop();
            mapView.onDestroy();
        }
        mapView = null;
        map = null;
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
            map.setOnMapClickListener(latLng -> save(latLng.latitude, latLng.longitude));
        }
        map.setOnMarkerClickListener(marker -> {
            selectedReport = (Report) marker.getTag();
            showScreen(R.layout.screen_pin_detail);
            return true;
        });
    }

    // One pin per saved report, in its category's color
    private void addMarkers() {
        try {
            float[] hsv = new float[3];
            for (Report report : store.loadAll()) {
                Color.colorToHSV(getColor(report.category.color), hsv);
                Marker marker = map.addMarker(new MarkerOptions()
                        .position(positionOf(report))
                        .title(report.title)
                        .icon(BitmapDescriptorFactory.defaultMarker(hsv[0])));
                if (marker != null) marker.setTag(report);
            }
        } catch (IOException e) {
            showMessage(R.string.error_load_failed);
        }
    }

    private static LatLng positionOf(Report report) {
        return new LatLng(report.latitude, report.longitude);
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (mapView != null) mapView.onStart();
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
        if (mapView != null) mapView.onStop();
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        weatherScreen.close();
        destroyMap();
        super.onDestroy();
    }

    @Override
    public void onLowMemory() {
        super.onLowMemory();
        if (mapView != null) mapView.onLowMemory();
    }
}
