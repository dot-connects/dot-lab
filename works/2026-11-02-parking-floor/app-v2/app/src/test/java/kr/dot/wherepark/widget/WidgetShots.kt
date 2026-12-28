package kr.dot.wherepark.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.util.SizeF
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import java.io.File
import kr.dot.wherepark.Device
import kr.dot.wherepark.core.Car
import kr.dot.wherepark.core.Floor
import kr.dot.wherepark.core.Palette
import kr.dot.wherepark.core.Park
import kr.dot.wherepark.core.ParkState
import kr.dot.wherepark.core.Shape
import kr.dot.wherepark.core.Spot
import kr.dot.wherepark.data.FakeNet
import kr.dot.wherepark.data.Kit
import kr.dot.wherepark.groupOn
import kr.dot.wherepark.shot
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Widget bitmaps at 2x for the comparison with mockups/v6-widget (A 층 타일, C 한 문장) and the contrast check (tools/contrast.py):
 * 2 designs x 6 cell sizes (82x100 dp cells) x 1/2/3 cars x strength 0/100, plus states and long text
 * -> app-v2/shots/widget/<a|c>-<cols>x<rows>-<cars>car-<strength>.png (+ .json text boxes and hits).
 * Each shot = the widget with a 12 dp strip of a dune-like wallpaper around it; the samples are that wallpaper's colours.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class WidgetShots {
    @get:Rule val rule = createComposeRule()
    private val ctx get() = Kit.ctx()

    private val day = 1_763_564_400_000L   // 2025-11-20 00:00 KST
    private val now = day + 18 * 3_600_000L
    private val dune = intArrayOf(0xFF04141A.toInt(), 0xFF17404B.toInt(), 0xFF5A8391.toInt(), 0xFFB39883.toInt(), 0xFFC9AE96.toInt())
    private val samples = dune.toList()
    private val whiteWall = intArrayOf(0xFFF8F9FB.toInt(), 0xFFEEF1F5.toInt(), 0xFFFFFFFF.toInt(), 0xFFDDE5EE.toInt(), 0xFFE4E9EF.toInt())

    private fun look(shape: String, paint: String) = kr.dot.wherepark.core.Look.SHAPES.indexOf(shape).let { kr.dot.wherepark.core.Look(it, kr.dot.wherepark.core.Look.PAINTS_OF[it].indexOf(paint)).id }
    private val cars = listOf(
        Car("p", "흰 차", look("sedan", "white"), null, 0), Car("w", "회색 차", look("suv", "grey"), null, 1),
        Car("d", "아빠 차", 0xFF3D4148.toInt(), null, 2), Car("n", "새 차", 0xFFD8402F.toInt(), null, 3),
    )
    private fun park(car: String, spot: Spot, by: String, at: Long, state: ParkState = ParkState.PARKED) =
        Park(at, car, spot, at, "m", by, null, false, state)
    private val parks: Map<String, Park?> = mapOf(
        "p" to park("p", Spot(Floor.Under(2), "C", 37, null, "엘리베이터 옆"), "아빠", day + (14 * 60 + 32) * 60_000L),
        "w" to park("w", Spot(Floor.Under(1), "A", 12, null, null), "엄마", day - (2 * 60 + 57) * 60_000L),
        "d" to park("d", Spot(Floor.Under(1), "B", 3, null, null), "아빠", day + 3_600_000L, ParkState.DRIVING),
        "n" to null,
    )
    private val sizes = listOf(2 to 1, 3 to 1, 4 to 1, 2 to 2, 3 to 2, 4 to 2)

    private fun save(name: String, spec: WidgetSpec, n: Int, cols: Int, rows: Int, parks: Map<String, Park?> = this.parks, mic: Boolean = true,
                     pending: Set<String> = emptySet(), cars: List<Car> = this.cars, wall: IntArray = dune, scale: Float = 1f,
                     left: Map<String, Long> = emptyMap(), night: Boolean? = null) =
        saveAt(name, spec, n, SizeF(cols * 82f, rows * 100f), parks, mic, pending, cars, wall, scale, left, night)

    private fun saveAt(name: String, spec: WidgetSpec, n: Int, size: SizeF, parks: Map<String, Park?> = this.parks, mic: Boolean = true,
                     pending: Set<String> = emptySet(), cars: List<Car> = this.cars, wall: IntArray = dune, scale: Float = 1f,
                     left: Map<String, Long> = emptyMap(), night: Boolean? = null) {
        if (!groupOn("widget")) return
        val out = WidgetRenderer.draw(ctx, spec, cars.take(n), parks, size, 2f, wall.toList(), now, mic, pending, null, scale, left, night = night)
        val bmp = out.rendered.bitmap
        val m = 24   // 12 dp at 2x
        val shot = Bitmap.createBitmap(bmp.width + 2 * m, bmp.height + 2 * m, Bitmap.Config.ARGB_8888)
        val c = Canvas(shot)
        c.drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, shot.width * .3f, shot.height.toFloat(), wall, null, Shader.TileMode.CLAMP) })
        c.drawBitmap(bmp, m.toFloat(), m.toFloat(), null)
        val f = File("../shots/widget/$name.png").apply { parentFile?.mkdirs() }
        if (name == "preview") File("../shots/widget-preview.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }  // res previewImage
        f.outputStream().use { shot.compress(Bitmap.CompressFormat.PNG, 100, it) }
        fun box(l: Float, t: Float, r: Float, b: Float) = JSONArray(listOf(l, t, r, b).map { (it * 2 + m).toDouble() })
        val boxes = JSONArray(out.texts.map { t -> JSONObject().put("text", t.text).put("base", (t.base * 2 + m).toDouble()).put("box", box(t.rect.left, t.rect.top, t.rect.right, t.rect.bottom)) })
        val hits = JSONArray(out.rendered.hits.map { h -> JSONObject().put("car", h.carId).put("kind", h.kind).put("box", box(h.rectDp.left, h.rectDp.top, h.rectDp.right, h.rectDp.bottom)) })
        File("../shots/widget/$name.json").writeText(JSONObject().put("card", box(0f, 0f, size.width, size.height)).put("texts", boxes).put("hits", hits).toString())
    }

    private fun spec(d: Design, strength: Int, text: String = "auto") = WidgetSpec(1, Shape.ROW, null, strength, Palette.default(Shape.ROW), null, text, d)
    private val Design.key get() = if (this == Design.TILE) "a" else "c"

    /** The picture in the launcher's widget list and on the invited person's last page (res/drawable-nodpi/widget_preview.png): the light card. */
    @Test fun preview() = save("preview", spec(Design.TILE, 100), 2, 4, 2, wall = whiteWall, night = false)

    /** Both designs (a = 층 타일, c = 한 문장) x 6 cell sizes x 1/2/3 cars x strength 100/0. */
    @Test fun designs() {
        for (d in Design.values()) for (st in listOf(100, 0)) for (n in 1..3) for ((cw, ch) in sizes)
            save("${d.key}-${cw}x$ch-${n}car-$st", spec(d, st), n, cw, ch)
    }

    /**
     * The look at every launcher size, in both modes, at 투명도 0 / 50 / 100 (strength 100 / 50 / 0):
     * p-<a|c>-<cols>x<rows>-<dark|light|lightdune>-<strength>.png. dark = dark mode on the dune wallpaper, light = light mode on a
     * white wallpaper, lightdune = light mode on the dune (a thin light card over a dark photo has to turn).
     */
    @Test fun polish() {
        val all = listOf(1 to 1, 2 to 1, 3 to 1, 4 to 1, 5 to 1, 2 to 2, 3 to 2, 4 to 2, 5 to 2)
        for (d in Design.values()) for ((cw, ch) in all) for (st in listOf(100, 50, 0)) {
            val k = "p-${d.key}-${cw}x$ch"
            save("$k-dark-$st", spec(d, st), 1, cw, ch, night = true)
            save("$k-light-$st", spec(d, st), 1, cw, ch, wall = whiteWall, night = false)
            save("$k-lightdune-$st", spec(d, st), 1, cw, ch, night = false)
            if (ch == 2) { save("$k-dark-$st-2car", spec(d, st), 2, cw, ch, night = true); save("$k-light-$st-2car", spec(d, st), 2, cw, ch, wall = whiteWall, night = false) }
        }
    }

    /** States and long text on the main car, at the smallest and the widest one-row and two-row sizes. */
    @Test fun states() {
        val p = parks.getValue("p")!!
        fun with(q: Park?) = parks + ("p" to q)
        val long = listOf(Car("p", "우리 가족 큰 카니발", 0xFF2F6FDE.toInt(), null, 0)) + cars.drop(1)
        for (d in Design.values()) for ((cw, ch) in listOf(2 to 1, 4 to 1, 2 to 2, 4 to 2)) {
            val k = "${d.key}-${cw}x$ch"
            val s = spec(d, 100)
            save("st-pend-$k", s, 2, cw, ch, with(p.copy(atMs = now - 5 * 60_000L)), pending = setOf("p"))
            save("st-fail-$k", s, 2, cw, ch, with(p.copy(atMs = now - WidgetRenderer.FAIL_AFTER_MS - 60_000)), pending = setOf("p"))
            save("st-stale-$k", s, 2, cw, ch, with(p.copy(atMs = day - 3 * 86_400_000L + 10 * 3_600_000L)))
            save("st-drive-$k", s, 2, cw, ch, with(p.copy(state = ParkState.DRIVING, drivingBy = "엄마")))
            save("st-left-$k", s, 2, cw, ch, with(p.copy(state = ParkState.DRIVING, drivingBy = "아빠")), left = mapOf("p" to now - 20 * 60_000L))
            save("st-none-$k", s, 1, cw, ch, with(null))
            // v6: a park with no floor and no zone, only "집 앞": the memo takes the big spot
            save("st-place-$k", s, 1, cw, ch, with(p.copy(spot = Spot(null, null, null, null, "집 앞"))))
            save("st-place2-$k", s, 2, cw, ch, with(p.copy(spot = Spot(null, null, null, null, "집 앞"))))
            save("st-longmemo-$k", s, 1, cw, ch, with(p.copy(spot = p.spot.copy(memo = "엘리베이터 옆 기둥 뒤 두번째 칸, 소화기 앞"))))
            save("st-nofloor-$k", s, 1, cw, ch, with(p.copy(spot = Spot(null, "C", 156, "12", "엘리베이터 옆"))))
            save("st-longpillar-$k", s, 1, cw, ch, with(p.copy(spot = Spot(Floor.Under(2), "A", 1234, "C7", "엘리베이터 옆"))))
            save("st-longname-$k", s, 3, cw, ch, cars = long)
            save("st-sentence-$k", s, 1, cw, ch, with(p.copy(spot = Spot(Floor.Above(3), null, null, null, "H1 B타워 3층 계단 옆, 엘리베이터 내려서 오른쪽 맨 끝 기둥 뒤"))))
            save("st-midfloor-$k", s, 1, cw, ch, with(p.copy(spot = Spot(Floor.Named("MZ2"), "E", 212, null, "중2층 E구역 212번 화장실 앞"))))
            save("st-halffloor-$k", s, 1, cw, ch, with(p.copy(spot = Spot(Floor.Under(1, half = true), null, null, "12-3", "지하 1.5층 12-3 기둥 앞"))))
        }
        for (d in Design.values()) {
            save("st-nomic-${d.key}-2x1", spec(d, 100), 2, 2, 1, mic = false)
            save("st-nomic-${d.key}-4x2", spec(d, 100), 2, 4, 2, mic = false)
            save("st-nocar-${d.key}-2x1", spec(d, 100), 0, 2, 1)
            save("st-nocar-${d.key}-4x2", spec(d, 100), 0, 4, 2)
        }
    }

    /** Both cars without a spot (운행 중 + 기록 없음, the 11-21 phone): 4x2, the config preview size (328x200) and ~0.6x of 380x262. */
    @Test fun twoCarNoSpot() {
        val q = parks + ("p" to parks.getValue("p")!!.copy(state = ParkState.DRIVING, drivingBy = "아빠")) + ("w" to null)
        for (d in Design.values()) for (st in listOf(0, 100)) {
            save("st-gonenone-${d.key}-4x2-$st", spec(d, st), 2, 4, 2, q)
            saveAt("st-gonenone-${d.key}-228x157-$st", spec(d, st), 2, SizeF(228f, 157f), q)
        }
    }

    /** 설정 > 위젯 꾸미기 with three widgets on the home screen: each one drawn, caption under it. */
    @Test fun picker() {
        Kit.reset(FakeNet(), mutableListOf())
        listOf("p", "w").forEach { kr.dot.wherepark.data.ParkStore.save(ctx, parks.getValue(it)!!.copy(atMs = System.currentTimeMillis() - 3_600_000L)) }
        cars.take(2).forEach { kr.dot.wherepark.data.CarStore.upsert(ctx, it) }
        val mgr = android.appwidget.AppWidgetManager.getInstance(ctx)
        val sh = org.robolectric.Shadows.shadowOf(mgr)
        val ids = listOf(Design.TILE to SizeF(328f, 200f), Design.SENTENCE to SizeF(328f, 100f), Design.TILE to SizeF(164f, 100f)).mapIndexed { i, (d, size) ->
            val id = sh.createWidget(WidgetReceiver::class.java, kr.dot.wherepark.R.layout.w_root)
            mgr.updateAppWidgetOptions(id, android.os.Bundle().apply {
                putInt(android.appwidget.AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, size.width.toInt()); putInt(android.appwidget.AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, size.height.toInt())
                putInt(android.appwidget.AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, size.width.toInt()); putInt(android.appwidget.AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, size.height.toInt())
                putParcelableArrayList(android.appwidget.AppWidgetManager.OPTION_APPWIDGET_SIZES, arrayListOf(size))
            })
            WidgetSpecs.put(ctx, spec(d, if (i == 1) 60 else 100).copy(appWidgetId = id))
            id
        }
        rule.shot("widget", "picker", Device.MOCK_PHONE) {
            androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.background(androidx.compose.ui.graphics.Color(0xFFF6F5F2)).padding(24.dp)) {
                kr.dot.wherepark.ui.WidgetPicker(ids) {}
            }
        }
    }

    /** Short cells: two rows on a zoomed / 6-7 row grid (150 dp), and the smallest resize sizes. */
    @Test fun compact() {
        for (d in Design.values()) {
            saveAt("short-${d.key}-164x150-2car", spec(d, 100), 2, SizeF(164f, 150f))
            saveAt("short-${d.key}-110x50", spec(d, 100), 2, SizeF(110f, 50f))
            saveAt("short-${d.key}-164x60", spec(d, 100), 2, SizeF(164f, 60f))
            saveAt("short-${d.key}-180x150-1car", spec(d, 100), 1, SizeF(180f, 150f))
            saveAt("short-${d.key}-420x150-1car", spec(d, 100), 1, SizeF(420f, 150f))
        }
    }

    /** A white wallpaper (light card / light glass) at 100 % and 0 %, and small text at 1.3x (font scale / 글자 크게). */
    @Test fun whiteAndLargeText() {
        for (d in Design.values()) for ((cw, ch) in listOf(2 to 1, 4 to 1, 4 to 2)) {
            val k = "${d.key}-${cw}x$ch"
            save("white-$k", spec(d, 100), 1, cw, ch, wall = whiteWall)
            save("white0-$k", spec(d, 0), 1, cw, ch, wall = whiteWall)
            save("text13-$k-2car", spec(d, 100), 2, cw, ch, scale = 1.3f)
        }
    }

    /** 글자 색 forced, at 30 % and 100 %. */
    @Test fun textColours() {
        for (t in listOf("white", "black")) for (st in listOf(30, 100)) for (d in Design.values())
            save("tc-$t-${d.key}-$st", spec(d, st, t), 2, 4, 2)
    }

    /** A few shuffled accents (색 바꿔 보기) so they can be eyeballed. */
    @Test fun shuffled() {
        val r = java.util.Random(11)
        var prev: kr.dot.wherepark.core.Style? = null
        for (d in Design.values()) for (i in 0 until 2) {
            val st = Palette.shuffle(Shape.ROW, prev, r); prev = st
            save("shuf-${d.key}-$i", spec(d, 100).copy(style = st), 2, 4, 2)
        }
    }

    @Test fun config() {
        Kit.reset(FakeNet(), mutableListOf())
        listOf("p", "w").forEach { kr.dot.wherepark.data.ParkStore.save(ctx, parks.getValue(it)!!.copy(atMs = System.currentTimeMillis() - 3_600_000L)) }
        rule.shot("widget", "config", Device.MOCK_PHONE) {
            WidgetConfig(WidgetSpecs.default(1), cars.take(2), samples) {}
        }
    }

    @Test fun configC() {
        Kit.reset(FakeNet(), mutableListOf())
        listOf("p", "w").forEach { kr.dot.wherepark.data.ParkStore.save(ctx, parks.getValue(it)!!.copy(atMs = System.currentTimeMillis() - 3_600_000L)) }
        rule.shot("widget", "config-c", Device.MOCK_PHONE) {
            WidgetConfig(WidgetSpecs.default(1).copy(design = Design.SENTENCE), cars.take(2), samples) {}
        }
    }
}
