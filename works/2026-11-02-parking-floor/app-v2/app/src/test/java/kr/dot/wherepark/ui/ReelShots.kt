package kr.dot.wherepark.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.util.SizeF
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.takahirom.roborazzi.captureRoboImage
import java.io.File
import java.time.ZoneId
import java.time.ZonedDateTime
import kr.dot.wherepark.Device
import kr.dot.wherepark.core.Car
import kr.dot.wherepark.core.Floor
import kr.dot.wherepark.core.Look
import kr.dot.wherepark.core.Palette
import kr.dot.wherepark.core.Park
import kr.dot.wherepark.core.ParkState
import kr.dot.wherepark.core.Shape
import kr.dot.wherepark.core.Spot
import kr.dot.wherepark.data.CarLinkStore
import kr.dot.wherepark.data.CarStore
import kr.dot.wherepark.data.FakeNet
import kr.dot.wherepark.data.Group
import kr.dot.wherepark.data.GroupStore
import kr.dot.wherepark.data.Kit
import kr.dot.wherepark.data.Member
import kr.dot.wherepark.data.ParkStore
import kr.dot.wherepark.widget.Design
import kr.dot.wherepark.widget.WidgetRenderer
import kr.dot.wherepark.widget.WidgetSpec
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Screens for the lab #8 reel, all telling one story: 흰 차, parked by 아빠 at B2 C37, 오늘 14:32.
 * Writes only with -Pshot.group=reel, to works/2026-11-02-parking-floor/reel/app/ (not app-v2/shots).
 * listen-000.. = 30 fps frames of saying "지하 2층 C 37" and the saved sheet that follows.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class ReelShots {
    @get:Rule val rule = createComposeRule()
    private val ctx get() = Kit.ctx()
    private val out = File("../../reel/app")
    private val zone = ZoneId.of("Asia/Seoul")
    private fun at(h: Int, m: Int, day: Int = 14) = ZonedDateTime.of(2026, 12, day, h, m, 0, 0, zone).toInstant().toEpochMilli()

    private fun look(shape: String, paint: String) = Look.SHAPES.indexOf(shape).let { Look(it, Look.PAINTS_OF[it].indexOf(paint)).id }
    private val white = Car("w", "흰 차", look("sedan", "white"), null, 0)
    private val grey = Car("g", "회색 차", look("suv", "grey"), null, 1)
    private val b2c37 = Spot(Floor.Under(2), "C", 37, null, null)
    private val wPark = Park(at(14, 32), "w", b2c37, at(14, 32), "m1", "아빠", null, false, ParkState.PARKED)
    private val dad = Kit.me.copy(name = "아빠")

    @Before fun setUp() {
        assumeTrue(System.getProperty("shot.group") == "reel")
        out.mkdirs()
        Kit.reset(FakeNet(), mutableListOf())
        GroupStore.save(ctx, "m1", "s1", dad, listOf(Group("g1", "우리 가족", true, listOf(dad, Member("m2", "엄마", false, false, at(14, 0))))))
        CarStore.upsert(ctx, white)
        CarLinkStore.set(ctx, "w", "AA:BB:CC:DD:EE:01")
    }

    @Composable
    private fun Phone(clock: String, content: @Composable () -> Unit) = Column(Modifier.fillMaxSize().background(Wp.BG)) {
        Row(Modifier.fillMaxWidth().height(30.dp).padding(horizontal = 22.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(clock, Modifier.weight(1f), style = ts(12.5.sp, FontWeight.SemiBold, family = gro(600)))
            Text("● ▲ 82%", style = ts(12.5.sp, FontWeight.SemiBold, family = gro(600)))
        }
        Box(Modifier.weight(1f)) { content() }
    }

    private fun start(qualifiers: String = Device.MOCK_PHONE.qualifiers, content: @Composable () -> Unit) {
        RuntimeEnvironment.setQualifiers(qualifiers)
        rule.mainClock.autoAdvance = false
        rule.setContent(content)
        rule.mainClock.advanceTimeByFrame()
        rule.waitForIdle()
    }
    private fun cap(name: String) = rule.onRoot().captureRoboImage(File(out, "$name.png").path)

    /** 2.9 s of listening (words arrive as the recognizer would give them), then 정지 through the real save path, 1.5 s of the saved sheet. */
    @Test fun listenFrames() {
        val m = ListenModel(ctx, "w", null, "exit")
        m.state = Sheet.Listening()
        val home = HomeData.load(ctx, at(14, 32), micReady = true)
        start { ListenSheet(m, SheetActions()) { Phone("14:32") { HomeScreen(home, AppActions()) } } }
        // timed to the final voice take (reel/mix.py): the last words land a moment after they are said
        val words = listOf(15 to "지하", 27 to "지하 2층", 46 to "지하 2층 C", 87 to "지하 2층 C 37", 106 to "지하 2층 C 37 엘리베이터",
            112 to "지하 2층 C 37 엘리베이터 옆")
        var f = 0
        fun step() { rule.mainClock.advanceTimeBy(if (f % 3 == 0) 34 else 33); rule.waitForIdle(); cap("listen-%03d".format(f++)) }
        repeat(120) { i ->
            val text = words.lastOrNull { it.first <= i }?.second.orEmpty()
            val loud = if (i in 4..116) 5f + 5f * kotlin.math.abs(kotlin.math.sin(i * 0.9f)) else -2f
            m.state = Sheet.Listening(partial = text, rms = loud)
            step()
        }
        m.stop()
        // the fake network never settles the queue, so the sheet would fall back to "신호가 잡히면 그룹에 보내요": hold the sent line
        repeat(45) { (m.state as Sheet.Saved).let { m.state = it.copy(sent = ListenModel.SENT) }; step() }
    }

    @Test fun home() {
        ParkStore.save(ctx, wPark)
        val d = HomeData.load(ctx, at(14, 33), micReady = true)
        start("w326dp-h736dp-port-xhdpi") { Phone("14:33") { HomeScreen(d, AppActions()) } }
        cap("home")
    }

    /**
     * 차 꾸미기 showing one look -> look-N.png. One test (one fresh editor) per look: the picker's pager only follows swipes, and
     * changing the car inside one composition gave every second look twice (12-14). Every shape is opened (as after the ads).
     */
    private fun lookShot(n: Int, shape: String, paint: String) {
        Look.SHAPES.indices.forEach { kr.dot.wherepark.ads.Unlocks.unlock(ctx, it) }
        val c = white.copy(color = look(shape, paint))
        start { Phone("14:40") { CarEditScreen(CarDraft(c), c, isNew = false, linked = true, a = EditActions()) } }
        cap("look-$n")
    }
    @Test fun look0() = lookShot(0, "sedan", "white")
    @Test fun look1() = lookShot(1, "camper", "cream")
    @Test fun look2() = lookShot(2, "supercar", "orange")
    @Test fun look3() = lookShot(3, "moto", "ink")
    @Test fun look4() = lookShot(4, "bus", "blue")
    @Test fun look5() = lookShot(5, "jeep", "sage")
    @Test fun look6() = lookShot(6, "scooter", "butter")
    @Test fun look7() = lookShot(7, "classic", "blue")

    private val dune = intArrayOf(0xFF04141A.toInt(), 0xFF17404B.toInt(), 0xFF5A8391.toInt(), 0xFFB39883.toInt(), 0xFFC9AE96.toInt())
    private val whiteWall = intArrayOf(0xFFF8F9FB.toInt(), 0xFFEEF1F5.toInt(), 0xFFFFFFFF.toInt(), 0xFFDDE5EE.toInt(), 0xFFE4E9EF.toInt())

    private fun widget(name: String, spec: WidgetSpec, size: SizeF, cars: List<Car> = listOf(white), parks: Map<String, Park?> = mapOf("w" to wPark),
                       wall: IntArray = dune, night: Boolean? = null, margin: Int = 0, accent: IntArray? = null): Bitmap {
        val bmp = WidgetRenderer.draw(ctx, spec, cars, parks, size, 2f, wall.toList(), at(14, 36), true, emptySet(), null, accent = accent, night = night).rendered.bitmap
        val shot = Bitmap.createBitmap(bmp.width + 2 * margin, bmp.height + 2 * margin, Bitmap.Config.ARGB_8888)
        val c = Canvas(shot)
        if (margin > 0) c.drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, shot.width * .3f, shot.height.toFloat(), wall, null, Shader.TileMode.CLAMP) })
        c.drawBitmap(bmp, margin.toFloat(), margin.toFloat(), null)
        File(out, "$name.png").outputStream().use { shot.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return shot
    }

    /** Widgets as the family phone shows them (card only, transparent corners), plus the landing page one with its wallpaper strip. */
    @Test fun widgets() {
        fun spec(d: Design, strength: Int = 100) = WidgetSpec(1, Shape.ROW, null, strength, Palette.default(Shape.ROW), null, "auto", d)
        widget("widget-a-4x2", spec(Design.TILE), SizeF(328f, 200f))
        // 엄마's widget before 아빠 parks: yesterday's spot
        widget("widget-before", spec(Design.TILE), SizeF(328f, 200f), parks = mapOf("w" to Park(at(18, 20, 13), "w", Spot(Floor.Under(1), "A", 12, null, null), at(18, 20, 13), "m2", "엄마", null, false, ParkState.PARKED)))
        widget("widget-a-2x2", spec(Design.TILE), SizeF(164f, 200f))
        widget("widget-a-4x1", spec(Design.TILE), SizeF(328f, 100f))
        widget("widget-a-2x2-dark", spec(Design.TILE), SizeF(164f, 200f), night = true)
        widget("widget-a-2x2-light", spec(Design.TILE), SizeF(164f, 200f), wall = whiteWall, night = false)
        widget("widget-c-2x2", spec(Design.SENTENCE), SizeF(164f, 200f), night = false)
        widget("widget-c-4x1", spec(Design.SENTENCE), SizeF(328f, 100f))
        val r = java.util.Random(11)
        var prev: kr.dot.wherepark.core.Style? = null
        repeat(3) { i -> val st = Palette.shuffle(Shape.ROW, prev, r); prev = st; widget("widget-shuf-$i", spec(Design.TILE).copy(style = st), SizeF(164f, 200f)) }
        // landing page (page/img/widget.webp): the two cars of the hero shot, same 704x448 frame as shots/widget/a-4x2-2car-100.png
        val gPark = Park(at(19, 5, 13), "g", Spot(Floor.Under(4), "A", 12, null, null), at(19, 5, 13), "m2", "엄마", null, false, ParkState.PARKED)
        widget("landing-widget", spec(Design.TILE), SizeF(328f, 200f), listOf(white, grey),
            mapOf("w" to wPark.copy(spot = b2c37.copy(memo = "엘리베이터 옆")), "g" to gPark), margin = 24)
    }

    /**
     * Preview v2: the look the operator uses on the home screen - 배경 투명도 100 % (strength 0) on a dark wallpaper, so white text and
     * no card, with a white system accent (white floor tile / pill, white mic). Both designs at 4x1 and 4x2 -> v2-<a|c>-<size>-white.png,
     * plus three "색 바꿔 보기" accents (Palette.shuffle, the only colour choice the settings offer) -> ...-s0..s2.png, and the
     * family phone's widget before the save -> v2-<a|c>-4x2-before.png. Card only, transparent, for a neutral slate wallpaper.
     */
    @Test fun widgetsV2() {
        val slate = intArrayOf(0xFF161B26.toInt(), 0xFF232B3A.toInt(), 0xFF3A4458.toInt(), 0xFF566074.toInt(), 0xFF6C7587.toInt())
        val whiteAccent = intArrayOf(0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt())
        val park = wPark.copy(spot = b2c37.copy(memo = "엘리베이터 옆"))
        val before = Park(at(18, 20, 13), "w", Spot(Floor.Under(1), "A", 12, null, null), at(18, 20, 13), "m2", "엄마", null, false, ParkState.PARKED)
        fun spec(d: Design, style: kr.dot.wherepark.core.Style = Palette.default(Shape.ROW)) = WidgetSpec(1, Shape.ROW, null, 0, style, null, "auto", d)
        // shuffled accents that show on a dark wallpaper: coloured, not black or white
        val r = java.util.Random(7)
        val styles = ArrayList<kr.dot.wherepark.core.Style>()
        var prev: kr.dot.wherepark.core.Style? = null
        while (styles.size < 3) {
            val st = Palette.shuffle(Shape.ROW, prev, r); prev = st
            val hsv = FloatArray(3).also { android.graphics.Color.colorToHSV(st.acc, it) }
            if (hsv[1] > .45f && hsv[2] > .6f) styles += st
        }
        val sizes = listOf("4x1" to SizeF(328f, 100f), "4x2" to SizeF(328f, 200f))
        for ((d, k) in listOf(Design.TILE to "a", Design.SENTENCE to "c")) {
            for ((sn, size) in sizes) {
                widget("v2-$k-$sn-white", spec(d), size, parks = mapOf("w" to park), wall = slate, night = true, accent = whiteAccent)
                styles.forEachIndexed { i, st -> widget("v2-$k-$sn-s$i", spec(d, st), size, parks = mapOf("w" to park), wall = slate, night = true) }
            }
            widget("v2-$k-4x2-before", spec(d), SizeF(328f, 200f), parks = mapOf("w" to before), wall = slate, night = true, accent = whiteAccent)
        }
    }
}
