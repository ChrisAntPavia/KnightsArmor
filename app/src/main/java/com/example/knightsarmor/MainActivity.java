package com.example.knightsarmor;

import android.graphics.Color;
import android.os.Bundle;
import android.view.View;

import androidx.activity.EdgeToEdge;
import androidx.activity.SystemBarStyle;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.Lifecycle;

import com.google.android.gms.maps.CameraUpdateFactory;
import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.MapView;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.MapColorScheme;

public class MainActivity extends AppCompatActivity {

    private static final LatLng UCF_CENTER = new LatLng(28.6024, -81.2001);
    private static final float UCF_ZOOM = 15f;

    // Map on the current screen (null on screens without one)
    private MapView mapView;
    private GoogleMap map;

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
        showScreen(R.layout.activity_main);
    }

    // UI-only demo navigation: swaps the visible layout so each screen can be shown in the emulator
    private void showScreen(int layout) {
        destroyMap();
        setContentView(layout);
        link(R.id.btn_login, R.layout.screen_onboarding);
        link(R.id.btn_continue, R.layout.screen_home);
        link(R.id.btn_filter, R.layout.screen_categories);
        link(R.id.btn_close_categories, R.layout.screen_home);
        link(R.id.btn_close_pin, R.layout.screen_home);
        link(R.id.scrim, R.layout.screen_home);
        link(R.id.btn_cancel_report, R.layout.screen_home);
        link(R.id.btn_submit_report, R.layout.screen_home);
        link(R.id.nav_map, R.layout.screen_home);
        link(R.id.nav_report, R.layout.screen_report);
        link(R.id.nav_profile, R.layout.screen_profile);
        createMap();
    }

    private void link(int viewId, int layout) {
        View view = findViewById(viewId);
        if (view != null) {
            view.setOnClickListener(v -> showScreen(layout));
        }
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

    private void onMapReady(GoogleMap googleMap) {
        map = googleMap;
        map.setMapColorScheme(MapColorScheme.DARK);
        map.moveCamera(CameraUpdateFactory.newLatLngZoom(UCF_CENTER, UCF_ZOOM));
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
        destroyMap();
        super.onDestroy();
    }

    @Override
    public void onLowMemory() {
        super.onLowMemory();
        if (mapView != null) mapView.onLowMemory();
    }
}
