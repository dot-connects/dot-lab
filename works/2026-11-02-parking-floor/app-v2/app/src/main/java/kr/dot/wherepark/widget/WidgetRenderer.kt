package kr.dot.wherepark.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RectF
import android.util.SizeF
import kotlin.math.max
import kotlin.math.roundToInt
import kr.dot.wherepark.core.Car
import kr.dot.wherepark.core.isMine
import kr.dot.wherepark.core.Floor
import kr.dot.wherepark.core.Park
import kr.dot.wherepark.core.ParkRules
import kr.dot.wherepark.core.ParkState
import kr.dot.wherepark.core.Shape
import kr.dot.wherepark.core.Spot
import kr.dot.wherepark.core.label
import kr.dot.wherepark.core.restAfterFloor
import kr.dot.wherepark.core.Style
import kr.dot.wherepark.data.GroupStore
import kr.dot.wherepark.data.SyncQueue
import kr.dot.wherepark.ui.AppPrefs
import kr.dot.wherepark.ui.big
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** [text] = 글자 색: "auto" | "white" | "black"; [design] = A 층 타일 / C 한 문장 (what is drawn; [shape] is kept from older settings). */
data class WidgetSpec(
    val appWidgetId: Int, val shape: Shape, val carId: String?, val strength: Int, val style: Style, val prevStyle: Style?, val text: String = "auto",
    val design: Design = Design.TILE,
)
data class Hit(val carId: String, val rectDp: RectF, val kind: String)   // kind = "MIC" | "ROW"
data class Rendered(val bitmap: Bitmap, val hits: List<Hit>)

/** Draws a widget as one bitmap (spec 8.1) laid out against the launcher size itself: each size bucket has its own layout ([Faces]). */
object WidgetRenderer {
    /** Placeholder when no car exists yet: the mic still opens the sheet (which creates "내 차"). */
    internal val NO_CAR = Car("", "내 차", 0xFFB9B6B0.toInt(), null, 0)

    /** Height from which a widget counts as two rows: zoomed displays and 6-7 row grids report two rows at 146-165 dp; stacked cars then get ~74 dp each (compact tiles). */
    const val TWO_ROW_DP = 148f

    fun twoRow(hDp: Float): Boolean = hDp >= TWO_ROW_DP

    fun render(ctx: Context, spec: WidgetSpec, cars: List<Car>, parks: Map<String, Park?>, sizeDp: SizeF,
               density: Float, wallpaperColor: Int, now: Long, micReady: Boolean): Rendered =
        draw(ctx, spec, cars, parks, sizeDp, density, listOf(wallpaperColor), now, micReady, pending(ctx), AppPrefs.mainCar(ctx), left = left(ctx, cars),
            accent = WidgetReceiver.systemAccent(ctx), night = WidgetReceiver.night(ctx), corner = WidgetReceiver.corner(ctx)).rendered

    /** Cars whose latest park is still in the send queue while a family exists ("저장 중"). */
    internal fun left(ctx: Context, cars: List<Car>): Map<String, Long> =
        cars.mapNotNull { c -> kr.dot.wherepark.data.ParkStore.latest(ctx, c.id)?.leftAt?.let { c.id to it } }.toMap()

    internal fun pending(ctx: Context): Set<String> =
        if (!GroupStore.joined(ctx)) emptySet() else SyncQueue.ops(ctx).filter { it.key.startsWith("park:") }.map { it.key.removePrefix("park:") }.toSet()

    internal class Out(val rendered: Rendered, val texts: List<TextBox>, val mics: List<RectF> = emptyList(), val radius: Float = 0f)

    /** 메인 차량: the chosen car if still visible (any group's), else my lowest-order car, else any visible car. */
    fun mainCar(cars: List<Car>, mainId: String?, meId: String? = null): Car? =
        cars.firstOrNull { it.id == mainId } ?: cars.filter { it.isMine(meId) }.minByOrNull { it.order } ?: cars.minByOrNull { it.order }

    /**
     * Which cars a size shows (A안), main car first, and how many are left out ("외 N대"):
     * one row -> the main car only; two rows -> every car when there are at most two, else the main car alone.
     * Which cars count: my cars + the main car when it is someone else's; every visible car for someone who owns none (invited family).
     */
    fun carsFor(cars: List<Car>, mainId: String?, twoRow: Boolean, meId: String? = null): Pair<List<Car>, Int> {
        val main = mainCar(cars, mainId, meId) ?: return listOf(NO_CAR) to 0
        val pool = if (cars.none { it.isMine(meId) }) cars else cars.filter { it.isMine(meId) || it.id == main.id }
        val rest = pool.sortedBy { it.order }.filter { it.id != main.id }
        return if (twoRow && pool.size <= 2) (listOf(main) + rest) to 0 else listOf(main) to rest.size
    }

    /** "3일 전" once a park is two or more calendar days old (yesterday still reads "어제 21:03"). */
    internal fun staleLabel(atMs: Long, now: Long, zone: ZoneId = ZoneId.of("Asia/Seoul")): String? {
        val d = ChronoUnit.DAYS.between(Instant.ofEpochMilli(atMs).atZone(zone).toLocalDate(), Instant.ofEpochMilli(now).atZone(zone).toLocalDate())
        return if (d >= 2) "${d}일 전" else null
    }

    /** A park still unsent after this long reads as 아직 못 보냄: it is safe on this phone and the queue keeps trying. */
    const val FAIL_AFTER_MS = 30 * 60_000L

    /** When to redraw so a still-unsent park flips to 아직 못 보냄 (nothing else triggers a refresh then); null = nothing to wait for. */
    internal fun failAlarmAt(pendingParks: List<Park>, now: Long): Long? =
        pendingParks.map { it.atMs + FAIL_AFTER_MS + 1 }.filter { it > now }.minOrNull()

    internal fun failed(park: Park, pending: Boolean, now: Long) = pending && now - park.atMs > FAIL_AFTER_MS

    internal fun line(car: Car, park: Park?, pending: Boolean, now: Long, leftAt: Long? = null): Line {
        if (park == null) return Line(car, "", "", "", St.NONE, "", "")
        val (f0, s) = park.spot.big()
        val memo0 = park.spot.restAfterFloor()   // the floor is already big beside it
        // no floor and no zone: the memo ("집 앞") takes the big spot instead of leaving it empty
        val place = f0.isEmpty() && memo0.isNotEmpty()
        val f = if (place) memo0 else f0
        val memo = if (place) "" else memo0
        val fw = park.spot.floor?.let(::floorWords).orEmpty()
        return when {
            park.state == ParkState.LEFT -> Line(car, f, s, "", St.LEFT, "", ParkRules.whenLabel(park.leftAt ?: park.atMs, now), fw = fw, place = place)
            park.state == ParkState.DRIVING -> Line(car, f, s, "", St.GONE, park.drivingBy ?: park.byName, "", fw = fw, place = place)
            failed(park, pending, now) -> Line(car, f, s, memo, St.FAIL, park.byName, ParkRules.whenLabel(park.atMs, now), fw = fw, place = place)
            pending -> Line(car, f, s, memo, St.PEND, park.byName, ParkRules.whenLabel(park.atMs, now), fw = fw, place = place)
            else -> Line(car, f, s, memo, St.OK, park.byName, ParkRules.whenLabel(park.atMs, now), staleLabel(park.atMs, now), fw, place)
        }
    }

    /**
     * [textScale] = font scale x 글자 크게 (1..1.3), small text only; [accent] = system accent for a dark / light card (null: from [samples]);
     * [night] = the system's dark mode (null: from [samples]); [corner] = the system's widget corner radius in dp.
     */
    internal fun draw(ctx: Context, spec: WidgetSpec, cars: List<Car>, parks: Map<String, Park?>, sizeDp: SizeF, density: Float,
                      samples: List<Int>, now: Long, micReady: Boolean, pending: Set<String>, mainId: String? = null,
                      textScale: Float = 1f, left: Map<String, Long> = emptyMap(), accent: IntArray? = null, night: Boolean? = null,
                      corner: Float = 24f): Out {
        val w = sizeDp.width; val h = sizeDp.height
        val (shown, more) = carsFor(cars, mainId, twoRow(h), GroupStore.me(ctx)?.id)
        val lines = shown.map { line(it, parks[it.id], it.id in pending, now, left[it.id]) }
        val bw = max(1, (w * density).roundToInt()); val bh = max(1, (h * density).roundToInt())
        val bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.scale(density, density)
        val tone = Tone.of(spec.design, spec.strength, samples, spec.text, spec.style, accent, night)
        val fc = Faces(ctx, c, spec.design, tone, micReady, textScale.coerceIn(1f, 1.3f), corner)
        val one = twoRow(h) && shown.size == 1 && shown[0] !== NO_CAR
        if (one) fc.paintArt = { box -> carArt(ctx, c, shown[0], parks[shown[0].id], w, h, emptyList(), box) }
        fc.draw(lines, more, w, h)
        if (one && fc.artBox == null) carArt(ctx, c, shown[0], parks[shown[0].id], w, h, fc.texts.map { it.rect } + fc.mics + fc.blocks, fc.artBox, fc.blocks.maxByOrNull { it.width() * it.height() }?.takeIf { spec.design == Design.SENTENCE })
        return Out(Rendered(bmp, fc.hits.map { Hit(it.carId, RectF(it.rectDp), it.kind) }), fc.texts.toList(), fc.mics.toList(), fc.cardRadius)
    }

    /**
     * 1.2.0: a widget two rows tall shows the car's picture in the largest free box of its lower right, clear of every
     * text and mic; too little room (under 56 dp wide) draws nothing.
     */
    internal fun carArt(ctx: Context, c: Canvas, car: Car, park: Park?, w: Float, h: Float, busy: List<RectF>, art: RectF? = null, floor: RectF? = null) {
        val pad = 10f
        val shared = carBox(RectF(0f, 0f, w, h))
        fun clear(b: RectF) = b.width() >= 56f && busy.none { RectF.intersects(RectF(it.left - 4, it.top - 4, it.right + 4, it.bottom + 4), b) }
        // 1.4.3: no room top-right (3x2, 2x2) -> right beside the floor pill, centred on it (operator 12-08)
        val beside = floor?.let { f ->
            val bw = minOf(w - 8f - (f.right + 4f), shared.width()); val bh = bw / 1.6f
            RectF(f.right + 4f, f.centerY() - bh / 2, f.right + 4f + bw, f.centerY() + bh / 2)
        }
        val box = shared.takeIf { art != null || clear(it) } ?: beside?.takeIf { it.width() >= 40f && busy.none { b -> b !== floor && RectF.intersects(b, it) } } ?: nudge(freeBox(w, h, pad, busy) ?: return, pad)
        val id = kr.dot.wherepark.ui.CarArt.res(ctx, kr.dot.wherepark.ui.CarArt.lookOf(ctx, car))
        if (id == 0) return
        val d = ctx.getDrawable(id) ?: return
        d.setBounds(box.left.roundToInt(), box.top.roundToInt(), box.right.roundToInt(), box.bottom.roundToInt())
        d.draw(c)
    }

    /**
     * Largest 1.6:1 box (at most 55% wide, 62% tall) that clears [busy] (each grown by 4 dp), searched from the lower
     * right towards the upper left in 4 dp steps; null when nothing 56 dp wide fits.
     */
    /**
     * 1.4.2: the car a little smaller and further up-right in its box (operator 12-07: it sat too big and low next to the
     * text, most of all at 4x2). Keeps the box's right edge, lifts it by [LIFT] of its height, never above [pad].
     */
    internal fun nudge(b: RectF, pad: Float): RectF {
        val bw = b.width() * CAR_SCALE; val bh = b.height() * CAR_SCALE
        val top = maxOf(pad, b.top - b.height() * LIFT)
        return RectF(b.right - bw, top, b.right, top + bh)
    }
    private const val CAR_SCALE = .86f
    private const val LIFT = .08f

    /**
     * 1.4.3: one car box for both designs (operator 12-08: the tile's car sat right but too small, the sentence's sat
     * big but lower) — top-right of the card [r], 16 dp in, about a third of its width, 1.6:1.
     */
    internal fun carBox(r: RectF): RectF {
        val bw = minOf(r.width() * .34f, (r.height() - 32f) * .5f * 1.6f) * 1.1f; val bh = bw / 1.6f
        // 12-08: 1.1x, a tenth of its height down and a twentieth of its width left of the corner
        val right = r.right - 16f - bw * .05f; val top = r.top + 16f + bh * .1f
        return RectF(right - bw, top, right, top + bh)
    }

    internal fun freeBox(w: Float, h: Float, pad: Float, busy: List<RectF>): RectF? {
        val grown = busy.map { RectF(it.left - 4, it.top - 4, it.right + 4, it.bottom + 4) }
        var bw = minOf(w * .55f, (h * .62f) * 1.6f)
        while (bw >= 56f) {
            val bh = bw / 1.6f
            var top = h - pad - bh
            while (top >= pad) {
                var left = w - pad - bw
                while (left >= pad) {
                    val r = RectF(left, top, left + bw, top + bh)
                    if (grown.none { RectF.intersects(it, r) }) return r
                    left -= 4f
                }
                top -= 4f
            }
            bw -= 6f
        }
        return null
    }

    /** Steps below each reported size (fine near 1 for launcher padding, down to ~0.5): a launcher that lays the widget out smaller than it reports still finds a layout. */
    private val STEPS = floatArrayOf(1f, .95f, .9f, .82f, .74f, .67f, .6f, .53f)

    /** RemoteViews(Map) takes at most 16 sizes. */
    private const val MAX_SIZES = 16

    /**
     * The sizes to draw for: every reported size first (as is), then each one scaled down in [STEPS], aspect kept, at most 16.
     * Android applies the layout whose size is closest among those that fit the real view and, when none fits, the smallest
     * (RemoteViews.findBestFitLayout): with only the reported sizes, a host that lays the widget out smaller than it reports
     * got a layout drawn for a bigger size, shrunk into its view (11-21 phone: content at ~0.6x, mic 48 dp shown at ~29 dp).
     */
    fun layoutSizes(reported: List<SizeF>): List<SizeF> {
        val base = reported.distinct()
        val out = LinkedHashSet<SizeF>(base)
        for (k in STEPS.drop(1)) for (s in base) {
            if (out.size >= MAX_SIZES) break
            out += SizeF(Math.round(s.width * k * 10) / 10f, Math.round(s.height * k * 10) / 10f)
        }
        return out.toList().take(MAX_SIZES)
    }

    /**
     * Resolution per size so the bitmaps of every size fit [limitBytes] (RemoteViews cap = 1.5 x screen x 4 bytes):
     * the biggest one drops to 0.75x until the sum fits, the first [keep] (the reported sizes) only once the others are at 0.42x.
     */
    fun budget(sizes: List<SizeF>, density: Float, limitBytes: Long, keep: Int = 0): List<Float> {
        val k = MutableList(sizes.size) { 1f }
        fun bytes(i: Int): Long { val d = density * k[i]; return (sizes[i].width * d).roundToInt().toLong() * (sizes[i].height * d).roundToInt() * 4 }
        var guard = 0
        while (sizes.indices.sumOf(::bytes) > limitBytes && guard++ < 128) {
            val extra = if (keep == 0) emptyList() else sizes.indices.filter { it >= keep && k[it] > .43f }
            k[(extra.ifEmpty { sizes.indices.toList() }).maxBy(::bytes)] *= .75f
        }
        return k
    }

    // ---------- talkback ----------

    /** "지하 4층", "3층", "중2층": the floor as said (talkback, and C 한 문장's band). */
    internal fun floorWords(f: Floor) = if (f is Floor.Under) "지하 ${f.label().drop(1)}층" else f.label()

    internal fun spotWords(s: Spot): String = listOfNotNull(
        s.floor?.let(::floorWords), s.zone?.let { "${it}구역" }, s.number?.let { "${it}번" }, s.pillar?.let { "기둥 $it" },
    ).joinToString(" ")

    /** "14:32" -> "14시 32분", "어제 19:05" -> "어제 19시 5분"; dates stay. */
    internal fun timeWords(t: String): String = Regex("(\\d{1,2}):(\\d{2})").replace(t) { m ->
        val h = m.groupValues[1].toInt(); val mm = m.groupValues[2].toInt()
        if (mm == 0) "${h}시" else "${h}시 ${mm}분"
    }

    /** "흰 차 지하 2층 C구역 37번, 엘리베이터 옆, 아빠 14시 32분" (spec 8.1) + the chip the widget shows (저장 중 / 아직 못 보냄 / N일 전). */
    fun describe(car: Car, park: Park?, pending: Boolean, now: Long, leftAt: Long? = null): String = when {
        park == null -> "${car.name} 기록 없음"
        park.state == ParkState.LEFT -> "${car.name} 내림, 위치 입력 전"
        park.state == ParkState.DRIVING -> "${car.name} 운행 중, ${park.drivingBy ?: park.byName} 출발"
        else -> listOfNotNull("${car.name} ${spotWords(park.spot)}", park.spot.memo?.trim()?.takeIf { it.isNotEmpty() },
            "${park.byName} ${timeWords(ParkRules.whenLabel(park.atMs, now))}".trim(),
            when { failed(park, pending, now) -> "아직 못 보냄"; pending -> "저장 중"; else -> staleLabel(park.atMs, now) }).joinToString(", ")
    }
}
