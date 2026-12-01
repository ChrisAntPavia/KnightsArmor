package com.example.knightsarmor;

import android.content.Intent;
import android.net.Uri;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.List;
import java.util.function.Consumer;

final class CampusMapScreen {
    private final WebView view;
    private final Map<String, IncidentReport> visible = new HashMap<>();
    private JSONArray markers = new JSONArray();
    private boolean ready;

    static boolean contains(double lat, double lon) {
        return lat >= 28.590 && lat <= 28.615 && lon >= -81.212 && lon <= -81.185;
    }

    CampusMapScreen(WebView view, Consumer<IncidentReport> open) {
        this.view = view;
        view.getSettings().setJavaScriptEnabled(true);
        view.getSettings().setAllowFileAccess(false);
        view.getSettings().setAllowContentAccess(false);
        view.getSettings().setUserAgentString(view.getSettings().getUserAgentString() + " KnightsArmor/1.0");
        view.setWebViewClient(new WebViewClient() {
            @Override public void onPageFinished(WebView page, String url) {
                ready = true;
                draw();
            }
            @Override public boolean shouldOverrideUrlLoading(WebView page, WebResourceRequest request) {
                Uri uri = request.getUrl();
                if ("knights-report".equals(uri.getScheme())) {
                    IncidentReport report = visible.get(uri.getLastPathSegment());
                    if (report != null) open.accept(report);
                } else if (uri.toString().equals("https://www.openstreetmap.org/copyright")) {
                    view.getContext().startActivity(new Intent(Intent.ACTION_VIEW, uri));
                }
                return true;
            }
        });
        try (InputStream in = view.getContext().getAssets().open("campus.html")) {
            String html = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            view.loadDataWithBaseURL("https://appassets.androidplatform.net/", html, "text/html", "UTF-8", null);
        } catch (IOException e) {
            throw new IllegalStateException("Missing campus map asset", e);
        }
    }

    int render(List<IncidentReport> reports, IncidentReport.Category filter) {
        markers = new JSONArray();
        visible.clear();
        for (IncidentReport r : reports) {
            if (filter != null && r.category != filter) continue;
            visible.put(r.id, r);
            int color = view.getContext().getColor(r.category.color);
            try {
                markers.put(new JSONObject().put("id", r.id).put("title", r.title)
                        .put("lat", r.latitude).put("lon", r.longitude)
                        .put("color", String.format(Locale.ROOT, "#%06x", color & 0xffffff)));
            } catch (JSONException e) {
                throw new IllegalArgumentException(e);
            }
        }
        draw();
        return visible.size();
    }

    private void draw() {
        if (ready) view.evaluateJavascript("window.setReports(" + markers + ")", null);
    }

    void close() {
        ready = false;
        view.setWebViewClient(null);
        ((android.view.ViewGroup) view.getParent()).removeView(view);
        view.destroy();
    }
}
