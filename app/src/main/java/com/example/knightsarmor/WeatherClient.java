package com.example.knightsarmor;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

final class WeatherClient {
    private static final int FORECAST_HOURS = 6;
    // UCF Student Union. Request extra steps so six periods remain after the current hour.
    private static final String FORECAST_URL = "https://api.open-meteo.com/v1/forecast"
            + "?latitude=28.601908&longitude=-81.200568"
            + "&current=temperature_2m,weather_code"
            + "&hourly=temperature_2m,precipitation_probability"
            + "&temperature_unit=fahrenheit&timeformat=unixtime&forecast_hours=8";

    Weather load() throws IOException, JSONException {
        HttpURLConnection connection =
                (HttpURLConnection) URI.create(FORECAST_URL).toURL().openConnection();
        try {
            connection.setConnectTimeout(8000);
            connection.setReadTimeout(8000);
            int status = connection.getResponseCode();
            if (status != HttpURLConnection.HTTP_OK) {
                throw new IOException("Open-Meteo returned HTTP " + status);
            }
            try (InputStream body = connection.getInputStream()) {
                return parse(new JSONObject(new String(body.readAllBytes(), StandardCharsets.UTF_8)),
                        Instant.now());
            }
        } finally {
            connection.disconnect();
        }
    }

    static Weather parse(JSONObject response, Instant now) throws JSONException {
        JSONObject current = response.getJSONObject("current");
        JSONObject hourly = response.getJSONObject("hourly");
        JSONArray times = hourly.getJSONArray("time");
        JSONArray temperatures = hourly.getJSONArray("temperature_2m");
        JSONArray rainChances = hourly.getJSONArray("precipitation_probability");
        List<Hour> hours = new ArrayList<>(FORECAST_HOURS);
        for (int i = 0; i < times.length() && hours.size() < FORECAST_HOURS; i++) {
            Instant end = Instant.ofEpochSecond(times.getLong(i));
            if (end.isAfter(now)) {
                int rainChance = rainChances.optInt(i, -1);
                hours.add(new Hour(end, roundTemperature(temperatures.optDouble(i)),
                        rainChance >= 0 && rainChance <= 100 ? rainChance : null));
            }
        }
        if (hours.size() < FORECAST_HOURS) {
            throw new JSONException("Open-Meteo returned fewer than six future forecast periods");
        }
        return new Weather(Instant.ofEpochSecond(current.getLong("time")),
                roundTemperature(current.optDouble("temperature_2m")),
                current.optInt("weather_code", -1), hours);
    }

    private static Integer roundTemperature(double degrees) {
        return Double.isFinite(degrees) ? (int) Math.round(degrees) : null;
    }

    static final class Weather {
        final Instant estimatedAt;
        final Integer temperature;
        final int weatherCode;
        final List<Hour> hours;

        Weather(Instant estimatedAt, Integer temperature, int weatherCode, List<Hour> hours) {
            this.estimatedAt = estimatedAt;
            this.temperature = temperature;
            this.weatherCode = weatherCode;
            this.hours = hours;
        }
    }

    static final class Hour {
        final Instant end;
        final Integer temperature;
        final Integer rainChance;

        Hour(Instant end, Integer temperature, Integer rainChance) {
            this.end = end;
            this.temperature = temperature;
            this.rainChance = rainChance;
        }
    }
}
