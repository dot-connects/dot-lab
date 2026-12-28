package kr.dot.catchpet.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import kr.dot.catchpet.dex.Dex
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Play store screenshots from the real screens (store/listing.md "찍을 화면"); run with -PstoreShots so the
 * buttons read like the Play build. Pictures: the AI pets in works/2026-11-09-catch/out/ai.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class StoreShotTest {
    @get:Rule val rule = createComposeRule()
    private val out = "build/outputs/roborazzi/store"
    private val LINE = "세 번 놓치고 네 번째에 뽑힘"

    // a real photo and what our Worker really drew from it (store/shots/src, sources in store/listing.md)
    private fun src(name: String) = File("../../store/shots/src/$name").readBytes()

    private fun seed(): Dex.Entry {
        // no live Worker from a test: /quota would overwrite the counts below with whatever is deployed
        System.setProperty("http.proxyHost", "127.0.0.1"); System.setProperty("http.proxyPort", "9")
        System.setProperty("https.proxyHost", "127.0.0.1"); System.setProperty("https.proxyPort", "9")
        val ctx = RuntimeEnvironment.getApplication()
        Dex.root(ctx).deleteRecursively()
        // the yard in daylight whatever the clock says
        Intro.done(ctx)
        ctx.getSharedPreferences("catchpet", Context.MODE_PRIVATE).edit().putBoolean("camera_off", true).commit()
        val cat = Dex.add(ctx, "cat", src("cat-a09-cut.png"), null, "front", name = "라떼")
        Dex.saveSheet(ctx, cat.id, src("cat-a09-fluff.webp"), "webp", "fluff")
        Dex.saveSheet(ctx, cat.id, src("cat-a09-figure.webp"), "webp", "figure")
        Dex.saveCard(ctx, cat.id, LINE, emptyList())
        for (c in listOf("monggeul", "meongsom", "dalsom", "bamtol", "nyangsom", "kkulkkul")) Dex.add(ctx, "critter", null, c, "front")
        return Dex.get(ctx, cat.id)!!
    }

    /** Right after the catch: the card as it stands before any line from the server. */
    @Test fun bragCard() {
        seed()
        val pic = BitmapFactory.decodeFile(File("../../store/shots/src/cat-a09-cut.png").path)
        val brag = Brag("라떼", "cat", pic, null, CapColors.of(1)).also { it.line = LINE }
        rule.setContent { BragCard(brag, {}, {}, {}, {}) }
        repeat(3) { rule.waitForIdle(); Thread.sleep(800) }; rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/card.png")
    }

    @Test fun catchScreen() {
        seed()
        val sink = object : CatchSink {
            override fun onCaught(kind: String, png: Bitmap?, critterId: String?, label: String, cap: Int, line: String?) = Caught(true, "몽글")
        }
        rule.mainClock.autoAdvance = false   // the catch screen animates forever: step the clock by hand
        rule.setContent { CatchScreen(sink, NoCritters, 7) {} }
        repeat(4) { rule.mainClock.advanceTimeBy(500); Thread.sleep(500) }
        rule.onRoot().captureRoboImage("$out/catch.png")
    }

    @Test fun dexScreen() {
        seed()
        rule.setContent { DexScreen({}, {}, {}) }
        repeat(3) { rule.waitForIdle(); Thread.sleep(1500) }; rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/dex.png")
    }

    @Test fun detailScreen() {
        val cat = seed()
        rule.setContent { DetailScreen(cat.id, {}) {} }
        rule.waitForIdle(); Thread.sleep(2000); rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/detail.png")
    }
}
