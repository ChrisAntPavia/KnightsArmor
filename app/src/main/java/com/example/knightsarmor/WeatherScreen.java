package com.example.knightsarmor;

import android.content.Context;
import android.text.Html;
import android.text.method.LinkMovementMethod;
import android.util.Log;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONException;

import java.io.IOException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class WeatherScreen {
    private static final ZoneId ORLANDO = ZoneId.of("America/New_York");
    private static final DateTimeFormatter ESTIMATE_TIME =
            DateTimeFormatter.ofPattern("MMM d, h:mm a z", Locale.US);
    private static final DateTimeFormatter HOUR = DateTimeFormatter.ofPattern("h:mm a", Locale.US);
    private static final DateTimeFormatter DAY_AND_HOUR =
            DateTimeFormatter.ofPattern("EEE h:mm a", Locale.US);
    private static final DateTimeFormatter HOUR_WITH_ZONE =
            DateTimeFormatter.ofPattern("h:mm a z", Locale.US);

    private final MainActivity activity;
    private final WeatherClient client = new WeatherClient();
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private boolean loading;

    WeatherScreen(MainActivity activity) {
        this.activity = activity;
    }

    void show() {
        activity.findViewById(R.id.nav_weather).setSelected(true);
        activity.findViewById(R.id.weather_retry).setOnClickListener(view -> load());
        TextView attribution = activity.findViewById(R.id.weather_attribution);
        attribution.setText(Html.fromHtml(activity.getString(R.string.weather_attribution),
                Html.FROM_HTML_MODE_COMPACT));
        attribution.setMovementMethod(LinkMovementMethod.getInstance());
        load();
    }

    void close() {
        executor.shutdownNow();
    }

    private void load() {
        if (loading) {
            return;
        }
        loading = true;
        activity.findViewById(R.id.weather_progress).setVisibility(View.VISIBLE);
        TextView status = activity.findViewById(R.id.weather_status);
        status.setText(R.string.weather_loading);
        status.setVisibility(View.VISIBLE);
        activity.findViewById(R.id.weather_retry).setVisibility(View.GONE);
        executor.execute(() -> {
            try {
                WeatherClient.Weather weather = client.load();
                activity.runOnUiThread(() -> finishLoading(weather));
            } catch (IOException | JSONException exception) {
                Log.w("CampusWeather", "Unable to load the campus forecast", exception);
                activity.runOnUiThread(() -> finishLoading(null));
            }
        });
    }

    private void finishLoading(WeatherClient.Weather weather) {
        loading = false;
        TextView status = activity.findViewById(R.id.weather_status);
        if (activity.isDestroyed() || status == null) {
            return;
        }
        activity.findViewById(R.id.weather_progress).setVisibility(View.GONE);
        if (weather == null) {
            status.setText(R.string.weather_unavailable);
            activity.findViewById(R.id.weather_retry).setVisibility(View.VISIBLE);
            return;
        }
        status.setVisibility(View.GONE);
        activity.<TextView>findViewById(R.id.weather_temperature)
                .setText(temperatureText(weather.temperature));
        activity.<TextView>findViewById(R.id.weather_conditions)
                .setText(conditionLabel(weather.weatherCode));
        activity.<TextView>findViewById(R.id.weather_as_of).setText(activity.getString(
                R.string.weather_as_of, ESTIMATE_TIME.format(weather.estimatedAt.atZone(ORLANDO))));

        LinearLayout hours = activity.findViewById(R.id.weather_hours);
        for (WeatherClient.Hour hour : weather.hours) {
            View row = activity.getLayoutInflater().inflate(R.layout.item_weather_hour, hours, false);
            row.<TextView>findViewById(R.id.weather_hour_range).setText(hourRange(activity, hour.end));
            String rain = hour.rainChance == null
                    ? activity.getString(R.string.weather_no_rain_chance)
                    : activity.getString(R.string.weather_rain_chance, hour.rainChance);
            row.<TextView>findViewById(R.id.weather_hour_details).setText(activity.getString(
                    R.string.weather_hour_details, temperatureText(hour.temperature), rain));
            hours.addView(row);
        }
        activity.findViewById(R.id.weather_data).setVisibility(View.VISIBLE);
    }

    static String hourRange(Context context, Instant periodEnd) {
        // Open-Meteo timestamps rain probability at the end of the preceding hour.
        ZonedDateTime start = periodEnd.minus(1, ChronoUnit.HOURS).atZone(ORLANDO);
        ZonedDateTime end = periodEnd.atZone(ORLANDO);
        if (!start.getOffset().equals(end.getOffset())) {
            return context.getString(R.string.weather_hour_range,
                    HOUR_WITH_ZONE.format(start), HOUR_WITH_ZONE.format(end));
        }
        DateTimeFormatter endFormat =
                start.toLocalDate().equals(end.toLocalDate()) ? HOUR : DAY_AND_HOUR;
        return context.getString(R.string.weather_hour_range, HOUR.format(start), endFormat.format(end));
    }

    private String temperatureText(Integer degrees) {
        return degrees == null ? activity.getString(R.string.weather_unknown_temperature)
                : activity.getString(R.string.weather_temperature, degrees);
    }

    private int conditionLabel(int code) {
        switch (code) {
            case 0: return R.string.weather_clear;
            case 1: return R.string.weather_mostly_clear;
            case 2: return R.string.weather_partly_cloudy;
            case 3: return R.string.weather_overcast;
            case 45: case 48: return R.string.weather_fog;
            case 51: case 53: case 55: return R.string.weather_drizzle;
            case 56: case 57: return R.string.weather_freezing_drizzle;
            case 61: case 63: case 65: return R.string.weather_rain;
            case 66: case 67: return R.string.weather_freezing_rain;
            case 71: case 73: case 75: case 77: return R.string.weather_snow;
            case 80: case 81: case 82: return R.string.weather_rain_showers;
            case 85: case 86: return R.string.weather_snow_showers;
            case 95: return R.string.weather_thunderstorm;
            case 96: case 99: return R.string.weather_thunderstorm_hail;
            default: return R.string.weather_unknown_conditions;
        }
    }
}
