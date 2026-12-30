package kr.dot.sb.data

import android.app.LocaleManager
import android.content.Context
import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.core.text.util.LocalePreferences
import androidx.core.text.util.LocalePreferences.FirstDayOfWeek
import androidx.core.text.util.LocalePreferences.TemperatureUnit
import java.time.DayOfWeek
import java.util.Locale

/** What follows the phone's region (temperature unit, first weekday), whatever language the app itself is set to. */
object Region {
    private val FAHRENHEIT = setOf("US", "BS", "BZ", "KY", "PR", "PW")

    /** The phone's own locale: LocaleManager leaves out this app's per-app language, which in-process configs carry. */
    fun locale(ctx: Context): Locale =
        ctx.getSystemService(LocaleManager::class.java)?.systemLocales?.takeIf { !it.isEmpty }?.get(0)
            ?: Resources.getSystem().configuration.locales[0]

    /**
     * Weather in °F? The unit picked in the phone's regional preferences (`-u-mu-`) first, then the region; a phone in Korea that
     * only reads English (en-US) stays in °C. ICU without unit data = the country list.
     */
    fun fahrenheit(l: Locale, zone: String = java.time.ZoneId.systemDefault().id): Boolean =
        if (l.getUnicodeLocaleType("mu") == null && zone == "Asia/Seoul") false
        else runCatching { LocalePreferences.getTemperatureUnit(l) == TemperatureUnit.FAHRENHEIT }.getOrElse { l.country in FAHRENHEIT }

    fun weekStart(l: Locale): DayOfWeek = when (LocalePreferences.getFirstDayOfWeek(l)) {
        FirstDayOfWeek.MONDAY -> DayOfWeek.MONDAY
        FirstDayOfWeek.TUESDAY -> DayOfWeek.TUESDAY
        FirstDayOfWeek.WEDNESDAY -> DayOfWeek.WEDNESDAY
        FirstDayOfWeek.THURSDAY -> DayOfWeek.THURSDAY
        FirstDayOfWeek.FRIDAY -> DayOfWeek.FRIDAY
        FirstDayOfWeek.SATURDAY -> DayOfWeek.SATURDAY
        else -> DayOfWeek.SUNDAY
    }

    /** Column (0..6) of [day] in a week that starts on [start]; of a month's 1st = the blank cells before it. */
    fun column(day: DayOfWeek, start: DayOfWeek): Int = (day.value - start.value + 7) % 7

    /** Monday-first weekday [names] turned to begin on [start]. */
    fun weekNames(names: Array<String>, start: DayOfWeek): List<String> = List(7) { names[(start.value - 1 + it) % 7] }
}

@Composable
fun rememberWeekStart(): DayOfWeek {
    val ctx = LocalContext.current
    return remember(LocalConfiguration.current) { Region.weekStart(Region.locale(ctx)) }
}
