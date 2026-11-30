package kr.dot.wherepark.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.hasScrollAction
import kr.dot.wherepark.core.Floor
import kr.dot.wherepark.core.Park
import kr.dot.wherepark.core.ParkState
import kr.dot.wherepark.core.Spot
import kr.dot.wherepark.data.CarStore
import kr.dot.wherepark.data.FakeNet
import kr.dot.wherepark.data.Kit
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The bottom buttons stay reachable on small and short windows (360x640, landscape). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)   // real text measuring, so lines wrap like on a phone
@Config(sdk = [34])
class ScreenFitTest {
    @get:Rule val rule = createComposeRule()
    private val ctx get() = Kit.ctx()
    private val c37 = Spot(Floor.Under(2), "C", 37, null, null)

    @Before fun setUp() { Kit.reset(FakeNet(), mutableListOf()) }

    @Config(qualifiers = "w360dp-h640dp-port")
    @Test fun practiceResultKeepsTheFinishButtonsOnScreen() {
        rule.setContent { WpTheme(bigText = true) { StepPractice(Practice(mic = true, pack = true, raw = "지하 2층 C 37", spot = c37), {}, {}, {}) } }
        rule.onNodeWithText("위젯 놓고 끝내기").assertIsDisplayed()
        rule.onNodeWithText("끝내기").assertIsDisplayed()
    }

    @Config(qualifiers = "w360dp-h640dp-port")
    @Test fun detailWithALongMemoKeepsTookOnScreen() {
        val memo = "엘리베이터 내려서 왼쪽으로 돌면 기둥 옆 ".repeat(20)
        val park = Park(1, "w", c37.copy(memo = memo), 1, "m1", "나", null, false, ParkState.PARKED)
        rule.setContent { DetailScreen(Kit.car("w").copy(name = "흰 차", plate = "12가 3456"), park, null, 60_000, DetailActions()) }
        rule.onNodeWithText("새 자리 말하기").assertIsDisplayed()
        rule.onNodeWithText("가져갔어요").assertIsDisplayed()
    }

    @Config(qualifiers = "w640dp-h360dp-land")
    @Test fun landscapeGroupStepReachesEveryButton() {
        // short window: the buttons join the page scroll instead of being cut off
        rule.setContent { StepGroups(joined = false, create = {}, join = {}, ask = {}, next = {}) }
        rule.onNodeWithText("그룹 만들기").assert(hasAnyAncestor(hasScrollAction()))
        rule.onNodeWithText("나중에").assert(hasAnyAncestor(hasScrollAction()))
    }

    @Config(qualifiers = "w360dp-h640dp-port")
    @Test fun savedSheetCarPillsScrollSidewaysAndKeepTheTitle() {
        listOf("A", "B", "C", "D").forEachIndexed { i, n -> CarStore.upsert(ctx, Kit.car("c$i", i).copy(name = "$n family long car")) }
        val m = ListenModel(ctx, "c0", null, "widget").apply { state = Sheet.Saved(Park(1, "c0", c37, 1, "m1", "x", null, false, ParkState.PARKED), null) }
        rule.mainClock.autoAdvance = false   // the undo countdown would run otherwise
        rule.setContent { ListenSheet(m, SheetActions()) { Box(Modifier.fillMaxSize().background(Color.White)) } }
        rule.mainClock.advanceTimeByFrame()
        rule.onNodeWithText("D family long car").assert(hasAnyAncestor(SemanticsMatcher.keyIsDefined(SemanticsProperties.HorizontalScrollAxisRange)))
        rule.onNodeWithText("A family long car").assertIsDisplayed()
        rule.onNodeWithText("저장했어요").assertIsDisplayed()
    }
}
