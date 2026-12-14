package kr.dot.sb.settings

import androidx.compose.material3.Text
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import kr.dot.sb.model.AppConfig
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** T-0214: a drafted screen writes nothing until [저장]; leaving with changes asks first. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DraftedTest {
    @get:Rule val rule = createComposeRule()

    private class Rec : Nav {
        val log = mutableListOf<String>()
        override fun push(route: String) { log += "push $route" }
        override fun back() { log += "back" }
        override fun replace(route: String) { log += "replace $route" }
    }

    private var stored = AppConfig()
    private val writes = mutableListOf<AppConfig>()
    private val nav = Rec()

    private fun show() {
        RuntimeEnvironment.setQualifiers("ko-rKR-w411dp-h914dp-port-xxhdpi")
        rule.setContent {
            SettingsTheme(SK.ok) {
                Drafted(stored, { f -> stored = f(stored); writes += stored }, nav) { c, u, n ->
                    Page("밤", n::back) {
                        Text("start ${c.nightStartHour}")
                        androidx.compose.material3.Button({ u { it.copy(nightStartHour = 21) } }) { Text("set21") }
                    }
                }
            }
        }
    }

    @Test fun editStaysInTheDraftUntilSave() {
        show()
        rule.onNodeWithText("set21").performClick()
        rule.onNodeWithText("start 21").assertExists()          // the screen shows the draft
        assertEquals(0, writes.size)                            // nothing stored yet
        rule.onNodeWithText("저장").performClick()
        rule.waitForIdle()
        assertEquals(1, writes.size)
        assertEquals(21, stored.nightStartHour)
        assertEquals(emptyList<String>(), nav.log)               // 저장 stays on the screen
    }

    @Test fun cancelWithoutChangesJustLeaves() {
        show()
        rule.onNodeWithText("취소").performClick()
        assertEquals(listOf("back"), nav.log)
    }

    @Test fun cancelWithChangesAsksAndLeaveDropsThem() {
        show()
        rule.onNodeWithText("set21").performClick()
        rule.onNodeWithText("취소").performClick()
        rule.onNodeWithText("저장하지 않고 나갈까요?").assertExists()
        assertEquals(emptyList<String>(), nav.log)
        rule.onNodeWithText("나가기").performClick()
        assertEquals(listOf("back"), nav.log)
        assertEquals(0, writes.size)
    }

    @Test fun saveInTheLeaveDialogStoresThenLeaves() {
        show()
        rule.onNodeWithText("set21").performClick()
        rule.onNodeWithText("취소").performClick()
        rule.onAllNodesWithText("저장")[1].performClick()        // [0] is the title-bar button under the dialog
        rule.waitForIdle()
        assertEquals(21, stored.nightStartHour)
        assertEquals(listOf("back"), nav.log)
    }
}
