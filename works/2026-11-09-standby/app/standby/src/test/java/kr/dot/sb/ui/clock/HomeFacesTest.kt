package kr.dot.sb.ui.clock

import kr.dot.sb.data.AirParser
import kr.dot.sb.data.WeatherParser
import kr.dot.sb.ui.state.DayTemp
import kr.dot.sb.ui.state.WeatherCondition
import kr.dot.sb.ui.state.WeatherInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.LocalTime

/** Rules of the 11-30 faces: what a box holds, which tiles the feeds fill, and the new feed fields. */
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

    private val now = LocalDateTime.of(2026, 11, 9, 14, 0)
    private fun wx(days: List<DayTemp> = emptyList(), feels: Int? = null, wind: Int? = null, pm10: Int? = null, pm25: Int? = null) =
        WeatherInfo("서울", 7, WeatherCondition.CLEAR, 11, 2, emptyList(), 0, days = days, sunrise = LocalTime.of(7, 5), sunset = LocalTime.of(17, 25), feelsC = feels, windMs = wind, pm10 = pm10, pm25 = pm25)

    @Test fun tilesShowOnlyWhatTheFeedsCarry() {
        assertEquals(listOf("해 짐" to "5:25"), weatherTiles(wx(), now, false).map { it.label to it.value })
        assertEquals(emptyList<String>(), weatherTiles(wx(), now.withHour(20), false).map { it.label })
        val rain = listOf(DayTemp(now.toLocalDate().plusDays(1), 9, 0, WeatherCondition.CLEAR), DayTemp(now.toLocalDate().plusDays(3), 8, 3, WeatherCondition.RAIN))
        val all = weatherTiles(wx(rain, feels = -4, wind = 5, pm10 = 20, pm25 = 40), now, false)
        assertEquals(listOf("3일 뒤" to "비", "5 m/s" to "바람", "-4°" to "체감", "나쁨" to "미세먼지"), all.map { it.value to it.label })
        // dropped in a fixed order: wind, the rain / sun tile, 미세먼지, 체감
        assertEquals(listOf("비", "체감", "미세먼지"), all.fitTo(3).map { it.label })
        assertEquals(listOf("체감", "미세먼지"), all.fitTo(2).map { it.label })
        assertEquals(listOf("체감"), all.fitTo(1).map { it.label })
    }

    @Test fun airGradeIsTheWorseOfTheTwo() {
        assertEquals("좋음", AirParser.grade(30, 15))
        assertEquals("보통", AirParser.grade(31, 10))
        assertEquals("매우 나쁨", AirParser.grade(40, 76))
        assertEquals("나쁨", AirParser.grade(null, 36))
        assertNull(AirParser.grade(null, null))
        assertEquals(28 to 12, AirParser.parse("""{"current":{"time":"2026-11-09T14:00","pm10":27.6,"pm2_5":12.4}}"""))
        assertEquals(null to null, AirParser.parse("{}"))
    }

    @Test fun feelsAndWindAreOptionalInTheForecast() {
        val base = """{"current":{"time":"2026-11-09T14:15","temperature_2m":10,"weather_code":0,"is_day":1EXTRA},
            "hourly":{"time":[],"temperature_2m":[],"weather_code":[],"is_day":[]},
            "daily":{"time":["2026-11-09"],"temperature_2m_max":[11],"temperature_2m_min":[2],"weather_code":[0]}}"""
        val old = WeatherParser.parse(base.replace("EXTRA", ""), "서울", 1)
        assertNull(old.feelsC); assertNull(old.windMs)
        val new = WeatherParser.parse(base.replace("EXTRA", ""","apparent_temperature":6.6,"wind_speed_10m":4.4"""), "서울", 1)
        assertEquals(7, new.feelsC); assertEquals(4, new.windMs)
    }
}
