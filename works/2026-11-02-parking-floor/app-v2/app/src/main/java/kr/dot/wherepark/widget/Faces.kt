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
 * Colours of one widget. [sf] card, [sf2] quiet fill (mic, empty tile), [fg]/[mu] text, [acc]/[on] the floor colour and its text,
 * [cardA] card alpha (A: the strength; C: a glass alpha high enough for 4.5:1 over the wallpaper, times the strength).
 * [halo] = the card is too thin to carry the text, so text gets a soft shadow.
 */
internal data class Tone(
    val dark: Boolean, val sf: Int, val sf2: Int, val fg: Int, val mu: Int, val acc: Int, val on: Int, val cardA: Float, val halo: Boolean,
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
         */
        fun of(design: Design, strength: Int, samples: List<Int>, text: String, style: Style, sys: IntArray? = null): Tone {
            val ws = samples.ifEmpty { listOf(0xFF808080.toInt()) }
            val dark = when (text) { "white" -> true; "black" -> false; else -> wallDark(ws) }
            val acc = OPAQUE or when {
                style.family != "default" -> style.acc
                sys != null && sys.size >= 2 -> if (dark) sys[0] else sys[1]
                else -> wallAccent(ws, dark)
            }
            val hs = toHsl(acc)
            val h = hs[0]; val ts = if (hs[1] < .08) 0.0 else 1.0   // a grey accent keeps the card grey too
            val on = Contrast.readableOn(acc)
            val a = strength.coerceIn(0, 100) / 100f
            if (design == Design.TILE) {
                return if (dark) Tone(true, hsl(h, .35 * ts, .13), hsl(h, .22 * ts, .24), hsl(h, .25 * ts, .94), hsl(h, .12 * ts, .74), acc, on, a, a < .5f)
                else Tone(false, hsl(h, .45 * ts, .965), hsl(h, .3 * ts, .895), hsl(h, .3 * ts, .1), hsl(h, .1 * ts, .36), acc, on, a, a < .5f)
            }
            // C: glass over the wallpaper, thickened until the muted text reads 4.5:1 over every wallpaper colour
            val sf = if (dark) hsl(h, .5 * ts, .045) else 0xFFFFFFFF.toInt()
            val fg = if (dark) 0xFFFFFFFF.toInt() else 0xFF1B1613.toInt()
            val mu = fg.alpha(if (dark) .82f else .76f)
            var ga = if (dark) .6f else .74f
            fun worst() = ws.minOf { w -> val bg = Contrast.blend(sf, ga.toDouble(), w or OPAQUE); Contrast.ratio(Contrast.blend(fg, (mu ushr 24) / 255.0, bg), bg) }
            while (ga < .9f && worst() < 4.5) ga += .04f
            val sf2 = if (dark) 0xFF2A2F33.toInt() else 0xFFE9E4DE.toInt()
            return Tone(dark, sf, sf2, fg, mu, acc, on, ga * a, a < .5f)
        }
    }
}

/**
 * Canvas drawing of the v6 widget looks (mockups/v6-widget): A 층 타일 = opaque card, a colour tile on the left holding the big
 * floor; C 한 문장 = translucent card, the floor said in words ("지하 4층") on a colour band. One row per car (two cars stack);
 * a row from [BIG] dp tall gets the big layout. Colour sits on the floor only: the mic is neutral, accented only with no record.
 * [textScale] = system font scale x 글자 크게, already clamped to 1..1.3; it grows small text only.
 */
internal class Faces(
    private val ctx: Context, private val c: Canvas, private val design: Design, private val t: Tone,
    private val micOn: Boolean, private val textScale: Float = 1f,
) {
    val hits = ArrayList<Hit>()
    val texts = ArrayList<TextBox>()
    /** Mic circles as drawn (widget dp), for the corner test. */
    val mics = ArrayList<RectF>()
    var cardRadius = 0f
        private set
    private val p = TextPaint(Paint.ANTI_ALIAS_FLAG)

    companion object {
        private val KO500: Typeface = Typeface.create(Typeface.DEFAULT, 500, false)
        private val KO600: Typeface = Typeface.create(Typeface.DEFAULT, 600, false)
        private val KO700: Typeface = Typeface.create(Typeface.DEFAULT, 700, false)
        private val KO800: Typeface = Typeface.create(Typeface.DEFAULT, 800, false)
        private val tfCache = HashMap<Int, Typeface>()
        private const val MIC_MIN = 48f
        /** Row widths below this are the narrow (2x1) layouts. */
        const val NARROW = 190f
        /** A car's row from this height gets the big layout (one car on a 4x2). */
        const val BIG = 120f
        /** Narrow rows from this height get the A tile across the top (below it, the 2x1 layout). */
        const val TALL_NARROW = 170f
        /** Narrow rows from this height put the text on top and the mic under it. */
        const val STACK = 88f
        /** The launcher's widget corner clip (Android 12+ system_app_widget_background_radius is at most 28 dp). */
        private const val LAUNCHER_R = 28f
        /** Distance from a corner where a box corner just touches the rounded curve: r * (1 - 1/sqrt 2). */
        private const val CURVE = .2929f
        const val HINT = "눌러서 말하기"
    }

    private fun num(w: Int): Typeface = synchronized(tfCache) { tfCache.getOrPut(w) { AssetFonts.typeface(ctx, "Inter Tight", w) } }

    // ---------- text primitives ----------

    private fun fill(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
    private fun rrPath(r: RectF, rad: Float) = Path().apply { addRoundRect(r, rad, rad, Path.Direction.CW) }
    private fun setText(size: Float, tf: Typeface, ls: Float = 0f) { p.reset(); p.flags = Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG; p.typeface = tf; p.textSize = size; p.letterSpacing = ls }
    private fun measure(s: String, size: Float, tf: Typeface, ls: Float = 0f): Float { setText(size, tf, ls); return p.measureText(s) }

    /** [s] cut to [max] with "…" (by measuring: TextUtils.ellipsize is a no-op under Robolectric). */
    private fun clip(s: String, size: Float, tf: Typeface, max: Float, ls: Float = 0f): String {
        if (max <= 0f) return ""
        setText(size, tf, ls)
        if (p.measureText(s) <= max) return s
        var n = p.breakText(s, true, max(0f, max - p.measureText("…")), null)
        while (n > 0 && s[n - 1] == ' ') n--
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

    /** Baseline that centres the ink of [s] in a [h]-tall box at [top]. */
    private fun inkBase(s: String, top: Float, h: Float, size: Float, tf: Typeface): Float {
        setText(size, tf); val r = Rect(); p.getTextBounds(s, 0, s.length, r)
        return if (r.height() == 0) top + h * .8f else top + h / 2 - (r.top + r.bottom) / 2f
    }

    private fun isLight(color: Int) = Contrast.readableOn(color or (0xFF shl 24)) == Contrast.INK

    /** Text at a baseline (with a soft halo over a thin card). Returns the advance width. */
    private fun text(s: String, x: Float, base: Float, size: Float, tf: Typeface, color: Int, ls: Float = 0f, halo: Boolean = t.halo): Float {
        if (s.isEmpty()) return 0f
        setText(size, tf, ls)
        val w = p.measureText(s)
        if (halo) {
            val sh = if (isLight(color)) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
            for ((blur, al) in listOf(2f to .8f, 6f to .5f)) {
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

    // ---------- shared parts ----------

    private fun shown(l: Line) = l.st == St.OK || l.st == St.PEND || l.st == St.FAIL

    private fun chipOf(l: Line): String? = when {
        l.st == St.PEND -> "저장 중"; l.st == St.FAIL -> "실패"; l.st == St.OK && l.stale != null -> l.stale; else -> null
    }

    private fun nameMore(l: Line, more: Int) = l.car.name + if (more > 0) " 외 ${more}대" else ""

    /** "아직 없음" / "운행 중" / "내림 13:37" for a car with no spot to show. */
    private fun stateWords(l: Line) = when (l.st) { St.GONE -> "운행 중"; St.LEFT -> "내림 ${l.time}".trim(); else -> "아직 없음" }

    /**
     * One small line: the car's colour bar (when [bar]), the first of [cands] that fits (the last one clipped), a state chip at the
     * right end. Drawn in a [z] x 1.3 tall box at [top].
     */
    private fun meta(l: Line, x: Float, top: Float, w: Float, z: Float, cands: List<String>, color: Int = t.mu, tf: Typeface = KO500,
                     bar: Boolean = true, chip: String? = chipOf(l)) {
        if (w < 16f) return
        val lh = z * 1.3f
        val base = midBase(top, lh, z, tf)
        var x0 = x
        if (bar) {
            val cy = top + lh / 2; val bh = z * .85f
            val r = RectF(x, cy - bh / 2, x + 4f, cy + bh / 2)
            c.drawRoundRect(RectF(r).apply { inset(-1f, -1f) }, 3f, 3f, fill(t.fg.alpha(.45f)))
            c.drawRoundRect(r, 2f, 2f, fill(l.car.color or (0xFF shl 24)))
            x0 += 9f
        }
        var right = x + w
        if (chip != null) {
            val zs = z * .92f; val ch = zs * 1.36f
            val cw = measure(chip, zs, KO700) + zs
            if (right - x0 >= cw + (if (cands.isEmpty()) 0f else 24f)) {
                val r = RectF(right - cw, top + lh / 2 - ch / 2, right, top + lh / 2 + ch / 2)
                val (bg, tc) = when (l.st) {
                    St.PEND -> t.fg to (if (isLight(t.fg)) 0xFF111111.toInt() else 0xFFFFFFFF.toInt())
                    St.FAIL -> 0xFFA3120A.toInt() to 0xFFFFFFFF.toInt()
                    else -> 0xFFFFD24A.toInt() to 0xFF161616.toInt()
                }
                c.drawRoundRect(r, ch / 2, ch / 2, fill(bg))
                text(chip, r.left + zs / 2, midBase(r.top, ch, zs, KO700), zs, KO700, tc, halo = false)
                right = r.left - 6f
            }
        }
        val room = right - x0
        if (room < 12f || cands.isEmpty()) return
        val s = cands.firstOrNull { measure(it, z, tf) <= room } ?: clip(cands.last(), z, tf, room)
        text(s, x0, base, z, tf, color)
    }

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

    /** 말하기: neutral normally, accent only when there is no record yet ("press here"); off = outlined, slashed, "켜기". */
    private fun mic(l: Line, r: RectF) {
        val d = r.width(); val cx = r.centerX(); val cy = r.centerY()
        if (!micOn) {
            c.drawCircle(cx, cy, d / 2 - .75f, fill(t.fg.alpha(.38f)).apply { style = Paint.Style.STROKE; strokeWidth = 1.5f })
            val gy = cy - d * .1f
            micGlyph(cx, gy, d * .38f, t.mu, false)
            c.save(); c.rotate(-45f, cx, gy); c.drawRect(cx - d * .22f, gy - .75f, cx + d * .22f, gy + .75f, fill(t.mu)); c.restore()
            val z = d * .2f
            text("켜기", cx - measure("켜기", z, KO700) / 2, cy + d * .3f, z, KO700, t.fg)
            return
        }
        val glyph = when {
            l.st == St.NONE -> { c.drawOval(r, fill(t.acc)); t.on }
            design == Design.TILE -> { c.drawOval(r, fill(t.sf2)); t.fg }
            else -> {
                if (t.cardA < .3f) c.drawOval(r, fill(t.sf.alpha(.35f)))   // keeps the ring off a busy wallpaper
                c.drawCircle(cx, cy, d / 2 - .75f, fill(t.fg).apply { style = Paint.Style.STROKE; strokeWidth = 1.5f })
                t.fg
            }
        }
        micGlyph(cx, cy, d * .46f, glyph, l.st == St.PEND)
    }

    // ---------- layout ----------

    /** One car's row: [r] the row, [i] its place (later rows get a quieter tile), [pt]/[pb] extra pads at the widget's corners. */
    private class Cell(val l: Line, val more: Int, val r: RectF, val i: Int, val pt: Float, val pb: Float, val cin: Float) {
        var mic = RectF()
    }

    /** [lines] = the cars this size shows (main first, at most two, stacked); [more] = cars left out ("외 N대"). */
    fun draw(lines: List<Line>, more: Int, w: Float, h: Float) {
        cardRadius = min(if (h >= BIG) 28f else 24f, Shapes.R_MAX * min(w, h))
        // content keeps clear of the card's corner curve and of the launcher's own rounded clip
        val clipR = max(cardRadius, min(LAUNCHER_R, Shapes.R_MAX * min(w, h)))
        val cin = ceil(CURVE * clipR) + 1f
        val whole = RectF(0f, 0f, w, h)
        val box = rrPath(whole, cardRadius)
        if (t.cardA > 0f) {
            c.drawPath(box, fill(t.sf.alpha(t.cardA)))
            if (design == Design.SENTENCE) {
                val q = fill((if (t.dark) 0xFFFFFFFF.toInt() else 0xFF1B1613.toInt()).alpha(.16f * t.cardA)).apply { style = Paint.Style.STROKE; strokeWidth = 1f }
                c.drawRoundRect(RectF(whole).apply { inset(.5f, .5f) }, cardRadius - .5f, cardRadius - .5f, q)
            }
        }
        c.save(); c.clipPath(box)
        val n = lines.size; val rh = h / n
        lines.forEachIndexed { i, l ->
            val r = RectF(0f, i * rh, w, (i + 1) * rh)
            if (i > 0) c.drawRect(0f, r.top - .5f, w, r.top + .5f, fill(t.fg.alpha(.14f + .2f * (1 - t.cardA))))
            val cl = Cell(l, more, r, i, if (i == 0) cin else 0f, if (i == n - 1) cin else 0f, cin)
            if (design == Design.TILE) tile(cl) else sentence(cl)
            mics += RectF(cl.mic)
            mic(l, cl.mic)
            hits += Hit(l.car.id, RectF(r), "ROW")
            hits += Hit(l.car.id, RectF(cl.mic).apply { inset(-4f, -4f); intersect(r) }, "MIC")
        }
        c.restore()
    }

    /** Small-text factor: font scale, a little more in tall rows. */
    private fun kSmall(rh: Float) = textScale * (rh / 84f).coerceIn(1f, 1.25f)

    /** Mic beside the text, centred in the row. */
    private fun sideMic(cl: Cell, d0: Float): RectF {
        val r = cl.r; val sp = max(9f, cl.cin)
        val d = max(MIC_MIN, min(d0, r.height() - 2f))
        val top = (r.centerY() - d / 2).coerceIn(r.top, r.bottom - d)
        return RectF(r.right - sp - d, top, r.right - sp, top + d)
    }

    /** Mic in the row's bottom-right corner. */
    private fun cornerMic(cl: Cell, d: Float, pad: Float): RectF {
        val r = cl.r; val sp = max(pad, cl.cin); val bp = max(pad, cl.pb)
        return RectF(r.right - sp - d, r.bottom - bp - d, r.right - sp, r.bottom - bp)
    }

    /** Width left for a line spanning [top]..[bottom] from [x] to [right] that must not run under the mic. */
    private fun room(cl: Cell, x: Float, right: Float, top: Float, bottom: Float) =
        (if (bottom > cl.mic.top && top < cl.mic.bottom) min(right, cl.mic.left - 8f) else right) - x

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

    /** The colour tile: the floor, a "P" pin when the spot has no floor, "–" with no spot. [big] adds the floor words under it. */
    private fun slab(cl: Cell, r: RectF, big: Boolean) {
        val l = cl.l
        val on = shown(l)
        val bg = if (!on) t.sf2 else if (cl.i == 0) t.acc else Contrast.blend(t.acc, .32, t.sf or (0xFF shl 24))
        val ink = if (!on) t.mu else if (cl.i == 0) t.on else t.fg
        c.drawRect(r, fill(bg))
        val small = if (big) 13f * min(1.3f, textScale) else 0f
        val gap = if (big) 8f else 0f
        when {
            !on -> {
                val z = if (big) min(60f, r.height() * .4f) else min(r.width() * .5f, r.height() * .36f)
                val tf = num(800)
                text("–", r.centerX() - measure("–", z, tf) / 2, inkBase("–", r.top, r.height(), z, tf), z, tf, ink, halo = false)
            }
            l.fw.isNotEmpty() -> {
                val tf = num(800)
                val z0 = if (big) min(r.height() * .57f, 150f) else r.height() * .6f
                val z = fitZ(l.f, z0, tf, r.width() - (if (big) 20f else 18f), .35f, -.03f)
                val words = if (big) clip(l.fw, small, KO600, r.width() - 12f) else ""
                val sh = if (words.isEmpty()) 0f else small * 1.2f + max(gap, z * .1f)
                val ink0 = inkBase(l.f, r.top, r.height() - sh, z, tf)
                text(l.f, r.centerX() - measure(l.f, z, tf, -.03f) / 2, ink0, z, tf, ink, -.03f, halo = false)
                if (words.isNotEmpty()) {
                    setText(z, tf); val b = Rect(); p.getTextBounds(l.f, 0, l.f.length, b)
                    val wb = ink0 + b.bottom + max(gap, z * .1f) + small
                    text(words, r.centerX() - measure(words, small, KO600) / 2, wb, small, KO600, ink.alpha(.86f), halo = false)
                }
            }
            else -> {   // pin: a rounded box with "P"
                val s = if (big) min(56f, r.width() * .45f) else min(26f, r.width() * .62f)
                val words = if (big) clip("층 없음", small, KO600, r.width() - 12f) else ""
                val sh = if (words.isEmpty()) 0f else small * 1.2f + gap
                val top = r.centerY() - (s + sh) / 2
                val box = RectF(r.centerX() - s / 2, top, r.centerX() + s / 2, top + s)
                val sw = if (big) 4f else 2.5f
                c.drawRoundRect(RectF(box).apply { inset(sw / 2, sw / 2) }, s * .28f, s * .28f, fill(ink).apply { style = Paint.Style.STROKE; strokeWidth = sw })
                val tf = num(800); val z = s * .68f
                text("P", box.centerX() - measure("P", z, tf) / 2, inkBase("P", box.top, s, z, tf), z, tf, ink, halo = false)
                if (words.isNotEmpty()) text(words, r.centerX() - measure(words, small, KO600) / 2, box.bottom + gap + small * .9f, small, KO600, ink.alpha(.86f), halo = false)
            }
        }
    }

    /** Head (+ memo) in [w] at [top], in a [lh]-tall line. */
    /** Returns true when the memo was drawn beside the head. */
    private fun headLine(l: Line, x: Float, top: Float, w: Float, z0: Float, zKo: Float, memoZ: Float, withMemo: Boolean): Boolean {
        val (s, latin) = headA(l)
        val tf = if (latin) num(700) else KO800
        val z = fitZ(s, if (latin) z0 else zKo, tf, w, .7f)
        val base = midBase(top, z0 * 1.2f, z, tf)
        val hw = text(clip(s, z, tf, w), x, base, z, tf, if (l.st == St.NONE) t.mu else t.fg)
        val m = if (withMemo) memoAfterHead(l) else ""
        val mw = w - hw - 8f
        if (m.isEmpty() || mw < 30f) return false
        text(clip(m, memoZ, KO500, mw), x + hw + 8f, base, memoZ, KO500, t.mu)
        return true
    }

    private fun metaA(l: Line, more: Int, narrow: Boolean): List<String> {
        val nm = nameMore(l, more); val chip = chipOf(l) != null
        return if (narrow) when (l.st) {
            St.NONE -> listOf(l.car.name)
            St.GONE -> listOf("${l.who} 출발".trim(), "출발")
            St.LEFT -> listOf(l.car.name)
            else -> if (chip) emptyList() else listOf(l.time)
        } else when (l.st) {
            St.NONE -> listOf("$nm · $HINT", nm, l.car.name)
            St.GONE -> listOf("$nm · ${l.who} 출발", nm, l.car.name)
            St.LEFT -> listOf(nm, l.car.name)
            else -> if (chip) listOf(nm, l.car.name) else listOf("$nm · ${l.who} ${l.time}", "$nm · ${l.time}", nm, l.car.name)
        }
    }

    private fun tile(cl: Cell) {
        val r = cl.r; val rh = r.height(); val w = r.width(); val l = cl.l
        val narrow = w < NARROW
        if (rh >= BIG && !narrow) { tileBig(cl); return }
        if (rh >= TALL_NARROW && narrow) { tileTallNarrow(cl); return }
        val k = kSmall(rh); val kh = (rh / 66f).coerceIn(.8f, 1.3f)
        if (narrow) {
            val slabW = (w * .3f).coerceIn(34f, 56f)
            slab(cl, RectF(r.left, r.top, r.left + slabW, r.bottom), false)
            val x0 = r.left + slabW + 8f
            if (rh >= STACK) {   // 2x1: head on top, time left of the mic at the bottom
                cl.mic = cornerMic(cl, MIC_MIN, 8f)
                val top = r.top + max(9f, cl.pt)
                val zh = 18f * kh
                headLine(l, x0, top, r.right - max(9f, cl.cin) - x0, zh, zh * .95f, 0f, false)
                val mz = 11.5f * k
                meta(l, x0, cl.mic.centerY() - mz * .65f, cl.mic.left - 6f - x0, mz, metaA(l, cl.more, true))
            } else {
                cl.mic = sideMic(cl, MIC_MIN)
                val bw = cl.mic.left - 6f - x0
                val zh = 16f * kh; val mz = 11f * k
                val bh = zh * 1.2f + 2f + mz * 1.3f
                val top = r.centerY() - bh / 2
                headLine(l, x0, top, bw, zh, zh, 0f, false)
                meta(l, x0, top + zh * 1.2f + 2f, bw, mz, metaA(l, cl.more, true))
            }
            return
        }
        val slabW = min(rh * 1.15f, w * .26f).coerceIn(50f, 110f)
        slab(cl, RectF(r.left, r.top, r.left + slabW, r.bottom), false)
        cl.mic = sideMic(cl, (rh * .56f).coerceIn(MIC_MIN, 56f))
        val x0 = r.left + slabW + 12f
        val bw = cl.mic.left - 8f - x0
        val zh = 22f * kh; val mz = 12f * k
        val bh = zh * 1.2f + 3f + mz * 1.3f
        val top = r.centerY() - bh / 2
        val beside = headLine(l, x0, top, bw, zh, zh * .96f, 13f * k, true)
        val m = memoAfterHead(l)
        // a long zone leaves no room beside it: the memo moves to the small line, after the time
        val cands = if (beside || m.isEmpty() || chipOf(l) != null) metaA(l, cl.more, false) else listOf("${nameMore(l, cl.more)} · ${l.time} · $m", "${l.time} · $m")
        meta(l, x0, top + zh * 1.2f + 3f, bw, mz, cands)
    }

    /** One car on a 4x2: a tall tile on the left; name, head, memo and who/when beside it; mic bottom-right. */
    private fun tileBig(cl: Cell) {
        val r = cl.r; val rh = r.height(); val w = r.width(); val l = cl.l
        val kb = (rh / 150f).coerceIn(.8f, 1.5f); val k = textScale * kb.coerceIn(.9f, 1.25f)
        val slabW = min(w * .38f, rh * .83f).coerceAtMost(200f)
        slab(cl, RectF(r.left, r.top, r.left + slabW, r.bottom), true)
        cl.mic = cornerMic(cl, (rh * .37f).coerceIn(MIC_MIN, 64f), 12f)
        val x0 = r.left + slabW + 16f; val right = r.right - max(14f, cl.cin)
        val top = r.top + max(14f, cl.pt); val bottom = r.bottom - max(12f, cl.pb)
        val tz = 14f * k
        meta(l, x0, top, right - x0, tz, listOf(nameMore(l, cl.more), l.car.name), t.fg, KO600, chip = null)
        var y = top + tz * 1.3f + 6f * kb
        val (s, latin) = headA(l)
        val tf = if (latin) num(700) else KO800
        val z0 = (if (latin) 40f else 32f) * kb
        val lh = z0 * 1.2f
        val z = fitZ(s, z0, tf, room(cl, x0, right, y, y + lh), .55f)
        text(clip(s, z, tf, room(cl, x0, right, y, y + lh)), x0, midBase(y, lh, z, tf), z, tf, if (l.st == St.NONE) t.mu else t.fg)
        y += lh + 2f
        val mz = 13f * k
        val botTop = bottom - mz * 1.3f
        val m = memoAfterHead(l)
        val memoZ = 15f * k
        if (m.isNotEmpty() && y + memoZ * 1.3f <= botTop - 2f) {
            val mw = room(cl, x0, right, y, y + memoZ * 1.3f)
            text(clip(m, memoZ, KO500, mw), x0, midBase(y, memoZ * 1.3f, memoZ, KO500), memoZ, KO500, t.mu)
        }
        val bot = when (l.st) {
            St.NONE -> listOf(HINT); St.GONE -> listOf("${l.who} 출발".trim(), "출발"); St.LEFT -> emptyList()
            else -> listOf("${l.who} ${l.time}".trim(), l.time)
        }
        meta(l, x0, botTop, cl.mic.left - 8f - x0, mz, bot, bar = false)
    }

    /** One car on a tall narrow cell (2x2): the tile across the top, name / head / when + mic under it. */
    private fun tileTallNarrow(cl: Cell) {
        val r = cl.r; val rh = r.height(); val l = cl.l
        val k = kSmall(rh)
        val tz = 12.5f * k
        // under the tile: name, head, then the mic row; the tile takes what is left, at most 42 %
        val below = 7f + tz * 1.3f + 2f + 24f * 1.2f + 4f + MIC_MIN + max(9f, cl.pb)
        val sh = min(rh * .42f, rh - below)
        slab(cl, RectF(r.left, r.top, r.right, r.top + sh), false)
        cl.mic = cornerMic(cl, MIC_MIN, 9f)
        val x0 = r.left + max(12f, cl.cin); val right = r.right - max(9f, cl.cin)
        var y = r.top + sh + 7f
        meta(l, x0, y, right - x0, tz, listOf(nameMore(l, cl.more), l.car.name), t.fg, KO600, chip = null)
        y += tz * 1.3f + 2f
        val (s, latin) = headA(l)
        val tf = if (latin) num(700) else KO800
        val z0 = if (latin) 24f else 21f
        val lh = z0 * 1.2f
        val hw = room(cl, x0, right, y, y + lh)
        val z = fitZ(s, z0, tf, hw, .7f)
        text(clip(s, z, tf, hw), x0, midBase(y, lh, z, tf), z, tf, if (l.st == St.NONE) t.mu else t.fg)
        val mz = 11.5f * k
        meta(l, x0, cl.mic.centerY() - mz * .65f, cl.mic.left - 6f - x0, mz, metaA(l, cl.more, true), bar = false)
    }

    // ---------- C: 한 문장 ----------

    /** (band text, plain text when there is no spot, Latin zone after the band). */
    private fun sayOf(l: Line): Triple<String, String, String> = when {
        !shown(l) -> Triple("", stateWords(l), "")
        l.fw.isNotEmpty() -> Triple(l.fw, "", l.s)
        else -> Triple(l.f, "", "")   // the zone/number, or the memo raised to the big spot
    }

    /** The say line: the band (or the plain state words) at [z], then the Latin zone when [withLat] and it fits. */
    private fun say(l: Line, x: Float, top: Float, w: Float, z0: Float, withLat: Boolean) {
        val (band, plain, lat) = sayOf(l)
        val lh = z0 * 1.3f
        if (band.isEmpty()) {
            val z = fitZ(plain, z0, KO800, w, .7f)
            text(clip(plain, z, KO800, w), x, midBase(top, lh, z, KO800), z, KO800, if (l.st == St.NONE) t.mu else t.fg, -.02f)
            return
        }
        val pad = z0 * .3f
        val z = fitZ(band, z0, KO800, w - 2 * pad, .62f, -.02f)
        val s = clip(band, z, KO800, w - 2 * pad, -.02f)
        if (s.isEmpty()) return
        val bw = measure(s, z, KO800, -.02f) + 2 * pad
        setText(z, KO800); val fm = p.fontMetrics
        val base = midBase(top, lh, z, KO800)
        val br = RectF(x, base + fm.ascent * .9f - 1f, x + bw, base + fm.descent * .75f + 1f)
        c.drawRoundRect(br, z * .36f, z * .36f, fill(t.acc))
        text(s, x + pad, base, z, KO800, t.on, -.02f, halo = false)
        val lw = w - bw - z0 * .32f
        if (withLat && lat.isNotEmpty() && lw > 24f) {
            val tf = num(700)
            val lz = fitZ(lat, z0, tf, lw, .75f)
            text(clip(lat, lz, tf, lw), x + bw + z0 * .32f, base, lz, tf, t.fg)
        }
    }

    private fun sentence(cl: Cell) {
        val r = cl.r; val rh = r.height(); val w = r.width(); val l = cl.l
        if (rh >= BIG) { sentenceBig(cl); return }
        val k = kSmall(rh); val kh = (rh / 66f).coerceIn(.8f, 1.3f)
        val nm = nameMore(l, cl.more); val chip = chipOf(l) != null
        if (w < NARROW) {
            val x0 = r.left + max(10f, cl.cin)
            val narrowMeta = when (l.st) {
                St.NONE -> listOf(l.car.name); St.GONE -> listOf("${l.who} 출발".trim(), "출발"); St.LEFT -> listOf(l.car.name)
                else -> if (chip) emptyList() else listOfNotNull(if (l.s.isNotEmpty() && l.fw.isNotEmpty()) "${l.s} · ${l.time}" else null, l.time)
            }
            if (rh >= STACK) {
                cl.mic = cornerMic(cl, MIC_MIN, 8f)
                val z = 19f * kh
                say(l, x0, r.top + max(9f, cl.pt), r.right - max(9f, cl.cin) - x0, z, false)
                val mz = 11.5f * k
                meta(l, x0, cl.mic.centerY() - mz * .65f, cl.mic.left - 6f - x0, mz, narrowMeta)
            } else {
                cl.mic = sideMic(cl, MIC_MIN)
                val bw = cl.mic.left - 6f - x0
                val z = 18f * kh; val mz = 11.5f * k
                val bh = z * 1.3f + 2f + mz * 1.3f
                val top = r.centerY() - bh / 2
                say(l, x0, top, bw, z, false)
                meta(l, x0, top + z * 1.3f + 2f, bw, mz, narrowMeta)
            }
            return
        }
        cl.mic = sideMic(cl, (rh * .56f).coerceIn(MIC_MIN, 56f))
        val x0 = r.left + max(14f, cl.cin)
        val bw = cl.mic.left - 8f - x0
        val z = 22f * kh; val mz = 12f * k
        val bh = z * 1.3f + 4f + mz * 1.3f
        val top = r.centerY() - bh / 2
        say(l, x0, top, bw, z, true)
        val memo = if (shown(l) && l.memo.isNotEmpty()) " · ${l.memo}" else ""
        val cands = when (l.st) {
            St.NONE -> listOf("$nm · $HINT", nm, l.car.name)
            St.GONE -> listOf("$nm · ${l.who} 출발", nm, l.car.name)
            St.LEFT -> listOf(nm, l.car.name)
            else -> if (chip) listOf("$nm$memo", nm, l.car.name)
            else if (memo.isNotEmpty()) listOf("$nm · ${l.who} ${l.time}$memo", "$nm · ${l.time}$memo", "${l.time}$memo")   // keep the memo, drop the name first
            else listOf("$nm · ${l.who} ${l.time}", "$nm · ${l.time}", nm, l.car.name)
        }
        meta(l, x0, top + z * 1.3f + 4f, bw, mz, cands)
    }

    /** One car on a 4x2: "펠리는 지금" / the floor in words on a band / zone + memo / "동찬이 13:37에 댔어요", mic bottom-right. */
    private fun sentenceBig(cl: Cell) {
        val r = cl.r; val rh = r.height(); val l = cl.l
        val kb = (rh / 150f).coerceIn(.8f, 1.5f); val k = textScale * kb.coerceIn(.9f, 1.25f)
        val narrow = r.width() < NARROW
        cl.mic = cornerMic(cl, (rh * .37f).coerceIn(MIC_MIN, if (narrow) 52f else 64f), 12f)
        val x0 = r.left + max(16f, cl.cin); val right = r.right - max(14f, cl.cin)
        val top = r.top + max(13f, cl.pt); val bottom = r.bottom - max(12f, cl.pb)
        val tz = 14f * k
        val head = if (shown(l)) listOf("${josa(l.car.name, "은", "는")} 지금", l.car.name) else listOf(nameMore(l, cl.more), l.car.name)
        meta(l, x0, top, right - x0, tz, head, t.fg, KO600, chip = null)
        var y = top + tz * 1.3f + 5f * kb
        val (band, _, lat) = sayOf(l)
        val z0 = (if (band.isNotEmpty() && l.fw.isEmpty() || !shown(l)) 44f else 36f) * kb * (if (narrow) .62f else 1f)
        val sayH = z0 * 1.3f
        say(l, x0, y, room(cl, x0, right, y, y + sayH), z0, false)
        y += sayH + 4f
        val mz = 13f * k
        val botTop = bottom - mz * 1.3f
        val subZ = 21f * kb * (if (narrow) .8f else 1f)
        val memo = if (shown(l)) l.memo else ""
        if ((lat.isNotEmpty() || memo.isNotEmpty()) && y + subZ * 1.3f <= botTop - 2f) {
            val sw = room(cl, x0, right, y, y + subZ * 1.3f)
            val tf = num(700)
            val base = midBase(y, subZ * 1.3f, subZ, tf)
            val lw = if (lat.isEmpty()) 0f else text(clip(lat, subZ, tf, sw), x0, base, subZ, tf, t.fg)
            val mx = x0 + lw + (if (lw > 0) 8f else 0f)
            val memoZ = 15f * k
            if (memo.isNotEmpty() && x0 + sw - mx >= 30f) text(clip(memo, memoZ, KO500, x0 + sw - mx), mx, base, memoZ, KO500, t.mu)
        }
        val who = l.who.trim()
        val bot = when (l.st) {
            St.NONE -> listOf("마이크를 눌러 말로 남기기", HINT)
            St.GONE -> listOf("${who} 출발".trim(), "출발")
            St.LEFT -> emptyList()
            else -> listOfNotNull(if (who.isEmpty()) null else "${josa(who, "이", "가")} ${l.time}에 댔어요", "${l.time}에 댔어요", l.time)
        }
        meta(l, x0, botTop, cl.mic.left - 8f - x0, mz, bot, bar = false)
    }
}
