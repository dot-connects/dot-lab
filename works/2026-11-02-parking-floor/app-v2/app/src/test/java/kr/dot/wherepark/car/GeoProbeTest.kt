package kr.dot.wherepark.car

import org.junit.Assert.*
import org.junit.Test

class GeoProbeTest {
    @Test fun offersOnlyFreshFixesWithin15m() {
        assertTrue(GeoProbe.shouldOffer(8f, 1_000))
        assertTrue(GeoProbe.shouldOffer(15f, 0))
        assertFalse(GeoProbe.shouldOffer(15.1f, 0))
        assertFalse(GeoProbe.shouldOffer(null, 0))
        assertFalse(GeoProbe.shouldOffer(0f, 0))
        assertFalse(GeoProbe.shouldOffer(5f, 60_000))
        assertFalse(GeoProbe.shouldOffer(5f, -1))
    }
}
