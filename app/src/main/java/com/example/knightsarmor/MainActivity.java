package com.example.knightsarmor;

import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.Manifest;
import android.content.pm.PackageManager;
import android.location.LocationManager;
import android.net.Uri;
import android.os.CancellationSignal;
import android.webkit.WebView;
import android.widget.Button;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import java.util.UUID;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;

import androidx.activity.EdgeToEdge;
import androidx.activity.SystemBarStyle;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

public class MainActivity extends AppCompatActivity {
    private static final String SCREEN_STATE = "screen";
    private static final String REPORT_DRAFT_STATE = "reportDraft";
    private static final String REPORT_TITLE = "title";
    private static final String REPORT_DESCRIPTION = "description";

    private final WeatherScreen weatherScreen = new WeatherScreen(this);
    private Bundle reportDraft = new Bundle();
    private int currentScreen;
    private SharedReportFeed reportFeed;
    private CampusMapScreen campusMap;
    private TextView feedStatus;
    private boolean started;
    private EditText locationField;
    private Spinner reportCategory;
    private boolean askedNetwork;
    private final ActivityResultLauncher<String> networkPermission = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(), granted -> {
                if (!granted) Toast.makeText(this, "Allow nearby devices to reach your local report server.",
                        Toast.LENGTH_LONG).show();
            });
    private CancellationSignal locationRequest;

    private final ActivityResultLauncher<String[]> pickPhoto = registerForActivityResult(
            new ActivityResultContracts.OpenDocument(), uri -> {
                if (uri == null || currentScreen != R.layout.screen_report) return;
                reportDraft.putString("photo", uri.toString());
                updatePhotoLabel();
            });
    private final ActivityResultLauncher<String[]> locationPermission = registerForActivityResult(
            new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                if (locationField != null) fillLocation();
            });
    private IncidentReport.Category filter;
    private Runnable stopObserving;


    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        reportFeed = new SharedReportFeed(this);
        // Knights Armor is always dark, so keep the system bar icons light
        EdgeToEdge.enable(this, SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT));
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(android.R.id.content), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });
        int firstScreen = R.layout.activity_main;
        if (savedInstanceState != null) {
            firstScreen = savedInstanceState.getInt(SCREEN_STATE, firstScreen);
            String category = savedInstanceState.getString("mapCategory");
            if (category != null) {
                filter = IncidentReport.Category.valueOf(category);
            }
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
        outState.putInt(SCREEN_STATE, currentScreen == R.layout.screen_pin_detail
                ? R.layout.screen_home : currentScreen);
        if (filter != null) {
            outState.putString("mapCategory", filter.name());
        }
        outState.putBundle(REPORT_DRAFT_STATE, reportDraft);
        super.onSaveInstanceState(outState);
    }

    @Override
    protected void onDestroy() {
        detachMap();
        reportFeed.close();
        cancelLocation();
        weatherScreen.close();
        super.onDestroy();
    }

    private void showScreen(int layout) {
        saveReportDraft();
        detachMap();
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
        WebView map = findViewById(R.id.campus_map);
        if (map != null) {
            requestLocalNetworkIfNeeded();
            campusMap = new CampusMapScreen(map, this::openReport);
            feedStatus = findViewById(R.id.feed_status);
            observeMap();
        }
        if (layout == R.layout.screen_categories) {
            findViewById(R.id.filter_all).setOnClickListener(v -> applyFilter(null));
            for (IncidentReport.Category category : IncidentReport.Category.values()) {
                findViewById(category.filterView).setOnClickListener(v -> applyFilter(category));
            }
        }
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
            findViewById(R.id.btn_submit_report).setOnClickListener(v -> chooseReportLocation(title, description));
        }
    }

    private void requestLocalNetworkIfNeeded() {
        if (!BuildConfig.DEBUG || askedNetwork || android.os.Build.VERSION.SDK_INT < 37) return;
        String host = Uri.parse(BuildConfig.REPORT_SERVER).getHost();
        boolean local = host != null && (host.startsWith("10.") || host.startsWith("192.168.")
                || host.matches("172[.](1[6-9]|2[0-9]|3[01])[.].*") || host.endsWith(".local"));
        String permission = "android.permission.ACCESS_LOCAL_NETWORK";
        if (local && checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) {
            askedNetwork = true;
            networkPermission.launch(permission);
        }
    }

    private void updatePhotoLabel() {
        ((TextView) findViewById(R.id.photo_label)).setText(reportDraft.containsKey("photo")
                ? "Photo attached (tap to replace)" : getString(R.string.add_photo));
    }

    @Override protected void onStart() {
        super.onStart();
        started = true;
        observeMap();
    }

    @Override protected void onStop() {
        started = false;
        stopFeed();
        super.onStop();
    }

    private void observeMap() {
        if (!started || campusMap == null || stopObserving != null) return;
        stopObserving = reportFeed.observe(reports -> {
            int count = campusMap.render(reports, filter);
            feedStatus.setText(R.string.map_empty);
            feedStatus.setVisibility(count == 0 ? View.VISIBLE : View.GONE);
        }, error -> {
            feedStatus.setText(error);
            feedStatus.setVisibility(View.VISIBLE);
        });
    }

    private void detachMap() {
        stopFeed();
        if (campusMap != null) {
            campusMap.close();
            campusMap = null;
        }
    }

    private void stopFeed() {
        if (stopObserving != null) {
            stopObserving.run();
            stopObserving = null;
        }
    }

    private void applyFilter(IncidentReport.Category category) {
        filter = category;
        showScreen(R.layout.screen_home);
    }

    private void openReport(IncidentReport report) {
        showScreen(R.layout.screen_pin_detail);
        if (report.hasPhoto) {
            ImageView photo = findViewById(R.id.detail_photo);
            reportFeed.photo(report.id, bitmap -> {
                if (!photo.isAttachedToWindow()) return;
                if (bitmap == null) {
                    Toast.makeText(this, "Photo unavailable", Toast.LENGTH_SHORT).show();
                } else {
                    photo.setImageBitmap(bitmap);
                    photo.setVisibility(View.VISIBLE);
                }
            });
        }
        ((TextView) findViewById(R.id.detail_pin_title)).setText(report.title);
        ((TextView) findViewById(R.id.detail_pin_description)).setText(report.description);
        ((ImageView) findViewById(R.id.detail_icon)).setColorFilter(getColor(report.category.color));
    }

    private void chooseReportLocation(EditText title, EditText description) {
        String name = title.getText().toString().trim();
        String details = description.getText().toString().trim();
        if (name.isEmpty() || details.isEmpty()) {
            (name.isEmpty() ? title : description).setError(getString(R.string.report_required));
            return;
        }
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        Spinner categories = new Spinner(this);
        IncidentReport.Category[] choices = IncidentReport.Category.values();
        ArrayAdapter<String> labels = new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item);
        for (IncidentReport.Category choice : choices) {
            labels.add(getString(choice.label));
        }
        categories.setAdapter(labels);
        form.addView(categories);
        reportCategory = categories;
        EditText coordinates = new EditText(this);
        coordinates.setSingleLine();
        coordinates.setHint(R.string.local_report_coords);
        coordinates.setText(reportDraft.getString("coordinates", ""));
        categories.setSelection(reportDraft.getInt("category", 0));
        form.addView(coordinates);
        locationField = coordinates;
        Button gps = new Button(this);
        gps.setText("Use my location");
        gps.setOnClickListener(v -> {
            if (hasLocationPermission()) fillLocation();
            else locationPermission.launch(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION,
                    Manifest.permission.ACCESS_FINE_LOCATION});
        });
        form.addView(gps);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(R.string.local_report_location)
                .setView(form)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.local_report_post, null)
                .show();
        dialog.setOnDismissListener(d -> {
            if (currentScreen == R.layout.screen_report) {
                reportDraft.putString("coordinates", coordinates.getText().toString());
                reportDraft.putInt("category", categories.getSelectedItemPosition());
            }
            cancelLocation();
            locationField = null;
            reportCategory = null;
        });
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String[] pair = coordinates.getText().toString().split(",", -1);
            double lat = Double.NaN;
            double lon = Double.NaN;
            if (pair.length == 2) {
                try {
                    lat = Double.parseDouble(pair[0].trim());
                    lon = Double.parseDouble(pair[1].trim());
                } catch (NumberFormatException ignored) {
                    // Invalid coordinates are handled below, keeping the dialog open.
                }
            }
            if (!CampusMapScreen.contains(lat, lon)) {
                coordinates.setError(getString(R.string.local_report_error));
                return;
            }
            String attachment = reportDraft.getString("photo");
            String signature = new org.json.JSONArray().put(name).put(details)
                    .put(categories.getSelectedItemPosition()).put(Double.toString(lat))
                    .put(Double.toString(lon)).put(attachment).toString();
            if (!signature.equals(reportDraft.getString("signature"))) {
                reportDraft.putString("signature", signature);
                reportDraft.putString("id", UUID.randomUUID().toString());
            }
            IncidentReport report = new IncidentReport(reportDraft.getString("id"), attachment != null, name, details,
                    choices[categories.getSelectedItemPosition()], lat, lon);
            v.setEnabled(false);
            dialog.setCancelable(false);
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setEnabled(false);
            reportFeed.publish(report, attachment == null ? null : Uri.parse(attachment), () -> {
                filter = null;
                dialog.dismiss();
                closeReport();
            }, message -> {
                dialog.setCancelable(true);
                dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setEnabled(true);
                v.setEnabled(true);
                Toast.makeText(this, message, Toast.LENGTH_LONG).show();
            });
        });
    }

    private boolean hasLocationPermission() {
        return checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                || checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    private void cancelLocation() {
        if (locationRequest != null) locationRequest.cancel();
        locationRequest = null;
    }

    private void fillLocation() {
        cancelLocation();
        EditText field = locationField;
        if (!hasLocationPermission()) {
            field.setError("Location permission declined. Enter the incident coordinates.");
            return;
        }
        LocationManager manager = getSystemService(LocationManager.class);
        CancellationSignal request = new CancellationSignal();
        locationRequest = request;
        try {
            manager.getCurrentLocation(LocationManager.FUSED_PROVIDER, request, getMainExecutor(), fix -> {
                if (request != locationRequest || locationField != field) return;
                if (fix == null || !CampusMapScreen.contains(fix.getLatitude(), fix.getLongitude())) {
                    field.setError("No campus location available. Enter the incident coordinates.");
                    return;
                }
                field.setText(fix.getLatitude() + ", " + fix.getLongitude());
            });
        } catch (IllegalArgumentException | SecurityException e) {
            field.setError("Location unavailable. Enter the incident coordinates.");
        }
    }

    private void saveReportDraft() {
        if (currentScreen == R.layout.screen_report) {
            EditText title = findViewById(R.id.input_pin_title);
            EditText description = findViewById(R.id.input_pin_description);
            if (locationField != null && reportCategory != null) {
                reportDraft.putString("coordinates", locationField.getText().toString());
                reportDraft.putInt("category", reportCategory.getSelectedItemPosition());
            }
            reportDraft.putString(REPORT_TITLE, title.getText().toString());
            reportDraft.putString(REPORT_DESCRIPTION, description.getText().toString());
        }
    }

    private void closeReport() {
        showScreen(R.layout.screen_home);
        reportDraft.clear();
    }

    private void link(int viewId, int layout) {
        View view = findViewById(viewId);
        if (view != null) {
            view.setOnClickListener(v -> {
                if (currentScreen != layout) {
                    showScreen(layout);
                }
            });
        }
    }
}
