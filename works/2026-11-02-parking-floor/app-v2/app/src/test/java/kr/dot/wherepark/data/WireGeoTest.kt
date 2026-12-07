package kr.dot.wherepark.data

import kr.dot.wherepark.core.Geo
import kr.dot.wherepark.core.Park
import kr.dot.wherepark.core.ParkState
import kr.dot.wherepark.core.Spot
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class WireGeoTest {
    private val p = Park(1000, "c_00000001", Spot(null, null, null, null, "공원 쪽 출구 앞"), 1000, "d1", "아빠", null, false, ParkState.PARKED)

    @Test fun geoRoundTripsLocallyAndToTheServer() {
        val g = p.copy(geo = Geo(37.519512, 127.122012, 8f))
        assertEquals(g.geo, Wire.park(Wire.parkJson(g, local = true)).geo)
        assertEquals(g.geo, Wire.park(Wire.parkJson(g, local = false), "c_00000001").geo)
    }

    /** Parks saved before 1.2.0 and parks from older phones have no geo. */
    @Test fun missingOrBrokenGeoReadsAsNull() {
        assertNull(Wire.park(Wire.parkJson(p, local = true)).geo)
        assertFalse(Wire.parkJson(p, local = false).has("geo"))
        val broken = Wire.parkJson(p, local = true).put("geo", JSONObject().put("lat", 37.5))
        assertNull(Wire.park(broken).geo)
    }
}
