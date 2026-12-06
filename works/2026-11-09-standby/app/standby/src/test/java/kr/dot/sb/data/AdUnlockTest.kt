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
}
