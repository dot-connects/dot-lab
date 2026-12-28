package kr.dot.catchpet.ui

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import kr.dot.catchpet.ai.AiWork
import kr.dot.catchpet.ai.aiMessage
import kr.dot.catchpet.billing.Billing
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
    /** A look as the preview shows it: the first cell of the sheet our Worker really drew from this cat. */
    private fun cell(name: String): ByteArray {
        val b = src(name).let { android.graphics.BitmapFactory.decodeByteArray(it, 0, it.size) }
        val c = Bitmap.createBitmap(b, 0, 0, b.width / 4, b.height / 3)
        return ByteArrayOutputStream().also { c.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    }

    @OptIn(ExperimentalRoborazziApi::class)
    @Test fun flow() {
        System.setProperty("http.proxyHost", "127.0.0.1"); System.setProperty("http.proxyPort", "9")
        System.setProperty("https.proxyHost", "127.0.0.1"); System.setProperty("https.proxyPort", "9")
        Dex.root(ctx).deleteRecursively()
        val fresh = Dex.add(ctx, "cat", src("cat-a09-cut.png"), null, "front", name = "라떼")
        val drawn = Dex.add(ctx, "cat", src("cat-a09-cut.png"), null, "front", name = "모찌")
        Dex.savePreview(ctx, drawn.id, cell("cat-a09-fluff.webp"), "png", "fluff"); Dex.savePreview(ctx, drawn.id, cell("cat-a09-figure.webp"), "png", "figure")
        val made = Dex.add(ctx, "cat", src("cat-a09-cut.png"), null, "front", name = "초코")
        Dex.saveSheet(ctx, made.id, src("cat-a09-fluff.webp"), "webp", "fluff"); Dex.saveSheet(ctx, made.id, src("cat-a09-figure.webp"), "webp", "figure")
        val fur = Dex.add(ctx, "critter", null, "bamtol", "front")
        val pic = android.graphics.BitmapFactory.decodeFile(File("../../store/shots/src/cat-a09-cut.png").path)

        var show by mutableStateOf<@Composable () -> Unit>({})
        var n by mutableStateOf(0)
        rule.setContent { androidx.compose.runtime.key(n) { Box { show() } } }
        fun shot(name: String, content: @Composable () -> Unit) {
            show = content; n++
            repeat(3) { rule.waitForIdle(); Thread.sleep(700) }; rule.waitForIdle()
            // its picture is cut from twelve cells off the main thread: a busy PC takes seconds
            if (name == "home-done") rule.waitUntil(60_000) { rule.onAllNodesWithContentDescription(fur.name).fetchSemanticsNodes().size == 2 }
            // a dialog is its own window: the whole screen, or it is drawn as wide as the picture
            if (name in setOf("camera-blocked", "delete-free-open", "photo-notice")) captureScreenRoboImage("build/outputs/roborazzi/flow/$name.png")
            else rule.onRoot().captureRoboImage("build/outputs/roborazzi/flow/$name.png")
        }
        fun brag(kind: String, critter: String?, line: String, again: Boolean = false) = Brag(if (critter != null) "밤톨" else "라떼", kind, if (critter != null) null else pic, critter, CapColors.of(2), again = again, fur = if (critter != null) "털뭉치 7/16" else null).also { it.line = line }
        shot("card-real") { BragCard(brag("cat", null, "세 번 놓치고 네 번째에 뽑힘"), {}, {}, {}, {}) }
        shot("card-fur") { BragCard(brag("critter", "bamtol", "마당에서 굴러다니다 뽑힘"), {}, {}, {}, {}) }
        shot("card-again") { BragCard(brag("critter", "bamtol", "구경 나왔다가 뽑힘", again = true), {}, {}, {}, {}) }
        Billing.price = "700원"
        prefs(10, 1); shot("detail-preview") { DetailScreen(fresh.id, {}) {} }
        shot("detail-first-free") { DetailScreen(drawn.id, {}) {} }
        prefs(0, 0); shot("detail-no-previews") { DetailScreen(fresh.id, {}) {} }
        shot("detail-made") { DetailScreen(made.id, {}) {} }
        for (s in listOf(TakeHome.Step.ALLOW, TakeHome.Step.HIDE, TakeHome.Step.DONE))
            shot("home-${s.name.lowercase()}") { DetailScreen(fur.id, {}) {}; TakeHomePaper(fur, s, walks = false, {}, {}, {}, {}, {}) }
        shot("home-not-yet") { DetailScreen(fur.id, {}) {}; TakeHomePaper(fur, TakeHome.Step.HIDE, walks = false, {}, {}, {}, {}, {}, notYet = true) }

        // while and after it is made: what the button offers and what it says went wrong
        prefs(8, 1)
        AiWork.busy["${drawn.id}|sheet-both"] = "sheet-both"
        rule.mainClock.autoAdvance = false   // the capsules rock forever
        show = { DetailScreen(drawn.id, {}) {} }; n++
        androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()   // nothing else does it while the clock is held
        repeat(6) { rule.mainClock.advanceTimeBy(700); Thread.sleep(700) }
        rule.onRoot().captureRoboImage("build/outputs/roborazzi/flow/detail-making.png")
        AiWork.busy.clear(); show = {}; n++
        repeat(5) { rule.mainClock.advanceTimeByFrame() }
        rule.mainClock.autoAdvance = true
        fun said(name: String, text: String) { AiWork.message[drawn.id] = text; shot(name) { DetailScreen(drawn.id, {}) {} }; AiWork.message.clear() }
        said("detail-failed-free-left", aiMessage("model", 502, back = true))
        said("detail-refused", aiMessage("refused", 422, back = true))
        AiWork.monthShut = true; shot("detail-month-shut") { DetailScreen(drawn.id, {}) {} }; AiWork.monthShut = false
        prefs(8, 0)
        Billing.kept[drawn.id] = "tok"; said("detail-paid-not-yet", Billing.NOT_YET); Billing.kept.clear()
        AiWork.paidShut = true; shot("detail-cannot-buy") { DetailScreen(drawn.id, {}) {} }; AiWork.paidShut = false
        Billing.price = null

        kr.dot.catchpet.ai.PendingFree.add(ctx, drawn.id)
        shot("delete-free-open") { BookPage {}; DeleteDialog(listOf(drawn)) {} }
        kr.dot.catchpet.ai.PendingFree.remove(ctx, drawn.id)
        shot("photo-notice") { BookPage {}; PhotoNoticeDialog({}) {} }
        shot("camera-blocked") { BookPage {}; CameraBlocked {} }
        shot("intro") { IntroScreen {} }
    }
}
