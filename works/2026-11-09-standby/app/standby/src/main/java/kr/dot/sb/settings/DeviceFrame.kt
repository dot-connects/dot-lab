package kr.dot.sb.settings

import androidx.compose.ui.res.stringResource
import kr.dot.sb.R

import android.view.WindowManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * r6 option B "떠 있는 퍽" (mockups/redesign-r6/option-b.html): the preview is this phone, drawn straight on like a
 * product shot, floating just above a round charging puck. The screen has this phone's own proportions ([screenDp]); a
 * near-square screen (a Fold opened) gets a crease. Everything is Canvas gradients, so it stays crisp at any size.
 */

/** Overrides [screenDp] (screenshot tests draw long pages in a tall viewport that is not the phone's shape). */
val LocalScreenDp = androidx.compose.runtime.compositionLocalOf<Pair<Int, Int>?> { null }

/** The whole display of this window in dp, as (long side, short side): StandBy runs full screen, bars included. */
@Composable
internal fun screenDp(): Pair<Int, Int> {
    LocalScreenDp.current?.let { return it }
    val ctx = LocalContext.current
    val cfg = LocalConfiguration.current
    val density = LocalDensity.current.density
    return remember(cfg, density) {
        val wm = ctx.getSystemService(WindowManager::class.java)
        val b = runCatching { wm?.maximumWindowMetrics?.bounds }.getOrNull()
        val (w, h) = if (b != null && b.width() > 0 && b.height() > 0) (b.width() / density).roundToInt() to (b.height() / density).roundToInt()
        else cfg.screenWidthDp to cfg.screenHeightDp
        max(w, h) to min(w, h)
    }
}

// The object's own colours (a product render, not a settings surface: literal-ok throughout this file)
private val Ink = Color(0xFF1B2238)
private val RimStops = arrayOf(
    0f to Color(0xFFE6E8EC), 0.04f to Color(0xFF9BA0A8), 0.16f to Color(0xFF4A4E56), 0.55f to Color(0xFF2B2E34),
    0.86f to Color(0xFF3A3E45), 0.97f to Color(0xFF8E939B), 1f to Color(0xFFC9CCD1),
)
private val PuckSide = listOf(Color(0xFF7E838B), Color(0xFFCDD0D5), Color(0xFFECEDEF), Color(0xFFB9BDC3), Color(0xFF6F747C))

/** A soft elliptical shadow: a radial gradient squashed to [h] px tall, centred on [c], [w] px wide. */
private fun DrawScope.softOval(c: Offset, w: Float, h: Float, alpha: Float) {
    val r = w / 2
    scale(1f, h / w, c) {
        drawCircle(Brush.radialGradient(listOf(Ink.copy(alpha = alpha), Ink.copy(alpha = alpha * 0.35f), Color.Transparent), c, r), r, c)
    }
}

/**
 * The phone over its puck. [w] x [h] = the screen in dp at its real size (already oriented); it is scaled to the width
 * (minus the frame) and capped at [maxHeight]. [rotate] = the 세로로/가로로 chip on the frame's top edge.
 */
@Composable
internal fun DeviceStand(
    w: Int, h: Int, modifier: Modifier = Modifier, maxHeight: Dp = Dp.Infinity,
    rotate: (() -> Unit)? = null, portrait: Boolean = w < h, night: Float = 0f,
    overlay: @Composable BoxScope.(Float) -> Unit = {},
    content: @Composable BoxScope.() -> Unit,
) {
    BoxWithConstraints(modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        // a Fold opened is near square (1864 x 1408): thicker bezel, smaller corners, a crease
        val inner = max(w, h).toFloat() / min(w, h) < 1.5f
        val puckRoom = 54.dp
        val capW = maxWidth - 48.dp
        val capH = if (maxHeight == Dp.Infinity) capW * 2 else maxHeight - puckRoom - 16.dp
        val scale0 = min(capW.value / w, capH.value / h)
        val short0 = min(w, h) * scale0
        val bezel = (short0 * (if (inner) 0.04f else 0.028f)).coerceIn(3.5f, 12f).dp
        val rim = (short0 * 0.012f).coerceIn(1.6f, 3.2f).dp
        val frame = bezel + rim
        val scale = min((capW - frame * 2).value / w, (capH - frame * 2).value / h)
        val sw = (w * scale).dp
        val sh = (h * scale).dp
        val shortS = min(sw.value, sh.value)
        val screenR = (shortS * (if (inner) 0.055f else 0.115f)).coerceIn(5f, 34f).dp
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(top = 16.dp, bottom = 6.dp)) {
            Box {
                Phone(sw, sh, bezel, rim, screenR, inner, portrait) {
                    CompositionLocalProvider(LocalOnStage provides true, LocalPreviewPane provides null) {
                        PreviewFrame(w, h, Modifier.size(sw, sh), maxHeight = sh, radius = screenR, night = night, overlay = overlay, content = content)
                    }
                }
                if (rotate != null) Box(Modifier.align(Alignment.TopStart).offset(x = 16.dp, y = (-14).dp)) { RotateChip(portrait, rotate) }
            }
            Puck(sw + frame * 2, portrait)
        }
    }
}

/** The body: a titanium rim lit from the top left, black glass, side keys, the screen, a punch hole, a crease, glare. */
@Composable
private fun Phone(sw: Dp, sh: Dp, bezel: Dp, rim: Dp, screenR: Dp, inner: Boolean, portrait: Boolean, screen: @Composable () -> Unit) {
    val bodyR = screenR + bezel + rim
    Box(
        Modifier.size(sw + (bezel + rim) * 2, sh + (bezel + rim) * 2).drawBehind {
            val r = bodyR.toPx()
            val rimPx = rim.toPx()
            // the phone's own shadow on the wall behind: a tight one and a wide, low one (real blur, no rings)
            drawIntoCanvas { cv ->
                val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.TRANSPARENT }
                for ((blur, dy, a) in listOf(Triple(3.dp.toPx(), 2.dp.toPx(), 0.20f), Triple(14.dp.toPx(), 10.dp.toPx(), 0.20f))) {
                    paint.setShadowLayer(blur, 0f, dy, Ink.copy(alpha = a).toArgb())
                    paint.color = Ink.copy(alpha = 0.01f).toArgb()
                    cv.nativeCanvas.drawRoundRect(2f, 2f, size.width - 2f, size.height - 2f, r, r, paint)
                }
            }
            // side keys: the right edge held upright = the top edge lying down
            val key = Brush.verticalGradient(listOf(Color(0xFFC8CBD1), Color(0xFF5B6068)))
            val k = (rimPx * 1.2f).coerceAtLeast(2.dp.toPx())
            if (portrait) {
                val side = Brush.horizontalGradient(listOf(Color(0xFF5B6068), Color(0xFFC8CBD1)))
                drawRoundRect(side, Offset(size.width - k * 0.3f, size.height * 0.22f), Size(k, size.height * 0.12f), CornerRadius(k))
                drawRoundRect(side, Offset(size.width - k * 0.3f, size.height * 0.38f), Size(k, size.height * 0.06f), CornerRadius(k))
            } else {
                val (a, b) = if (inner) 0.18f to 0.32f else 0.24f to 0.40f
                drawRoundRect(key, Offset(size.width * (1 - a) - size.width * (if (inner) 0.11f else 0.13f), -k * 0.7f), Size(size.width * (if (inner) 0.11f else 0.13f), k), CornerRadius(k))
                drawRoundRect(key, Offset(size.width * (1 - b) - size.width * 0.06f, -k * 0.7f), Size(size.width * 0.06f, k), CornerRadius(k))
            }
            // titanium rim, light from above: a bright top lip, dark flanks, a softer lower lip
            drawRoundRect(Brush.verticalGradient(colorStops = RimStops), cornerRadius = CornerRadius(r))
            // a hairline specular line, strongest at the top left
            drawRoundRect(
                Brush.linearGradient(
                    0f to Color.White.copy(alpha = 0.55f), 0.22f to Color.Transparent, 0.78f to Color.Transparent, 1f to Color.White.copy(alpha = 0.18f),
                    start = Offset.Zero, end = Offset(size.width, size.height),
                ),
                topLeft = Offset(0.5f, 0.5f), size = Size(size.width - 1f, size.height - 1f), cornerRadius = CornerRadius(r), style = Stroke(1f),
            )
            // black glass inside the rim, a touch lighter at the top left
            drawRoundRect(
                Brush.radialGradient(listOf(Color(0xFF141519), Color(0xFF060607)), Offset(size.width * 0.2f, 0f), size.maxDimension * 0.9f),
                Offset(rimPx, rimPx), Size(size.width - rimPx * 2, size.height - rimPx * 2), CornerRadius(r - rimPx),
            )
        },
        Alignment.Center,
    ) {
        Box(
            Modifier.size(sw, sh).clip(RoundedCornerShape(screenR)).drawWithContent {
                drawContent()
                val s = min(size.width, size.height)
                if (inner) {
                    // the crease: a faint dark line with a lit edge either side
                    val cx = if (portrait) size.height / 2 else size.width / 2
                    val band = 10.dp.toPx()
                    val crease = listOf(Color.Transparent, Color.White.copy(alpha = 0.05f), Color.Black.copy(alpha = 0.16f), Color.White.copy(alpha = 0.05f), Color.Transparent)
                    if (portrait) drawRect(Brush.verticalGradient(crease, cx - band / 2, cx + band / 2), Offset(0f, cx - band / 2), Size(size.width, band))
                    else drawRect(Brush.horizontalGradient(crease, cx - band / 2, cx + band / 2), Offset(cx - band / 2, 0f), Size(band, size.height))
                }
                // punch hole: the short edge's middle on a bar phone lying down; the top right corner of a Fold's inner screen
                val cr = (s * (if (inner) 0.0175f else 0.025f)).coerceIn(2.5.dp.toPx(), 7.dp.toPx())
                val c = when {
                    inner -> Offset(size.width - cr * 2.6f, cr * 2.4f)
                    portrait -> Offset(size.width / 2, cr * 2.2f)
                    else -> Offset(cr * 2.2f, size.height / 2)
                }
                drawCircle(Brush.radialGradient(listOf(Color(0xFF3B4150), Color(0xFF0B0C10), Color(0xFF0B0C10), Color(0xFF23262E), Color(0xFF050506)), c + Offset(-cr * 0.3f, -cr * 0.3f), cr * 1.3f), cr, c)
                drawCircle(Color.White.copy(alpha = 0.08f), cr, c, style = Stroke(0.6.dp.toPx()))
                // glass glare: one faint sheet from the top left that fades out before the middle
                drawRect(
                    Brush.linearGradient(
                        0f to Color.White.copy(alpha = 0.09f), 0.30f to Color.White.copy(alpha = 0.035f), 0.44f to Color.Transparent,
                        start = Offset.Zero, end = Offset(size.width * 0.92f, size.width * 0.37f),
                    ),
                )
            },
        ) { screen() }
    }
}

/** The round charging puck under the phone: the phone's shadow on its top face, a turned side, a contact and long ground shadow. */
@Composable
private fun Puck(bodyW: Dp, portrait: Boolean) {
    Canvas(Modifier.fillMaxWidth().height(54.dp)) {
        val cx = size.width / 2
        val pw = (bodyW.toPx() * (if (portrait) 0.62f else 0.34f)).coerceIn(84.dp.toPx(), 170.dp.toPx())
        val topH = pw * 0.15f
        val sideH = pw * 0.12f
        val y0 = 12.dp.toPx()
        val bottom = y0 + topH / 2 + sideH + topH / 2
        // long ground shadow to the lower right (light from the top left), then the tight contact shadow
        softOval(Offset(cx + pw * 0.45f, bottom + 2.dp.toPx()), pw * 2.4f, 22.dp.toPx(), 0.13f)
        softOval(Offset(cx, bottom - 1.dp.toPx()), pw * 1.16f, 12.dp.toPx(), 0.42f)
        // the side band: from the top face's middle line down, closed by the bottom half-ellipse
        val top = Rect(cx - pw / 2, y0, cx + pw / 2, y0 + topH)
        val side = Path().apply {
            moveTo(top.left, top.center.y)
            lineTo(top.left, top.center.y + sideH)
            arcTo(Rect(top.left, top.top + sideH, top.right, top.bottom + sideH), 180f, -180f, false)
            lineTo(top.right, top.center.y)
            close()
        }
        drawPath(side, Brush.horizontalGradient(0f to PuckSide[0], 0.3f to PuckSide[1], 0.46f to PuckSide[2], 0.7f to PuckSide[3], 1f to PuckSide[4], startX = top.left, endX = top.right))
        // the top face, lit from the upper left, a bright rim
        drawOval(
            Brush.radialGradient(listOf(Color.White, Color(0xFFE3E5E8), Color(0xFFBFC3C9)), Offset(top.left + pw * 0.35f, top.top + topH * 0.3f), pw * 0.75f),
            top.topLeft, top.size,
        )
        drawOval(Color.White.copy(alpha = 0.9f), top.topLeft, top.size, style = Stroke(0.8.dp.toPx()))
        // the magnet ring, very faint
        drawOval(Ink.copy(alpha = 0.10f), Offset(top.left + pw * 0.28f, top.top + topH * 0.22f), Size(pw * 0.44f, topH * 0.56f), style = Stroke(1.dp.toPx()))
        // the hovering phone's shadow falling on the top face
        softOval(Offset(cx, top.center.y), pw * 1.5f, topH * 0.9f, 0.26f)
    }
}

/** The 세로로 / 가로로 chip that sits on the frame's top edge. */
@Composable
private fun RotateChip(portrait: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.height(30.dp).clip(RoundedCornerShape(50)).background(SK.sel).clickable(onClickLabel = stringResource(if (portrait) R.string.more_rotate_to_landscape else R.string.more_rotate_to_portrait), onClick = onClick)
            .padding(start = 8.dp, end = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Canvas(Modifier.size(16.dp)) {
            val s = size.minDimension
            val (pw, ph) = if (portrait) s * 0.7f to s * 0.46f else s * 0.46f to s * 0.7f
            drawRoundRect(SK.onSel, Offset((s - pw) / 2, (s - ph) / 2), Size(pw, ph), CornerRadius(s * 0.1f), style = Stroke(s / 11f))
        }
        T(stringResource(if (portrait) R.string.more_landscape else R.string.more_portrait), 12.sp, 700, SK.onSel, Modifier.padding(start = 5.dp), maxLines = 1)
    }
}
