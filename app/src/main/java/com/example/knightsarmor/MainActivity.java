package com.example.knightsarmor;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;

import androidx.activity.EdgeToEdge;
import androidx.activity.SystemBarStyle;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

public class MainActivity extends AppCompatActivity {

    // Color of the pin last tapped on the map, shown on the pin detail popup
    private int selectedPinColor = R.color.pin_events;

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
        setContentView(layout);
        link(R.id.btn_login, R.layout.screen_onboarding);
        link(R.id.btn_continue, R.layout.screen_home);
        link(R.id.btn_filter, R.layout.screen_categories);
        link(R.id.btn_close_categories, R.layout.screen_home);
        linkPin(R.id.pin_events, R.color.pin_events);
        linkPin(R.id.pin_alerts, R.color.pin_alerts);
        linkPin(R.id.pin_water, R.color.pin_water);
        linkPin(R.id.pin_events_2, R.color.pin_events);
        link(R.id.btn_close_pin, R.layout.screen_home);
        link(R.id.scrim, R.layout.screen_home);
        link(R.id.btn_cancel_report, R.layout.screen_home);
        link(R.id.btn_submit_report, R.layout.screen_home);
        link(R.id.nav_map, R.layout.screen_home);
        link(R.id.nav_report, R.layout.screen_report);
        link(R.id.nav_profile, R.layout.screen_profile);

        ImageView detailIcon = findViewById(R.id.pin_detail_icon);
        if (detailIcon != null) {
            int color = ContextCompat.getColor(this, selectedPinColor);
            detailIcon.setImageTintList(ColorStateList.valueOf(color));
            findViewById(R.id.pin_detail_divider).setBackgroundColor(color);
        }
    }

    private void link(int viewId, int layout) {
        View view = findViewById(viewId);
        if (view != null) {
            view.setOnClickListener(v -> showScreen(layout));
        }
    }

    private void linkPin(int pinId, int colorRes) {
        View pin = findViewById(pinId);
        if (pin != null) {
            pin.setOnClickListener(v -> {
                selectedPinColor = colorRes;
                showScreen(R.layout.screen_pin_detail);
            });
        }
    }
}
