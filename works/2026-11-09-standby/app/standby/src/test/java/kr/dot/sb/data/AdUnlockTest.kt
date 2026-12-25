package kr.dot.sb.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdUnlockTest {
    @Test fun windowBoundaries() {
        val now = 1_000_000L
        val until = AdUnlock.grant(now)
        assertEquals(now + AdUnlock.WINDOW_MS, until)
        assertTrue(AdUnlock.isOpen(now, until))
        assertTrue(AdUnlock.isOpen(until - 1, until))
        assertFalse(AdUnlock.isOpen(until, until))
        assertFalse(AdUnlock.isOpen(until + 1, until))
        assertFalse(AdUnlock.isOpen(now - 1, until))
        assertFalse(AdUnlock.isOpen(Long.MIN_VALUE, Long.MAX_VALUE))
    }

    @Test fun minutesLeftRoundsUp() {
        val until = AdUnlock.grant(0L)
        assertEquals(30, AdUnlock.minutesLeft(0L, until))
        assertEquals(29, AdUnlock.minutesLeft(60_000L, until))
        assertEquals(1, AdUnlock.minutesLeft(until - 1, until))
        assertEquals(0, AdUnlock.minutesLeft(until, until))
    }

    /** A rotation while asking or loading drops the trip; an ad that is on screen still pays out. */
    @Test fun aGoneScreenDropsOnlyWhatIsNotShownYet() {
        var ran = 0
        val f = AdFlow()
        f.ask { ran++ }
        val load = f.load()
        f.abandon()
        assertFalse(f.show(load))
        f.ask { ran++ }
        val second = f.load()
        assertTrue(f.show(second))
        f.abandon()
        assertTrue(f.showing(second))
        f.end(run = true)
        assertEquals(1, ran)
    }

    /** r56: cancel while the ad loads; the ad that arrives afterwards must not open, nor run what was cancelled. */
    @Test fun anAdThatArrivesAfterCancelNeverOpens() {
        var ran = 0
        val f = AdFlow()
        f.ask { ran++ }
        val first = f.load()
        f.end(run = false)
        assertFalse(f.show(first))
        assertEquals(AdFlow.Phase.CLOSED, f.phase)
        // asked again while the old load is still out: only the new one counts
        f.ask { ran += 10 }
        val second = f.load()
        assertFalse(f.loading(first))
        assertFalse(f.show(first))
        assertTrue(f.show(second))
        assertTrue(f.showing(second))
        f.end(run = true)
        assertEquals(10, ran)
        f.end(run = true) // a second report runs nothing
        assertEquals(10, ran)
    }
}
