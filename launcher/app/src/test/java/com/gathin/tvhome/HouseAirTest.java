package com.gathin.tvhome;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class HouseAirTest {
    @Test
    public void aReadingLastsHalfAnHour() {
        assertTrue(HouseAir.fresh(10_000, 10_000 + 29 * 60));
        assertFalse(HouseAir.fresh(10_000, 10_000 + 30 * 60));
        assertTrue(HouseAir.fresh(10_000, 10_000 - 60));
        assertFalse(HouseAir.fresh(10_000, 10_000 - 3600));
        assertFalse(HouseAir.fresh(0, 1_767_000_000L));
    }

    @Test
    public void theOutsideIsAWholeDegree() {
        assertEquals("12°", HouseAir.whole(12.4));
        assertEquals("0°", HouseAir.whole(-0.3));
        assertEquals("-4°", HouseAir.whole(-4.2));
    }

    @Test
    public void anUnknownSkyIsACloud() {
        assertEquals(CcIcon.SUN, HouseAir.icon("sunny"));
        assertEquals(CcIcon.MOON, HouseAir.icon("clear-night"));
        assertEquals(CcIcon.RAIN, HouseAir.icon("pouring"));
        assertEquals(CcIcon.CLOUD, HouseAir.icon(""));
        assertEquals(CcIcon.CLOUD, HouseAir.icon("partlycloudy"));
    }
}
