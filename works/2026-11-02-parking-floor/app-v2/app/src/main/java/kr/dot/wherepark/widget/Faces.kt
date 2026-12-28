package kr.dot.wherepark.widget

import android.content.Context
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kr.dot.wherepark.core.Contrast
import kr.dot.wherepark.core.Style
import kr.dot.wherepark.family.josa
import kr.dot.wherepark.ui.AssetFonts

/** The widget's look, chosen per widget (mockups/v6-widget, operator 2026-11-29): A 층 타일 or C 한 문장. */
enum class Design(val label: String) { TILE("층 타일"), SENTENCE("한 문장") }

/**
 * Colours of one widget. [sf] card, [fg]/[mu] text, [acc]/[on] the floor colour and its text, [cardA] card alpha (the user's
 * opacity; C 한 문장 is glass, so its 100 % is a translucent card thick enough for 4.5:1 over the wallpaper).
 * [halo] = the card is too thin to carry the text over this wallpaper ([score] under 4.5:1), so text gets a soft shadow.
 */
internal data class Tone(
    val dark: Boolean, val sf: Int, val fg: Int, val mu: Int, val acc: Int, val on: Int, val cardA: Float, val halo: Boolean,
    val score: Double = 21.0,
) {
    companion object {
        private const val OPAQUE = 0xFF shl 24

        private fun lin(v: Int): Double { val s = v / 255.0; return if (s <= .03928) s / 12.92 else ((s + .055) / 1.055).pow(2.4) }
        private fun lum(c: Int) = .2126 * lin(c shr 16 and 255) + .7152 * lin(c shr 8 and 255) + .0722 * lin(c and 255)

        /** h 0..360, s and l 0..1. */
        internal fun hsl(h: Double, s: Double, l: Double): Int {
            val a = s * min(l, 1 - l)
            fun f(n: Int): Int { val k = (n + h / 30) % 12; return ((l - a * max(-1.0, min(min(k - 3, 9 - k), 1.0))) * 255).roundToInt().coerceIn(0, 255) }
            return OPAQUE or (f(0) shl 16) or (f(8) shl 8) or f(4)
        }

        /** [h, s, l] of an RGB colour. */
        internal fun toHsl(c: Int): DoubleArray {
            val r = (c shr 16 and 255) / 255.0; val g = (c shr 8 and 255) / 255.0; val b = (c and 255) / 255.0
            val mx = maxOf(r, g, b); val mn = minOf(r, g, b); val l = (mx + mn) / 2; val d = mx - mn
            if (d < 1e-9) return doubleArrayOf(0.0, 0.0, l)
            val s = d / (1 - abs(2 * l - 1))
            val h = when (mx) { r -> 60 * (((g - b) / d) % 6); g -> 60 * ((b - r) / d + 2); else -> 60 * ((r - g) / d + 4) }
            return doubleArrayOf((h + 360) % 360, s, l)
        }

        /** A wallpaper reads dark when its main colour and the average of the rest sit below mid-grey (white text reads better). */
        internal fun wallDark(samples: List<Int>): Boolean {
            val ws = samples.ifEmpty { listOf(0xFF808080.toInt()) }
            return (lum(ws[0]) + ws.drop(1).ifEmpty { ws }.map(::lum).average()) / 2 < .18
        }

        /** Without a system accent: the most coloured wallpaper colour's hue (the app's orange on a grey wallpaper). */
        private fun wallAccent(samples: List<Int>, dark: Boolean): Int {
            val best = samples.map(::toHsl).filter { it[2] in .06..0.94 }.maxByOrNull { it[1] }
            val h = if (best == null || best[1] < .12) 22.0 else best[0]
            return if (dark) hsl(h, .55, .72) else hsl(h, .7, .38)
        }

        /**
         * [text] = 글자 색 (auto | white | black): white text means a dark card. [sys] = system accent for a dark card and a light card
         * (Android 12+ dynamic colour); a shuffled style's accent wins over both, the wallpaper's own colour is the fallback.
         * auto: the system's dark mode ([night]; null = from the wallpaper) decides, unless the card at this opacity cannot carry
         * that text over the wallpaper and the other one reads better (a thin light card over a dark photo turns dark).
         */
        fun of(design: Design, strength: Int, samples: List<Int>, text: String, style: Style, sys: IntArray? = null, night: Boolean? = null): Tone {
            val ws = samples.ifEmpty { listOf(0xFF808080.toInt()) }.map { it or OPAQUE }
            val a = strength.coerceIn(0, 100) / 100f
            fun make(dark: Boolean): Tone {
                val acc = OPAQUE or when {
                    style.family != "default" -> style.acc
                    sys != null && sys.size >= 2 -> if (dark) sys[0] else sys[1]
                    else -> wallAccent(ws, dark)
                }
                val hs = toHsl(acc)
                val h = hs[0]; val ts = if (hs[1] < .08) 0.0 else 1.0   // a grey accent keeps the card grey too
                val tile = design == Design.TILE
                // near-neutral surfaces with a breath of the accent's hue
                val sf = if (dark) hsl(h, (if (tile) .16 else .3) * ts, if (tile) .115 else .06) else if (tile) hsl(h, .3 * ts, .975) else 0xFFFFFFFF.toInt()
                val fg = if (dark) hsl(h, .1 * ts, .97) else hsl(h, .2 * ts, .09)
                val mu = if (tile) (if (dark) hsl(h, .08 * ts, .7) else hsl(h, .08 * ts, .39)) else fg.alpha(if (dark) .8f else .72f)
                fun worst(ca: Float) = ws.minOf { w -> val bg = Contrast.blend(sf, ca.toDouble(), w); Contrast.ratio(Contrast.blend(mu, (mu ushr 24) / 255.0, bg), bg) }
                var full = 1f
                if (!tile) { full = if (dark) .7f else .8f; while (full < .9f && worst(full) < 4.5) full += .04f }   // glass, thickened until it reads
                val score = worst(full * a)
                // too thin to carry the text: the quiet text comes up to nearly full strength under its shadow
                return Tone(dark, sf, fg, if (score < 4.5) fg.alpha(.92f) else mu, acc, Contrast.readableOn(acc), full * a, score < 4.5, score)
            }
            if (text != "auto") return make(text == "white")
            val first = make(night ?: wallDark(ws))
            if (!first.halo) return first
            val other = make(!first.dark)
            return if (other.score > first.score * 1.2) other else first
        }
    }
}

/**
 * Canvas drawing of the widget looks: A 층 타일 = an inset colour tile holding the big floor, the spot beside it; C 한 문장 = glass,
 * the floor said in words ("지하 4층") on a colour band. One row per car (two cars stack). Every size bucket has its own layout:
 * one big value, one quiet second line, the rest dropped (never shrunk) when it does not fit. Colour sits on the floor and the mic:
 * the mic wears the floor tile's colours and stays solid at any card opacity (operator 11-30, mockups/v7-mic).
 * [textScale] = system font scale x 글자 크게, already clamped to 1..1.3; it grows small text only. [corner] = the system's widget
 * corner radius in dp.
 */
internal class Faces(
    private val ctx: Context, private val c: Canvas, private val design: Design, private val t: Tone,
    private val micOn: Boolean, private val textScale: Float = 1f, private val corner: Float = 24f,
) {
    val hits = ArrayList<Hit>()
    val texts = ArrayList<TextBox>()
    /** Mic circles as drawn (widget dp), for the corner test. */
    val mics = ArrayList<RectF>()
    /** Filled tiles and chips (1.2.0): the car picture keeps clear of them like of texts and mics. */
    val blocks = ArrayList<RectF>()
    /** 1.3.1 widget v12 A (세 칸): where the car picture goes on a one-car 4x2/5x2 tile layout; null = let the renderer find room. */
    var artBox: RectF? = null
    /** Draws the car into [artBox] before the mic, so the mic sits on top of the car's corner. */
    var paintArt: ((RectF) -> Unit)? = null
    private var soleCar = false
    var cardRadius = 0f
        private set
    private val p = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val k = textScale
    /** Quiet fill (mic, empty tile, chips): a tint of the text colour on a card, a chip of the card colour over the bare wallpaper. */
    private val quiet = if (t.halo) t.sf.alpha(.5f) else t.fg.alpha(if (t.dark) .14f else .07f)

    companion object {
        private val KO500: Typeface = Typeface.create(Typeface.DEFAULT, 500, false)
        private val KO600: Typeface = Typeface.create(Typeface.DEFAULT, 600, false)
        private val KO700: Typeface = Typeface.create(Typeface.DEFAULT, 700, false)
        private val tfCache = HashMap<Int, Typeface>()
        /** Smallest tap target of the mic (the drawn circle may be smaller). */
        private const val HIT = 48f
        /** Row widths below this are the narrow (2-column) layouts. */
        const val NARROW = 190f
        /** A car's row from this height gets the big layout (one car on a 4x2). */
        const val BIG = 120f
        /** Narrow rows from this height get the small-square layout (one car on a 2x2). */
        const val TALL = 140f
        /** Narrow rows from this height put the mic in the bottom corner, under the text. */
        const val STACK = 88f
        /** Largest corner radius as a share of the widget's short side. */
        const val R_MAX = .22f
        /** The launcher's widget corner clip (Android 12+ system_app_widget_background_radius is at most 28 dp). */
        private const val LAUNCHER_R = 28f
        /** Distance from a corner where a box corner just touches the rounded curve: r * (1 - 1/sqrt 2). */
        private const val CURVE = .2929f
        /** Letter spacing of the big value (numerals and Korean alike): tight, not cramped. */
        private const val LS = -.015f
        const val HINT = "눌러서 말하기"
        /** Line height of the C floor band, as a share of its text size: the band is 1.5x the letters (operator 11-30: was too thin). */
        private const val BAND = 1.58f
    }

    private fun num(w: Int): Typeface = synchronized(tfCache) { tfCache.getOrPut(w) { AssetFonts.typeface(ctx, "Inter Tight", w) } }

    // ---------- text primitives ----------

    private fun fill(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
    private fun rrPath(r: RectF, rad: Float) = Path().apply { addRoundRect(r, rad, rad, Path.Direction.CW) }
    private fun setText(size: Float, tf: Typeface, ls: Float = 0f) { p.reset(); p.flags = Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG; p.typeface = tf; p.textSize = size; p.letterSpacing = ls }
    private fun measure(s: String, size: Float, tf: Typeface, ls: Float = 0f): Float { setText(size, tf, ls); return p.measureText(s) }

    /** [s] cut to [max] with "…", at a word end when one is near (by measuring: TextUtils.ellipsize is a no-op under Robolectric). */
    private fun clip(s: String, size: Float, tf: Typeface, max: Float, ls: Float = 0f): String {
        if (max <= 0f) return ""
        setText(size, tf, ls)
        if (p.measureText(s) <= max) return s
        var n = p.breakText(s, true, max(0f, max - p.measureText("…")), null)
        val sp = s.lastIndexOf(' ', n)
        if (n < s.length && s[n] != ' ' && sp >= n * .5f) n = sp
        while (n > 0 && (s[n - 1] == ' ' || s[n - 1] == '·' || s[n - 1] == ',')) n--
        return if (n <= 0) "" else s.substring(0, n) + "…"
    }

    /** [z0] shrunk until [s] fits [maxW], down to [minK] x [z0]. */
    private fun fitZ(s: String, z0: Float, tf: Typeface, maxW: Float, minK: Float = .6f, ls: Float = 0f): Float {
        var z = z0
        while (z > z0 * minK && measure(s, z, tf, ls) > maxW) z = max(z0 * minK, z * .94f)
        return z
    }

    /** Baseline that centres one line of [tf] at [size] in a [h]-tall box at [top]. */
    private fun midBase(top: Float, h: Float, size: Float, tf: Typeface): Float { setText(size, tf); val fm = p.fontMetrics; return top + h / 2 - (fm.ascent + fm.descent) / 2 }

    private fun isLight(color: Int) = Contrast.readableOn(color or (0xFF shl 24)) == Contrast.INK

    /** Text at a baseline (with a soft shadow over a thin card). Returns the advance width. */
    private fun text(s: String, x: Float, base: Float, size: Float, tf: Typeface, color: Int, ls: Float = 0f, halo: Boolean = t.halo): Float {
        if (s.isEmpty()) return 0f
        setText(size, tf, ls)
        val w = p.measureText(s)
        if (halo) {
            val sh = if (isLight(color)) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
            for ((blur, al) in listOf(1.5f to .5f, 7f to .45f)) {
                p.color = sh.alpha(al); p.maskFilter = BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL)
                c.drawText(s, x, base, p)
            }
            p.maskFilter = null
        }
        p.color = color
        c.drawText(s, x, base, p)
        val fm = p.fontMetrics
        texts += TextBox(RectF(x, base + fm.ascent * .72f, x + w, base + fm.descent * .35f), s, base)
        return w
    }

    /** One line of a column: [h] tall, drawn at a top; the lowest [keep] is dropped first when the column does not fit. */
    private class Ln(val h: Float, val keep: Int, val draw: (Float) -> Unit)

    /** Stacks [lines] between [top] and [bottom] ([centre]d or from the top), dropping the least important ones until they fit. */
    private fun column(top: Float, bottom: Float, centre: Boolean, gap: Float, lines: List<Ln>) {
        var ls = lines
        fun total() = ls.sumOf { it.h.toDouble() }.toFloat() + gap * (ls.size - 1)
        while (ls.size > 1 && total() > bottom - top + .5f) ls = ls - ls.minBy { it.keep }
        var y = if (centre) top + (bottom - top - total()) / 2 else top
        ls.forEach { it.draw(y); y += it.h + gap }
    }

    // ---------- shared parts ----------

    private fun shown(l: Line) = l.st == St.OK || l.st == St.PEND || l.st == St.FAIL

    private fun chipOf(l: Line): String? = when {
        l.st == St.PEND -> "저장 중"; l.st == St.FAIL -> "아직 못 보냄"; l.st == St.OK && l.stale != null -> l.stale; else -> null
    }

    private fun nameMore(l: Line, more: Int) = l.car.name + if (more > 0) " 외 ${more}대" else ""

    /** The name line of a one-car layout, and "외 N대" as a line of its own when it does not fit beside the name in [w]. */
    private fun nameLines(l: Line, more: Int, w: Float, z: Float): Pair<String, String?> =
        if (more == 0 || measure(nameMore(l, more), z, KO600) <= w) nameMore(l, more) to null else l.car.name to "외 ${more}대"

    /** "아직 없음" / "운행 중" / "내림 13:37" for a car with no spot to show. */
    private fun stateWords(l: Line) = when (l.st) { St.GONE -> "운행 중"; St.LEFT -> "내림 ${l.time}".trim(); else -> "아직 없음" }

    /** Who and when, for the foot of the tall layouts. */
    private fun foot(l: Line): List<String> = when (l.st) {
        St.NONE -> listOf(HINT); St.GONE -> listOf("${l.who} 출발".trim(), "출발"); St.LEFT -> emptyList()
        else -> listOf("${l.who} ${l.time}".trim(), l.time)
    }

    /**
     * One small line: the car's colour dot (when [bar]), the first of [cands] that fits (the last one clipped), a state chip at the
     * right end. [soft] = the candidate that may be cut instead of dropped (the one ending in the memo), while 3 letters of its
     * last part still show. Drawn in a [z] x 1.3 tall box at [top].
     */
    private fun meta(l: Line, x: Float, top: Float, w: Float, z: Float, cands: List<String>, color: Int = t.mu, tf: Typeface = KO500,
                     bar: Boolean = true, chip: String? = chipOf(l), soft: String? = null) {
        if (w < 16f) return
        val lh = z * 1.3f
        val base = midBase(top, lh, z, tf)
        var x0 = x
        if (bar) {
            val d = z * .58f; val cy = top + lh / 2 + z * .04f
            c.drawCircle(x + d / 2, cy, d / 2 + .75f, fill(t.fg.alpha(.3f)))
            c.drawCircle(x + d / 2, cy, d / 2, fill(t.acc))   // the floor tile's colour (operator 11-30: no car colours)
            x0 += d + z * .42f
        }
        var right = x + w
        if (chip != null) {
            val zs = z * .92f; val ch = zs * 1.5f
            val cw = measure(chip, zs, KO600) + zs * 1.1f
            if (right - x0 >= cw + (if (cands.isEmpty()) 0f else 24f)) {
                val r = RectF(right - cw, top + lh / 2 - ch / 2, right, top + lh / 2 + ch / 2)
                c.drawRoundRect(r, ch / 2, ch / 2, fill(quiet)); blocks += RectF(r)
                text(chip, r.left + zs * .55f, midBase(r.top, ch, zs, KO600), zs, KO600, t.fg, halo = false)
                right = r.left - 6f
            }
        }
        val room = right - x0
        if (room < 12f || cands.isEmpty()) return
        var s: String? = null
        for (cd in cands) {
            if (measure(cd, z, tf) <= room) { s = cd; break }
            if (cd == soft) { val cut = clip(cd, z, tf, room); if (cut.length > cd.lastIndexOf(" · ") + 6) { s = cut; break } }
        }
        text(s ?: clip(cands.last(), z, tf, room), x0, base, z, tf, color)
    }

    /** "17:15 · 엘리베이터 옆": the memo candidate that [meta] may cut. */
    private fun softOf(l: Line, memo: String) = if (memo.isEmpty()) null else "${l.time} · $memo"

    private fun micGlyph(cx: Float, cy: Float, size: Float, color: Int, dots: Boolean) {
        c.save(); c.translate(cx - size / 2, cy - size / 2); c.scale(size / 24f, size / 24f)
        if (dots) listOf(5f, 12f, 19f).forEach { c.drawCircle(it, 12f, 2.4f, fill(color)) }
        else {
            c.drawRoundRect(RectF(8.8f, 2.8f, 15.2f, 14.5f), 3.2f, 3.2f, fill(color))
            val q = fill(color).apply { style = Paint.Style.STROKE; strokeWidth = 2f; strokeCap = Paint.Cap.ROUND }
            c.drawArc(RectF(6.3f, 5.5f, 17.7f, 16.9f), 0f, 180f, false, q)
            c.drawLine(12f, 17f, 12f, 20.2f, q)
        }
        c.restore()
    }

    /** 말하기: a circle (a pill on 1x1) in the floor tile's colours, solid over any card; off = quiet, dimmed and slashed. */
    private fun mic(l: Line, r: RectF, i: Int) {
        val d = min(r.width(), r.height()); val cx = r.centerX(); val cy = r.centerY()
        val (bg, ink) = when {
            !micOn -> quiet to t.mu
            i == 0 || design != Design.TILE -> t.acc to t.on
            else -> Contrast.blend(t.acc, .34, t.sf or (0xFF shl 24)) to t.fg   // like the second row's tile
        }
        c.drawRoundRect(r, d / 2, d / 2, fill(bg))
        // a breath of an edge, so a light mic does not melt into a light card or wallpaper
        if (micOn) c.drawRoundRect(RectF(r).apply { inset(.5f, .5f) }, d / 2 - .5f, d / 2 - .5f,
            fill(t.fg.alpha(.1f)).apply { style = Paint.Style.STROKE; strokeWidth = 1f })
        val g = if (r.width() > r.height() * 1.3f) r.height() * .6f else d * .5f
        micGlyph(cx, cy, g, ink, micOn && l.st == St.PEND)
        if (!micOn) {
            c.save(); c.rotate(-45f, cx, cy)
            c.drawRoundRect(RectF(cx - d * .3f, cy - 1f, cx + d * .3f, cy + 1f), 1f, 1f, fill(ink))
            c.restore()
        }
    }

    /** The mic's tap target: at least [HIT] square around the drawn circle, kept inside the row. */
    private fun hitOf(m: RectF, row: RectF): RectF {
        val hw = max(HIT, m.width()) / 2; val hh = min(hw, row.height() / 2)
        val cx = m.centerX().coerceIn(row.left + hw, max(row.left + hw, row.right - hw))
        val cy = m.centerY().coerceIn(row.top + hh, row.bottom - hh)
        return RectF(cx - hw, cy - hh, cx + hw, cy + hh)
    }

    // ---------- layout ----------

    /** One car's row: [r] the row, [i] its place (later rows get a quieter tile), [pt]/[pb] extra pads at the widget's corners. */
    private class Cell(val l: Line, val more: Int, val r: RectF, val i: Int, val pt: Float, val pb: Float, val cin: Float) {
        var mic = RectF()
    }

    /** Inner padding of a row: 16 dp like a system widget, less only where the cell itself is small. */
    private fun padOf(w: Float, rh: Float): Float {
        val m = min(w, rh)
        return when { m >= 96f -> if (w >= NARROW) 16f else 14f; m >= 72f -> 12f; m >= 56f -> 9f; else -> 6f }
    }

    /** [lines] = the cars this size shows (main first, at most two, stacked); [more] = cars left out ("외 N대"). */
    fun draw(lines: List<Line>, more: Int, w: Float, h: Float) {
        val cap = R_MAX * min(w, h)
        cardRadius = min(min(corner, LAUNCHER_R), cap)
        // content keeps clear of the card's corner curve and of the launcher's own rounded clip
        val cin = ceil(CURVE * max(cardRadius, min(LAUNCHER_R, cap))) + 1f
        val whole = RectF(0f, 0f, w, h)
        val box = rrPath(whole, cardRadius)
        if (t.cardA > 0f) {
            c.drawPath(box, fill(t.sf.alpha(t.cardA)))
            // a breath of an edge, so a light card does not melt into a light wallpaper
            val q = fill(t.fg.alpha(.07f * t.cardA)).apply { style = Paint.Style.STROKE; strokeWidth = 1f }
            c.drawRoundRect(RectF(whole).apply { inset(.5f, .5f) }, cardRadius - .5f, cardRadius - .5f, q)
        }
        c.save(); c.clipPath(box)
        val n = lines.size; val rh = h / n
        soleCar = n == 1
        lines.forEachIndexed { i, l ->
            val r = RectF(0f, i * rh, w, (i + 1) * rh)
            if (i > 0) { val px = max(padOf(w, rh), cin); c.drawRect(px, r.top - .5f, w - px, r.top + .5f, fill(t.fg.alpha(.12f))) }
            val cl = Cell(l, more, r, i, if (i == 0) cin else 0f, if (i == n - 1) cin else 0f, cin)
            if (design == Design.TILE) tile(cl) else sentence(cl)
            mics += RectF(cl.mic)
            mic(l, cl.mic, i)
            hits += Hit(l.car.id, RectF(r), "ROW")
            hits += Hit(l.car.id, hitOf(cl.mic, r), "MIC")
        }
        c.restore()
    }

    /** Width left for a line spanning [top]..[bottom] from [x] to [right] that must not run under the mic. */
    private fun room(cl: Cell, x: Float, right: Float, top: Float, bottom: Float) =
        (if (bottom > cl.mic.top && top < cl.mic.bottom) min(right, cl.mic.left - 8f) else right) - x

    /** A one-line row's mic: 52 dp on a full-width 4x1, 44 on a smaller wide row, 40 on narrow rows; smaller only when the row is too short. */
    private fun micD(rh: Float, pad: Float, w: Float) = min(if (w < NARROW) 40f else if (w >= 340f) 52f else 44f, max(min(28f, rh - 8f), rh - 2 * pad))

    private fun midMic(cl: Cell, right: Float, d: Float) = RectF(right - d, cl.r.centerY() - d / 2, right, cl.r.centerY() + d / 2)

    // ---------- A: 층 타일 ----------

    /** What the A head line says: (text, Latin numerals?). Consumes the memo when it stands in for a missing zone. */
    private fun headA(l: Line): Pair<String, Boolean> = when {
        !shown(l) -> stateWords(l) to false
        l.fw.isEmpty() -> l.f to !l.place          // no floor: the zone/number, or the memo raised to the big spot ("집 앞")
        l.s.isNotEmpty() -> l.s to true
        l.memo.isNotEmpty() -> l.memo to false
        else -> l.fw to false
    }

    private fun memoAfterHead(l: Line) = if (shown(l) && l.fw.isNotEmpty() && l.s.isNotEmpty()) l.memo else ""

    /** The head in a [lh]-tall line at [top], shrunk a little before it is cut. */
    private fun head(l: Line, x: Float, top: Float, w: Float, lh: Float, zLatin: Float, zKo: Float, minK: Float = .72f): Float {
        val (s, latin) = headA(l)
        val tf = if (latin) num(700) else KO700
        val z = fitZ(s, if (latin) zLatin else zKo, tf, w, minK, LS)
        return text(clip(s, z, tf, w, LS), x, midBase(top, lh, z, tf), z, tf, if (l.st == St.NONE) t.mu else t.fg, LS)
    }

    /**
     * The colour tile, a rounded square concentric with the card: the floor, "P" when the spot has no floor or there is no spot.
     * [big] adds the floor in words under it.
     */
    private fun slab(cl: Cell, r: RectF, big: Boolean) {
        val l = cl.l
        val on = shown(l)
        val bg = if (!on) quiet else if (cl.i == 0) t.acc else Contrast.blend(t.acc, .34, t.sf or (0xFF shl 24))
        val ink = if (!on) t.mu else if (cl.i == 0) t.on else t.fg
        val short = min(r.width(), r.height())
        val rMin = min(8f, short * .3f)
        val rad = (cardRadius - (r.left - cl.r.left)).coerceIn(rMin, max(rMin, short * .34f))
        c.drawRoundRect(r, rad, rad, fill(bg)); blocks += RectF(r)
        val floor = on && l.fw.isNotEmpty()
        val s = if (floor) l.f else "P"
        val tf = num(700)
        val wz = 12.5f * k
        // "3층" is already its own words
        val words = if (!big || !on || l.fw == l.f) "" else clip(if (floor) l.fw else "층 없음", wz, KO600, r.width() - 12f)
        val wh = if (words.isEmpty()) 0f else wz * 1.25f + 5f
        val z0 = if (big) min(r.width() * .58f, (r.height() - wh) * .46f) else short * .5f
        val z = fitZ(s, z0, tf, r.width() - min(20f, r.width() * .24f), .35f, -.02f)
        setText(z, tf, -.02f); val b = Rect(); p.getTextBounds(s, 0, s.length, b)
        val topInk = r.centerY() - (b.height() + wh) / 2
        text(s, r.centerX() - (b.left + b.right) / 2f, topInk - b.top, z, tf, ink, -.02f, halo = false)
        if (words.isNotEmpty()) text(words, r.centerX() - measure(words, wz, KO600) / 2, topInk + b.height() + 5f + wz * .95f, wz, KO600, ink.alpha(.86f), halo = false)
    }

    /** The second line of a one-row tile. [cap] = the car's name already stands above the head. */
    private fun subA(l: Line, more: Int, narrow: Boolean, cap: Boolean): List<String> {
        val nm = nameMore(l, more); val chip = chipOf(l) != null
        val wt = "${l.who} ${l.time}".trim()
        val m = memoAfterHead(l)
        return when {
            narrow -> when (l.st) {
                St.NONE, St.LEFT -> listOf(l.car.name)
                St.GONE -> listOf("${l.who} 출발".trim(), "출발")
                else -> if (chip) emptyList() else listOf(l.time, l.time.substringAfterLast(' '))   // "어제 21:03" -> "21:03"
            }
            cap -> when (l.st) {
                St.NONE -> listOf(HINT)
                St.GONE -> listOf("${l.who} 출발".trim(), "출발")
                St.LEFT -> emptyList()
                else -> if (m.isEmpty()) listOf(wt, l.time) else listOf("$wt · $m", "${l.time} · $m", wt, l.time)
            }
            else -> when (l.st) {
                St.NONE -> listOf("$nm · $HINT", nm, l.car.name)
                St.GONE -> listOf("$nm · ${l.who} 출발", nm, l.car.name)
                St.LEFT -> listOf(nm, l.car.name)
                else -> if (chip) listOf(nm, l.car.name)
                else if (m.isEmpty()) listOf("$nm · $wt", "$nm · ${l.time}", nm, l.car.name)
                else listOf("$nm · ${l.time} · $m", "${l.time} · $m", "$nm · ${l.time}", nm, l.car.name)   // keep the memo, drop the name first
            }
        }
    }

    private fun tile(cl: Cell) {
        val narrow = cl.r.width() < NARROW; val rh = cl.r.height()
        when {
            rh >= BIG && !narrow -> tileBig(cl)
            rh >= TALL && narrow -> tileTall(cl)
            else -> tileRow(cl)
        }
    }

    /** One row: the square tile, the spot and one quiet line beside it, the mic at the right. */
    private fun tileRow(cl: Cell) {
        val r = cl.r; val rh = r.height(); val w = r.width(); val l = cl.l
        val narrow = w < NARROW
        val pad = padOf(w, rh); val px = max(pad, cl.cin)
        if (w < 120f && rh >= STACK) {   // 1x1: the floor on top, a pill mic as wide as the tile under it
            val top = r.top + max(pad, cl.pt); val bottom = r.bottom - max(pad, cl.pb)
            val sh = (bottom - top - 5f) * .54f
            slab(cl, RectF(r.left + px, top, r.right - px, top + sh), false)
            cl.mic = RectF(r.left + px, top + sh + 5f, r.right - px, bottom)
            return
        }
        if (narrow && rh >= STACK) {   // 2x1: tile, name and mic on the top line; the spot and the time under them, full width
            val top = r.top + max(pad, cl.pt); val bottom = r.bottom - max(pad, cl.pb)
            val sd = min(44f, (bottom - top) * .56f)
            val tl = RectF(r.left + px, top, r.left + px + sd, top + sd)
            slab(cl, tl, false)
            val right = r.right - px
            cl.mic = RectF(right - sd, top, right, top + sd)
            val nx = tl.right + 8f; val cz = 13f * k
            meta(l, nx, top + sd / 2 - cz * .65f, cl.mic.left - 6f - nx, cz, listOf(nameMore(l, cl.more), l.car.name), t.fg, KO600, bar = false)
            val x0 = r.left + px; val lh = bottom - tl.bottom - 4f
            if (lh < 12f) return
            val bz = min(16f, lh / 1.15f); val tz = 12f * k
            val tm = if (shown(l) && chipOf(l) == null) l.time.substringAfterLast(' ') else ""
            val tmW = if (tm.isEmpty()) 0f else measure("· $tm", tz, KO500) + 6f
            val hw = head(l, x0, bottom - lh, right - x0 - tmW, lh, bz * 1.1f, bz, .8f)
            if (tm.isNotEmpty() && hw > 0f) text("· $tm", x0 + hw + 6f, midBase(bottom - lh, lh, tz, KO500), tz, KO500, t.mu)
            return
        }
        val side = min(min(rh - 2 * pad, 76f), w * .44f)
        val tr = RectF(r.left + px, r.centerY() - side / 2, r.left + px + side, r.centerY() + side / 2)
        slab(cl, tr, false)
        val x0 = tr.right + if (side >= 60f) 12f else 8f
        val right = r.right - px
        val tall = rh >= STACK
        cl.mic = midMic(cl, right, micD(rh, pad, w))
        val tw = cl.mic.left - (if (narrow) 6f else 10f) - x0
        if (tw < 24f) return
        val zl = if (tall) 25f else 18f; val lh = zl * 1.2f
        val mz = (if (tall) 12.5f else 11.5f) * k; val cz = 12f * k
        val cap = !narrow && tall && w >= 300f && cz * 1.3f + lh + mz * 1.3f + 4f <= side + 4f
        column(tr.top - 2f, tr.bottom + 2f, true, 2f, listOfNotNull(
            if (cap) Ln(cz * 1.3f, 1) { y -> meta(l, x0, y, tw, cz, listOf(nameMore(l, cl.more), l.car.name), tf = KO600, chip = null) } else null,
            Ln(lh, 3) { y -> head(l, x0, y, tw, lh, zl, zl * .86f) },
            Ln(mz * 1.3f, 2) { y -> meta(l, x0, y, tw, mz, subA(l, cl.more, narrow, cap), bar = !cap && !narrow, soft = softOf(l, memoAfterHead(l))) },
        ))
    }

    /** One car on a wide two-row cell (4x2): a tall tile with the floor and its words; name, spot, memo beside it; who/when and the mic at the foot. */
    private fun tileBig(cl: Cell) {
        val r = cl.r; val rh = r.height(); val w = r.width(); val l = cl.l
        val kb = (rh / 200f).coerceIn(.72f, 1.15f)
        val px = max(16f, cl.cin); val top = r.top + max(16f, cl.pt); val bottom = r.bottom - max(16f, cl.pb)
        // v12 A on a wide one-car cell: a slimmer tile leaves the right part to the car
        val slim = soleCar && w >= 260f
        val tr = RectF(r.left + px, top, r.left + px + (if (slim) (w * .25f).coerceIn(64f, 104f) else (w * .34f).coerceIn(64f, 132f)), bottom)
        slab(cl, tr, true)
        val x0 = tr.right + 16f; val edge = r.right - px
        val d = if (rh >= 160f) 52f else 48f
        cl.mic = RectF(edge - d, bottom - d, edge, bottom)
        // v12 A: tile | info | car — on a wide one-car cell the right part belongs to the car, the info keeps to the middle
        val three = slim
        val car = WidgetRenderer.carBox(r)
        val right = if (three) minOf(x0 + (edge - x0) * .44f, car.left - 6f) else edge
        if (three) artBox = car.also { paintArt?.invoke(it) }
        val mz = 13f * k; val botTop = bottom - mz * 1.3f + 2f
        meta(l, x0, botTop, (if (three && botTop < car.bottom) right else cl.mic.left - 10f) - x0, mz, foot(l), bar = false)
        val cz = 13f * k; val memoZ = 15f * k; val zl = (if (three) 34f else 38f) * kb; val lh = zl * 1.18f
        val m = memoAfterHead(l)
        // 1.4.3: the car owns the top-right; the spot and memo drop under it and take the full width (operator 12-08).
        // The picture's lowest ~7% is empty, so lines may start that much above the box's bottom.
        val under = car.bottom - car.height() * .07f
        fun rt(y: Float) = if (three && y >= under - .5f) edge else right
        val g = 3f * kb
        val (nm, rest) = nameLines(l, cl.more, right - x0 - cz, cz)   // the colour dot takes one letter
        val mh = if (rest == null) 0f else cz * 1.3f + g
        column(top - 2f, botTop - 4f, false, g, listOfNotNull(
            Ln(cz * 1.3f, 3) { y -> meta(l, x0, y, right - x0, cz, listOf(nm), tf = KO600, chip = null) },
            rest?.let { s -> Ln(cz * 1.3f, 2) { y ->
                val x = if (measure(s, cz, KO500) <= right - x0 - cz) x0 + cz else x0   // under the name, not under the dot
                meta(l, x, y, right - x, cz, listOf(s), bar = false, chip = null)
            } },
            // shrinks before the memo is dropped (large text): the head then starts a little into the car's empty foot
            if (three) Ln(max(0f, min(under - (top - 2f + cz * 1.3f + mh + 2 * g), (botTop - 4f) - (top - 2f) - cz * 1.3f - mh - lh - (if (m.isEmpty()) 0f else memoZ * 1.3f) - 4 * g)), 3) { } else null,
            Ln(lh, 4) { y -> head(l, x0, y, room(cl, x0, rt(y), y, y + lh), lh, zl, zl * .8f, .55f) },
            if (m.isEmpty()) null else Ln(memoZ * 1.3f, 1) { y ->
                text(clip(m, memoZ, KO500, room(cl, x0, rt(y), y, y + memoZ * 1.3f)), x0, midBase(y, memoZ * 1.3f, memoZ, KO500), memoZ, KO500, t.mu)
            },
        ))
    }

    /** One car on a narrow tall cell (2x2), a small square widget: tile and name on top, the spot under them, when + mic at the foot. */
    private fun tileTall(cl: Cell) {
        val r = cl.r; val rh = r.height(); val w = r.width(); val l = cl.l
        val pad = if (w >= 150f) 16f else 12f
        val px = max(pad, cl.cin); val top = r.top + max(pad, cl.pt); val bottom = r.bottom - max(pad, cl.pb)
        val kb = (rh / 200f).coerceIn(.78f, 1.1f)
        val side = min(min(64f, rh * .32f), w - 2 * px)
        val tr = RectF(r.left + px, top, r.left + px + side, top + side)
        slab(cl, tr, false)
        val x0 = r.left + px; val right = r.right - px
        val d = 48f
        cl.mic = RectF(right - d, bottom - d, right, bottom)
        val cx = tr.right + 10f; val cz = 13f * k; val wz = 12f * k
        val (nm, rest) = nameLines(l, cl.more, right - cx, cz)
        column(tr.top, tr.bottom, true, 1f, listOfNotNull(
            Ln(cz * 1.3f, 3) { y -> meta(l, cx, y, right - cx, cz, listOf(nm), t.fg, KO600, bar = false, chip = null) },
            rest?.let { s -> Ln(wz * 1.3f, 2) { y -> meta(l, cx, y, right - cx, wz, listOf(s), bar = false, chip = null) } },
            if (shown(l) && l.fw.isNotEmpty()) Ln(wz * 1.3f, 1) { y -> meta(l, cx, y, right - cx, wz, listOf(l.fw), bar = false, chip = null) } else null,
        ))
        val mz = 12f * k; val botTop = bottom - mz * 1.3f + 2f
        meta(l, x0, botTop, cl.mic.left - 8f - x0, mz, foot(l), bar = false)
        val zl = 28f * kb; val lh = zl * 1.2f; val memoZ = 13f * k
        val m = memoAfterHead(l)
        column(tr.bottom + 9f * kb, min(botTop, cl.mic.top) - 3f, false, 1f, listOfNotNull(
            Ln(lh, 2) { y -> head(l, x0, y, room(cl, x0, right, y, y + lh), lh, zl, zl * .82f, .6f) },
            if (m.isEmpty()) null else Ln(memoZ * 1.3f, 1) { y -> text(clip(m, memoZ, KO500, room(cl, x0, right, y, y + memoZ * 1.3f)), x0, midBase(y, memoZ * 1.3f, memoZ, KO500), memoZ, KO500, t.mu) },
        ))
    }

    // ---------- C: 한 문장 ----------

    /** (band text, plain text when there is no spot, Latin zone after the band). */
    private fun sayOf(l: Line): Triple<String, String, String> = when {
        !shown(l) -> Triple("", stateWords(l), "")
        l.fw.isNotEmpty() -> Triple(l.fw, "", l.s)
        else -> Triple(l.f, "", "")   // the zone/number, or the memo raised to the big spot
    }

    /** The say line: the band (or the plain state words) at [z0], then the Latin zone when [withLat] and it fits. */
    private fun say(l: Line, x: Float, top: Float, w: Float, z0: Float, withLat: Boolean) {
        val (band, plain, lat) = sayOf(l)
        val lh = z0 * BAND
        if (band.isEmpty()) {
            val z = fitZ(plain, z0, KO700, w, .7f, LS)
            text(clip(plain, z, KO700, w, LS), x, midBase(top, lh, z, KO700), z, KO700, if (l.st == St.NONE) t.mu else t.fg, LS)
            return
        }
        val pad = z0 * .32f
        val z = fitZ(band, z0, KO700, w - 2 * pad, .62f, LS)
        val s = clip(band, z, KO700, w - 2 * pad, LS)
        if (s.isEmpty()) return
        val bw = measure(s, z, KO700, LS) + 2 * pad
        val base = midBase(top, lh, z, KO700)
        val bh = min(lh, z * 1.5f)
        val br = RectF(x, top + lh / 2 - bh / 2, x + bw, top + lh / 2 + bh / 2)
        c.drawRoundRect(br, bh * .3f, bh * .3f, fill(t.acc)); blocks += RectF(br)
        text(s, x + pad, base, z, KO700, t.on, LS, halo = false)
        val lw = w - bw - z0 * .36f
        if (withLat && lat.isNotEmpty() && lw > 24f) {
            val tf = num(700)
            val lz = fitZ(lat, z0, tf, lw, .75f, LS)
            text(clip(lat, lz, tf, lw, LS), x + bw + z0 * .36f, base, lz, tf, t.fg, LS)
        }
    }

    private fun sentence(cl: Cell) {
        val r = cl.r; val rh = r.height(); val w = r.width(); val l = cl.l
        if (rh >= BIG) { sentenceBig(cl); return }
        val narrow = w < NARROW; val tall = rh >= STACK
        val pad = padOf(w, rh); val px = max(pad, cl.cin)
        val x0 = r.left + px; val right = r.right - px
        val nm = nameMore(l, cl.more); val chip = chipOf(l) != null
        if (narrow) {
            val narrowMeta = when (l.st) {
                St.NONE -> if (tall) listOf(HINT, "") else listOf(l.car.name)
                St.GONE -> listOf("${l.who} 출발".trim(), "출발")
                St.LEFT -> if (tall) emptyList() else listOf(l.car.name)
                else -> if (chip) emptyList() else listOfNotNull(if (l.s.isNotEmpty() && l.fw.isNotEmpty()) "${l.s} · ${l.time}" else null, l.time, "")
            }
            if (tall && w < 120f) {   // 1x1: the floor band on top, a pill mic as wide as the cell under it
                val top = r.top + max(pad, cl.pt); val bottom = r.bottom - max(pad, cl.pb)
                val sh = (bottom - top - 5f) * .54f
                cl.mic = RectF(x0, top + sh + 5f, right, bottom)
                val z = min(20f, sh / BAND)
                say(l, x0, top + (sh - z * BAND) / 2, right - x0, z, false)
                return
            }
            if (tall) {   // 2x1: the car and the floor band beside the mic at the top right, spot · time full width under them
                val top = r.top + max(pad, cl.pt); val bottom = r.bottom - max(pad, cl.pb)
                val d = min(40f, (bottom - top) * .56f)
                cl.mic = RectF(right - d, top, right, top + d)
                val mz = 11.5f * k; val botTop = bottom - mz * 1.3f + 1f
                meta(l, x0, botTop, right - x0, mz, narrowMeta, bar = false)
                val cz = 12f * k; val z = 20f
                column(top - 2f, botTop - 2f, false, 3f, listOf(
                    Ln(cz * 1.3f, 1) { y -> meta(l, x0, y, room(cl, x0, right, y, y + cz * 1.3f), cz, listOf(nm, l.car.name), tf = KO600, chip = null) },
                    Ln(z * BAND, 2) { y -> say(l, x0, y, room(cl, x0, right, y, y + z * BAND), z, false) },
                ))
            } else {
                cl.mic = midMic(cl, right, micD(rh, pad, w))
                val bw = cl.mic.left - 6f - x0
                if (bw < 24f) return
                val z = if (rh >= 64f) 17f else 15f; val mz = 11.5f * k
                column(r.top + pad - 2f, r.bottom - pad + 2f, true, 1f, listOf(
                    Ln(z * BAND, 2) { y -> say(l, x0, y, bw, z, false) },
                    Ln(mz * 1.3f, 1) { y -> meta(l, x0, y, bw, mz, narrowMeta, bar = false) },
                ))
            }
            return
        }
        cl.mic = midMic(cl, right, micD(rh, pad, w))
        val bw = cl.mic.left - 10f - x0
        val z = if (tall) 24f else 18f; val mz = (if (tall) 12.5f else 11.5f) * k
        val memo = if (shown(l) && l.memo.isNotEmpty()) " · ${l.memo}" else ""
        val cands = when (l.st) {
            St.NONE -> listOf("$nm · $HINT", nm, l.car.name)
            St.GONE -> listOf("$nm · ${l.who} 출발", nm, l.car.name)
            St.LEFT -> listOf(nm, l.car.name)
            else -> if (chip) listOf("$nm$memo", nm, l.car.name)
            else if (memo.isNotEmpty()) listOf("$nm · ${l.who} ${l.time}$memo", "$nm · ${l.time}$memo", "${l.time}$memo", "$nm · ${l.time}", nm, l.car.name)   // keep the memo, drop the name first
            else listOf("$nm · ${l.who} ${l.time}", "$nm · ${l.time}", nm, l.car.name)
        }
        column(r.top + pad - 2f, r.bottom - pad + 2f, true, 4f, listOf(
            Ln(z * BAND, 2) { y -> say(l, x0, y, bw, z, true) },
            Ln(mz * 1.3f, 1) { y -> meta(l, x0, y, bw, mz, cands, soft = softOf(l, if (shown(l)) l.memo else "")) },
        ))
    }

    /** One car on a two-row cell: "흰 차는 지금" / the floor in words on a band / zone + memo / "아빠가 13:37에 댔어요", mic bottom-right. */
    private fun sentenceBig(cl: Cell) {
        val r = cl.r; val rh = r.height(); val l = cl.l
        val narrow = r.width() < NARROW
        val kb = (rh / 200f).coerceIn(.72f, 1.15f)
        val pad = if (r.width() >= 150f) 16f else 12f
        val px = max(pad, cl.cin); val top = r.top + max(pad, cl.pt); val bottom = r.bottom - max(pad, cl.pb)
        val x0 = r.left + px; val right = r.right - px
        val d = if (rh >= 160f && !narrow) 52f else 48f
        cl.mic = RectF(right - d, bottom - d, right, bottom)
        val mz = (if (narrow) 12f else 13f) * k; val botTop = bottom - mz * 1.3f + 2f
        val who = l.who.trim()
        val bot = when (l.st) {
            St.NONE -> listOf("마이크를 눌러 말로 남기기", HINT)
            St.GONE -> listOf("$who 출발".trim(), "출발")
            St.LEFT -> emptyList()
            else -> listOfNotNull(if (who.isEmpty()) null else "${josa(who, "이", "가")} ${l.time}에 댔어요", "${l.time}에 댔어요", l.time)
        }
        meta(l, x0, botTop, cl.mic.left - 8f - x0, mz, bot, bar = false)
        val cz = (if (narrow) 13f else 14f) * k
        val nowLine = "${josa(l.car.name, "은", "는")} 지금"
        val rest = " 외 ${cl.more}대"   // a long name is cut before this is
        val headLine = when {
            cl.more == 0 -> if (shown(l)) listOf(nowLine, l.car.name) else listOf(l.car.name)
            else -> listOfNotNull(if (shown(l)) "$nowLine ·$rest" else null, nameMore(l, cl.more),
                clip(l.car.name, cz, KO600, right - x0 - cz - measure(rest, cz, KO600)) + rest)
        }
        val (band, _, lat) = sayOf(l)
        val z0 = (if (narrow) 27f else if (band.isNotEmpty() && l.fw.isEmpty() || !shown(l)) 40f else 36f) * kb
        val sayH = z0 * BAND
        val subZ = (if (narrow) 18f else 21f) * kb; val memoZ = (if (narrow) 13f else 15f) * k
        val memo = if (shown(l)) l.memo else ""
        column(top - 2f, (if (narrow) min(botTop, cl.mic.top) else botTop) - 4f, false, 5f * kb, listOfNotNull(
            Ln(cz * 1.3f, 2) { y -> meta(l, x0, y, right - x0, cz, headLine, t.fg, KO600, chip = null) },
            Ln(sayH, 3) { y -> say(l, x0, y, room(cl, x0, right, y, y + sayH), z0, false) },
            if (lat.isEmpty() && memo.isEmpty()) null else Ln(subZ * 1.3f, 1) { y ->
                val sw = room(cl, x0, right, y, y + subZ * 1.3f)
                val tf = num(700)
                val base = midBase(y, subZ * 1.3f, subZ, tf)
                val lw = if (lat.isEmpty()) 0f else text(clip(lat, subZ, tf, sw, LS), x0, base, subZ, tf, t.fg, LS)
                val mx = x0 + lw + (if (lw > 0) 8f else 0f)
                if (memo.isNotEmpty() && x0 + sw - mx >= 30f) text(clip(memo, memoZ, KO500, x0 + sw - mx), mx, base, memoZ, KO500, t.mu)
            },
        ))
    }
}
