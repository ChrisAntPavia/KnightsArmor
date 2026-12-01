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
    public final long createdAt; // epoch millis; 0 for reports from the shared server, which doesn't send it
    public final boolean hasPhoto;

    public Report(String id, String title, String description, Category category,
                  double latitude, double longitude, long createdAt, boolean hasPhoto) {
        this.id = id;
        this.title = title;
        this.description = description;
        this.category = category;
        this.latitude = latitude;
        this.longitude = longitude;
        this.createdAt = createdAt;
        this.hasPhoto = hasPhoto;
    }

    // Same shape the shared server accepts (it ignores createdAt)
    JSONObject toJson() throws JSONException {
        return new JSONObject()
                .put("id", id)
                .put("title", title)
                .put("description", description)
                .put("category", category.name())
                .put("latitude", latitude)
                .put("longitude", longitude)
                .put("createdAt", createdAt)
                .put("hasPhoto", hasPhoto);
    }

    // Reads both reports saved on this phone and rows from the shared server
    static Report fromJson(JSONObject o) throws JSONException {
        return new Report(
                o.getString("id"),
                o.getString("title"),
                o.getString("description"),
                Category.valueOf(o.getString("category")),
                o.getDouble("latitude"),
                o.getDouble("longitude"),
                o.optLong("createdAt", 0),
                o.optBoolean("hasPhoto", false));
    }
}
