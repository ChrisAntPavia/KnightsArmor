package com.example.knightsarmor;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.json.JSONException;
import org.json.JSONObject;
import org.junit.Test;

public class ReportTest {

    @Test
    public void fromJson_serverRow_hasNoCreatedAt() throws JSONException {
        Report r = Report.fromJson(new JSONObject("{\"id\":\"s1\",\"title\":\"Free pizza\",\"description\":\"\","
                + "\"category\":\"EVENTS\",\"latitude\":28.6,\"longitude\":-81.2,\"hasPhoto\":true}"));
        assertEquals("s1", r.id);
        assertEquals(0L, r.createdAt);
        assertTrue(r.hasPhoto);
    }

    @Test
    public void fromJson_reportSavedBeforePhotos_hasNoPhoto() throws JSONException {
        Report r = Report.fromJson(new JSONObject("{\"id\":\"old\",\"title\":\"T\",\"description\":\"D\","
                + "\"category\":\"WATER\",\"latitude\":28.6,\"longitude\":-81.2,\"createdAt\":5}"));
        assertFalse(r.hasPhoto);
        assertEquals(5L, r.createdAt);
    }

    @Test
    public void campus_containsUcfButNotFarAway() {
        assertTrue(Campus.contains(28.6024, -81.2001));
        assertFalse(Campus.contains(0, 0));
        assertFalse(Campus.contains(28.6024, -81.3)); // west of campus
        assertFalse(Campus.contains(28.7, -81.2001)); // north of campus
    }
}
