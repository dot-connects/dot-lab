package kr.dot.sb.ui.clock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Rules of the 11-30 faces: what a box holds and how the fade face places its date. */
class HomeFacesTest {
    private fun mods(w: Int, h: Int, weather: Boolean = true) = ModForm.of(w.toFloat(), h.toFloat(), 1f, weather, 5).boxes.map { it.mod }.toSet()

    @Test fun modularGivesUpMonthThenWeatherThenDate() {
        val chain = listOf(setOf(Mod.DIAL), setOf(Mod.DIAL, Mod.DATE), setOf(Mod.DIAL, Mod.DATE, Mod.WEATHER), Mod.entries.toSet())
        // every box size holds one step of the chain (never the month without the weather, never anything without the dial)
        for (w in 80..940 step 20) for (h in 80..860 step 20) assertTrue("$w x $h: ${mods(w, h)}", mods(w, h) in chain)
        assertEquals(Mod.entries.toSet(), mods(686, 302)) // bar phone, landscape
        assertEquals(Mod.entries.toSet(), mods(317, 655)) // bar phone, upright
        assertEquals(setOf(Mod.DIAL, Mod.DATE, Mod.WEATHER), mods(391, 177))
        assertEquals(setOf(Mod.DIAL, Mod.DATE), mods(227, 155))
        assertEquals(setOf(Mod.DIAL), mods(112, 112))
    }

    @Test fun modularWithoutWeatherNeverLeavesItsBox() {
        for (w in 80..940 step 20) for (h in 80..860 step 20) {
            val f = ModForm.of(w.toFloat(), h.toFloat(), 1f, false, 6)
            assertTrue(f.boxes.none { it.mod == Mod.WEATHER })
            for (b in f.boxes) assertTrue("$w x $h ${b.mod}", b.l >= -0.5f && b.t >= -0.5f && b.r <= w + 0.5f && b.b <= h + 0.5f && b.w > 0 && b.h > 0)
        }
    }

    @Test fun fadeKeepsTheDateOnlyWhileTheDialStaysBig() {
        assertEquals(FadeDate.SIDE, FadeFit.of(660f, 440f, 80f, 40f, 12f).date)
        assertEquals(FadeDate.TOP, FadeFit.of(300f, 600f, 80f, 40f, 12f).date)
        assertEquals(FadeDate.NONE, FadeFit.of(170f, 150f, 80f, 40f, 12f).date)
    }

    /** 11-30: 날씨 시계 was cut; a config that still names it loads and falls back to the defaults. */
    @Test fun aSavedRemovedWeatherFaceLoadsAsTheDefault() {
        val json = """{"v":16,"clockFace":"WEATHER","clockCardFace":"WEATHER","myClocks":["WEATHER","FLIP"],"styles":{"WEATHER":{"color":1}},
            |"boards":[{"id":"a","layout":"ONE","clockFace":"WEATHER","slots":[["CLOCK"]],"slotOptions":{"0:0":{"face":"WEATHER"}}}]}""".trimMargin()
        val c = kr.dot.sb.settings.ConfigCodec.decode(json)
        assertEquals(listOf(kr.dot.sb.model.FaceId.FLIP), c.myClocks)
        assertEquals(kr.dot.sb.model.FaceId.DIGITAL, c.boards.single().clockFace)
        assertTrue(c.styles.isEmpty())
    }
}
