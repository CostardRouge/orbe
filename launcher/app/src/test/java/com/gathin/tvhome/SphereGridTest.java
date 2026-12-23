package com.gathin.tvhome;

import static com.gathin.tvhome.SphereGrid.DOWN;
import static com.gathin.tvhome.SphereGrid.LEFT;
import static com.gathin.tvhome.SphereGrid.RIGHT;
import static com.gathin.tvhome.SphereGrid.UP;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Where the arrows lead on the spheres, for the focus and for a sphere being carried. */
public class SphereGridTest {
    /** Airy: 0-4, 5-8, 9-13 on the first page, 14-18, 19-22, 23-27 on the second. */
    private static final int[] AIRY = SphereGrid.ROWS[0];

    private static int next(int count, int from, int direction) {
        return SphereGrid.next(AIRY, count, from, direction);
    }

    @Test public void leftAndRightFollowTheRow() {
        assertEquals(1, next(28, 0, RIGHT));
        assertEquals(6, next(28, 7, LEFT));
        assertEquals(20, next(28, 19, RIGHT));
    }

    @Test public void theRowsEndsTurnThePageOnTheSameRow() {
        assertEquals(14, next(28, 4, RIGHT));
        assertEquals(19, next(28, 8, RIGHT));
        assertEquals(23, next(28, 13, RIGHT));
        assertEquals(4, next(28, 14, LEFT));
        assertEquals(8, next(28, 19, LEFT));
        assertEquals(13, next(28, 23, LEFT));
    }

    @Test public void aShortLastPageIsReachedOnItsLastSphere() {
        assertEquals(15, next(16, 13, RIGHT));
        assertEquals(14, next(16, 4, RIGHT));
    }

    @Test public void leftAndUpLeaveTheSpheresAndTheFarEdgesHold() {
        assertEquals(-1, next(28, 0, LEFT));
        assertEquals(-1, next(28, 5, LEFT));
        assertEquals(-1, next(28, 3, UP));
        assertEquals(-1, next(28, 16, UP));
        assertEquals(27, next(28, 27, RIGHT));
        assertEquals(11, next(28, 11, DOWN));
        assertEquals(3, next(4, 3, RIGHT));
        assertEquals(3, next(4, 3, DOWN));
    }

    @Test public void upAndDownGoToTheNearestSphereOfTheNextRow() {
        assertEquals(5, next(28, 0, DOWN));
        assertEquals(6, next(28, 2, DOWN));
        assertEquals(8, next(28, 4, DOWN));
        assertEquals(9, next(28, 5, DOWN));
        assertEquals(0, next(28, 5, UP));
        assertEquals(20, next(28, 25, UP));
        // A short row: its last sphere is the nearest there is.
        assertEquals(6, next(7, 4, DOWN));
    }

    @Test public void everyArrowStaysOnTheAppsInEveryDensity() {
        for (int[] rows : SphereGrid.ROWS) {
            for (int count = 1; count <= 60; count++) {
                for (int from = 0; from < count; from++) {
                    for (int direction : new int[] {LEFT, UP, RIGHT, DOWN}) {
                        int to = SphereGrid.next(rows, count, from, direction);
                        assertTrue(count + " apps, from " + from + " to " + to, to >= -1 && to < count);
                    }
                }
            }
        }
    }
}
