package com.example.knightsarmor;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

// Talks to the shared report server (server/reports.py) so every phone sees everyone's reports.
// Adapted from Frank's SharedReportFeed (PR #2). Network work runs on one background thread;
// every callback runs on the main thread.
final class SharedReportFeed {
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ScheduledExecutorService worker = Executors.newSingleThreadScheduledExecutor();
    private boolean closed;

    private HttpURLConnection connect(String suffix) throws IOException {
        if (BuildConfig.REPORT_SERVER.isEmpty()) {
            throw new IOException("No report server configured");
        }
        URL url = new URL(BuildConfig.REPORT_SERVER.replaceAll("/+$", "") + "/reports" + suffix);
        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        connection.setConnectTimeout(5000);
        connection.setReadTimeout(8000);
        return connection;
    }

    private void deliver(Runnable result) {
        main.post(() -> {
            if (!closed) result.run();
        });
    }

    // Checks the server every 3 seconds. The observer hears only when the list changed (ETag),
    // onError on every failed check. Run the returned Runnable to stop.
    Runnable observe(Consumer<List<Report>> observer, Runnable onError) {
        class Subscription implements Runnable {
            String version;
            volatile boolean active = true;

            public void run() {
                try {
                    HttpURLConnection c = connect("");
                    try {
                        if (version != null) c.setRequestProperty("If-None-Match", version);
                        if (c.getResponseCode() == 304) return;
                        JSONArray rows;
                        try (InputStream in = c.getInputStream()) {
                            rows = new JSONArray(new String(in.readAllBytes(), StandardCharsets.UTF_8));
                        }
                        List<Report> reports = new ArrayList<>();
                        for (int i = 0; i < rows.length(); i++) {
                            reports.add(Report.fromJson(rows.getJSONObject(i)));
                        }
                        version = c.getHeaderField("ETag");
                        deliver(() -> { if (active) observer.accept(reports); });
                    } finally {
                        c.disconnect();
                    }
                } catch (Exception e) {
                    version = null;
                    deliver(() -> { if (active) onError.run(); });
                }
            }
        }
        Subscription subscription = new Subscription();
        ScheduledFuture<?> timer = worker.scheduleWithFixedDelay(subscription, 0, 3, TimeUnit.SECONDS);
        return () -> {
            subscription.active = false;
            timer.cancel(false);
        };
    }

    // Sends one report (and its saved JPEG, if any). The server ignores a report it already has.
    void publish(Report report, File photo, Runnable onSaved, Runnable onError) {
        worker.execute(() -> {
            try {
                JSONObject body = report.toJson();
                if (photo != null && photo.exists()) {
                    body.put("photo", Base64.encodeToString(Files.readAllBytes(photo.toPath()), Base64.NO_WRAP));
                }
                HttpURLConnection c = connect("");
                try {
                    c.setRequestMethod("POST");
                    c.setDoOutput(true);
                    c.setRequestProperty("Content-Type", "application/json");
                    byte[] data = body.toString().getBytes(StandardCharsets.UTF_8);
                    c.setFixedLengthStreamingMode(data.length);
                    try (OutputStream out = c.getOutputStream()) {
                        out.write(data);
                    }
                    if (c.getResponseCode() != 200) throw new IOException("Server returned " + c.getResponseCode());
                } finally {
                    c.disconnect();
                }
                deliver(onSaved);
            } catch (Exception e) {
                deliver(onError);
            }
        });
    }

    // Downloads another phone's report photo; display gets null if it can't be loaded
    void photo(String id, Consumer<Bitmap> display) {
        worker.execute(() -> {
            Bitmap image = null;
            try {
                HttpURLConnection c = connect("/" + Uri.encode(id) + "/photo");
                try (InputStream in = c.getInputStream()) {
                    image = BitmapFactory.decodeStream(in);
                } finally {
                    c.disconnect();
                }
            } catch (IOException ignored) {
                // null tells the pin popup to say the photo is unavailable
            }
            Bitmap result = image;
            deliver(() -> display.accept(result));
        });
    }

    void close() {
        closed = true;
        worker.shutdownNow();
    }
}
