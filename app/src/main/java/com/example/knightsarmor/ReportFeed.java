package com.example.knightsarmor;

import java.util.List;
import java.util.function.Consumer;

/** All callbacks run on the UI thread. Observers receive a complete initial snapshot and updates. */
interface ReportFeed {
    Runnable observe(Consumer<List<IncidentReport>> observer, Consumer<String> onError);
    void publish(IncidentReport report, android.net.Uri photo, Runnable onSaved, Consumer<String> onError);
}
