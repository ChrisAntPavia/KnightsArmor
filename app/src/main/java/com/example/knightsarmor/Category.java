package com.example.knightsarmor;

import androidx.annotation.ColorRes;
import androidx.annotation.StringRes;

// The one list of report categories: the Categories filter and the New Report form are both built from it
public enum Category {
    EVENTS(R.string.category_events, R.color.pin_events),
    ALERTS(R.string.category_alerts, R.color.pin_alerts),
    WATER(R.string.category_water, R.color.pin_water);

    public final @StringRes int label;
    public final @ColorRes int color;

    Category(@StringRes int label, @ColorRes int color) {
        this.label = label;
        this.color = color;
    }
}
