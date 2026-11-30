package com.example.knightsarmor;

import org.json.JSONException;
import org.json.JSONObject;

// One incident report; fields follow the ERD's Incident Report so a later Supabase table maps 1:1
public final class Report {
    public final String id;
    public final String title;
    public final String description;
    public final Category category;
    public final double latitude;
    public final double longitude;
    public final long createdAt; // epoch millis

    public Report(String id, String title, String description, Category category,
                  double latitude, double longitude, long createdAt) {
        this.id = id;
        this.title = title;
        this.description = description;
        this.category = category;
        this.latitude = latitude;
        this.longitude = longitude;
        this.createdAt = createdAt;
    }

    JSONObject toJson() throws JSONException {
        return new JSONObject()
                .put("id", id)
                .put("title", title)
                .put("description", description)
                .put("category", category.name())
                .put("latitude", latitude)
                .put("longitude", longitude)
                .put("createdAt", createdAt);
    }

    static Report fromJson(JSONObject o) throws JSONException {
        return new Report(
                o.getString("id"),
                o.getString("title"),
                o.getString("description"),
                Category.valueOf(o.getString("category")),
                o.getDouble("latitude"),
                o.getDouble("longitude"),
                o.getLong("createdAt"));
    }
}
