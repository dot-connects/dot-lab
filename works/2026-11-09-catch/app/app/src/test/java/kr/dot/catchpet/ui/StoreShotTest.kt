package kr.dot.catchpet.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import kr.dot.catchpet.camera.FrameSource
import kr.dot.catchpet.game.Mask
import kr.dot.catchpet.seg.ScreenMap
import kr.dot.catchpet.seg.Segmenter
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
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

    /** The camera's picture: a frame of the clip 라떼 was cut from (reel/SOURCES.md A09), shown as CameraX shows its own. */
    private class Still(private val frame: Bitmap) : FrameSource {
        override fun latest() = frame
        override fun map(viewW: Float, viewH: Float) = if (viewW <= 0f) null else ScreenMap(frame.width, frame.height, 0, viewW, viewH)
        @Composable override fun Preview(modifier: Modifier) = Image(frame.asImageBitmap(), null, modifier, contentScale = ContentScale.Crop)
        override fun close() {}
    }

    /** The real catch screen over that frame; the model does not run here, so the cat's own cut-out gives its mask. */
    @Test fun cameraScreen() {
        seed()
        val ctx = RuntimeEnvironment.getApplication()
        ctx.getSharedPreferences("catchpet", Context.MODE_PRIVATE).edit().putBoolean("hinted", true).commit()
        val frame = BitmapFactory.decodeFile(File("../../reel/frames/a09-1.jpg").path)
        val cut = BitmapFactory.decodeFile(File("../../store/shots/src/cat-a09-cut.png").path)
        val gw = ScreenMap.GRID_W; val gh = ScreenMap.GRID_H
        // where the cut-out sits in the frame: measured once by matching the two pictures
        val mask = Mask(gw, gh, BooleanArray(gw * gh) { i ->
            val x = (((i % gw + 0.5f) * frame.width / gw - 42) / 1.22f).toInt(); val y = (((i / gw + 0.5f) * frame.height / gh - 314) / 1.22f).toInt()
            x in 0 until cut.width && y in 0 until cut.height && (cut.getPixel(x, y) ushr 24) > 127
        }, Mask.Kind.CAT)
        val seg = Segmenter(ctx)
        val sink = object : CatchSink {
            override fun onCaught(kind: String, png: Bitmap?, critterId: String?, label: String, cap: Int, line: String?) = Caught(true, "라떼")
        }
        rule.mainClock.autoAdvance = false
        rule.setContent { CatchView(ctx, Still(frame), NoCritters, sink, 7, {}, {}, {}, cameraOn = true, seg = seg) }
        fun run(ms: Long) = repeat((ms / 48).toInt()) { rule.mainClock.advanceTimeBy(48) }
        run(500); Thread.sleep(1500)
        seg.masks = listOf(mask); seg.sure = listOf(mask)
        rule.onRoot().performTouchInput { down(Offset(width * 0.44f, height * 0.3f)); moveTo(Offset(width * 0.45f, height * 0.3f)) }
        run(1500)
        rule.onRoot().captureRoboImage("$out/camera.png")
        rule.onRoot().performTouchInput { up() }
        run(100)
        rule.onRoot().performTouchInput { click(Offset(width - 70.dp.toPx(), height - 100.dp.toPx())) }
        repeat(19) { run(150); Thread.sleep(150) }   // down, grip, into the capsule, and up: the button is grey while it works
        rule.onRoot().captureRoboImage("$out/camera-capsule.png")
    }

    @Test fun dexScreen() {
        seed()
        var n by mutableStateOf(0)
        rule.setContent { key(n) { DexScreen({}, {}, {}) } }
        // now and then a picture read off the main thread never reaches its cell here (seen twice, 12-28): opened again
        val names = Dex.list(RuntimeEnvironment.getApplication()).map { it.name }
        fun missing() = names.filter { rule.onAllNodesWithContentDescription(it).fetchSemanticsNodes().isEmpty() }
        for (i in 0 until 20) { rule.waitForIdle(); Thread.sleep(1000); if (missing().isEmpty()) break; if (i % 4 == 3) n++ }
        assertEquals("cells without a picture", emptyList<String>(), missing())
        rule.onRoot().captureRoboImage("$out/dex.png")
    }

    @Test fun detailScreen() {
        val cat = seed()
        rule.setContent { DetailScreen(cat.id, {}) {} }
        rule.waitForIdle(); Thread.sleep(2000); rule.waitForIdle()
        rule.onRoot().captureRoboImage("$out/detail.png")
    }
}
