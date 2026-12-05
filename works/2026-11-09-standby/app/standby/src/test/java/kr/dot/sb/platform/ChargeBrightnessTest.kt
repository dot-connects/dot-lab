package kr.dot.sb.platform

import kr.dot.sb.model.AppConfig
import kr.dot.sb.ui.screens.barFraction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test

/** Plug-in launch decision and window brightness rules (pure JVM). */
class ChargeBrightnessTest {
    private fun decide(
        on: Boolean = true, charging: Boolean = true, interactive: Boolean = false, locked: Boolean = true,
        session: Boolean = false, notif: Boolean = true, fsi: Boolean = true,
    ) = ChargeRules.decide(on, charging, interactive, locked, session, notif, fsi)

    // 11-18: the screen saver ignored 무선 충전일 때만 and ran all night on a cable; one rule for every start path now
    @Test fun chargerRule() {
        val ac = android.os.BatteryManager.BATTERY_PLUGGED_AC
        val usb = android.os.BatteryManager.BATTERY_PLUGGED_USB
        val pad = android.os.BatteryManager.BATTERY_PLUGGED_WIRELESS
        assertEquals(listOf(false, true, true, true), listOf(0, ac, usb, pad).map { ChargeRules.chargerOk(it, wirelessOnly = false) })
        assertEquals(listOf(false, false, false, true), listOf(0, ac, usb, pad).map { ChargeRules.chargerOk(it, wirelessOnly = true) })
    }

    @Test fun screenOffLockedLaunches()= assertEquals(ChargeVerdict.LAUNCH, decide())
    @Test fun screenOnButLockedLaunches() = assertEquals(ChargeVerdict.LAUNCH, decide(interactive = true, locked = true))
    @Test fun screenOffAndUnlockedLaunches() = assertEquals(ChargeVerdict.LAUNCH, decide(interactive = false, locked = false))
    @Test fun usingTheUnlockedPhoneSkips() = assertEquals(ChargeVerdict.USING_PHONE, decide(interactive = true, locked = false))
    @Test fun optionOffSkips() = assertEquals(ChargeVerdict.OPTION_OFF, decide(on = false))
    @Test fun notChargingSkips() = assertEquals(ChargeVerdict.NOT_CHARGING, decide(charging = false))
    @Test fun aLiveSessionSkips() = assertEquals(ChargeVerdict.ALREADY_SHOWING, decide(session = true))
    @Test fun missingNotificationPermissionSkips() {
        assertEquals(ChargeVerdict.NO_NOTIFICATIONS, decide(notif = false))
        assertFalse(ChargeVerdict.NO_NOTIFICATIONS.shows)
    }

    // 12-05 Play policy: full-screen intent is not granted by default to a non-alarm app; without it the start still
    // posts its notification (Android shows it as a tappable heads-up instead of opening the screen)
    @Test fun missingFullScreenStillShowsAsANotice() {
        assertEquals(ChargeVerdict.NO_FULL_SCREEN, decide(fsi = false))
        assertTrue(ChargeVerdict.NO_FULL_SCREEN.shows)
        assertTrue(ChargeVerdict.LAUNCH.shows)
        assertEquals(listOf(ChargeVerdict.LAUNCH, ChargeVerdict.NO_FULL_SCREEN), ChargeVerdict.entries.filter { it.shows })
    }

    @Test fun wiredSkipsOnlyWhenWirelessOnly() {
        assertEquals(ChargeVerdict.NOT_WIRELESS, ChargeRules.decide(true, true, false, true, false, true, true, pluggedOk = false))
        assertEquals(ChargeVerdict.NOT_CHARGING, ChargeRules.decide(true, false, false, true, false, true, true, pluggedOk = false))
    }

    @Test fun clampKeepsTheBarOffZeroAndNaN() {
        assertEquals(Brightness.MIN, Brightness.clamp(0f))
        assertEquals(Brightness.MIN, Brightness.clamp(-3f))
        assertEquals(Brightness.MIN, Brightness.clamp(Float.NaN))
        assertEquals(1f, Brightness.clamp(4f))
        assertEquals(0.4f, Brightness.clamp(0.4f))
    }

    @Test fun targetPicksOffThenNightThenDay() {
        val c = AppConfig(nightMaxBrightness = 0.25f, dayBrightness = 0.7f)
        assertEquals(Brightness.OFF, Brightness.target(off = true, night = true, c = c))
        assertEquals(0.25f, Brightness.target(off = false, night = true, c = c))
        assertEquals(0.7f, Brightness.target(off = false, night = false, c = c))
    }

    @Test fun dayNullFollowsSystemAuto() =
        assertEquals(Brightness.AUTO, Brightness.target(off = false, night = false, c = AppConfig(dayBrightness = null)))

    @Test fun editLandsInTheValueThatAppliesNow() {
        val c = AppConfig(nightMaxBrightness = 0.3f, dayBrightness = null)
        assertEquals(0.8f, Brightness.store(c, night = false, v = 0.8f).dayBrightness)
        assertEquals(0.3f, Brightness.store(c, night = false, v = 0.8f).nightMaxBrightness)
        assertEquals(0.5f, Brightness.store(c, night = true, v = 0.5f).nightMaxBrightness)
        assertEquals(null, Brightness.store(c, night = true, v = 0.5f).dayBrightness)
        assertEquals(Brightness.MIN, Brightness.store(c, night = true, v = 0f).nightMaxBrightness)
    }

    @Test fun barShowsStoredValueOrMiddleWhileAuto() {
        // r14: the bar is perceptual, so it shows the stored window value through toBar
        assertEquals(Brightness.toBar(0.5f), Brightness.shown(night = false, c = AppConfig(dayBrightness = null)))
        assertEquals(Brightness.toBar(0.9f), Brightness.shown(night = false, c = AppConfig(dayBrightness = 0.9f)))
        assertEquals(Brightness.toBar(0.3f), Brightness.shown(night = true, c = AppConfig(nightMaxBrightness = 0.3f)))
        assertEquals(0.9f, Brightness.fromBar(Brightness.shown(night = false, c = AppConfig(dayBrightness = 0.9f))), 1e-4f)
    }

    @Test fun barFractionMapsFingerAlongTheBar() {
        // 800 dp wide: bar is 480 dp (cap), from x=160 to x=640
        assertEquals(0f, barFraction(100f, 800f))
        assertEquals(0.5f, barFraction(400f, 800f))
        assertEquals(1f, barFraction(700f, 800f))
        // 400 dp wide: bar is 240 dp from x=80 to x=320
        assertEquals(0.25f, barFraction(140f, 400f), 1e-6f)
    }

    @Test fun heatCapsOnlyTheAppliedWindowValue() {
        val c = AppConfig(nightMaxBrightness = 0.25f, dayBrightness = 0.7f)
        assertEquals(0.35f, Brightness.target(off = false, night = false, c = c, hot = true))
        // plan-r16 T7: system AUTO stays AUTO (it used to be raised to 35 %)
        assertEquals(Brightness.AUTO, Brightness.target(off = false, night = false, c = c.copy(dayBrightness = null), hot = true))
        assertEquals(0.25f, Brightness.target(off = false, night = true, c = c, hot = true)) // already lower
        assertEquals(Brightness.OFF, Brightness.target(off = true, night = false, c = c, hot = true))
        assertEquals(0.7f, Brightness.target(off = false, night = false, c = c.copy(heatProtect = false), hot = true))
        assertEquals(0.35f, Brightness.applied(0.9f, c, hot = true))
        assertEquals(0.9f, Brightness.applied(0.9f, c, hot = false))
    }
}
