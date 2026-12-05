package kr.dot.sb.board

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import kr.dot.sb.Fixtures
import kr.dot.sb.model.AppConfig
import kr.dot.sb.model.Board
import kr.dot.sb.model.CalendarStyle
import kr.dot.sb.model.CardType
import kr.dot.sb.model.Layout
import kr.dot.sb.settings.ConfigCodec
import kr.dot.sb.ui.board.BoardView
import kr.dot.sb.ui.cards.bigDateGrid
import kr.dot.sb.ui.state.StandbyActions
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 11-30: the 달력 card has two styles; its arrows switch them and the pick is saved; older saves read as 기본. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class CalendarStyleTest {
    @get:Rule val rule = createComposeRule()

    @Test fun styleSurvivesASaveAndOldSavesAreBasic() {
        val c = AppConfig(calendarStyle = CalendarStyle.BIG_DATE)
        assertEquals(c, ConfigCodec.decode(ConfigCodec.encode(c)))
        val o = JSONObject(ConfigCodec.encode(c))
        o.remove("calendarStyle")
        assertEquals(CalendarStyle.BASIC, ConfigCodec.decode(o.toString()).calendarStyle)
        // a style from a newer build
        o.put("calendarStyle", "WEEK_STRIP")
        assertEquals(CalendarStyle.BASIC, ConfigCodec.decode(o.toString()).calendarStyle)
    }

    @Test fun arrowsStepToBigDateAndSaveAfterThreeSeconds() {
        RuntimeEnvironment.setQualifiers("ko-rKR-w751dp-h475dp-land-xhdpi")
        val saved = mutableListOf<CalendarStyle>()
        val actions = object : StandbyActions {
            override fun setCalendarStyle(style: CalendarStyle) { saved += style }
        }
        val b = Board("b1", "b", Layout.ONE, listOf(listOf(CardType.CALENDAR)))
        rule.mainClock.autoAdvance = false
        rule.setContent { BoardView(b, Fixtures.full(), AppConfig(), actions) }
        rule.onRoot().performTouchInput { click(Offset(width * 0.5f, height * 0.9f)) }
        rule.mainClock.advanceTimeBy(100)
        rule.onNodeWithText("기본 · 1 / 2").assertExists()
        rule.onNode(androidx.compose.ui.test.SemanticsMatcher("다음 달력") { it.config.getOrElseNullable(androidx.compose.ui.semantics.SemanticsActions.OnClick) { null }?.label == "다음 달력" })
            .performTouchInput { click(center) }
        rule.mainClock.advanceTimeBy(100)
        rule.onNodeWithText("큰 날짜 · 2 / 2").assertExists()
        rule.mainClock.advanceTimeBy(2_500)
        assertEquals(emptyList<CalendarStyle>(), saved) // still browsing
        rule.mainClock.advanceTimeBy(600)
        assertEquals(listOf(CalendarStyle.BIG_DATE), saved)
    }

    @Test fun previewsHaveNoArrows() {
        RuntimeEnvironment.setQualifiers("ko-rKR-w751dp-h475dp-land-xhdpi")
        val b = Board("b1", "b", Layout.ONE, listOf(listOf(CardType.CALENDAR)))
        rule.mainClock.autoAdvance = false
        rule.setContent { BoardView(b, Fixtures.full(), AppConfig(), StandbyActions.NONE) }
        rule.onRoot().performTouchInput { click(center) }
        rule.mainClock.advanceTimeBy(100)
        rule.onNodeWithText("기본 · 1 / 2").assertDoesNotExist()
    }

    @Test fun theMonthNeedsTwelveDpDigits() {
        assertTrue(bigDateGrid(292f, 271f, 5))
        assertTrue(bigDateGrid(292f, 271f, 6))
        assertFalse(bigDateGrid(130f, 271f, 5)) // columns too narrow
        assertFalse(bigDateGrid(292f, 130f, 5)) // rows too short
    }
}
