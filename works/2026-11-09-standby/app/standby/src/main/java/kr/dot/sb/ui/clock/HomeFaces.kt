package kr.dot.sb.ui.clock

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.BlendMode
import android.graphics.Canvas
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
    val FACES = setOf(FaceId.MODULAR, FaceId.FADE, FaceId.WEATHER, FaceId.BIG_ANALOG)

    private fun hsl(h: Float, s: Float, l: Float): Long = Color.hsl((h % 360f + 360f) % 360f, s, l).toArgb().toLong() and 0xFFFFFFFFL

    fun dial(face: FaceId, s: ClockStyle): Long = s.faceColor ?: when (face) {
        FaceId.MODULAR -> hsl(78f, 0.30f, 0.40f) // .mod (--h 78), a step lighter than the mockup so its dark ink reads at 3:1
        FaceId.WEATHER -> 0xFF2A6FBF // shown in settings; unset, the sky follows the weather
        FaceId.FADE -> 0xFFBFB8AE // .fade, the middle of its warm grey light
        else -> hsl(208f, 0.65f, 0.50f) // 큰 숫자 아날로그 (.ana, --h 208)
    }

    fun accent(face: FaceId, s: ClockStyle): Long = s.accentColor ?: when (face) {
        FaceId.MODULAR -> hsl(68f, 0.85f, 0.70f)
        FaceId.WEATHER -> 0xFF8FDCFB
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
            FaceId.WEATHER -> hsl(h, 0.6f * k, 0.42f)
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
 * 큰 숫자 아날로그 (mockup `.ana`): 12 · 3 · 6 · 9 bigger than a dial would hold (cap 32.7 u, a tight cluster 84 x 81 u),
 * thin white hands with a shadow passing over them, an amber second hand; "9:24:10" bottom-left and "11월 9일 월"
 * bottom-right. The cluster fills the box (u = min(h / 88, w / 92)). The texts stay only where they clear the
 * numerals: each in its corner beside the 6, or (upright boxes) on a row under the cluster, the running time dropped
 * first, then the date. Numerals in [ClockStyle.font].
 */
@Composable
internal fun BigAnalogFace(style: ClockStyle, d: FaceData, ink: Ink, inSlot: Boolean, modifier: Modifier, slotBleed: Dp = 0.dp) {
    val pal = homePal(FaceId.BIG_ANALOG, style, ink)
    val tf = rememberClockTypeface(style.font, style.weight)
    val num = remember(tf, style.weight) { uiPaint(tf, style.weight).apply { letterSpacing = -0.055f } }
    val ui = rememberUi(600).apply { fontFeatureSettings = "tnum" }
    val second = rememberSecond()
    val dateText = "${d.month}월 ${d.day}일 ${d.weekday}"
    val inkDay = Home.ink(Home.dial(FaceId.BIG_ANALOG, style))
    val handDay = if (Contrast.ratio(Color(Home.SOFT_WHITE), pal.dial) >= 1.8f) Home.SOFT_WHITE else inkDay
    // numerals: the dial's ink; dimmed wherever the hands share their colour (a dark or pale dial, no dial, night)
    val numC = if (pal.clear) pal.ink.a(0.3f) else lerp(pal.ink.copy(alpha = if (handDay == inkDay) 0.36f else 0.92f), Ink.NIGHT_DIM.copy(alpha = 0.6f), pal.night).toArgb()
    val handC = (if (pal.clear) pal.ink else pal.on(handDay)).toArgb()
    val textC = (if (pal.clear) ink.ink2 else lerp(pal.ink, Ink.NIGHT_DIM, pal.night)).toArgb()

    fun CacheDrawScope.geo(): BigGeo {
        val w = size.width; val h = size.height; val s = min(w, h)
        val m = if (inSlot && slotBleed > 0.dp) 0f else 0.055f * s
        val label = max(16.dp.toPx(), 0.056f * s)
        ui.textSize = label
        val tw = ui.measureText("00:00:00"); val dw = ui.measureText(dateText)
        val cap = ui.capRatio() * label
        val base = h - m - 0.01f * s; val rowTop = base - cap
        val gap = 0.6f * label
        val u0 = min(h / 88f, w / 92f)
        val cy0 = h / 2 - 0.65f * u0
        // beside the 6: under the 9 / 3 and clear of the 6's half width
        val room = w / 2 - 15f * u0 - gap - m
        if (rowTop >= cy0 + 16f * u0 + gap && dw <= room) return BigGeo(w / 2, cy0, u0, label, base, tw <= room, true, true, m)
        // a row under the cluster, while the cluster keeps most of its size
        val top = if (inSlot && slotBleed > 0.dp) 0f else 0.6f * m
        val u1 = min((rowTop - gap - top) / 81f, w / 92f)
        if (u1 >= 0.72f * u0 && dw <= w - 2 * m) {
            val cy = top + (rowTop - gap - top - 81f * u1) / 2 + 39.7f * u1
            val both = tw + dw + 2 * gap <= w - 2 * m
            return BigGeo(w / 2, cy, u1, label, base, both, true, both, m)
        }
        return BigGeo(w / 2, cy0, u0, label, base, false, false, false, m)
    }

    Box(modifier) {
        FaceCanvas(Modifier) {
            val w = size.width
            val (bleed, r) = bleedOf(inSlot, slotBleed)
            val bg = homeBg(pal, bleed, r, 0.5f, 0.1f, 0.08f, 0.07f)
            val g = geo()
            val u = g.u
            num.textSize = 32.7f * u / num.capRatio()
            num.color = numC
            val hands = handPaint(handC, u, pal.shadow)
            val hr = d.now.hour % 12 + d.now.minute / 60f; val mn = d.now.minute.toFloat()
            return@FaceCanvas {
                bg()
                fun big(t: String, x: Float, bottom: Float) = drawText(t, g.cx + x * u - num.measureText(t) / 2, g.cy + bottom * u, num)
                big("12", 0f, -7f); big("9", -29f, 16f); big("3", 29f, 16f); big("6", 0f, 41f)
                hand(g.cx, g.cy, hr * 30f, 4f * u, 0.7f * u, 22f * u, 2.6f * u, hands)
                hand(g.cx, g.cy, mn * 6f, 4f * u, 0.7f * u, 35f * u, 2.6f * u, hands)
                if (g.date) {
                    ui.textSize = g.label; ui.color = textC
                    val dw = ui.measureText(dateText)
                    drawText(dateText, if (g.split) w - g.m - dw else (w - dw) / 2, g.base, ui)
                }
            }
        }
        // the second hand, the hub and the running time: the only things redrawn each second
        FaceCanvas(Modifier.fillMaxSize().graphicsLayer()) {
            val g = geo()
            val u = g.u
            val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.acc.toArgb(); strokeWidth = max(0.45f * u, 1.dp.toPx()); strokeCap = Paint.Cap.ROUND }
            val hub = Paint(Paint.ANTI_ALIAS_FLAG)
            val accC = pal.acc.toArgb()
            return@FaceCanvas {
                val sec = second.intValue
                val a = sec * Math.PI.toFloat() / 30f
                val sx = sin(a); val sy = -cos(a)
                drawLine(g.cx - sx * 6f * u, g.cy - sy * 6f * u, g.cx + sx * 41f * u, g.cy + sy * 41f * u, sp)
                hub.color = handC; drawCircle(g.cx, g.cy, 1.5f * u, hub)
                hub.color = accC; drawCircle(g.cx, g.cy, 0.6f * u, hub)
                if (g.time) {
                    ui.textSize = g.label; ui.color = textC
                    drawText("${d.h}:${d.m}:${sec.toString().padStart(2, '0')}", g.m, g.base, ui)
                }
            }
        }
    }
}

/* ------------------------------------------------------------------ 흐려지는 숫자 */

/** Lower-arc numerals of 흐려지는 숫자 and how much of each shows (mockup `num`): 6 full, fading out towards 9 and 3. */
private val FADE_NUMS = listOf(9 to 0.14f, 8 to 0.55f, 7 to 0.86f, 6 to 1f, 5 to 0.86f, 4 to 0.55f, 3 to 0.14f)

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
 * 흐려지는 숫자 (mockup `.fade`): thick dark hands over a pale dial whose only numerals are 9 ... 3 pressed into the
 * lower arc, fading to nothing at both ends; the weekday (accent) over a light day number at the right. Narrower boxes
 * put "월요일 9" on one line above the dial, right-aligned; the date goes when it would cost the dial more than a fifth.
 */
@Composable
internal fun FadeFace(style: ClockStyle, d: FaceData, ink: Ink, inSlot: Boolean, modifier: Modifier, slotBleed: Dp = 0.dp) {
    val pal = homePal(FaceId.FADE, style, ink)
    val light = rememberClockTypeface(kr.dot.sb.model.FontId.LIGHT, 300)
    val num = remember(light) { uiPaint(light, 300) }
    val dayP = remember(light) { uiPaint(light, 300).apply { letterSpacing = -0.03f } }
    val wkP = rememberUi(600)
    val second = rememberSecond()
    val weekday = "${d.weekday}요일"; val day = d.day.toString()
    val emboss = pal.shadow // the pressed-in look needs the dial
    val numFill = (if (pal.clear) ink.ink2 else lerp(Hsl.shift(pal.dial, 0.03f), Ink.NIGHT_DIM, pal.night)).toArgb()
    val numDark = Hsl.shift(pal.dial, -0.28f).toArgb(); val numLight = Hsl.shift(pal.dial, 0.24f).toArgb()
    val handC = pal.ink.toArgb()
    val dayC = pal.ink.a(0.78f)

    fun CacheDrawScope.geo(): FadeGeo {
        val w = size.width; val h = size.height; val s = min(w, h)
        val mx = if (inSlot && slotBleed > 0.dp) 0f else 0.06f * w; val my = if (inSlot && slotBleed > 0.dp) 0f else 0.03f * s
        val wk = max(15.dp.toPx(), 0.06f * s); val dayF = max(26.dp.toPx(), 0.15f * s)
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
            val bg = homeBg(pal, bleed, rad, 0.5f, 0.2f, 0.06f, 0.08f)
            val g = geo()
            val r = g.fit.r; val u = r / 34f
            num.textSize = 13f * u
            val cap = num.capRatio() * num.textSize
            val hands = handPaint(handC, u, pal.shadow)
            val hr = d.now.hour % 12 + d.now.minute / 60f; val mn = d.now.minute.toFloat()
            val wkC = pal.acc.toArgb()
            return@FaceCanvas {
                bg()
                for ((i, o) in FADE_NUMS) {
                    val a = Math.toRadians(i * 30.0)
                    val x = g.cx + sin(a).toFloat() * r * g.fit.k; val y = g.cy - cos(a).toFloat() * r
                    val t = i.toString(); val tx = x - num.measureText(t) / 2; val ty = y + cap / 2
                    save(); rotate((i - 6) * 26f, x, y)
                    if (emboss > 0f) {
                        num.color = numDark; num.alpha = (o * 0.9f * emboss * 255).toInt(); drawText(t, tx - 0.35f * u, ty - 0.35f * u, num)
                        num.color = numLight; num.alpha = (o * 0.95f * emboss * 255).toInt(); drawText(t, tx + 0.4f * u, ty + 0.45f * u, num)
                    }
                    num.color = numFill; num.alpha = (o * (if (emboss > 0f) 1f else 0.85f) * 255).toInt(); drawText(t, tx, ty, num)
                    restore()
                }
                hand(g.cx, g.cy, hr * 30f, 5f * u, 0.8f * u, 22f * u, 3.6f * u, hands)
                hand(g.cx, g.cy, mn * 6f, 5f * u, 0.8f * u, 34f * u, 3.6f * u, hands)
                wkP.textSize = g.wk; wkP.color = wkC; dayP.textSize = g.day; dayP.color = dayC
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
            val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pal.acc.toArgb(); strokeWidth = max(0.5f * u, 1.dp.toPx()); strokeCap = Paint.Cap.ROUND }
            val hub = Paint(Paint.ANTI_ALIAS_FLAG)
            val accC = pal.acc.toArgb()
            return@FaceCanvas {
                val a = second.intValue * Math.PI.toFloat() / 30f
                val sx = sin(a); val sy = -cos(a)
                drawLine(g.cx - sx * 7f * u, g.cy - sy * 7f * u, g.cx + sx * 38f * u, g.cy + sy * 38f * u, sp)
                hub.color = accC; drawCircle(g.cx, g.cy, 1.6f * u, hub)
                hub.color = handC; drawCircle(g.cx, g.cy, 0.55f * u, hub)
            }
        }
    }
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
                val lw = 0.37f * w; val rx = 0.44f * w
                val d = if (weather) min(0.46f * h, 0.5f * (w - rx)) else min(h, w - rx)
                return ModForm(
                    listOfNotNull(
                        ModBox(Mod.DATE, 0f, 0f, lw, 0.44f * h), ModBox(Mod.MONTH, 0f, 0.5f * h, lw, h),
                        if (weather) ModBox(Mod.DIAL, w - d, 0f, w, d) else ModBox(Mod.DIAL, rx + (w - rx - d) / 2, (h - d) / 2, rx + (w - rx + d) / 2, (h + d) / 2),
                        if (weather) ModBox(Mod.WEATHER, rx, 0.56f * h, w, h) else null,
                    ),
                    listOf(rule(0.405f * w, 0.02f * h, 0.405f * w, 0.98f * h)),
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
 * 모듈 (mockup `.mod`): the date, a small analog dial, this month and the weather on one coloured plate, in the dial's
 * dark ink with one light accent (weekday, month name, today, city, second hand). [ModForm] says which modules a box
 * holds; each module then sizes its own text to its box.
 */
@Composable
internal fun ModularFace(
    style: ClockStyle, d: FaceData, ink: Ink, inSlot: Boolean, weather: kr.dot.sb.ui.state.WeatherInfo?, modifier: Modifier, slotBleed: Dp = 0.dp,
) {
    val pal = homePal(FaceId.MODULAR, style, ink)
    val inter = rememberClockTypeface(kr.dot.sb.model.FontId.BOLD, 700)
    val big = remember(inter) { uiPaint(inter, 700).apply { letterSpacing = -0.045f } }
    val temp = remember(inter) { uiPaint(inter, 600).apply { letterSpacing = -0.04f } }
    val dialNum = remember(inter) { uiPaint(inter, 600) }
    val grid = remember(inter) { uiPaint(inter, 500).apply { fontFeatureSettings = "tnum" } }
    val ui = rememberUi(600)
    val second = rememberSecond()
    val today = d.now.toLocalDate()
    val lead = today.withDayOfMonth(1).dayOfWeek.value % 7
    val days = today.lengthOfMonth()
    val weeks = (lead + days + 6) / 7
    val inkC = pal.ink.toArgb(); val accC = pal.acc.toArgb()
    // text on the accent disc: the ink, or the dial colour when the ink would not read on it
    val onAcc = when {
        pal.clear -> ink.on(pal.acc)
        Contrast.ratio(pal.ink, pal.acc) >= 2.5f -> pal.ink
        else -> lerp(pal.dial, ThemeTokens.NIGHT_BG.base, pal.night)
    }.toArgb()

    fun CacheDrawScope.margins(): Pair<Float, Float> = if (inSlot && slotBleed > 0.dp) 0f to 0f else 0.06f * size.width to 0.08f * size.height
    fun CacheDrawScope.form(): ModForm { val (mx, my) = margins(); return ModForm.of(size.width - 2 * mx, size.height - 2 * my, 1.dp.toPx(), weather != null, weeks) }

    Box(modifier) {
        FaceCanvas(Modifier) {
            val dp = 1.dp.toPx()
            val (bleed, rad) = bleedOf(inSlot, slotBleed)
            val bg = homeBg(pal, bleed, rad, 0.2f, 0f, 0.08f, 0.09f)
            val (mx, my) = margins()
            val f = form()
            val rule = Paint().apply { color = pal.ink.a(0.18f); strokeWidth = max(dp, 0.0028f * size.width); strokeCap = Paint.Cap.ROUND }
            val disc = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accC }

            fun Canvas.date(b: ModBox) {
                val wk = "${d.weekday}요일"; val mo = " ${d.month}월"; val day = d.day.toString()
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
                    ui.textSize = fs * 1.13f; ui.color = accC
                    drawText("${d.month}월", b.l + (cell - fs) / 2, y + ui.capRatio() * ui.textSize, ui)
                    ui.textSize = fs; y += 1.3f * rowH
                }
                val dim = pal.ink.a(0.6f)
                for ((i, s) in listOf("일", "월", "화", "수", "목", "금", "토").withIndex()) {
                    ui.color = dim
                    drawText(s, b.l + cell * i + (cell - ui.measureText(s)) / 2, y + (rowH + uiCap) / 2, ui)
                }
                y += rowH
                for (n in 1..days) {
                    val col = (lead + n - 1) % 7; val row = (lead + n - 1) / 7
                    val cx = b.l + cell * col + cell / 2; val cy = y + rowH * row + rowH / 2
                    val t = n.toString()
                    if (n == d.day) {
                        drawCircle(cx, cy, min(rowH, cell) * 0.47f, disc)
                        grid.color = onAcc; grid.isFakeBoldText = true
                    } else { grid.color = if (col == 0) dim else inkC; grid.isFakeBoldText = false }
                    drawText(t, cx - grid.measureText(t) / 2, cy + cap / 2, grid)
                }
                grid.isFakeBoldText = false
            }

            fun Canvas.weather(b: ModBox, w: kr.dot.sb.ui.state.WeatherInfo) {
                val label = "${w.city} · ${w.condition.ko}"; val t = "${w.tempC}°"
                val hi = "최고 ${w.highC}°"; val lo = "최저 ${w.lowC}°"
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
                val r = min(b.w, b.h) / 2; val u = r / 17.5f
                val cx = (b.l + b.r) / 2; val cy = (b.t + b.b) / 2
                val numbers = 4.3f * u >= 9.5f * dp
                val tick = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.BUTT }
                for (i in 0 until 60) {
                    val majorTick = i % 5 == 0
                    if (!majorTick && !numbers) continue
                    val a = Math.toRadians(i * 6.0); val sx = sin(a).toFloat(); val sy = -cos(a).toFloat()
                    val r1 = r - (if (majorTick) 2.4f else 1.3f) * u
                    tick.color = pal.ink.a(if (majorTick) 0.9f else 0.55f); tick.strokeWidth = max(dp * 0.75f, (if (majorTick) 0.55f else 0.22f) * u)
                    drawLine(cx + sx * r1, cy + sy * r1, cx + sx * r, cy + sy * r, tick)
                }
                if (numbers) {
                    dialNum.textSize = 4.3f * u; dialNum.color = inkC
                    val cap = dialNum.capRatio() * dialNum.textSize
                    for (i in 1..12) {
                        val a = Math.toRadians(i * 30.0); val t = i.toString()
                        drawText(t, cx + sin(a).toFloat() * (r - 6f * u) - dialNum.measureText(t) / 2, cy - cos(a).toFloat() * (r - 6f * u) + cap / 2, dialNum)
                    }
                }
                val hands = handPaint(inkC, u, pal.shadow)
                val hr = d.now.hour % 12 + d.now.minute / 60f
                // without numerals the hands may use the whole dial
                val k = if (numbers) 1f else 1.25f
                hand(cx, cy, hr * 30f, 3f * u, 0.6f * u, 9.5f * u * k, 1.7f * u, hands)
                hand(cx, cy, d.now.minute * 6f, 3f * u, 0.6f * u, 15f * u * (if (numbers) 1f else 1.08f), 1.5f * u, hands)
            }

            return@FaceCanvas {
                bg()
                save(); translate(mx, my)
                for (r in f.rules) drawLine(r[0], r[1], r[2], r[3], rule)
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
            val r = min(b.w, b.h) / 2; val u = r / 17.5f
            val cx = mx + (b.l + b.r) / 2; val cy = my + (b.t + b.b) / 2
            val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accC; strokeWidth = max(0.4f * u, 1.dp.toPx()); strokeCap = Paint.Cap.ROUND }
            val hub = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accC }
            return@FaceCanvas {
                val a = second.intValue * Math.PI.toFloat() / 30f
                val sx = sin(a); val sy = -cos(a)
                drawLine(cx - sx * 3.5f * u, cy - sy * 3.5f * u, cx + sx * 16.5f * u, cy + sy * 16.5f * u, sp)
                drawCircle(cx, cy, max(0.9f * u, 1.5f.dp.toPx()), hub)
            }
        }
    }
}

/* ------------------------------------------------------------------ 날씨 시계 */

internal enum class WxIcon { RAIN, SNOW, WIND, FEELS, AIR_GOOD, AIR_BAD, SUN }

/** One glass tile of 날씨 시계: a value over its label; [keep] = how long it stays as tiles are dropped (higher stays). */
internal class WxTile(val icon: WxIcon, val value: String, val label: String, val keep: Int)

/**
 * The tiles [w] can fill, in the mockup's order: rain or snow ahead ("3일 뒤 · 비"; none in the forecast = the next
 * sunrise / sunset), wind, 체감, 미세먼지. Only what the feeds really carry: a missing value is a missing tile.
 */
internal fun weatherTiles(w: kr.dot.sb.ui.state.WeatherInfo, now: java.time.LocalDateTime, use24h: Boolean): List<WxTile> {
    val out = ArrayList<WxTile>()
    val wet = w.days.firstOrNull { it.condition == kr.dot.sb.ui.state.WeatherCondition.RAIN || it.condition == kr.dot.sb.ui.state.WeatherCondition.SNOW || it.condition == kr.dot.sb.ui.state.WeatherCondition.THUNDER }
    val ahead = wet?.let { java.time.temporal.ChronoUnit.DAYS.between(now.toLocalDate(), it.date).toInt() }
    fun clock(t: java.time.LocalTime) = timeParts(now.toLocalDate().atTime(t), use24h).let { (h, m) -> "$h:$m" }
    val t = now.toLocalTime()
    when {
        wet != null && ahead != null && ahead >= 1 -> {
            val snow = wet.condition == kr.dot.sb.ui.state.WeatherCondition.SNOW
            out += WxTile(if (snow) WxIcon.SNOW else WxIcon.RAIN, if (ahead == 1) "내일" else "${ahead}일 뒤", if (snow) "눈" else "비", 1)
        }
        w.sunrise != null && t < w.sunrise -> out += WxTile(WxIcon.SUN, clock(w.sunrise), "해 뜸", 1)
        w.sunset != null && t < w.sunset -> out += WxTile(WxIcon.SUN, clock(w.sunset), "해 짐", 1)
    }
    w.windMs?.let { out += WxTile(WxIcon.WIND, "$it m/s", "바람", 0) }
    w.feelsC?.let { out += WxTile(WxIcon.FEELS, "$it°", "체감", 3) }
    kr.dot.sb.data.AirParser.grade(w.pm10, w.pm25)?.let { out += WxTile(if (it.endsWith("나쁨")) WxIcon.AIR_BAD else WxIcon.AIR_GOOD, it, "미세먼지", 2) }
    return out
}

/** [tiles] cut to [n], dropping the lowest [WxTile.keep] first, order kept. */
internal fun List<WxTile>.fitTo(n: Int): List<WxTile> = if (size <= n) this else sortedByDescending { it.keep }.take(n).let { kept -> filter { it in kept } }

/** The sky of 날씨 시계, top to bottom (mockup `.wx3` = a clear day), by the weather and whether the sun is up. */
private fun sky(w: kr.dot.sb.ui.state.WeatherInfo?, now: java.time.LocalTime): LongArray {
    val c = w?.condition
    val dark = if (w?.sunrise != null && w.sunset != null) now < w.sunrise || now > w.sunset else c == kr.dot.sb.ui.state.WeatherCondition.NIGHT_CLEAR
    return when {
        dark && (c == kr.dot.sb.ui.state.WeatherCondition.RAIN || c == kr.dot.sb.ui.state.WeatherCondition.THUNDER) -> longArrayOf(0xFF0A0F1A, 0xFF141C2B, 0xFF222D40, 0xFF34415A)
        dark -> longArrayOf(0xFF070C22, 0xFF0F1D42, 0xFF1E3163, 0xFF3A4C82)
        c == kr.dot.sb.ui.state.WeatherCondition.RAIN || c == kr.dot.sb.ui.state.WeatherCondition.THUNDER -> longArrayOf(0xFF2B3A4D, 0xFF3F5269, 0xFF5E748C, 0xFF8496AA)
        c == kr.dot.sb.ui.state.WeatherCondition.SNOW -> longArrayOf(0xFF4F627C, 0xFF6C819C, 0xFF8FA2BA, 0xFFB4C2D4)
        c == kr.dot.sb.ui.state.WeatherCondition.CLOUDY || c == kr.dot.sb.ui.state.WeatherCondition.FOG -> longArrayOf(0xFF435468, 0xFF5C6E84, 0xFF7F90A4, 0xFFA7B4C3)
        c == kr.dot.sb.ui.state.WeatherCondition.PARTLY -> longArrayOf(0xFF22548F, 0xFF3F77B5, 0xFF789FCB, 0xFFAFC6DF)
        else -> longArrayOf(0xFF0F4C96, 0xFF2A6FBF, 0xFF6E9FD6, 0xFFB9D0EA)
    }
}

private val WX_PATHS: Map<String, android.graphics.Path> by lazy {
    mapOf(
        "cloud" to "M7 14.5h9.5a3.5 3.5 0 0 0 .3-7 5 5 0 0 0-9.6 1.4A2.9 2.9 0 0 0 7 14.5z",
        "drops" to "M9 17.5 8 20M12.5 17.5l-1 2.5M16 17.5 15 20",
        "wind" to "M3 8.5h10.5a2.5 2.5 0 1 0-2.5-2.5M3 12.5h15a3 3 0 1 1-3 3M3 16.5h7",
        "tube" to "M10 13.6V5a2 2 0 1 1 4 0v8.6a4 4 0 1 1-4 0z",
        "mercury" to "M12 9v6.4",
        "smile" to "M8.5 13.5c1 1.4 2.1 2 3.5 2s2.5-.6 3.5-2",
        "frown" to "M8.5 15.5c1-1.4 2.1-2 3.5-2s2.5.6 3.5 2",
        "sun" to "M3 18h18M7.5 15a4.5 4.5 0 0 1 9 0M12 4.5v3.5M5.6 8.6l1.8 1.8M18.4 8.6l-1.8 1.8M10 20.5h4",
    ).mapValues { androidx.core.graphics.PathParser.createPathFromPathData(it.value) }
}

/** A tile glyph (the mockup's 24-grid line icons) in a [box] px square at ([x], [y]): [fg] lines, [acc] detail. */
private fun Canvas.wxIcon(icon: WxIcon, x: Float, y: Float, box: Float, fg: Int, acc: Int) {
    val k = box / 24f
    val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.6f; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND; color = fg }
    val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fg }
    fun p(name: String) = WX_PATHS.getValue(name)
    save(); translate(x, y); scale(k, k)
    when (icon) {
        WxIcon.RAIN -> { drawPath(p("cloud"), fill); line.color = acc; line.strokeWidth = 1.7f; drawPath(p("drops"), line) }
        WxIcon.SNOW -> { drawPath(p("cloud"), fill); fill.color = acc; for (cx in floatArrayOf(8.5f, 12f, 15.5f)) drawCircle(cx, 18.8f, 1f, fill) }
        WxIcon.WIND -> drawPath(p("wind"), line)
        WxIcon.SUN -> drawPath(p("sun"), line)
        WxIcon.FEELS -> {
            drawPath(p("tube"), line)
            line.color = acc; line.strokeWidth = 2f; drawPath(p("mercury"), line)
            fill.color = acc; drawCircle(12f, 16.8f, 1.8f, fill)
        }
        WxIcon.AIR_GOOD, WxIcon.AIR_BAD -> {
            line.strokeWidth = 1.5f; drawCircle(12f, 12f, 8.5f, line)
            drawCircle(9f, 10f, 0.9f, fill); drawCircle(15f, 10f, 0.9f, fill)
            line.color = acc; line.strokeWidth = 1.8f; drawPath(p(if (icon == WxIcon.AIR_GOOD) "smile" else "frown"), line)
        }
    }
    restore()
}

/**
 * 날씨 시계 (mockup `.wx3`): the temperature is the hero (thin, pale-to-accent), "대체로 흐림 · 서울" and 최고 / 최저 top-left,
 * the time top-right, glass tiles along the bottom, on a sky that follows the weather and the hour (or
 * [ClockStyle.faceColor] once picked). Tiles need a 280 dp box and stay while each is 76 dp wide (two rows upright);
 * smaller boxes keep the time, the temperature and one line. No weather yet = the time alone as the hero.
 */
@Composable
internal fun WeatherFace(
    style: ClockStyle, d: FaceData, ink: Ink, inSlot: Boolean, weather: kr.dot.sb.ui.state.WeatherInfo?, error: kr.dot.sb.ui.state.FeedError?,
    modifier: Modifier, slotBleed: Dp = 0.dp,
) {
    val n = ink.night
    val clear = style.clearBg
    val stops = style.faceColor?.let { c -> Color(c).let { arrayOf(Hsl.shift(it, -0.16f), it, Hsl.shift(it, 0.14f), Hsl.shift(it, 0.28f)) } }
        ?: sky(weather, d.now.toLocalTime()).map { Color(it) }.toTypedArray()
    val paint = if (clear) 0f else 1f - n
    // white on the sky; a pale picked sky takes the dark ink
    val white = Contrast.ratio(Color(0xFFFFFFFF), stops[2]) >= 1.6f
    val dayInk = if (white) Color(0xFFFFFFFF) else Color(Home.ink(stops[2].toArgb().toLong() and 0xFFFFFFFFL))
    val fg = if (clear) ink.ink else lerp(dayInk, NIGHT_INK, n)
    val fgDim = if (clear) ink.ink2 else lerp(dayInk.copy(alpha = 0.86f), Ink.NIGHT_DIM, n)
    val accDay = Color(Home.accent(FaceId.WEATHER, style))
    val acc = if (clear) ink.accent(accDay) else lerp(if (white) accDay else dayInk, NIGHT_INK, n)
    val tempTop = if (clear) ink.ink else lerp(if (white) Color(0xFFE9FBFF) else dayInk, NIGHT_INK, n)
    val inter = rememberClockTypeface(kr.dot.sb.model.FontId.BOLD, 600)
    val timeP = remember(inter) { uiPaint(inter, 600).apply { letterSpacing = -0.02f; fontFeatureSettings = "tnum" } }
    val thin = rememberClockTypeface(kr.dot.sb.model.FontId.LIGHT, 200)
    val tempP = remember(thin) { uiPaint(thin, 200).apply { letterSpacing = -0.06f } }
    val ui = rememberUi(600); val ui5 = rememberUi(500)
    val tiles = remember(weather, d.now, d.use24h) { weather?.let { weatherTiles(it, d.now, d.use24h) } ?: emptyList() }
    val time = "${d.h}:${d.m}"
    val glowing = weather?.condition.let { it == kr.dot.sb.ui.state.WeatherCondition.CLEAR || it == kr.dot.sb.ui.state.WeatherCondition.PARTLY || it == kr.dot.sb.ui.state.WeatherCondition.NIGHT_CLEAR }
    val moon = weather?.condition == kr.dot.sb.ui.state.WeatherCondition.NIGHT_CLEAR

    FaceCanvas(modifier) {
        val w = size.width; val h = size.height; val s = min(w, h); val dp = 1.dp.toPx()
        val (bleed, rad) = bleedOf(inSlot, slotBleed)
        val mx = if (inSlot && slotBleed > 0.dp) 0f else max(0.05f * w, 0.06f * s); val my = if (inSlot && slotBleed > 0.dp) 0f else 0.075f * s
        val iw = w - 2 * mx; val ih = h - 2 * my
        val bw = w + 2 * bleed; val bh = h + 2 * bleed
        val bgP = if (paint <= 0f) null else Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = android.graphics.LinearGradient(0f, 0f, 0f, bh, stops.map { it.a(paint) }.toIntArray(), floatArrayOf(0f, 0.4f, 0.78f, 1f), Shader.TileMode.CLAMP)
        }
        // the sun (a pale moon at night) glows from the top-right corner on a clear sky
        val glowR = 0.44f * s * 1.6f
        val gx = bleed + w - 0.29f * s; val gy = bleed + 0.15f * s
        val glowP = if (paint <= 0f || !glowing || style.faceColor != null) null else Paint(Paint.ANTI_ALIAS_FLAG).apply {
            val c = if (moon) 0xC8D7FF else 0xFFECAA
            fun a(al: Float) = ((al * paint * 255).toInt() shl 24) or c
            shader = RadialGradient(gx, gy, glowR, intArrayOf(a(if (moon) 0.3f else 0.55f), a(0.12f), a(0f)), floatArrayOf(0f, 0.45f, 0.7f), Shader.TileMode.CLAMP)
        }
        val fgC = fg.toArgb(); val dimC = fgDim.toArgb(); val accC = acc.toArgb()

        // ---- what fits
        val full = weather != null && s >= 280 * dp && iw >= 300 * dp
        val wide = w >= 1.3f * h
        val label = if (full) max(15 * dp, 0.062f * s) else max(14 * dp, 0.075f * s)
        ui.textSize = label; ui5.textSize = label
        val cap = ui.capRatio() * label
        val timeF = if (full) max(26 * dp, 0.12f * s) else (0.2f * s).coerceIn(20 * dp, 44 * dp)
        timeP.textSize = timeF
        val timeW = timeP.measureText(time); val timeCap = timeP.capRatio() * timeF
        val condFull = weather?.let { "${it.condition.ko} · ${it.city}" }
        val hilo = weather?.let { "최고 ${it.highC}° 최저 ${it.lowC}°" }
        val room = iw - timeW - 0.8f * label
        val cond = when {
            weather == null -> null
            ui.measureText(condFull!!) <= room -> condFull
            ui.measureText(weather.condition.ko) <= room -> weather.condition.ko
            else -> null
        }
        val hiloTop = hilo != null && cond != null && ui5.measureText(hilo) <= room && ih >= 150 * dp
        val headH = max(timeCap, if (cond != null) cap + (if (hiloTop) 1.45f * label else 0f) else 0f)

        // ---- tiles
        val tileGap = max(6 * dp, 0.012f * w)
        val tilesW = if (wide) 0.62f * iw else iw
        var perRow = 0; var rows = 0
        var shown = emptyList<WxTile>()
        var valF = max(15 * dp, 0.066f * s); var labF = max(13 * dp, 0.042f * s)
        // a tile is as wide as its widest text needs; the text steps down (to its floor) before a tile is dropped
        fun need(list: List<WxTile>): Float {
            ui.textSize = valF; ui5.textSize = labF
            return list.maxOf { max(ui.measureText(it.value), ui5.measureText(it.label)) } + 0.045f * s
        }
        fun fits(list: List<WxTile>, per: Int) = per * need(list) + (per - 1) * tileGap <= tilesW
        if (full && tiles.isNotEmpty()) {
            val two = !wide && ih >= 520 * dp
            for (k in floatArrayOf(1f, 0.88f, 0.78f)) {
                valF = max(15 * dp, 0.066f * s * k); labF = max(13 * dp, 0.042f * s * k)
                if (fits(tiles, tiles.size)) { shown = tiles; perRow = tiles.size; break }
            }
            if (shown.isEmpty() && two && tiles.size >= 3) {
                // upright: two rows of two
                valF = max(15 * dp, 0.066f * s); labF = max(13 * dp, 0.042f * s)
                val four = tiles.fitTo(4).let { if (it.size == 3) it.fitTo(2) else it }
                if (fits(four, 2)) { shown = four; perRow = 2 }
            }
            if (shown.isEmpty()) for (n in tiles.size - 1 downTo 1) { val cut = tiles.fitTo(n); if (fits(cut, n)) { shown = cut; perRow = n; break } }
            rows = if (shown.isEmpty()) 0 else (shown.size + perRow - 1) / perRow
        }
        val icon = max(20 * dp, valF * 1.14f)
        val tilePad = 0.03f * s
        val tileH = tilePad + icon + 0.014f * s + valF * 1.3f + labF * 1.3f + 0.6f * tilePad
        val tileW = if (perRow == 0) 0f else max(need(shown), min((tilesW - tileGap * (perRow - 1)) / perRow, 1.5f * tileH))
        val tilesH = if (rows == 0) 0f else rows * tileH + (rows - 1) * tileGap
        ui.textSize = label; ui5.textSize = label
        val tileFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (clear) ink.ink.a(0.08f) else lerp(dayInk.copy(alpha = 0.14f), Color(0x00000000), n).toArgb() }
        val tileEdge = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.style = Paint.Style.STROKE; strokeWidth = dp; color = if (clear) ink.ink.a(0.16f) else lerp(dayInk.copy(alpha = 0.22f), Ink.NIGHT_DIM.copy(alpha = 0.55f), n).toArgb() }

        // ---- the temperature: under the header, beside the tiles (wide) or above them
        val temp = weather?.let { "${it.tempC}°" }
        tempP.textSize = 100f
        val tCapR = tempP.capRatio(); val tEm = temp?.let { tempP.measureText(it) / 100f } ?: 1f
        val gap = 0.05f * s
        val tempTopY = my + headH + gap
        val tempBottom = h - my - (if (!wide && rows > 0) tilesH + gap else 0f) - (if (!full && hilo != null && !hiloTop) cap + 0.6f * label else 0f)
        val tempWRoom = if (wide && rows > 0) iw - (perRow * tileW + (perRow - 1) * tileGap) - gap else iw
        // mockup: cap 38 % of the height; a small box lets it fill what is left
        val tempF = if (temp == null) 0f else max(0f, minOf((tempBottom - tempTopY) / tCapR, tempWRoom / tEm, if (full) 0.4f * s / tCapR else Float.MAX_VALUE))
        tempP.textSize = tempF
        val tempCap = tCapR * tempF
        val tempBase = tempTopY + tempCap + (tempBottom - tempTopY - tempCap) * (if (full && wide) 0.2f else 0.5f)
        if (temp != null && tempF > 0f) tempP.shader = android.graphics.LinearGradient(0f, tempBase - tempCap, 0f, tempBase, intArrayOf(tempTop.toArgb(), tempTop.toArgb(), accC), floatArrayOf(0f, 0.15f, 0.8f), Shader.TileMode.CLAMP)
        if (paint > 0f && temp != null) tempP.setShadowLayer(0.02f * s, 0f, 0.006f * s, ((0.3f * paint * 255).toInt() shl 24) or 0x0A285A) else tempP.clearShadowLayer()
        val bottomLine = if (!full && hilo != null && !hiloTop && ui5.measureText(hilo) <= iw && ih >= 110 * dp) hilo else null

        // ---- no weather: the time is the hero
        val wait = if (weather != null) null else if (error != null) "날씨를 불러오지 못했어요" else "날씨를 불러오는 중"
        val heroF = min(0.42f * ih / timeP.capRatio(), 0.9f * iw / (timeP.measureText(time) / timeF))

        return@FaceCanvas draw@{
            if (bgP != null) {
                save(); translate(-bleed, -bleed)
                if (rad > 0f) drawRoundRect(0f, 0f, bw, bh, rad, rad, bgP) else drawRect(0f, 0f, bw, bh, bgP)
                if (glowP != null) { save(); if (rad > 0f) clipPath(android.graphics.Path().apply { addRoundRect(0f, 0f, bw, bh, rad, rad, android.graphics.Path.Direction.CW) }); drawCircle(gx, gy, glowR, glowP); restore() }
                restore()
            }
            if (weather == null) {
                timeP.textSize = heroF; timeP.color = fgC
                val tc = timeP.capRatio() * heroF
                val showWait = ih >= 120 * dp && ui5.measureText(wait!!) <= iw
                val top = (h - tc - (if (showWait) cap + 0.9f * label else 0f)) / 2
                drawText(time, (w - timeP.measureText(time)) / 2, top + tc, timeP)
                if (showWait) { ui5.color = dimC; drawText(wait!!, (w - ui5.measureText(wait!!)) / 2, top + tc + 0.9f * label + cap, ui5) }
                return@draw
            }
            timeP.textSize = timeF; timeP.color = fgC
            drawText(time, w - mx - timeW, my + timeCap, timeP)
            if (cond != null) {
                ui.color = fgC; drawText(cond, mx, my + cap, ui)
                if (hiloTop) { ui5.color = dimC; drawText(hilo!!, mx, my + cap + 1.45f * label, ui5) }
            }
            if (tempF > 0f) drawText(temp!!, mx - 0.05f * tempF, tempBase, tempP)
            if (bottomLine != null) { ui5.color = dimC; drawText(bottomLine, mx, h - my, ui5) }
            if (rows > 0) {
                val rowW = perRow * tileW + (perRow - 1) * tileGap
                val x0 = w - mx - rowW; val y0 = h - my - tilesH
                ui.textSize = valF; ui5.textSize = labF
                val r = 0.032f * s
                shown.forEachIndexed { i, t ->
                    val x = x0 + (i % perRow) * (tileW + tileGap); val y = y0 + (i / perRow) * (tileH + tileGap)
                    drawRoundRect(x, y, x + tileW, y + tileH, r, r, tileFill); drawRoundRect(x, y, x + tileW, y + tileH, r, r, tileEdge)
                    wxIcon(t.icon, x + (tileW - icon) / 2, y + tilePad, icon, fgC, accC)
                    var by = y + tilePad + icon + 0.014f * s + valF * 1.05f
                    ui.color = fgC; ui.fit(t.value, tileW - 4 * dp).let { v -> drawText(v, x + (tileW - ui.measureText(v)) / 2, by, ui) }
                    by += labF * 1.3f
                    ui5.color = dimC; drawText(t.label, x + (tileW - ui5.measureText(t.label)) / 2, by, ui5)
                }
                ui.textSize = label; ui5.textSize = label
            }
        }
    }
}
