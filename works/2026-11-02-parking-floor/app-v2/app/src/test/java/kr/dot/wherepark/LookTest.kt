package kr.dot.wherepark

import kr.dot.wherepark.core.Look
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import kotlin.random.Random

class LookTest {
    @Test fun idRoundTrips() {
        for (s in Look.SHAPES.indices) for (p in Look.PAINTS_OF[s].indices) assertEquals(Look(s, p), Look.fromColor(Look(s, p).id))
    }

    /** Car.color held ARGB colours before 1.2.0; those and anything out of range draw the default car. */
    @Test fun oldColoursAndJunkReadAsDefault() {
        assertEquals(Look.DEFAULT, Look.fromColor(0xFFF4F1EA.toInt()))
        assertEquals(Look.DEFAULT, Look.fromColor(0xFF1C1C1C.toInt()))
        assertEquals(Look.DEFAULT, Look.fromColor(Look.SHAPES.size * 16))
        assertEquals(Look.DEFAULT, Look.fromColor(Look(0, 7).id))
    }

    @Test fun randomSkipsExcluded() {
        val r = Random(1)
        repeat(200) { val prev = Look.random(r); assertNotEquals(prev.id, Look.random(r, setOf(prev.id)).id) }
        val all = Look.SHAPES.indices.flatMap { s -> Look.PAINTS_OF[s].indices.map { Look(s, it).id } }.toSet()
        assertTrue(Look.random(r, all).id in all)
    }

    @Test fun everyLookHasItsPictureAndPaint() {
        val res = File("src/main/res/drawable-nodpi")
        for (s in Look.SHAPES.indices) for (p in Look.PAINTS_OF[s].indices) {
            val l = Look(s, p)
            assertTrue(l.res, File(res, "${l.res}.webp").exists())
            assertNotNull(l.paintKey, Look.PAINT_COLORS[l.paintKey])
        }
        assertEquals(7, Look.PARADE.size); Look.PARADE.forEach { assertTrue(Look.valid(it.shape, it.paint)) }
    }
}
