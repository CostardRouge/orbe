package com.gathin.tvhome;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Plain JVM tests for appearance: dark, light or auto by the sun or a schedule, and the ink for white text. */
public class AppearanceTest {
    private static final int RISE = 7 * 60 + 24, SET = 17 * 60 + 25;

    @Test
    public void unknownModesAreDark() {
        assertEquals(Appearance.DARK, Appearance.mode("night"));
        assertEquals(Appearance.DARK, Appearance.mode(null));
        assertEquals(Appearance.LIGHT, Appearance.mode(" light "));
        assertEquals(Appearance.AUTO, Appearance.mode("auto"));
    }

    @Test
    public void fixedModesIgnoreTheClock() {
        assertTrue(Appearance.lightAt(Appearance.LIGHT, RISE, SET, 23 * 60));
        assertFalse(Appearance.lightAt(Appearance.DARK, RISE, SET, 12 * 60));
    }

    @Test
    public void autoIsLightFromSunriseToSunset() {
        assertFalse(Appearance.lightAt(Appearance.AUTO, RISE, SET, RISE - 1));
        assertTrue(Appearance.lightAt(Appearance.AUTO, RISE, SET, RISE));
        assertTrue(Appearance.lightAt(Appearance.AUTO, RISE, SET, 13 * 60));
        assertFalse(Appearance.lightAt(Appearance.AUTO, RISE, SET, SET));
        assertFalse(Appearance.lightAt(Appearance.AUTO, RISE, SET, 21 * 60 + 42));
    }

    @Test
    public void aScheduleCanCrossMidnight() {
        int from = 22 * 60, to = 2 * 60;
        assertTrue(Appearance.lightAt(Appearance.AUTO, from, to, 23 * 60));
        assertTrue(Appearance.lightAt(Appearance.AUTO, from, to, 60));
        assertFalse(Appearance.lightAt(Appearance.AUTO, from, to, 12 * 60));
    }

    @Test
    public void theNextChangeIsTheNearerOfTheTwo() {
        assertEquals(SET - 13 * 60, Appearance.minutesToNextChange(RISE, SET, 13 * 60));
        assertEquals(1440 - (21 * 60 + 42) + RISE, Appearance.minutesToNextChange(RISE, SET, 21 * 60 + 42));
        // Exactly at a change, the next one is the other, not now.
        assertEquals(SET - RISE, Appearance.minutesToNextChange(RISE, SET, RISE));
    }

    @Test
    public void timesParseWithOrWithoutTheLeadingZero() {
        assertEquals(7 * 60, Appearance.minutes("07:00", 0));
        assertEquals(7 * 60 + 5, Appearance.minutes("7:05", 0));
        assertEquals(19 * 60 + 30, Appearance.minutes("19:30", 0));
        assertEquals(42, Appearance.minutes("evening", 42));
    }

    @Test
    public void onlyWhitesTurnIntoTheInk() {
        assertEquals(0xB3111114, Appearance.inkFor(0xB3FFFFFF));
        assertEquals(0xFF111114, Appearance.inkFor(0xFFF2F2F7));
        assertEquals(0xFF0A84FF, Appearance.inkFor(0xFF0A84FF));
        assertEquals(0xFF111111, Appearance.inkFor(0xFF111111));
    }
}
