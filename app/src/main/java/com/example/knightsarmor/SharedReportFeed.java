package com.example.knightsarmor;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageDecoder;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

final class SharedReportFeed implements ReportFeed {
    private final Context context;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ScheduledExecutorService worker = Executors.newSingleThreadScheduledExecutor();
    private boolean closed;

    SharedReportFeed(Context context) {
        this.context = context.getApplicationContext();
    }

    private HttpURLConnection connect(String suffix) throws IOException {
        if (BuildConfig.REPORT_SERVER.isEmpty()) {
            throw new IOException("Set reportServerUrl to the shared service address.");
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

    @Override
    public Runnable observe(Consumer<List<IncidentReport>> observer, Consumer<String> onError) {
        class Subscription implements Runnable {
            String version;
            boolean active = true;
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
                        List<IncidentReport> reports = new ArrayList<>();
                        for (int i = 0; i < rows.length(); i++) {
                            JSONObject r = rows.getJSONObject(i);
                            reports.add(new IncidentReport(r.getString("id"), r.getBoolean("hasPhoto"),
                                    r.getString("title"), r.getString("description"),
                                    IncidentReport.Category.valueOf(r.getString("category")),
                                    r.getDouble("latitude"), r.getDouble("longitude")));
                        }
                        version = c.getHeaderField("ETag");
                        deliver(() -> { if (active) observer.accept(reports); });
                    } finally {
                        c.disconnect();
                    }
                } catch (Exception e) {
                    version = null;
                    deliver(() -> { if (active) onError.accept("Reports unavailable. Reconnecting..."); });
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

    @Override
    public void publish(IncidentReport r, Uri photo, Runnable onSaved, Consumer<String> onError) {
        worker.execute(() -> {
            try {
                JSONObject body = new JSONObject().put("id", r.id).put("title", r.title)
                        .put("description", r.description).put("category", r.category.name())
                        .put("latitude", r.latitude).put("longitude", r.longitude);
                if (photo != null) {
                    Bitmap bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.getContentResolver(), photo),
                            (decoder, info, source) -> {
                                int largest = Math.max(info.getSize().getWidth(), info.getSize().getHeight());
                                decoder.setTargetSampleSize(Math.max(1, (largest + 799) / 800));
                                decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                            });
                    ByteArrayOutputStream jpeg = new ByteArrayOutputStream();
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 80, jpeg);
                    bitmap.recycle();
                    body.put("photo", Base64.encodeToString(jpeg.toByteArray(), Base64.NO_WRAP));
                }
                HttpURLConnection c = connect("");
                try {
                    c.setRequestMethod("POST");
                    c.setDoOutput(true);
                    c.setRequestProperty("Content-Type", "application/json");
                    byte[] data = body.toString().getBytes(StandardCharsets.UTF_8);
                    c.setFixedLengthStreamingMode(data.length);
                    try (OutputStream out = c.getOutputStream()) { out.write(data); }
                    int status = c.getResponseCode();
                    if (status != 200) throw new IOException("Service returned " + status);
                } finally {
                    c.disconnect();
                }
                deliver(onSaved);
            } catch (Exception e) {
                deliver(() -> onError.accept("Could not save report: " + e.getMessage()));
            }
        });
    }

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
                // Null tells the detail screen to show the image error.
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
