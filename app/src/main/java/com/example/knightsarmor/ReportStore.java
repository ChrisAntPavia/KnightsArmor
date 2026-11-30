package com.example.knightsarmor;

import org.json.JSONArray;
import org.json.JSONException;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

// Saves reports on this device as a JSON array in one file.
// shortcut: rewrites the whole file per save on the main thread, fine for hundreds of reports;
// replace with Supabase (D1) or Room when reports are shared or numerous
public final class ReportStore {
    private final File file;

    public ReportStore(File file) {
        this.file = file;
    }

    // Newest first. A missing file is an empty list; an unreadable one throws so callers never overwrite it.
    public List<Report> loadAll() throws IOException {
        List<Report> reports = new ArrayList<>();
        if (!file.exists()) {
            return reports;
        }
        try {
            JSONArray array = new JSONArray(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
            for (int i = 0; i < array.length(); i++) {
                reports.add(Report.fromJson(array.getJSONObject(i)));
            }
        } catch (JSONException | IllegalArgumentException e) {
            throw new IOException("Reports file is unreadable: " + file, e);
        }
        reports.sort(Comparator.comparingLong((Report r) -> r.createdAt).reversed());
        return reports;
    }

    public void add(Report report) throws IOException {
        List<Report> reports = loadAll();
        reports.add(report);
        JSONArray array = new JSONArray();
        try {
            for (Report r : reports) {
                array.put(r.toJson());
            }
        } catch (JSONException e) {
            throw new IOException("Couldn't save report", e);
        }
        // Write a temp file, then swap it in, so a crash mid-write can't corrupt the saved reports
        File tmp = new File(file.getPath() + ".tmp");
        Files.write(tmp.toPath(), array.toString().getBytes(StandardCharsets.UTF_8));
        Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }
}
