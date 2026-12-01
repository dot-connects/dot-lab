package kr.dot.sb.ui.clock

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.os.Build
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kr.dot.sb.model.ClockStyle
import kr.dot.sb.ui.state.StandbyState
import kr.dot.sb.ui.theme.BURN_IN_BLEED
import kr.dot.sb.ui.theme.Ink
import kr.dot.sb.ui.theme.ThemeTokens
import kotlin.math.max
import kotlin.math.min

/*
 * 사진 위 유리 시계 (mockups/homeview-faces.src.html `.pho`, 11-30): the time as thick glass numerals lying on the
 * user's photo (the photos 사진 위 시간 shows). Layers, bottom to top, in mockup units (1 = box height / 90 at the
 * mockup's 46-unit digits, scaled with the digits):
 *   photo · cast shadow (tight + wide, down-right) · body = the photo again, magnified 1.16 about the digits, blurred
 *   and lifted (contrast .68 + .25, saturation 1.25), clipped to the digits · light gathered at the edges · bevel
 *   (light on the top-left inner edges, shade on the bottom-right) · rim hairline · diagonal sheen.
 * Light comes from the top-left everywhere. The mockup's edge refraction (displacement map) is an AGSL RuntimeShader on
 * API 33+ ([refractedBody]: the blurred digits are a height map, its slope bends where the photo is read, red and
 * green/blue apart); below 33 or when the shader cannot be built, the magnified, blurred body alone carries the lens.
 * The accent colour (default white) tints the rim light: the edge glow, the lit bevel and the rim hairline.
 */

/** Night tint of a photo (cards' `nightFilter`): luminance in the night ink, faded in by [n]. */
private fun nightMatrix(n: Float): ColorMatrix {
    val c = ThemeTokens.NIGHT_INK
    val lum = floatArrayOf(0.2126f, 0.7152f, 0.0722f)
    val m = FloatArray(20)
    for (row in 0..2) {
        val tint = when (row) { 0 -> c.red; 1 -> c.green; else -> c.blue }
        for (col in 0..2) m[row * 5 + col] = (if (row == col) 1f else 0f) * (1f - n) + lum[col] * tint * n
    }
    m[18] = 1f
    return ColorMatrix(m)
}

/** Centre-crop matrix: [bw] x [bh] bitmap covering a [w] x [h] box at ([x], [y]). */
private fun cover(bw: Int, bh: Int, x: Float, y: Float, w: Float, h: Float): Matrix {
    val k = max(w / bw, h / bh)
    return Matrix().apply { setScale(k, k); postTranslate(x + (w - bw * k) / 2, y + (h - bh * k) / 2) }
}

@Composable
internal fun GlassPhotoFace(
    style: ClockStyle, d: FaceData, ink: Ink, inSlot: Boolean, state: StandbyState, back: PhotoBack, modifier: Modifier, slotBleed: Dp = 0.dp,
) {
    val photos = state.photos
    val tf = rememberClockTypeface(style.font, style.weight)
    val ui = rememberUi(600)
    if (photos.isNullOrEmpty()) {
        // no photo to look through: the hint (tap = pick a folder) and the time as plain numerals
        Box(modifier) {
            if (!inSlot) PhotoBackdrop(state, back, ink)
            GlassCanvas(style, d, ink, inSlot, null, tf, ui, slotBleed)
        }
        return
    }
    var idx by remember { mutableIntStateOf(0) }
    LaunchedEffect(photos.size, back.everySec) {
        while (back.everySec > 0 && photos.size > 1) { delay(back.everySec * 1000L); idx = (idx + 1) % photos.size }
    }
    Crossfade(photos[idx % photos.size], modifier, animationSpec = tween(1_000), label = "glass") { p ->
        val bmp = remember(p) { p.image.asAndroidBitmap() }
        // ponytail: the lens blur is the photo scaled down (1/5, then halved) and drawn back up with bilinear filtering:
        // no per-frame cost and the same in tests; RenderEffect.createBlurEffect on the body if it ever looks blocky
        val soft = remember(bmp) {
            val a = Bitmap.createScaledBitmap(bmp, max(2, bmp.width / 5), max(2, bmp.height / 5), true)
            val half = Bitmap.createScaledBitmap(a, max(1, a.width / 2), max(1, a.height / 2), true)
            Bitmap.createScaledBitmap(half, a.width, a.height, true)
        }
        GlassCanvas(style, d, ink, inSlot, bmp to soft, tf, ui, slotBleed)
    }
}

@Composable
private fun GlassCanvas(
    style: ClockStyle, d: FaceData, ink: Ink, inSlot: Boolean, photo: Pair<Bitmap, Bitmap>?, tf: android.graphics.Typeface,
    ui: android.text.TextPaint, slotBleed: Dp,
) {
    val n = ink.night
    val date = "${d.month}월 ${d.day}일 ${d.weekday}요일"
    FaceCanvas(Modifier) {
        val w = size.width; val h = size.height; val s = min(w, h); val dp = 1.dp.toPx()
        val bleed = if (inSlot) slotBleed.toPx() else BURN_IN_BLEED.toPx()
        val mx = if (inSlot && slotBleed > 0.dp) 0f else 0.05f * w; val my = if (inSlot && slotBleed > 0.dp) 0f else 0.07f * s
        // ---- digits: mockup 46 of 90 high, never wider than 88 % of the box; sized on the widest time of this hour class
        val text = uiPaint(tf, style.weight).apply { letterSpacing = 0.022f; textSize = 100f }
        val wide = (if (d.h.length == 1) "0" else "00") + ":00"
        val em = text.measureText(wide) / 100f
        val f = min(0.51f * h, 0.88f * (w - 2 * mx) / em) * style.sizePct.coerceIn(60, 100) / 100f
        text.textSize = f
        val u = f / 46f
        val cap = text.capRatio() * f
        val base = h - my - (if (inSlot) 0.02f * s else 0.01f * s)
        val hw = text.measureText(d.h); val cw = text.measureText(":"); val mw = text.measureText(d.m)
        val x0 = (w - hw - cw - mw) / 2
        // union, not addPath: a variable font draws a glyph as overlapping contours, and their inner edges would be stroked
        val path = Path().also { all ->
            val p = Path()
            text.getTextPath(d.h, 0, d.h.length, x0, base, p); all.op(p, Path.Op.UNION)
            // the colon sits on the digits' middle, not the x-height
            text.getTextPath(":", 0, 1, x0 + hw, base - 0.074f * f, p); all.op(p, Path.Op.UNION)
            text.getTextPath(d.m, 0, d.m.length, x0 + hw + cw, base, p); all.op(p, Path.Op.UNION)
        }
        val top = base - cap
        // ---- date, top-left: only where it clears the digits
        val label = max(15 * dp, 0.06f * s)
        ui.textSize = label
        val showDate = style.showInfo && top - my >= 2.2f * label && ui.measureText(date) <= w - 2 * mx
        val fg = (if (photo == null) ink.ink else androidx.compose.ui.graphics.lerp(androidx.compose.ui.graphics.Color(0xFFFFFFFF), ThemeTokens.NIGHT_INK, n)).toArgb()
        if (photo == null) {
            text.color = fg
            return@FaceCanvas {
                drawPath(path, text)
                if (showDate) { ui.color = ink.ink2.toArgb(); ui.clearShadowLayer(); drawText(date, mx, my + ui.capRatio() * label, ui) }
            }
        }
        val (bmp, soft) = photo
        val night = nightMatrix(n)
        val photoP = Paint(Paint.FILTER_BITMAP_FLAG).apply { if (n > 0f) colorFilter = ColorMatrixColorFilter(night) }
        val full = cover(bmp.width, bmp.height, -bleed, -bleed, w + 2 * bleed, h + 2 * bleed)
        // top scrim under the date (text over a picture)
        val scrim = Paint().apply { shader = LinearGradient(0f, -bleed, 0f, 0.5f * h, 0x73000000, 0x00000000, Shader.TileMode.CLAMP) }
        // body: magnified about the digits and nudged up, toned (saturation 1.25, contrast .68, lift .25), then night
        val tone = ColorMatrix().apply {
            setSaturation(1.25f)
            postConcat(ColorMatrix(floatArrayOf(0.68f, 0f, 0f, 0f, 64f, 0f, 0.68f, 0f, 0f, 64f, 0f, 0f, 0.68f, 0f, 69f, 0f, 0f, 0f, 1f, 0f)))
            postConcat(night)
        }
        val bodyP = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG).apply { colorFilter = ColorMatrixColorFilter(tone) }
        val body = cover(soft.width, soft.height, -bleed, -bleed, w + 2 * bleed, h + 2 * bleed).apply { postScale(1.16f, 1.16f, w / 2, top + cap / 2); postTranslate(0f, -3f * u) }
        val k = 1f - 0.45f * n // the glass dims with the room
        fun a(alpha: Float, rgb: Int = 0xFFFFFF) = ((alpha * k * 255).toInt().coerceIn(0, 255) shl 24) or rgb
        val far = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = a(0.55f, 0); maskFilter = BlurMaskFilter(max(1f, 3f * u * 2), BlurMaskFilter.Blur.NORMAL) }
        val near = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = a(0.5f, 0); maskFilter = BlurMaskFilter(max(1f, 0.8f * u * 2), BlurMaskFilter.Blur.NORMAL) }
        fun edge(alpha: Float, rgb: Int, width: Float, blur: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.style = Paint.Style.STROKE; strokeWidth = width; strokeJoin = Paint.Join.ROUND; color = a(alpha, rgb)
            if (blur > 0f) maskFilter = BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL)
        }
        val tint = ((style.accentColor ?: 0xFFFFFFFF) and 0xFFFFFF).toInt()
        val glow = edge(0.34f, tint, 2.6f * u, 1.6f * u)
        val lit = edge(0.85f, tint, 1.5f * u, 1.1f * u)
        val shade = edge(0.5f, 0x000510, 1.5f * u, 1.1f * u)
        // the clip keeps the inner half of the stroke: a hairline of light on every edge
        val rim = edge(0.75f, tint, max(1.5f * dp, 0.7f * u), 0f)
        val sheen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                x0, top, x0 + 60f * u, top + 42f * u,
                intArrayOf(a(0.30f), a(0.10f), a(0f), a(0f), a(0.12f)), floatArrayOf(0f, 0.34f, 0.46f, 0.8f, 1f), Shader.TileMode.CLAMP,
            )
        }
        val refract: Paint? = if (Build.VERSION.SDK_INT >= 33) runCatching { refractedBody(soft, body, path, u, w.toInt(), h.toInt(), ColorMatrixColorFilter(tone)) }.getOrNull() else null
        ui.color = fg
        ui.setShadowLayer(0.25f * label, 0f, 0.07f * label, 0x66000000)
        return@FaceCanvas {
            drawBitmap(bmp, full, photoP)
            if (showDate) { drawRect(-bleed, -bleed, w + bleed, 0.5f * h, scrim); drawText(date, mx, my + ui.capRatio() * label, ui) }
            save(); translate(1.4f * u, 2.4f * u); drawPath(path, far); restore()
            save(); translate(0.8f * u, 1.1f * u); drawPath(path, near); restore()
            save(); clipPath(path)
            if (refract != null && isHardwareAccelerated) drawRect(0f, 0f, w, h, refract) else drawBitmap(soft, body, bodyP) // a software canvas (an offscreen bitmap) cannot run a RuntimeShader
            drawPath(path, glow)
            save(); translate(-0.75f * u, -0.75f * u); drawPath(path, shade); restore()
            save(); translate(0.75f * u, 0.75f * u); drawPath(path, lit); restore()
            drawPath(path, rim)
            drawPath(path, sheen)
            restore()
        }
    }
}

/** AGSL of the refraction; [ev] writes a child lookup (`child.eval(p)` on devices, `sample(child, p)` in the older runtime Robolectric ships). */
private fun refractAgsl(ev: (String, String) -> String) = """
uniform shader photo;
uniform shader hmap;
uniform float e;
uniform float sr;
uniform float sg;
half4 main(float2 p) {
    half4 xp = ${ev("hmap", "p + float2(e, 0.0)")};
    half4 xm = ${ev("hmap", "p - float2(e, 0.0)")};
    half4 yp = ${ev("hmap", "p + float2(0.0, e)")};
    half4 ym = ${ev("hmap", "p - float2(0.0, e)")};
    float2 g = float2(0.5 * (xp.a - xm.a), 0.5 * (yp.a - ym.a));
    half4 cr = ${ev("photo", "p + g * sr")};
    half4 cg = ${ev("photo", "p + g * sg")};
    return half4(cr.r, cg.g, cg.b, 1.0);
}
""".trimIndent()

/**
 * The glass body with the mockup's edge refraction (`feDisplacementMap`, scale 18 for red and 14.5 for green / blue, in
 * mockup units, so x [u]): the digits blurred by 1.15 u are the height map, the slope across +-0.75 u says how far the
 * photo is read from. Needs a hardware canvas (a RuntimeShader), so the caller catches anything this throws.
 */
@androidx.annotation.RequiresApi(33)
private fun refractedBody(soft: Bitmap, body: Matrix, path: Path, u: Float, w: Int, h: Int, tone: ColorMatrixColorFilter): Paint {
    val mask = Bitmap.createBitmap(w, h, Bitmap.Config.ALPHA_8)
    Canvas(mask).drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.BLACK; maskFilter = BlurMaskFilter(max(1f, 2.3f * u), BlurMaskFilter.Blur.NORMAL) })
    val rs = runCatching { android.graphics.RuntimeShader(refractAgsl { c, at -> "$c.eval($at)" }) }.getOrElse { android.graphics.RuntimeShader(refractAgsl { c, at -> "sample($c, $at)" }) }
    rs.setInputShader("photo", BitmapShader(soft, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(body) })
    rs.setInputShader("hmap", BitmapShader(mask, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP))
    rs.setFloatUniform("e", 0.75f * u); rs.setFloatUniform("sr", 18f * u); rs.setFloatUniform("sg", 14.5f * u)
    return Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = rs; colorFilter = tone }
}
