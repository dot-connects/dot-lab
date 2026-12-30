package kr.dot.sb.ui.clock

import kr.dot.sb.R
import androidx.compose.ui.res.stringResource
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.text.TextPaint
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kr.dot.sb.model.ClockStyle
import kr.dot.sb.model.FaceId
import kr.dot.sb.ui.theme.BURN_IN_BLEED
import kr.dot.sb.ui.theme.Contrast
import kr.dot.sb.ui.theme.Hsl
import kr.dot.sb.ui.theme.Ink
import kr.dot.sb.ui.theme.ThemeTokens
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/*
 * 11-30 faces (mockups/homeview-faces.src.html, operator-approved): each paints its own coloured dial with a soft
 * light and paper grain, an ink derived from the dial and one accent. Mockup units: 1 = 1 % of a 200 x 90 frame's
 * height / 0.9 (the SVG viewBox), scaled to the box. Night: the dial fades to the night page, every ink to the night
 * ink (same layout). 배경 없애기 draws the same face in the theme ink on the card plate / page.
 */

/** Dial and accent of the 11-30 faces: `ClockStyle.faceColor` / `accentColor`, null = the mockup's. */
object Home {
    val FACES = setOf(FaceId.MODULAR, FaceId.FADE, FaceId.BIG_ANALOG)

    internal fun hsl(h: Float, s: Float, l: Float): Long = Color.hsl((h % 360f + 360f) % 360f, s, l).toArgb().toLong() and 0xFFFFFFFFL

    fun dial(face: FaceId, s: ClockStyle): Long = s.faceColor ?: when (face) {
        FaceId.MODULAR -> hsl(78f, 0.30f, 0.34f) // .mod (--h 78), a hair lighter than the mockup's 31 % so its dark ink reads at 3:1
        FaceId.FADE -> 0xFFC3BCB1 // .fade, the middle stop of its warm grey light
        else -> hsl(208f, 0.66f, 0.46f) // 큰 숫자 아날로그 (.ana, --h 208): the middle stop of its dial
    }

    fun accent(face: FaceId, s: ClockStyle): Long = s.accentColor ?: when (face) {
        FaceId.MODULAR -> hsl(Hsl.toHsl(Color(dial(face, s)))[0] - 10f, 0.85f, 0.70f)
        FaceId.FADE -> 0xFFD9601D
        else -> 0xFFFFB347 // 큰 숫자 아날로그: the amber second hand
    }

    /** Text and numerals on [dial]: a near-black tint of its hue (the mockup's ink) while that reads at 3:1, else a soft white. */
    fun ink(dial: Long): Long {
        val (h, s, _) = Hsl.toHsl(Color(dial))
        val dark = hsl(h, min(s, 0.6f), 0.09f)
        return if (Contrast.ratio(Color(dark), Color(dial)) >= 3f) dark else SOFT_WHITE
    }

    /** 색 조합 바꾸기: [swatch]'s hue as [face]'s dial, at the saturation and lightness of the mockup's own dial. */
    fun shuffled(face: FaceId, swatch: Long): Long {
        val (h, s, _) = Hsl.toHsl(Color(swatch))
        // a grey swatch stays grey
        val k = if (s < 0.1f) 0f else 1f
        return when (face) {
            FaceId.MODULAR -> hsl(h, 0.30f * k, 0.45f)
            FaceId.FADE -> hsl(h, 0.14f * k, 0.72f)
            else -> hsl(h, 0.65f * k, 0.50f)
        }
    }

    internal const val SOFT_WHITE = 0xFFF3F6FA
}

private val NIGHT_INK = ThemeTokens.NIGHT_INK

/** Colours of one Home face after 배경 없애기 and night mapping; [paint] = how much of the dial shows (0 = none). */
private class HomePal(val dial: Color, val ink: Color, val acc: Color, val paint: Float, val clear: Boolean, val night: Float) {
    /** [day] drawn over the dial, in the night ink at night. */
    fun on(day: Long, nightTo: Color = NIGHT_INK): Color = lerp(Color(day), nightTo, night)
    val shadow: Float get() = if (clear) 0f else 1f - night
}

private fun homePal(face: FaceId, style: ClockStyle, ink: Ink): HomePal {
    val n = ink.night
    val dial = Color(Home.dial(face, style))
    val clear = style.clearBg
    // an accent that would vanish on the dial (a pale dial under the default light accent) moves until it reads
    val acc = Color(Home.accent(face, style)).let { a -> if (clear || Contrast.ratio(a, dial) >= 2f) a else Contrast.fit(a, listOf(dial), light = dial.luminance() > 0.4f) }
    return HomePal(
        dial = dial,
        ink = if (clear) ink.ink else lerp(Color(Home.ink(Home.dial(face, style))), NIGHT_INK, n),
        acc = if (clear) ink.accent(acc) else lerp(acc, NIGHT_INK, n),
        paint = if (clear) 0f else 1f - n, clear = clear, night = n,
    )
}

private fun Color.a(alpha: Float) = copy(alpha = this.alpha * alpha).toArgb()

/** Paper grain (mockup `.grain`): one small grey-noise tile, made once, overlaid at a few percent. */
private val GRAIN: Bitmap by lazy {
    val n = 96
    val rnd = Random(11)
    Bitmap.createBitmap(IntArray(n * n) { val v = 64 + rnd.nextInt(128); (0xFF shl 24) or (v shl 16) or (v shl 8) or v }, n, n, Bitmap.Config.ARGB_8888)
}

/**
 * The dial over the whole box plus [bleed] on every side (a clock card: to the card edge, clipped by the card; full
 * screen: the burn-in overscan): a radial light from ([lx], [ly]) of the box, [up] lighter there and [down] darker at
 * the far corner, then the grain. [r] > 0 = a rounded plate (a slot drawn without a card).
 */
private fun CacheDrawScope.homeBg(p: HomePal, bleed: Float, r: Float, lx: Float, ly: Float, up: Float, down: Float): Canvas.() -> Unit {
    if (p.paint <= 0f) return {}
    val w = size.width + 2 * bleed; val h = size.height + 2 * bleed
    val cx = lx * w; val cy = ly * h
    val far = max(hypot(cx, cy), max(hypot(w - cx, cy), max(hypot(cx, h - cy), hypot(w - cx, h - cy))))
    val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
            cx, cy, far, intArrayOf(Hsl.shift(p.dial, up).a(p.paint), p.dial.a(p.paint), Hsl.shift(p.dial, -down).a(p.paint)),
            floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP,
        )
    }
    val grain = Paint().apply {
        shader = BitmapShader(GRAIN, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT).apply { setLocalMatrix(Matrix().apply { setScale(density * 0.75f, density * 0.75f) }) }
        blendMode = BlendMode.OVERLAY
        alpha = (0.13f * 255 * p.paint).toInt()
    }
    return {
        save(); translate(-bleed, -bleed)
        if (r > 0f) { drawRoundRect(0f, 0f, w, h, r, r, fill); drawRoundRect(0f, 0f, w, h, r, r, grain) }
        else { drawRect(0f, 0f, w, h, fill); drawRect(0f, 0f, w, h, grain) }
        restore()
    }
}

/** Bleed and plate radius of an own-background face (as 색 블록 / 파스텔). */
private fun CacheDrawScope.bleedOf(inSlot: Boolean, slotBleed: Dp): Pair<Float, Float> {
    val bleed = if (inSlot) slotBleed.toPx() else BURN_IN_BLEED.toPx()
    return bleed to if (inSlot && bleed == 0f) max(0.05f * min(size.width, size.height), 12.dp.toPx()) else 0f
}

/** A watch hand (mockup `hand`): a thin stem from the centre, then a round bar from [stem] to [len]. */
private fun Canvas.hand(cx: Float, cy: Float, deg: Float, stem: Float, stemW: Float, len: Float, w: Float, p: Paint) {
    val a = Math.toRadians(deg.toDouble()); val sx = sin(a).toFloat(); val sy = -cos(a).toFloat()
    p.strokeWidth = stemW; drawLine(cx, cy, cx + sx * stem, cy + sy * stem, p)
    p.strokeWidth = w; drawLine(cx + sx * stem, cy + sy * stem, cx + sx * len, cy + sy * len, p)
}

private fun handPaint(color: Int, u: Float, shadow: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    this.color = color; strokeCap = Paint.Cap.ROUND
    // mockup feDropShadow dx .5 dy 1 blur .7, 32 % black
    if (shadow > 0f) setShadowLayer(1.4f * u, 0.5f * u, u, ((0.32f * shadow * 255).toInt() shl 24))
}

/* ------------------------------------------------------------------ 큰 숫자 아날로그 */

/** Where the numeral cluster sits and which of the two bottom texts fit ([split] = one in each corner, else the date centred). */
private class BigGeo(val cx: Float, val cy: Float, val u: Float, val label: Float, val base: Float, val time: Boolean, val date: Boolean, val split: Boolean, val m: Float)

/**
 * 큰 숫자 아날로그 (mockup `.ana`): 12 · 3 · 6 · 9 in Nunito 800, far bigger than a dial would hold, spread over the
 * wide frame (cap 35 u, a cluster 141 x 79 u, all of it inside the box with a margin), thin white hands with an inlay and a
 * shadow passing over them, an amber second hand; "12:10:37" bottom-left and "12월 2일 수" bottom-right. The texts stay
 * only where they clear the numerals: each in its corner beside the 6, or (upright boxes) on a row under the cluster,
 * the running time dropped first, then the date. Tokens per ground and night: [anaTok].
 */
@Composable
internal fun BigAnalogFace(style: ClockStyle, d: FaceData, ink: Ink, inSlot: Boolean, modifier: Modifier, slotBleed: Dp = 0.dp) {
    val pal = homePal(FaceId.BIG_ANALOG, style, ink)
    val tk = anaTok(style, ink)
    val tf = rememberClockTypeface(kr.dot.sb.model.FontId.ROUNDED, 800)
    val num = remember(tf) { uiPaint(tf, 800).apply { letterSpacing = -0.03f } }
    val tm = remember(tf) { uiPaint(tf, 700).apply { fontFeatureSettings = "tnum" } }
    val ui = rememberUi(600)
    val second = rememberSecond()
    val dateText = d.dateShort

    fun CacheDrawScope.geo(): BigGeo {
        val w = size.width; val h = size.height; val s = min(w, h)
        val m = if (inSlot && slotBleed > 0.dp) 0f else 0.055f * s
        val label = max(16.dp.toPx(), 0.056f * s)
        ui.textSize = label; tm.textSize = label
        val tw = tm.measureText("00:00:00"); val dw = ui.measureText(dateText)
        val cap = ui.capRatio() * label
        val base = h - m - 0.01f * s; val rowTop = base - cap
        val gap = 0.6f * label
        val u0 = min(h / 90f, (w - 2 * m) / 141f)
        val cy0 = h / 2 - 1.1f * u0
        // beside the 6: under the 9 / 3 and clear of the 6's half width
        val room = w / 2 - 15.5f * u0 - gap - m
        if (rowTop >= cy0 + 18.5f * u0 + gap && dw <= room) return BigGeo(w / 2, cy0, u0, label, base, tw <= room, true, true, m)
        // a row under the cluster, while the cluster keeps most of its size
        val top = if (inSlot && slotBleed > 0.dp) 0f else 0.6f * m
        val u1 = min((rowTop - gap - top) / 78.8f, (w - 2 * m) / 141f)
        if (u1 >= 0.72f * u0 && dw <= w - 2 * m) {
            val cy = top + (rowTop - gap - top - 78.8f * u1) / 2 + 38.3f * u1
            val both = tw + dw + 2 * gap <= w - 2 * m
            return BigGeo(w / 2, cy, u1, label, base, both, true, both, m)
        }
        return BigGeo(w / 2, cy0, u0, label, base, false, false, false, m)
    }

    Box(modifier) {
        FaceCanvas(Modifier) {
            val w = size.width
            val (bleed, r) = bleedOf(inSlot, slotBleed)
            val bg = homeBg(pal, bleed, r, 0.5f, 0.08f, 0.13f, 0.07f)
            val g = geo()
            val u = g.u
            num.textSize = 50f * u
            val numCap = num.capRatio() * num.textSize
            val hands = handPaint(tk.hand, u, pal.shadow)
            val hr = d.now.hour % 12 + d.now.minute / 60f; val mn = d.now.minute.toFloat()
            return@FaceCanvas {
                bg()
                fun big(t: String, x: Float, base: Float) {
                    // vertical tone-on-tone gradient over the glyph's height (mockup `#aNum`)
                    num.shader = LinearGradient(0f, g.cy + base * u - numCap, 0f, g.cy + base * u, tk.n1, tk.n2, Shader.TileMode.CLAMP)
                    drawText(t, g.cx + x * u - num.measureText(t) / 2, g.cy + base * u, num)
                }
                big("12", -1f, -3f); big("9", -55f, 18.5f); big("3", 55f, 18.5f); big("6", 0f, 40.5f)
                handInlay(g.cx, g.cy, hr * 30f, 5f * u, 1f * u, 23f * u, 3.2f * u, hands, tk.inl)
                handInlay(g.cx, g.cy, mn * 6f, 5f * u, 1f * u, 36f * u, 3.2f * u, hands, tk.inl)
                hands.color = tk.hand; drawCircle(g.cx, g.cy, 2f * u, hands)
                if (g.date) {
                    ui.textSize = g.label; ui.color = tk.date
                    if (pal.shadow > 0f && !pal.clear) ui.setShadowLayer(0.012f * size.height, 0f, 0.003f * size.height, 0x73000000)
                    val dw = ui.measureText(dateText)
                    drawText(dateText, if (g.split) w - g.m - dw else (w - dw) / 2, g.base, ui)
                    ui.clearShadowLayer()
                }
            }
        }
        // the second hand, the hub and the running time: the only things redrawn each second
        FaceCanvas(Modifier.fillMaxSize().graphicsLayer()) {
            val g = geo()
            val u = g.u
            val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tk.acc; strokeWidth = max(0.5f * u, 1.dp.toPx()); strokeCap = Paint.Cap.ROUND }
            if (pal.shadow > 0f) sp.setShadowLayer(1.4f * u, 0.5f * u, u, (0.32f * pal.shadow * 255).toInt() shl 24)
            val hub = Paint(Paint.ANTI_ALIAS_FLAG)
            return@FaceCanvas {
                val sec = second.intValue
                val a = sec * Math.PI.toFloat() / 30f
                val sx = sin(a); val sy = -cos(a)
                drawLine(g.cx - sx * 8.5f * u, g.cy - sy * 8.5f * u, g.cx + sx * 40f * u, g.cy + sy * 40f * u, sp)
                sp.strokeWidth = max(0.5f * u, 1.dp.toPx()) * 2.6f
                drawLine(g.cx - sx * 8.5f * u, g.cy - sy * 8.5f * u, g.cx - sx * 4.25f * u, g.cy - sy * 4.25f * u, sp)
                hub.color = tk.acc; drawCircle(g.cx, g.cy, 1.2f * u, hub)
                hub.color = tk.cap; drawCircle(g.cx, g.cy, 0.4f * u, hub)
                if (g.time) {
                    tm.textSize = g.label; tm.color = tk.time
                    if (pal.shadow > 0f && !pal.clear) tm.setShadowLayer(0.012f * size.height, 0f, 0.003f * size.height, 0x73000000)
                    drawText("${d.h}:${d.m}:${sec.toString().padStart(2, '0')}", g.m, g.base, tm)
                    tm.clearShadowLayer()
                }
            }
        }
    }
}

/** Mockup `.ana` colour tokens after the ground (own / dark board / paper) and night mapping. */
private class AnaTok(val n1: Int, val n2: Int, val hand: Int, val inl: Int, val acc: Int, val cap: Int, val time: Int, val date: Int)

private fun anaTok(style: ClockStyle, ink: Ink): AnaTok {
    val g = homeGround(style, ink)
    val h = Hsl.toHsl(Color(Home.dial(FaceId.BIG_ANALOG, style)))[0]
    fun c(l: Long) = Color(l)
    fun hs(s: Float, l: Float) = Color(Home.hsl(h, s, l))
    fun pick(own: Color, dark: Color, paper: Color, night: Long): Color = lerp(when (g) { Ground.OWN -> own; Ground.DARK -> dark; Ground.PAPER -> paper }, c(night), ink.night)
    val white = c(0xFFF6F8FB)
    val text = pick(Color.White.copy(alpha = 0.94f), Color.White.copy(alpha = 0.94f), c(0xFF1B2238), NIGHT_RED)
    return AnaTok(
        n1 = pick(hs(0.70f, 0.30f), hs(0.62f, 0.58f), hs(0.52f, 0.52f), 0xFFA80000).toArgb(),
        n2 = pick(hs(0.74f, 0.22f), hs(0.62f, 0.46f), hs(0.56f, 0.40f), 0xFFA80000).toArgb(),
        hand = pick(white, white, c(0xFF1B2238), NIGHT_RED).toArgb(),
        inl = pick(c(0xFFCFD8E3), c(0xFF9AA4B2), c(0xFF6B7390), 0xFFA80000).toArgb(),
        acc = lerp(c(style.accentColor ?: 0xFFFFB347), c(NIGHT_RED), ink.night).toArgb(),
        cap = pick(c(0xFF5A3A12), c(0xFF5A3A12), c(0xFFFFFAF0), 0xFF000000).toArgb(),
        time = text.toArgb(),
        date = pick(Color.White.copy(alpha = 0.94f), Color.White.copy(alpha = 0.94f), c(0xFF1B2238), 0xFFA80000).toArgb(),
    )
}

/* ------------------------------------------------------------------ 흐려지는 숫자 */

/** Lower-arc numerals of 흐려지는 숫자 and how much of each shows (mockup `num`): 6 full, fading out towards 9 and 3. */
private val FADE_NUMS = listOf(9 to 0.1f, 8 to 0.4f, 7 to 0.78f, 6 to 1f, 5 to 0.78f, 4 to 0.4f, 3 to 0.1f)

/** How 흐려지는 숫자 places its date: beside the dial, on a line above it, or not at all. */
internal enum class FadeDate { SIDE, TOP, NONE }

/**
 * The dial radius [r] (= the minute hand; the arc is [k] x r wide, 1 r tall) and the date form for a box of [w] x [h]
 * (margins already taken off): the date keeps its place only while the dial keeps 78 % of the radius it would have
 * alone. [sideW] = the date block's width (weekday over the day), [topH] = the height of the one-line date.
 */
internal class FadeFit(val r: Float, val k: Float, val date: FadeDate) {
    companion object {
        /** Up: the second hand (1.12 r). Down: the numerals' far edge (1.2 r). Sideways at k = 1.35: 1.5 r. */
        const val TALL = 2.32f
        fun of(w: Float, h: Float, sideW: Float, topH: Float, gap: Float): FadeFit {
            val alone = min(h / TALL, w / 2 / 1.15f)
            fun k(r: Float, half: Float) = ((half - 0.19f * r) / r).coerceIn(1f, 1.35f)
            val side = min(h / TALL, (w - gap - sideW) / 3f)
            if (w >= 1.15f * h && side >= 0.78f * alone) return FadeFit(side, 1.35f, FadeDate.SIDE)
            val top = min((h - topH - gap) / TALL, w / 2 / 1.15f)
            if (top >= 0.78f * alone) return FadeFit(top, k(top, w / 2), FadeDate.TOP)
            return FadeFit(alone, k(alone, w / 2), FadeDate.NONE)
        }
    }
}

private class FadeGeo(val cx: Float, val cy: Float, val fit: FadeFit, val mx: Float, val top: Float, val wk: Float, val day: Float)

/**
 * 흐려지는 숫자 (mockup `.fade`): thick dark hands with an inlay over a warm grey dial whose only numerals are 9 ... 3,
 * upright and engraved (lit lip, shaded wall, floor) along the lower arc, fading to nothing at both ends; the weekday
 * (accent) over a light day number at the right. Narrower boxes put "월요일 9" on one line above the dial, right-aligned;
 * the date goes when it would cost the dial more than a fifth. Tokens per ground and night: [fadeTok].
 */
@Composable
internal fun FadeFace(style: ClockStyle, d: FaceData, ink: Ink, inSlot: Boolean, modifier: Modifier, slotBleed: Dp = 0.dp) {
    val pal = homePal(FaceId.FADE, style, ink)
    val tk = fadeTok(style, ink)
    val nunN = rememberClockTypeface(kr.dot.sb.model.FontId.ROUNDED, 700)
    val nunL = rememberClockTypeface(kr.dot.sb.model.FontId.ROUNDED, 300)
    val num = remember(nunN) { uiPaint(nunN, 700) }
    val dayP = remember(nunL) { uiPaint(nunL, 300).apply { letterSpacing = -0.02f } }
    val wkP = rememberUi(600)
    val second = rememberSecond()
    val weekday = d.weekdayLong; val day = d.day.toString()
    val handC = tk.hand

    fun CacheDrawScope.geo(): FadeGeo {
        val w = size.width; val h = size.height; val s = min(w, h)
        val mx = if (inSlot && slotBleed > 0.dp) 0f else 0.06f * w; val my = if (inSlot && slotBleed > 0.dp) 0f else 0.03f * s
        val wk = max(15.dp.toPx(), 0.056f * s); val dayF = max(26.dp.toPx(), 0.19f * s)
        wkP.textSize = wk; dayP.textSize = dayF
        val sideW = max(wkP.measureText(weekday), dayP.measureText("30"))
        val topH = dayP.capRatio() * dayF
        val fit = FadeFit.of(w - 2 * mx, h - 2 * my, sideW, topH, 0.6f * wk)
        val r = fit.r
        // the date line and the dial are one group, centred in the box
        val head = if (fit.date == FadeDate.TOP) topH + 0.6f * wk else 0f
        val top = my + (h - 2 * my - head - FadeFit.TALL * r) / 2
        val cy = top + head + 1.12f * r
        val cx = if (fit.date == FadeDate.SIDE) mx + (w - 2 * mx - sideW - 0.6f * wk) / 2 else w / 2
        return FadeGeo(cx, cy, fit, mx, top, wk, dayF)
    }

    Box(modifier) {
        FaceCanvas(Modifier) {
            val w = size.width; val h = size.height
            val (bleed, rad) = bleedOf(inSlot, slotBleed)
            val bg = homeBg(pal, bleed, rad, 0.42f, 0.3f, 0.06f, 0.07f)
            val g = geo()
            val r = g.fit.r; val u = r / 34f
            num.textSize = 13.5f * u
            val cap = num.capRatio() * num.textSize
            val hands = handPaint(handC, u, pal.shadow)
            val hr = d.now.hour % 12 + d.now.minute / 60f; val mn = d.now.minute.toFloat()
            return@FaceCanvas {
                bg()
                for ((i, o) in FADE_NUMS) {
                    val a = Math.toRadians(i * 30.0)
                    val x = g.cx + sin(a).toFloat() * r * g.fit.k; val y = g.cy - cos(a).toFloat() * r
                    val t = i.toString(); val tx = x - num.measureText(t) / 2; val ty = y + cap / 2
                    // three draws: lit lip (down-right), shaded wall (up-left), then the floor of the groove
                    num.color = tk.n1; num.alpha = (o * 0.8f * 255).toInt(); drawText(t, tx + 0.3f * u, ty + 0.36f * u, num)
                    num.color = tk.n2; num.alpha = (o * 0.8f * 255).toInt(); drawText(t, tx - 0.2f * u, ty - 0.24f * u, num)
                    num.color = tk.n3; num.alpha = (o * 255).toInt(); drawText(t, tx + 0.05f * u, ty + 0.07f * u, num)
                }
                handInlay(g.cx, g.cy, hr * 30f, 5.5f * u, 1f * u, 21f * u, 3.2f * u, hands, tk.inl)
                handInlay(g.cx, g.cy, mn * 6f, 5.5f * u, 1f * u, 33f * u, 3.2f * u, hands, tk.inl)
                hands.color = handC; drawCircle(g.cx, g.cy, 2f * u, hands)
                wkP.textSize = g.wk; wkP.color = tk.d1; dayP.textSize = g.day; dayP.color = tk.d2
                val right = w - g.mx
                when (g.fit.date) {
                    FadeDate.SIDE -> {
                        // weekday over the day, the pair centred on the box
                        val dayCap = dayP.capRatio() * g.day; val wkCap = wkP.capRatio() * g.wk
                        val top = (h - wkCap - 0.5f * g.wk - dayCap) / 2
                        drawText(weekday, right - wkP.measureText(weekday), top + wkCap, wkP)
                        drawText(day, right - dayP.measureText(day), top + wkCap + 0.5f * g.wk + dayCap, dayP)
                    }
                    FadeDate.TOP -> {
                        val base = g.top + dayP.capRatio() * g.day
                        val dw = dayP.measureText(day)
                        drawText(day, right - dw, base, dayP)
                        drawText(weekday, right - dw - 0.35f * g.wk - wkP.measureText(weekday), base, wkP)
                    }
                    FadeDate.NONE -> {}
                }
            }
        }
        FaceCanvas(Modifier.fillMaxSize().graphicsLayer()) {
            val g = geo()
            val u = g.fit.r / 34f
            val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tk.acc; strokeWidth = max(0.5f * u, 1.dp.toPx()); strokeCap = Paint.Cap.ROUND }
            if (pal.shadow > 0f) sp.setShadowLayer(1.4f * u, 0.5f * u, u, (0.32f * pal.shadow * 255).toInt() shl 24)
            val hub = Paint(Paint.ANTI_ALIAS_FLAG)
            return@FaceCanvas {
                val a = second.intValue * Math.PI.toFloat() / 30f
                val sx = sin(a); val sy = -cos(a)
                drawLine(g.cx - sx * 8.5f * u, g.cy - sy * 8.5f * u, g.cx + sx * 38f * u, g.cy + sy * 38f * u, sp)
                sp.strokeWidth = max(0.5f * u, 1.dp.toPx()) * 2.6f
                drawLine(g.cx - sx * 8.5f * u, g.cy - sy * 8.5f * u, g.cx - sx * 4.25f * u, g.cy - sy * 4.25f * u, sp)
                hub.color = tk.acc; drawCircle(g.cx, g.cy, 1.25f * u, hub)
                hub.color = tk.n2; drawCircle(g.cx, g.cy, 0.42f * u, hub)
            }
        }
    }
}

/** Mockup `.fade` colour tokens after the ground (own / dark board / paper) and night mapping. */
private class FadeTok(val n1: Int, val n2: Int, val n3: Int, val hand: Int, val inl: Int, val acc: Int, val d1: Int, val d2: Int)

private fun fadeTok(style: ClockStyle, ink: Ink): FadeTok {
    val g = homeGround(style, ink)
    val accL = Home.accent(FaceId.FADE, style)
    val h = Hsl.toHsl(Color(accL))[0]
    fun c(l: Long) = Color(l)
    fun hs(s: Float, l: Float) = Color(Home.hsl(h, s, l))
    fun pick(own: Color, dark: Color, paper: Color, night: Long): Color = lerp(when (g) { Ground.OWN -> own; Ground.DARK -> dark; Ground.PAPER -> paper }, c(night), ink.night)
    // a chosen accent is used as picked (nudged to read on the board when the dial is off)
    val acc = if (g == Ground.OWN || style.accentColor == null) c(accL) else ink.accent(c(accL))
    return FadeTok(
        n1 = pick(c(0xFFFFFAF0), c(0xFF3C3C42), c(0xFFFFFAF0), 0xFF3A0000).toArgb(),
        n2 = pick(c(0xFF51483F), c(0xFF000000), c(0xFF51483F), 0xFF000000).toArgb(),
        n3 = pick(c(0xFFB0A89C), c(0xFFD6D2CA), c(0xFFB0A89C), 0xFFA80000).toArgb(),
        hand = pick(c(0xFF2E241E), c(0xFFEFEAE2), c(0xFF1B2238), NIGHT_RED).toArgb(),
        inl = pick(c(0xFF6B5A4E), c(0xFF8A8178), c(0xFF5A6282), 0xFFA80000).toArgb(),
        acc = lerp(acc, c(NIGHT_RED), ink.night).toArgb(),
        d1 = pick(hs(0.78f, 0.40f), hs(0.82f, 0.62f), hs(0.75f, 0.40f), 0xFFA80000).toArgb(),
        d2 = pick(c(0xFF4C443D), c(0xFFD6D2CA), c(0xFF1B2238), NIGHT_RED).toArgb(),
    )
}

/* ------------------------------------------------------------------ 모듈 */

/** The four modules of 모듈, in the order they are given up as the box shrinks (the dial never goes). */
internal enum class Mod { MONTH, WEATHER, DATE, DIAL }

/** One module's box inside the face; [centre] = a date under the dial (centred, one line when short). */
internal class ModBox(val mod: Mod, val l: Float, val t: Float, val r: Float, val b: Float, val centre: Boolean = false) {
    val w: Float get() = r - l
    val h: Float get() = b - t
}

/** Where each module of 모듈 sits in a box of [boxes]' size, and the hairlines between them (x1, y1, x2, y2). */
internal class ModForm(val boxes: List<ModBox>, val rules: List<FloatArray>) {
    operator fun get(m: Mod): ModBox? = boxes.firstOrNull { it.mod == m }

    companion object {
        /** The month needs a 20 dp column and a 19 dp row (13 dp digits) for its header and [weeks] rows. */
        private fun monthFits(w: Float, h: Float, weeks: Int, dp: Float) = w / 7 >= 20 * dp && h / (weeks + 1) >= 19 * dp

        /**
         * The layout for a [w] x [h] px box (margins taken off). All four modules while the month's digits fit
         * (mockup `.mod`: date over month | dial over weather; upright: date | dial, month, weather), then without the
         * month (date over weather | dial; squarer: date | dial over weather), then date and dial, then the dial with
         * a date line, then the dial alone. No weather data = the same forms without that module.
         */
        fun of(w: Float, h: Float, dp: Float, weather: Boolean, weeks: Int): ModForm {
            val g = 0.05f * min(w, h)
            val wide = w >= 1.25f * h
            fun rule(x1: Float, y1: Float, x2: Float, y2: Float) = floatArrayOf(x1, y1, x2, y2)
            if (wide && h >= 240 * dp && w >= 440 * dp && monthFits(0.37f * w, 0.5f * h, weeks, dp)) {
                // mockup: date + month | weather | a big dial on the right, vertically centred
                val lw = 0.36f * w; val rx = 0.44f * w
                val d = if (weather) min(0.9f * h, 0.35f * w) else min(h, w - rx)
                val wx0 = 0.4136f * w
                return ModForm(
                    listOfNotNull(
                        ModBox(Mod.DATE, 0f, 0f, lw, 0.44f * h), ModBox(Mod.MONTH, 0f, 0.5f * h, lw, h),
                        if (weather) ModBox(Mod.DIAL, w - d, (h - d) / 2, w, (h + d) / 2) else ModBox(Mod.DIAL, rx + (w - rx - d) / 2, (h - d) / 2, rx + (w - rx + d) / 2, (h + d) / 2),
                        if (weather) ModBox(Mod.WEATHER, wx0, 0f, min(wx0 + 0.215f * w, w - d - g), h) else null,
                    ),
                    listOf(rule(0.3705f * w, 0f, 0.3705f * w, h)),
                )
            }
            if (h >= 1.15f * w && w >= 280 * dp && h >= 520 * dp) {
                val a = 0.27f * h
                val d = min(a, 0.44f * w)
                val mb = if (weather) 0.7f * h else min(h, a + g + 0.5f * h)
                return ModForm(
                    listOfNotNull(
                        ModBox(Mod.DATE, 0f, (a - d) / 2, w - d - g, (a + d) / 2), ModBox(Mod.DIAL, w - d, (a - d) / 2, w, (a + d) / 2),
                        ModBox(Mod.MONTH, 0f, a + g, w, mb),
                        if (weather) ModBox(Mod.WEATHER, 0f, mb + g, w, h) else null,
                    ),
                    listOfNotNull(rule(0f, a + g / 2, w, a + g / 2), if (weather) rule(0f, mb + g / 2, w, mb + g / 2) else null),
                )
            }
            if (weather && wide && h >= 170 * dp && w >= 330 * dp) {
                val d = min(h, 0.45f * w)
                val lw = w - d - g
                return ModForm(
                    listOf(ModBox(Mod.DATE, 0f, 0f, lw, 0.56f * h), ModBox(Mod.WEATHER, 0f, 0.62f * h, lw, h), ModBox(Mod.DIAL, w - d, (h - d) / 2, w, (h + d) / 2)),
                    emptyList(),
                )
            }
            if (weather && !wide && w >= 230 * dp && h >= 230 * dp) {
                val d = min(0.48f * w, 0.5f * h)
                val wh = min(h - d - g, 0.5f * w)
                val top = (h - d - g - wh) / 2
                return ModForm(
                    listOf(ModBox(Mod.DATE, 0f, top, w - d - g, top + d), ModBox(Mod.DIAL, w - d, top, w, top + d), ModBox(Mod.WEATHER, 0f, top + d + g, w, top + d + g + wh)),
                    listOf(rule(0f, top + d + g / 2, w, top + d + g / 2)),
                )
            }
            if (wide && h >= 110 * dp && w - min(h, 0.5f * w) - g >= 90 * dp) {
                val d = min(h, 0.5f * w)
                return ModForm(listOf(ModBox(Mod.DATE, 0f, 0f, w - d - g, h), ModBox(Mod.DIAL, w - d, (h - d) / 2, w, (h + d) / 2)), emptyList())
            }
            // upright or small: the dial on top, the date under it while that costs the dial at most a fifth
            val line = 30 * dp
            if (h >= 1.25f * w && h - w >= 60 * dp) {
                val d = min(w, 0.62f * h)
                val dh = min(h - d - g, 0.6f * w)
                // a long slot also takes the weather under the date
                val wh = if (weather && h - d - dh - 2 * g >= 100 * dp) min(h - d - dh - 2 * g, 0.5f * w) else 0f
                val top = (h - d - g - dh - (if (wh > 0f) g + wh else 0f)) / 2
                return ModForm(
                    listOfNotNull(
                        ModBox(Mod.DIAL, (w - d) / 2, top, (w + d) / 2, top + d), ModBox(Mod.DATE, 0f, top + d + g, w, top + d + g + dh, centre = true),
                        if (wh > 0f) ModBox(Mod.WEATHER, 0f, top + d + dh + 2 * g, w, top + d + dh + 2 * g + wh) else null,
                    ),
                    if (wh > 0f) listOf(rule(0f, top + d + dh + 1.5f * g, w, top + d + dh + 1.5f * g)) else emptyList(),
                )
            }
            if (h - line >= 0.8f * min(w, h) && w >= 90 * dp) {
                val d = min(w, h - line)
                val top = (h - d - line) / 2
                return ModForm(listOf(ModBox(Mod.DIAL, (w - d) / 2, top, (w + d) / 2, top + d), ModBox(Mod.DATE, 0f, top + d + 0.3f * line, w, top + d + line, centre = true)), emptyList())
            }
            val d = min(w, h)
            return ModForm(listOf(ModBox(Mod.DIAL, (w - d) / 2, (h - d) / 2, (w + d) / 2, (h + d) / 2)), emptyList())
        }
    }
}

/**
 * 모듈 (mockup `.mod`): the date, this month, the weather and a big recessed dark dial on one coloured plate. Three
 * columns in the wide form (date + month | weather | dial); [ModForm] says which modules a smaller box holds, each
 * module then sizes its text to its box. Numerals in Nunito. Tokens per ground (own / dark board / paper) and night
 * come from [modTok] (mockup `.mod`, `.bg-dark .mod`, `.bg-paper .mod`, `.night .mod`).
 */
@Composable
internal fun ModularFace(
    style: ClockStyle, d: FaceData, ink: Ink, inSlot: Boolean, weather: kr.dot.sb.ui.state.WeatherInfo?, modifier: Modifier, slotBleed: Dp = 0.dp,
) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val pal = homePal(FaceId.MODULAR, style, ink)
    val tk = modTok(style, ink)
    val nun = rememberClockTypeface(kr.dot.sb.model.FontId.ROUNDED, 800)
    val big = remember(nun) { uiPaint(nun, 800).apply { letterSpacing = -0.02f } }
    val temp = remember(nun) { uiPaint(nun, 700).apply { letterSpacing = -0.03f } }
    val dialNum = remember(nun) { uiPaint(nun, 700) }
    val grid = remember(nun) { uiPaint(nun, 700).apply { fontFeatureSettings = "tnum" } }
    val ui = rememberUi(600)
    val second = rememberSecond()
    val today = d.now.toLocalDate()
    val ws = kr.dot.sb.data.rememberWeekStart()
    val sunCol = kr.dot.sb.data.Region.column(java.time.DayOfWeek.SUNDAY, ws)
    val lead = kr.dot.sb.data.Region.column(today.withDayOfMonth(1).dayOfWeek, ws)
    val days = today.lengthOfMonth()
    val weeks = (lead + days + 6) / 7
    val inkC = tk.ink; val accC = tk.acc

    fun CacheDrawScope.margins(): Pair<Float, Float> = if (inSlot && slotBleed > 0.dp) 0f to 0f else 0.06f * size.width to 0.08f * size.height
    fun CacheDrawScope.form(): ModForm { val (mx, my) = margins(); return ModForm.of(size.width - 2 * mx, size.height - 2 * my, 1.dp.toPx(), weather != null, weeks) }

    Box(modifier) {
        FaceCanvas(Modifier) {
            val dp = 1.dp.toPx()
            val (bleed, rad) = bleedOf(inSlot, slotBleed)
            val bg = homeBg(pal, bleed, rad, 0.18f, 0f, 0.12f, 0.09f)
            val (mx, my) = margins()
            val f = form()
            val disc = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accC; setShadowLayer(0.012f * size.height, 0f, 0.006f * size.height, (0.2f * 255 * pal.shadow).toInt() shl 24) }
            val track = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tk.line }

            fun Canvas.rule(r: FloatArray) {
                val p = Paint().apply {
                    strokeWidth = max(dp, 0.0014f * size.width); strokeCap = Paint.Cap.ROUND
                    // mockup `.sep`: fades out at both ends
                    shader = LinearGradient(r[0], r[1], r[2], r[3], intArrayOf(0, tk.line, tk.line, 0), floatArrayOf(0f, 0.14f, 0.86f, 1f), Shader.TileMode.CLAMP)
                }
                drawLine(r[0], r[1], r[2], r[3], p)
            }

            fun Canvas.date(b: ModBox) {
                val wk = d.weekdayLong; val mo = " ${d.monthText}"; val day = d.day.toString()
                ui.textSize = 100f; big.textSize = 100f
                val headEm = ui.measureText(wk + mo) / 100f; val wkEm = ui.measureText(wk) / 100f
                val dayEm = big.measureText("00") / 100f; val bigCap = big.capRatio(); val uiCap = ui.capRatio()
                if (b.centre && b.h < 70 * dp) {
                    // one line under the dial: "월요일 9"
                    val fh = min(max(14 * dp, 0.6f * b.h), b.w / (wkEm + 1.3f))
                    ui.textSize = fh; big.textSize = fh * 1.25f
                    val tw = ui.measureText(wk) + 0.3f * fh + big.measureText(day)
                    val base = b.t + (b.h + uiCap * fh) / 2
                    ui.color = accC; drawText(wk, b.l + (b.w - tw) / 2, base, ui)
                    big.color = inkC; drawText(day, b.l + (b.w - tw) / 2 + ui.measureText(wk) + 0.3f * fh, base, big)
                    return
                }
                // header (weekday + month; the weekday alone in a narrow box), then the day as big as the box allows
                val both = b.w / headEm >= 14 * dp
                val fh = max(14 * dp, min(0.2f * b.h, b.w / (if (both) headEm else wkEm)))
                val gap = 0.5f * fh
                val fd = min(min(0.62f * b.h, b.h - uiCap * fh - gap) / bigCap, b.w / dayEm)
                ui.textSize = fh; big.textSize = fd
                val block = uiCap * fh + gap + bigCap * fd
                val top = if (b.centre) b.t + max(0f, (b.h - block) / 2) else b.t
                fun x(tw: Float) = if (b.centre) b.l + (b.w - tw) / 2 else b.l
                val hw = ui.measureText(if (both) wk + mo else wk)
                ui.color = accC; drawText(wk, x(hw), top + uiCap * fh, ui)
                if (both) { ui.color = inkC; drawText(mo, x(hw) + ui.measureText(wk), top + uiCap * fh, ui) }
                big.color = inkC
                // optical: the day's first stem lines up with the header's left edge
                drawText(day, x(big.measureText(day)) - (if (b.centre) 0f else 0.03f * fd), top + block, big)
            }

            fun Canvas.month(b: ModBox) {
                val rows = weeks + 1
                val caption = b.h / (rows + 1.3f) >= 18 * dp
                val rowH = if (caption) b.h / (rows + 1.3f) else b.h / rows
                val cell = min(b.w / 7, rowH * 1.6f)
                val fs = min(rowH / 1.42f, cell * 0.6f)
                grid.textSize = fs; ui.textSize = fs
                val cap = grid.capRatio() * fs; val uiCap = ui.capRatio() * fs
                var y = b.t
                if (caption) {
                    grid.textSize = fs * 1.13f; grid.color = accC
                    drawText(d.monthText, b.l + (cell - fs) / 2, y + grid.capRatio() * grid.textSize, grid)
                    grid.textSize = fs; y += 1.3f * rowH
                }
                for ((i, s) in kr.dot.sb.data.Region.weekNames(ctx.resources.getStringArray(R.array.card_dow_narrow), ws).withIndex()) {
                    ui.color = tk.dim
                    drawText(s, b.l + cell * i + (cell - ui.measureText(s)) / 2, y + (rowH + uiCap) / 2, ui)
                }
                y += rowH
                for (n in 1..days) {
                    val col = (lead + n - 1) % 7; val row = (lead + n - 1) / 7
                    val cx = b.l + cell * col + cell / 2; val cy = y + rowH * row + rowH / 2
                    val t = n.toString()
                    if (n == d.day) {
                        drawCircle(cx, cy, min(rowH, cell) * 0.45f, disc)
                        grid.color = tk.cap; grid.isFakeBoldText = true
                    } else { grid.color = if (col == sunCol) tk.dim else inkC; grid.isFakeBoldText = false }
                    drawText(t, cx - grid.measureText(t) / 2, cy + cap / 2, grid)
                }
                grid.isFakeBoldText = false
            }

            fun Canvas.weather(b: ModBox, w: kr.dot.sb.ui.state.WeatherInfo) {
                val label = "${w.city} · ${ctx.getString(w.condition.label)}"; val t = "${w.tempC}°".replace("-", "−")
                val hi = ctx.getString(R.string.card_high, w.highC).replace("-", "−"); val lo = ctx.getString(R.string.card_low, w.lowC).replace("-", "−")
                if (b.h >= 1.3f * b.w) {
                    // mockup column: city line on top, the temperature, then the day's range bar over 최저 / 최고
                    val hq = b.h / 82f
                    val fl = max(14 * dp, 4.4f * hq)
                    ui.textSize = fl
                    val uiCap = ui.capRatio() * fl
                    val icon = 1.45f * fl
                    ui.color = accC
                    wxGlyph(w.condition, b.l, b.t + uiCap / 2 - icon / 2, icon, accC)
                    drawText(ui.fit(label, b.w - icon - 0.3f * fl), b.l + icon + 0.3f * fl, b.t + uiCap, ui)
                    temp.textSize = 100f
                    val tCap = temp.capRatio()
                    val tEm = temp.measureText(t) / 100f
                    val ft = min(30f * hq, b.w / tEm)
                    temp.textSize = ft; temp.color = inkC
                    val labelsTop = b.b - ui.capRatio() * 0.92f * fl
                    val barH = max(dp, 1.1f * hq); val barY = labelsTop - 2.6f * hq - barH
                    val free = barY - (b.t + uiCap)
                    val base = b.t + uiCap + (free - tCap * ft) / 2 + tCap * ft
                    drawText(t, b.l - 0.04f * ft, base, temp)
                    drawRoundRect(b.l, barY, b.r, barY + barH, barH, barH, track)
                    val span = (w.highC - w.lowC).coerceAtLeast(1)
                    val p = ((w.tempC - w.lowC).toFloat() / span).coerceIn(0f, 1f)
                    val dr = 1.3f * hq * 1.0f
                    val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = (if (pal.clear) ink.bg else Color(tk.ground)).toArgb() }
                    val dotC = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accC }
                    drawCircle(b.l + p * b.w, barY + barH / 2, dr + 0.5f * hq, ring); drawCircle(b.l + p * b.w, barY + barH / 2, dr, dotC)
                    ui.textSize = 0.92f * fl; ui.color = inkC
                    // narrow column (fold inner): shrink the two range labels until they stop touching
                    val need = ui.measureText(lo) + ui.measureText(hi) + 0.6f * fl
                    if (need > b.w) ui.textSize *= b.w / need
                    drawText(lo, b.l, b.b, ui); drawText(hi, b.r - ui.measureText(hi), b.b, ui)
                    return
                }
                val fl = (0.115f * b.h).coerceIn(14 * dp, 24 * dp)
                ui.textSize = fl
                val uiCap = ui.capRatio() * fl
                val gap = 0.75f * fl
                temp.textSize = 100f
                val tCap = temp.capRatio()
                val sideW = max(ui.measureText(hi), ui.measureText(lo)) + 0.6f * fl
                val tEm = temp.measureText(t) / 100f
                val capMax = min(0.6f * b.h, b.h - uiCap - gap)
                // 최고 / 최저 stay beside the temperature unless they cost it more than 30 % of its size
                val alone = min(capMax / tCap, b.w / tEm); val beside = min(capMax / tCap, (b.w - sideW) / tEm)
                val side = beside >= 0.7f * alone
                val ft = max(0f, if (side) beside else alone)
                temp.textSize = ft
                ui.color = accC; drawText(ui.fit(label, b.w), b.l, b.t + uiCap, ui)
                val base = b.t + uiCap + gap + tCap * ft
                temp.color = inkC; drawText(t, b.l - 0.04f * ft, base, temp)
                if (side) {
                    val x = b.l + temp.measureText(t) + 0.5f * fl
                    ui.color = inkC
                    drawText(lo, x, base, ui); drawText(hi, x, base - 1.45f * fl, ui)
                }
            }

            fun Canvas.dial(b: ModBox) {
                val r = min(b.w, b.h) / 2; val u = r / 32.5f
                val cx = (b.l + b.r) / 2; val cy = (b.t + b.b) / 2
                val numbers = 6.2f * u >= 9.5f * dp
                // recessed plate: radial light from the top left, a rim dark on the lit side and bright on the far side
                val plate = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(cx - 0.28f * r, cy - 0.44f * r, 1.7f * r, tk.pl1, tk.pl2, Shader.TileMode.CLAMP)
                }
                drawCircle(cx, cy, r, plate)
                val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.style = Paint.Style.STROKE; strokeWidth = max(0.6f * u, dp * 0.75f)
                    shader = LinearGradient(cx - r, cy - r, cx + r, cy + r, intArrayOf(0x99000000.toInt(), 0x26000000, (tk.rim and 0xFFFFFF) or (0xBF shl 24)), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
                }
                drawCircle(cx, cy, r + 0.3f * u, rim)
                val tick = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
                for (i in 0 until 60) {
                    val majorTick = i % 5 == 0
                    if (!majorTick && !numbers) continue
                    val a = Math.toRadians(i * 6.0); val sx = sin(a).toFloat(); val sy = -cos(a).toFloat()
                    val r1 = r - (if (majorTick) 6.2f else 4f) * u; val r2 = r - 2.6f * u
                    tick.color = (tk.lite and 0xFFFFFF) or (((if (majorTick) 0.95f else 0.45f) * 255).toInt() shl 24)
                    tick.strokeWidth = max(dp * 0.75f, (if (majorTick) 0.85f else 0.32f) * u)
                    drawLine(cx + sx * r1, cy + sy * r1, cx + sx * r2, cy + sy * r2, tick)
                }
                if (numbers) {
                    dialNum.textSize = 6.2f * u; dialNum.color = tk.lite
                    val cap = dialNum.capRatio() * dialNum.textSize
                    for (i in 1..12) {
                        val a = Math.toRadians(i * 30.0); val t = i.toString()
                        drawText(t, cx + sin(a).toFloat() * (r - 11.2f * u) - dialNum.measureText(t) / 2, cy - cos(a).toFloat() * (r - 11.2f * u) + cap / 2, dialNum)
                    }
                }
                val hands = handPaint(tk.lite, u, pal.shadow)
                val hr = d.now.hour % 12 + d.now.minute / 60f
                // without numerals the hands may use the whole dial
                val k = if (numbers) 1f else 1.25f
                handInlay(cx, cy, hr * 30f, 4.5f * u, 0.9f * u, 15.5f * u * k, 2.8f * u, hands, tk.inl)
                handInlay(cx, cy, d.now.minute * 6f, 4.5f * u, 0.9f * u, 24.5f * u * (if (numbers) 1f else 1.08f), 2.3f * u, hands, tk.inl)
                hands.color = tk.lite; drawCircle(cx, cy, 1.7f * u, hands)
            }

            return@FaceCanvas {
                bg()
                save(); translate(mx, my)
                for (r in f.rules) rule(r)
                for (b in f.boxes) when (b.mod) {
                    Mod.DATE -> date(b)
                    Mod.MONTH -> month(b)
                    Mod.WEATHER -> weather?.let { weather(b, it) }
                    Mod.DIAL -> dial(b)
                }
                restore()
            }
        }
        FaceCanvas(Modifier.fillMaxSize().graphicsLayer()) {
            val (mx, my) = margins()
            val b = form()[Mod.DIAL] ?: return@FaceCanvas {}
            val r = min(b.w, b.h) / 2; val u = r / 32.5f
            val cx = mx + (b.l + b.r) / 2; val cy = my + (b.t + b.b) / 2
            val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accC; strokeWidth = max(0.45f * u, 1.dp.toPx()); strokeCap = Paint.Cap.ROUND }
            if (pal.shadow > 0f) sp.setShadowLayer(1.4f * u, 0.5f * u, u, (0.32f * pal.shadow * 255).toInt() shl 24)
            val hub = Paint(Paint.ANTI_ALIAS_FLAG)
            return@FaceCanvas {
                val a = second.intValue * Math.PI.toFloat() / 30f
                val sx = sin(a); val sy = -cos(a)
                // hairline with a short thick counterweight behind the centre
                drawLine(cx - sx * 6.5f * u, cy - sy * 6.5f * u, cx + sx * 26.5f * u, cy + sy * 26.5f * u, sp)
                sp.strokeWidth = max(0.45f * u, 1.dp.toPx()) * 2.6f
                drawLine(cx - sx * 6.5f * u, cy - sy * 6.5f * u, cx - sx * 3.25f * u, cy - sy * 3.25f * u, sp)
                hub.color = accC; drawCircle(cx, cy, max(1f * u, 1.5f.dp.toPx()), hub)
                hub.color = tk.cap; drawCircle(cx, cy, 0.35f * u, hub)
            }
        }
    }
}

/** Mockup `.mod` colour tokens after the ground (own / dark board / paper) and night mapping. */
private class ModTok(
    val ink: Int, val acc: Int, val lite: Int, val inl: Int, val pl1: Int, val pl2: Int, val rim: Int, val cap: Int, val line: Int, val dim: Int, val ground: Int,
)

private fun modTok(style: ClockStyle, ink: Ink): ModTok {
    val g = homeGround(style, ink)
    val (h, _, _) = Hsl.toHsl(Color(Home.dial(FaceId.MODULAR, style)))
    fun c(l: Long) = Color(l)
    fun hs(s: Float, l: Float, hh: Float = h) = Color(Home.hsl(hh, s, l))
    fun pick(own: Color, dark: Color, paper: Color, night: Long): Color = lerp(when (g) { Ground.OWN -> own; Ground.DARK -> dark; Ground.PAPER -> paper }, c(night), ink.night)
    val inkOwn = c(Home.ink(Home.dial(FaceId.MODULAR, style)))
    val inkC = pick(inkOwn, c(0xFFF1F0EC), c(0xFF1B2238), NIGHT_RED)
    val acc = style.accentColor?.let { a -> if (g == Ground.OWN) c(a) else ink.accent(c(a)) }?.let { lerp(it, c(NIGHT_RED), ink.night) }
        ?: pick(hs(0.85f, 0.70f, h - 10f), hs(0.85f, 0.66f, h - 10f), hs(0.62f, 0.34f, h - 10f), NIGHT_RED)
    val line = pick(inkOwn.copy(alpha = 0.28f), Color.White.copy(alpha = 0.16f), c(0xFF1B2238).copy(alpha = 0.2f), 0xFF3A0000)
    val ground = pick(c(Home.dial(FaceId.MODULAR, style)), c(0xFF141416), c(0xFFEFE7D8), 0xFF000000)
    return ModTok(
        ink = inkC.toArgb(), acc = acc.toArgb(),
        lite = pick(hs(0.30f, 0.90f), c(0xFFF1F0EC), c(0xFFFFFAF0), NIGHT_RED).toArgb(),
        inl = pick(hs(0.30f, 0.22f), c(0xFF3A3A40), c(0xFF8A90A8), 0xFF3A0000).toArgb(),
        pl1 = pick(hs(0.24f, 0.19f), c(0xFF222226), c(0xFF2B3352), 0xFF1A0000).toArgb(),
        pl2 = pick(hs(0.32f, 0.08f), c(0xFF0C0C0E), c(0xFF1B2238), 0xFF000000).toArgb(),
        rim = pick(hs(0.45f, 0.80f), hs(0.40f, 0.62f), c(0xFFC9BEA9), 0xFF3A0000).toArgb(),
        cap = pick(hs(0.32f, 0.08f), c(0xFF141416), c(0xFFFFFAF0), 0xFF000000).toArgb(),
        line = line.toArgb(),
        dim = inkC.copy(alpha = 0.6f).toArgb(),
        ground = ground.toArgb(),
    )
}

private enum class Ground { OWN, DARK, PAPER }

/** Which of the mockup's token sets a face wears: its own dial, a dark board (`.bg-dark`) or the paper theme (`.bg-paper`). */
private fun homeGround(style: ClockStyle, ink: Ink) = if (!style.clearBg) Ground.OWN else if (ink.tokens.light) Ground.PAPER else Ground.DARK

/** Night tokens of design-system 2.2: hero ink on black. */
private const val NIGHT_RED = 0xFFFC0000

/** [hand] plus the mockup's inlay line (colour [lume]) down the middle of the bar. */
private fun Canvas.handInlay(cx: Float, cy: Float, deg: Float, stem: Float, stemW: Float, len: Float, w: Float, p: Paint, lume: Int) {
    hand(cx, cy, deg, stem, stemW, len, w, p)
    val a = Math.toRadians(deg.toDouble()); val sx = sin(a).toFloat(); val sy = -cos(a).toFloat()
    val inl = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = lume; strokeCap = Paint.Cap.ROUND; strokeWidth = 0.3f * w }
    val from = stem + 0.7f * w; val to = len - 0.7f * w
    if (to > from) drawLine(cx + sx * from, cy + sy * from, cx + sx * to, cy + sy * to, inl)
}

private val WX_SUN by lazy { androidx.core.graphics.PathParser.createPathFromPathData("M12 2.6v2.3M12 19.1v2.3M2.6 12h2.3M19.1 12h2.3M5.35 5.35l1.6 1.6M17.05 17.05l1.6 1.6M18.65 5.35l-1.6 1.6M6.95 17.05l-1.6 1.6") }
private val WX_CLOUD by lazy { androidx.core.graphics.PathParser.createPathFromPathData("M7 14.5h9.5a3.5 3.5 0 0 0 .3-7 5 5 0 0 0-9.6 1.4A2.9 2.9 0 0 0 7 14.5z") }

/** The weather line's icon (mockup 24-grid, 1.7 round stroke): a sun on a clear sky, a cloud otherwise. */
private fun Canvas.wxGlyph(c: kr.dot.sb.ui.state.WeatherCondition, x: Float, y: Float, box: Float, color: Int) {
    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.style = Paint.Style.STROKE; this.color = color; strokeWidth = 1.7f; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    save(); translate(x, y); scale(box / 24f, box / 24f)
    if (c == kr.dot.sb.ui.state.WeatherCondition.CLEAR) { drawCircle(12f, 12f, 4.1f, p); drawPath(WX_SUN, p) } else drawPath(WX_CLOUD, p)
    restore()
}
