package kr.dot.wherepark

import kr.dot.wherepark.core.Ask
import kr.dot.wherepark.core.Floor
import kr.dot.wherepark.core.Spot
import kr.dot.wherepark.core.SpotParser
import kr.dot.wherepark.core.floorOfWire
import kr.dot.wherepark.core.restAfterSpotWords
import kr.dot.wherepark.core.withEditedMemo
import kr.dot.wherepark.core.wire
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** B8 (memo after [고치기]) and I7 (wider floor and number limits; the Worker's wire regex says the same). */
class SpotEditTest {
    private val old = Spot(Floor.Under(2), "C", 37, null, "지하 2층 C 37 엘리베이터 옆")

    @Test fun restDropsFloorZoneAndNumberWords() {
        assertEquals("엘리베이터 옆", old.restAfterSpotWords())
        assertEquals("엘리베이터 옆", Spot(Floor.Under(2), "C", 37, null, "지하 2층 C구역 37번 엘리베이터 옆").restAfterSpotWords())
        assertEquals("기둥 옆", Spot(Floor.Above(3), "A", 7, null, "3층 A-7 기둥 옆").restAfterSpotWords())
        assertEquals("", Spot(Floor.Under(2), "C", 37, null, "지하 2층 C 37").restAfterSpotWords())
        assertEquals("37동 앞", Spot(Floor.Under(2), "C", 3, null, "지하 2층 C 3 37동 앞").restAfterSpotWords())   // only the spoken spot words go
    }

    @Test fun changedSpotKeepsOnlyTheRestOfTheOldSentence() {
        assertEquals("엘리베이터 옆", old.copy(floor = Floor.Under(3)).withEditedMemo(old).memo)
        assertEquals("엘리베이터 옆", old.copy(number = 12).withEditedMemo(old).memo)
        assertNull(old.copy(floor = Floor.Above(1), memo = "지하 2층 C 37").withEditedMemo(old.copy(memo = "지하 2층 C 37")).memo)
    }

    @Test fun unchangedSpotOrTypedMemoIsLeftAlone() {
        assertEquals(old, old.withEditedMemo(old))
        assertEquals("내가 쓴 메모", old.copy(floor = Floor.Under(3), memo = "내가 쓴 메모").withEditedMemo(old).memo)
        assertEquals(old.copy(floor = Floor.Under(3)), old.copy(floor = Floor.Under(3)).withEditedMemo(null))
    }

    @Test fun floorsReachTwentyAndBasementNine() {
        assertEquals("20F", Floor.Above(20).wire())
        assertEquals(Floor.Above(20), floorOfWire("20F"))
        assertEquals(Floor.Above(12, half = true), floorOfWire("12.5F"))
        assertNull(floorOfWire("21F"))
        assertEquals(Floor.Under(9), floorOfWire("B9"))
        assertNull(floorOfWire("B10"))
        assertEquals(Floor.Above(20), SpotParser.parse("20층 A 12").spot!!.floor)
        assertEquals(Floor.Above(12), SpotParser.parse("12층 엘리베이터 옆").spot!!.floor)
        assertEquals(Floor.Under(9), SpotParser.parse("지하 9층 B 3").spot!!.floor)
    }

    @Test fun tallFloorsNeverAskAboutBasement() {
        assertEquals(Ask.BASEMENT, SpotParser.parse("3층 A 12").ask)
        assertEquals(Ask.NONE, SpotParser.parse("12층 A 12").ask)   // B12 does not exist
        assertNull(SpotParser.parse("지하 12층 A 12").spot!!.floor)
    }

    @Test fun numbersGoUpToFourDigits() {
        assertEquals(1234, SpotParser.parse("지하 2층 C 1234번").spot!!.number)
        assertEquals(1234, SpotParser.parse("지하 2층 C1234").spot!!.number)
        assertEquals(999, SpotParser.parse("지하 2층 C 999").spot!!.number)
        assertNull(SpotParser.parse("지하 2층 C 12345").spot!!.number)
    }
}
