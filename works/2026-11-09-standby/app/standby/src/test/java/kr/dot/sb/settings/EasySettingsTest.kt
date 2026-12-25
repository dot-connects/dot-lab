package kr.dot.sb.settings

import kr.dot.sb.ui.theme.wordsWhole
import kr.dot.sb.model.AppConfig
import kr.dot.sb.model.DisplayOff
import kr.dot.sb.model.Layout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** plan-r13 Part B pure logic: the permission walk, the widget fit rules, the inverted night switch, the lux scale. */
class EasySettingsTest {
    // ---- B1 permission walk ----

    @Test fun walkOpensEachMissingPermissionOnceInOrder() {
        val missing = listOf(Perm.SCREEN_SAVER, Perm.POST, Perm.BATTERY)
        var w = PermWalk().advance(null, missing)
        assertEquals(Perm.SCREEN_SAVER, w.current)
        w = w.advance(Perm.SCREEN_SAVER, missing) // still missing (the user came back without granting): not asked again
        assertEquals(Perm.POST, w.current)
        w = w.advance(Perm.POST, listOf(Perm.SCREEN_SAVER, Perm.BATTERY))
        assertEquals(Perm.BATTERY, w.current)
        w = w.advance(Perm.BATTERY, listOf(Perm.SCREEN_SAVER))
        assertNull(w.current)
        assertTrue(w.done)
    }

    @Test fun aSecondAdvanceForTheSameStepIsIgnored() {
        val missing = listOf(Perm.POST, Perm.CALENDAR, Perm.BATTERY)
        val w = PermWalk().advance(null, missing).advance(Perm.POST, missing)
        assertEquals(Perm.CALENDAR, w.current)
        assertEquals(w, w.advance(Perm.POST, missing)) // the runtime callback and onResume both report POST
    }

    @Test fun nothingMissingEndsAtOnce() {
        val w = PermWalk().advance(null, emptyList())
        assertTrue(w.done)
        assertNull(w.current)
        assertEquals(w, w.advance(null, listOf(Perm.SCREEN_SAVER))) // a finished walk stays finished
    }

    @Test fun nextSkipsWhatWasAsked() {
        assertEquals(Perm.BATTERY, PermWalk.next(listOf(Perm.SCREEN_SAVER, Perm.BATTERY), setOf(Perm.SCREEN_SAVER)))
        assertNull(PermWalk.next(listOf(Perm.SCREEN_SAVER), setOf(Perm.SCREEN_SAVER)))
    }

    @Test fun walkStartsOnlyOnAFreshInstall() {
        assertTrue(PermWalk.starts(fresh = true, done = false, storedVersion = null))
        assertTrue(PermWalk.starts(fresh = true, done = false, storedVersion = 11)) // restored from a backup: still walks
        assertFalse(PermWalk.starts(fresh = false, done = false, storedVersion = null)) // an update without a saved config
        assertFalse(PermWalk.starts(fresh = true, done = false, storedVersion = 10)) // a v10 config = the app was used before
        assertFalse(PermWalk.starts(fresh = true, done = true, storedVersion = null))
    }

    /** plan-r15 F8 처음 설정으로: the first run opens again on an old install, until it is done. */
    @Test fun resetBringsTheFirstRunBackOnce() {
        assertTrue(PermWalk.starts(fresh = false, done = false, storedVersion = 10, again = true))
        assertFalse(PermWalk.starts(fresh = false, done = true, storedVersion = 15, again = true))
    }

    /** r56: only the two grants ChargeRules.decide refuses without count; the listener and the screen saver do not. */
    @Test fun startNeedsAreWhatTheChargeStartRefusesWithout() {
        fun shows(post: Boolean, full: Boolean) = kr.dot.sb.platform.ChargeRules.decide(true, true, false, true, false, post, full) == kr.dot.sb.platform.ChargeVerdict.LAUNCH
        for (post in listOf(true, false)) for (full in listOf(true, false)) for (rest in listOf(true, false)) {
            val granted = Perm.entries.associateWith { rest } + mapOf(Perm.POST to post, Perm.FULL_SCREEN to full)
            assertEquals("$granted", shows(post, full), Perm.startLeft(granted) == 0)
        }
    }

    /** r56: a new install with its two grants has nothing left to allow; a page that is on counts what it shows empty. */
    @Test fun onlyWhatIsOnIsCounted() {
        val none = Perm.entries.associateWith { it == Perm.SCREEN_SAVER }
        val f = kr.dot.sb.model.Presets.fresh()
        assertEquals(Perm.START_NEEDS, Perms.wanted(f, none))
        assertEquals(emptyList<Perm>(), Perms.wanted(f, none + Perm.START_NEEDS.associateWith { true }))
        assertFalse(Perms.wantsFolder(f))
        assertEquals(emptyList<Perm>(), Perms.wanted(f.copy(startOnCharge = false), none))
        assertEquals(Perm.START_NEEDS + listOf(Perm.NOTIFICATIONS, Perm.CALENDAR), Perms.wanted(AppConfig(), none)) // every page on
        assertTrue(Perms.wantsFolder(AppConfig()))
    }

    @Test fun koreanWordsStayWholeAndReadPlain() {
        fun whole(s: String) = androidx.compose.ui.text.AnnotatedString(s).wordsWhole(on = true).text
        assertEquals("수\u2060면 소\u2060리, D-day 7일", whole("수면 소리, D-day 7일"))
        assertEquals("plain", whole("plain"))
        assertEquals("", whole(""))
    }

    /** plan-r15 F10: the pull-down nudge comes first; a seen tip never comes back; the tent gets only its own. */
    @Test fun tipsNeverRepeat() {
        val clock = TipContext(Pages.CLOCK)
        // r56: first the pages at the sides, until swiped or said often enough; nothing to say with one page
        assertEquals(Tip.PAGE_SWIPE, Tips.pick(AppConfig(), clock))
        assertEquals(Tip.PULL_DOWN, Tips.pick(AppConfig(), clock, sideShown = Tips.SIDE_MAX))
        assertEquals(Tip.PULL_DOWN, Tips.pick(AppConfig(boards = emptyList(), pagesOff = setOf("widgets", "photos")), clock))
        assertEquals(Tip.PULL_DOWN, Tips.pick(AppConfig(tipsSeen = setOf(Tip.PAGE_SWIPE.name)), clock))
        val seen = AppConfig(tipsSeen = setOf(Tip.PAGE_SWIPE.name, Tip.PULL_DOWN.name))
        assertEquals(Tip.CLOCK_SWIPE, Tips.pick(seen, clock))
        assertEquals(Tip.CLOCK_HOLD, Tips.pick(seen.copy(tipsSeen = seen.tipsSeen + Tip.CLOCK_SWIPE.name), clock))
        assertNull(Tips.pick(AppConfig(tipsSeen = Tip.entries.map { it.name }.toSet()), clock))
        assertEquals(Tip.TENT, Tips.pick(AppConfig(), TipContext(-1, tent = true)))
        assertNull(Tips.pick(AppConfig(tipsSeen = setOf(Tip.TENT.name)), TipContext(-1, tent = true)))
    }

    /** plan-r15 F6: one 밤 감지 slider; the exit threshold always follows at enter + 2 lx (never at or below enter). */
    @Test fun nightDetectKeepsExitAboveEnter() {
        val c = NightDetect.set(AppConfig(nightEnterLux = 3f, nightExitLux = 40f), DarkLevel.of(10f))
        assertEquals(10f, c.nightEnterLux, 0.05f)
        assertEquals(c.nightEnterLux + 2f, c.nightExitLux, 1e-4f)
    }

    // ---- B5 night notification switch (shown inverted, stored meaning unchanged) ----

    @Test fun nightWakeSwitchIsTheInverseOfQuiet() {
        assertFalse(NightWake.shown(AppConfig(nightNotifQuiet = true)))
        assertTrue(NightWake.shown(AppConfig(nightNotifQuiet = false)))
        assertFalse(NightWake.shown(AppConfig(nightNotifQuiet = false, displayOff = DisplayOff.NEVER))) // shown off when always on
        assertEquals(false, NightWake.set(AppConfig(nightNotifQuiet = true), true).nightNotifQuiet)
        assertEquals(true, NightWake.set(AppConfig(nightNotifQuiet = false), false).nightNotifQuiet)
    }

    // ---- B4 어두움 정도: lux shown on a 1–20 log scale, stored as lux ----

    @Test fun darknessLevelMapsLuxBothWays() {
        assertEquals(20f, DarkLevel.of(DarkLevel.LO), 1e-4f) // darkest threshold = 20
        assertEquals(1f, DarkLevel.of(DarkLevel.HI), 1e-4f)
        for (lux in listOf(1f, 2.5f, 5f, 12f, 20f, 40f)) assertEquals(lux, DarkLevel.lux(DarkLevel.of(lux)), 0.06f)
        assertTrue(DarkLevel.of(3f) > DarkLevel.of(8f)) // darker room = higher level
    }
}
