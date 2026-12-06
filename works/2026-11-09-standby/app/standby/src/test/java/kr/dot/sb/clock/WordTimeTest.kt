package kr.dot.sb.clock

import kr.dot.sb.ui.clock.hangulTime
import kr.dot.sb.ui.clock.wordTime
import org.junit.Assert.assertEquals
import org.junit.Test

/** 문자 시계 (12-06): the hour and minute as words, Korean exactly as the 한글 시계 drew them, English as read aloud. */
class WordTimeTest {
    @Test fun englishTwelveHour() {
        assertEquals(Triple("PM", "nine", "twenty-four"), wordTime("en", 21, 24, use24 = false))
        assertEquals(Triple("AM", "twelve", "o'clock"), wordTime("en", 0, 0, use24 = false))
        assertEquals(Triple("PM", "twelve", "oh five"), wordTime("en", 12, 5, use24 = false))
        assertEquals(Triple("AM", "eleven", "fifty-nine"), wordTime("en", 11, 59, use24 = false))
        assertEquals(Triple("AM", "one", "thirteen"), wordTime("en", 1, 13, use24 = false))
        assertEquals(Triple("PM", "six", "thirty"), wordTime("en", 18, 30, use24 = false))
    }

    @Test fun englishTwentyFourHour() {
        assertEquals(Triple(null, "twenty-one", "twenty-four"), wordTime("en", 21, 24, use24 = true))
        assertEquals(Triple(null, "zero", "hundred"), wordTime("en", 0, 0, use24 = true))
        assertEquals(Triple(null, "thirteen", "oh seven"), wordTime("en", 13, 7, use24 = true))
    }

    @Test fun koreanIsTheHangulClockUnchanged() {
        for (h in 0 until 24) for (m in 0 until 60) for (u in listOf(true, false))
            assertEquals(hangulTime(h, m, u), wordTime("ko", h, m, u))
        assertEquals(Triple("오후", "아홉 시", "이십사 분"), wordTime("ko", 21, 24, use24 = false))
    }
}
