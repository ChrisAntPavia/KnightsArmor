package com.example.knightsarmor;

import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;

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

    @Override
    protected void onDestroy() {
        weatherScreen.close();
        super.onDestroy();
    }

    private void showScreen(int layout) {
        saveReportDraft();
        setContentView(layout);
        currentScreen = layout;
        link(R.id.btn_login, R.layout.screen_onboarding);
        link(R.id.btn_continue, R.layout.screen_home);
        link(R.id.btn_filter, R.layout.screen_categories);
        link(R.id.btn_close_categories, R.layout.screen_home);
        link(R.id.pin_events, R.layout.screen_pin_detail);
        link(R.id.pin_alerts, R.layout.screen_pin_detail);
        link(R.id.pin_water, R.layout.screen_pin_detail);
        link(R.id.pin_events_2, R.layout.screen_pin_detail);
        link(R.id.btn_close_pin, R.layout.screen_home);
        link(R.id.scrim, R.layout.screen_home);
        link(R.id.nav_map, R.layout.screen_home);
        link(R.id.nav_weather, R.layout.screen_weather);
        link(R.id.nav_report, R.layout.screen_report);
        link(R.id.nav_profile, R.layout.screen_profile);
        if (layout == R.layout.screen_weather) {
            weatherScreen.show();
        } else if (layout == R.layout.screen_report) {
            EditText title = findViewById(R.id.input_pin_title);
            EditText description = findViewById(R.id.input_pin_description);
            title.setText(reportDraft.getString(REPORT_TITLE));
            description.setText(reportDraft.getString(REPORT_DESCRIPTION));
            findViewById(R.id.btn_cancel_report).setOnClickListener(v -> closeReport());
            findViewById(R.id.btn_submit_report).setOnClickListener(v -> closeReport());
        }
    }

    private void saveReportDraft() {
        if (currentScreen == R.layout.screen_report) {
            EditText title = findViewById(R.id.input_pin_title);
            EditText description = findViewById(R.id.input_pin_description);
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
