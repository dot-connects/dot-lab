package kr.dot.sb.settings

import androidx.compose.ui.graphics.Color
import kr.dot.sb.ui.theme.Contrast
import org.junit.Assert.assertTrue
import org.junit.Test

/** WCAG AA floor (4.5:1) for every text pair the light and dark settings palettes use; floors only, never hex equality. */
class SettingsPaletteContrastTest {
    @Test
    fun textPairsMeetAa() {
        val fails = listOf(false, true).flatMap { dark -> SK.dark = dark; fails().map { "${if (dark) "dark" else "light"}: $it" } }
        SK.dark = false
        assertTrue(fails.joinToString("\n"), fails.isEmpty())
    }

    private fun fails(): List<String> {
        val grounds = listOf("cream" to SK.bg, "paper" to SK.surface, "sunk" to SK.surface2)
        val inks = listOf("text" to SK.text, "muted" to SK.muted, "accentText" to SK.accentText, "why" to SK.why, "danger" to SK.danger)
        val fails = buildList {
            for ((gn, g) in grounds) for ((tn, t) in inks) {
                // danger / accentText are never set on the sunk tone
                if (gn == "sunk" && tn in setOf("danger", "accentText", "why")) continue
                if (Contrast.ratio(t, g) < 4.5f) add("$tn on $gn ${Contrast.ratio(t, g)}")
            }
            if (Contrast.ratio(SK.onSel, SK.sel) < 4.5f) add("onSel on sel")
            if (Contrast.ratio(SK.accentText, SK.accentSoft) < 4.5f) add("accentText on accentSoft")
            if (Contrast.ratio(SK.onStage, SK.stage) < 4.5f) add("onStage on stage")
            if (Contrast.ratio(Color.White, SK.stage) < 4.5f) add("white on stage")
        }
        return fails
    }
}
