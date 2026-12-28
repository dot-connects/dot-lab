package kr.dot.catchpet.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onLast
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
import java.io.ByteArrayOutputStream
import java.io.File

/** From the catch to the home screen (r61), each state to build/outputs/roborazzi/flow for a look. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class FlowShotTest {
    @get:Rule val rule = createComposeRule()
    private val ctx get() = RuntimeEnvironment.getApplication()

    private fun src(name: String) = File("../../store/shots/src/$name").readBytes()
    private fun prefs(preview: Int, sheet: Int) = ctx.getSharedPreferences("catchpet", Context.MODE_PRIVATE).edit()
        .putInt("q_preview", preview).putInt("q_preview_total", 10).putInt("q_sheet", sheet).putInt("q_sheet_total", 1).commit()
    private fun dot(color: Int): ByteArray {
        val b = Bitmap.createBitmap(300, 400, Bitmap.Config.ARGB_8888)
        Canvas(b).drawOval(30f, 40f, 270f, 380f, Paint().apply { this.color = color })
        return ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    }

    @Test fun flow() {
        System.setProperty("http.proxyHost", "127.0.0.1"); System.setProperty("http.proxyPort", "9")
        System.setProperty("https.proxyHost", "127.0.0.1"); System.setProperty("https.proxyPort", "9")
        Dex.root(ctx).deleteRecursively()
        val fresh = Dex.add(ctx, "cat", src("cat-a09-cut.png"), null, "front", name = "라떼")
        val drawn = Dex.add(ctx, "cat", src("cat-a09-cut.png"), null, "front", name = "모찌")
        Dex.savePreview(ctx, drawn.id, dot(0xFFF0D0A0.toInt()), "png", "fluff"); Dex.savePreview(ctx, drawn.id, dot(0xFFB0C0F0.toInt()), "png", "figure")
        val made = Dex.add(ctx, "cat", src("cat-a09-cut.png"), null, "front", name = "초코")
        Dex.saveSheet(ctx, made.id, src("cat-a09-fluff.webp"), "webp", "fluff"); Dex.saveSheet(ctx, made.id, src("cat-a09-figure.webp"), "webp", "figure")
        val fur = Dex.add(ctx, "critter", null, "bamtol", "front")
        val pic = android.graphics.BitmapFactory.decodeFile(File("../../store/shots/src/cat-a09-cut.png").path)

        var show by mutableStateOf<@Composable () -> Unit>({})
        var n by mutableStateOf(0)
        rule.setContent { androidx.compose.runtime.key(n) { Box { show() } } }
        fun shot(name: String, content: @Composable () -> Unit) {
            show = content; n++
            repeat(if (name == "home-done") 8 else 3) { rule.waitForIdle(); Thread.sleep(700) }; rule.waitForIdle()
            // a dialog is its own root, the last one
            rule.onAllNodes(isRoot()).onLast().captureRoboImage("build/outputs/roborazzi/flow/$name.png")
        }
        fun brag(kind: String, critter: String?, line: String) = Brag(if (critter != null) "밤톨" else "라떼", kind, if (critter != null) null else pic, critter, CapColors.of(2)).also { it.line = line }
        shot("card-real") { BragCard(brag("cat", null, "세 번 놓치고 네 번째에 뽑힘"), {}, {}, {}, {}) }
        shot("card-fur") { BragCard(brag("critter", "bamtol", "마당에서 굴러다니다 뽑힘"), {}, {}, {}, {}) }
        prefs(10, 1); shot("detail-preview") { DetailScreen(fresh.id, {}) {} }
        shot("detail-first-free") { DetailScreen(drawn.id, {}) {} }
        prefs(0, 0); shot("detail-no-previews") { DetailScreen(fresh.id, {}) {} }
        shot("detail-made") { DetailScreen(made.id, {}) {} }
        for (s in listOf(TakeHome.Step.ALLOW, TakeHome.Step.HIDE, TakeHome.Step.DONE))
            shot("home-${s.name.lowercase()}") { DetailScreen(fur.id, {}) {}; TakeHomePaper(fur, s, hides = false, {}, {}, {}, {}, {}) }
        shot("camera-blocked") { CameraBlocked {} }
        shot("intro") { IntroScreen {} }
    }
}
