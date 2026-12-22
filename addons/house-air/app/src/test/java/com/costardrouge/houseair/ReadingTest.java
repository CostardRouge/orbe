package com.costardrouge.houseair;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.json.JSONException;
import org.junit.Test;

import java.util.Locale;

public class ReadingTest {
    @Test
    public void readsTheFeed() throws JSONException {
        Reading r = Reading.parse(Reading.demo(1767000000));
        assertEquals(1767000000, r.at);
        assertEquals(21.5, r.house.t, 0);
        assertEquals(820, r.house.co2, 0);
        assertEquals(12, r.outside.t, 0);
        assertEquals("cloudy", r.sky);
        assertEquals(3, r.rooms.size());
        assertTrue(Double.isNaN(r.rooms.get(2).co2));
    }

    @Test
    public void aMissingOrAbsurdMeasureIsNotAValue() throws JSONException {
        Reading r = Reading.parse("{\"v\":2,\"maj\":5,\"maison\":{\"t\":\"unavailable\",\"rh\":140,\"co2\":0}}");
        assertTrue(r.house.empty());
        assertTrue(r.outside.empty());
        assertEquals("", r.sky);
        assertTrue(r.rooms.isEmpty());
    }

    @Test
    public void refusesAnotherVersion() {
        assertThrows(JSONException.class, () -> Reading.parse("{\"v\":1,\"maj\":5}"));
        assertThrows(JSONException.class, () -> Reading.parse("{\"v\":2}"));
        assertThrows(JSONException.class, () -> Reading.parse("bonjour"));
    }

    @Test
    public void freshForHalfAnHour() {
        assertTrue(Reading.fresh(10_000, 10_000 + 29 * 60));
        assertFalse(Reading.fresh(10_000, 10_000 + 30 * 60));
        assertTrue(Reading.fresh(10_000, 10_000 - 60));
        assertFalse(Reading.fresh(10_000, 10_000 - 3600));
    }

    @Test
    public void aLineHoldsOnlyWhatWasMeasured() throws JSONException {
        Locale before = Locale.getDefault();
        Locale.setDefault(Locale.FRANCE);
        try {
            Reading r = Reading.parse(Reading.demo(1));
            assertEquals("21,2°  ·  46\u00A0%", MainActivity.line(r.rooms.get(2)));
        } finally {
            Locale.setDefault(before);
        }
    }
}
