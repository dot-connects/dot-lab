package kr.dot.catchpet.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import kr.dot.catchpet.dex.Dex
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** A dex tile whose picture could not be read the first time fills in by itself, without the screen being reopened. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class DexTileTest {
    @get:Rule val rule = createComposeRule()

    @Test fun aPictureThatFailedOnceStillComes() {
        val ctx = RuntimeEnvironment.getApplication()
        Dex.root(ctx).deleteRecursively()
        val e = Dex.add(ctx, "cat", File("../../store/shots/src/cat-a09-cut.png").readBytes(), null, "front", name = "라떼")
        val file = Dex.file(ctx, e.id, "front.png"); val png = file.readBytes()
        file.delete()   // unreadable for now
        fun shown() = rule.onAllNodesWithContentDescription("라떼").fetchSemanticsNodes().size
        rule.setContent { DexScreen({}, {}, {}) }
        rule.waitForIdle(); Thread.sleep(1000)
        assertEquals("nothing to show yet", 0, shown())
        file.writeBytes(png)
        for (i in 0 until 10) { rule.mainClock.advanceTimeBy(500); rule.waitForIdle(); Thread.sleep(300); if (shown() == 1) break }
        assertEquals(1, shown())
    }
}
