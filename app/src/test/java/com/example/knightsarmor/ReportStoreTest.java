package com.example.knightsarmor;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

public class ReportStoreTest {

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private static Report report(String id, long createdAt) {
        return new Report(id, "Title " + id, "Description " + id, Category.ALERTS, 28.6024, -81.2001, createdAt, false);
    }

    @Test
    public void missingFile_loadsEmpty() throws IOException {
        ReportStore store = new ReportStore(new File(tmp.getRoot(), "none.json"));
        assertTrue(store.loadAll().isEmpty());
    }

    @Test
    public void add_thenLoad_roundTripsAllFields() throws IOException {
        File file = new File(tmp.getRoot(), "reports.json");
        new ReportStore(file).add(new Report("a1", "Gas leak", "Near the library", Category.WATER, 28.6, -81.2, 1234L, true));

        Report loaded = new ReportStore(file).loadAll().get(0);
        assertEquals("a1", loaded.id);
        assertEquals("Gas leak", loaded.title);
        assertEquals("Near the library", loaded.description);
        assertEquals(Category.WATER, loaded.category);
        assertEquals(28.6, loaded.latitude, 0);
        assertEquals(-81.2, loaded.longitude, 0);
        assertEquals(1234L, loaded.createdAt);
        assertTrue(loaded.hasPhoto);
    }

    @Test
    public void loadAll_isNewestFirst() throws IOException {
        ReportStore store = new ReportStore(new File(tmp.getRoot(), "reports.json"));
        store.add(report("old", 1000));
        store.add(report("new", 2000));

        List<Report> all = store.loadAll();
        assertEquals("new", all.get(0).id);
        assertEquals("old", all.get(1).id);
    }

    @Test
    public void corruptFile_addThrows_fileUntouched() throws IOException {
        File file = tmp.newFile("reports.json");
        Files.write(file.toPath(), "not json".getBytes(StandardCharsets.UTF_8));

        assertThrows(IOException.class, () -> new ReportStore(file).add(report("x", 1)));
        assertEquals("not json", new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
    }
}
