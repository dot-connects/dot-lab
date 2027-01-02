package kr.dot.sb.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.util.Locale
import kr.dot.sb.model.AppConfig
import kr.dot.sb.model.Presets
import kr.dot.sb.settings.Cities
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The first update: unit, week start and a new install's city follow the phone's region; a Korean phone stays as it was. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RegionTest {
    private fun l(tag: String) = Locale.forLanguageTag(tag)

    private val NY = "America/New_York"

    @Test fun fahrenheitFollowsTheRegionNotTheLanguage() {
        assertTrue(Region.fahrenheit(l("en-US"), NY))
        assertTrue(Region.fahrenheit(l("ko-US"), NY))
        assertFalse(Region.fahrenheit(l("ko-KR"), NY))
        assertFalse(Region.fahrenheit(l("en-GB"), NY))
        // Android's Regional preferences put the choice in the locale
        assertTrue(Region.fahrenheit(l("ko-KR-u-mu-fahrenhe"), NY))
        assertFalse(Region.fahrenheit(l("en-US-u-mu-celsius"), NY))
        // an English phone in Korea stays in °C unless its owner picked °F
        assertFalse(Region.fahrenheit(l("en-US"), "Asia/Seoul"))
        assertTrue(Region.fahrenheit(l("en-US-u-mu-fahrenhe"), "Asia/Seoul"))
    }

    @Test fun theUrlAsksForFahrenheitOnlyThere() {
        val c = WeatherParser.url(37.5665, 126.978)
        assertTrue(c, c.endsWith("&timezone=auto&forecast_days=6"))
        assertEquals("$c&temperature_unit=fahrenheit", WeatherParser.url(37.5665, 126.978, fahrenheit = true))
    }

    @Test fun weekStartFollowsTheRegion() {
        assertEquals(DayOfWeek.SUNDAY, Region.weekStart(l("ko-KR")))
        assertEquals(DayOfWeek.SUNDAY, Region.weekStart(l("en-US")))
        assertEquals(DayOfWeek.MONDAY, Region.weekStart(l("en-GB")))
        assertEquals(DayOfWeek.MONDAY, Region.weekStart(l("ko-KR-u-fw-mon")))
        assertEquals(DayOfWeek.SUNDAY, Region.weekStart(Region.locale(RuntimeEnvironment.getApplication())))
    }

    @Test fun columnsAndNamesFollowTheWeekStart() {
        val names = arrayOf("M", "T", "W", "T2", "F", "S", "Su")
        assertEquals(listOf("Su", "M", "T", "W", "T2", "F", "S"), Region.weekNames(names, DayOfWeek.SUNDAY))
        for (start in DayOfWeek.entries) for (day in DayOfWeek.entries)
            assertEquals(names[day.value - 1], Region.weekNames(names, start)[Region.column(day, start)])
        // Sunday 1 November 2026: five rows Sunday first, six rows Monday first
        val first = LocalDate.of(2026, 11, 1)
        assertEquals(5, (Region.column(first.dayOfWeek, DayOfWeek.SUNDAY) + 30 + 6) / 7)
        assertEquals(6, (Region.column(first.dayOfWeek, DayOfWeek.MONDAY) + 30 + 6) / 7)
    }

    @Test fun aNewInstallTakesTheCityOfItsZone() {
        fun city(zone: String) = Cities.forZone(zone)?.let { Cities.inLanguage(it, "en").name }
        assertEquals("New York", city("America/New_York"))
        assertEquals("New York", city("America/Chicago"))
        assertEquals("Los Angeles", city("America/Denver"))
        assertEquals("Paris", city("Europe/Berlin"))
        assertEquals("London", city("Europe/Dublin"))
        assertEquals("Sydney", city("Australia/Perth"))
        assertEquals("Sydney", city("Pacific/Auckland"))
        assertEquals("Taipei", city("Asia/Taipei"))
        assertEquals("Hong Kong", city("Asia/Hong_Kong"))
        assertEquals("New Delhi", city("Asia/Calcutta")) // the older id some phones still report
        assertEquals("Karachi", city("Asia/Karachi"))
        assertNull(city("Asia/Seoul"))
        assertNull(city("not a zone"))
    }

    @Test fun koreaKeepsTheOldDefaults() {
        assertEquals(AppConfig().city, Presets.fresh("Asia/Seoul").city)
        val us = Presets.fresh("America/New_York")
        assertEquals("뉴욕", us.city.name) // named in Korean until an activity relocalizes it, like the page names
        assertEquals(Presets.fresh("Asia/Seoul"), us.copy(city = AppConfig().city)) // only the weather city differs
    }
}
