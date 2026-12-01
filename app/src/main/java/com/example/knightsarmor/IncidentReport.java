package com.example.knightsarmor;

final class IncidentReport {
    enum Category {
        EVENTS(R.string.category_events, R.color.pin_events, R.id.filter_events),
        ALERTS(R.string.category_alerts, R.color.pin_alerts, R.id.filter_alerts),
        WATER(R.string.category_water, R.color.pin_water, R.id.filter_water);

        final int label;
        final int color;
        final int filterView;

        Category(int label, int color, int filterView) {
            this.label = label;
            this.color = color;
            this.filterView = filterView;
        }
    }

    final String id;
    final boolean hasPhoto;
    final String title;
    final String description;
    final Category category;
    final double latitude;
    final double longitude;

    IncidentReport(String id, boolean hasPhoto, String title, String description, Category category,
                   double latitude, double longitude) {
        this.id = id;
        this.hasPhoto = hasPhoto;
        this.title = title;
        this.description = description;
        this.category = category;
        this.latitude = latitude;
        this.longitude = longitude;
    }
}
