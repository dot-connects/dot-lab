package kr.dot.wherepark.ui

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.random.Random

/** Pip spots per count, in face units around the centre (x right, y down). */
private val PIPS = mapOf(
    1 to listOf(0f to 0f), 2 to listOf(-1f to -1f, 1f to 1f), 3 to listOf(-1f to -1f, 0f to 0f, 1f to 1f),
    4 to listOf(-1f to -1f, 1f to -1f, -1f to 1f, 1f to 1f),
    5 to listOf(-1f to -1f, 1f to -1f, 0f to 0f, -1f to 1f, 1f to 1f),
    6 to listOf(-1f to -1f, 1f to -1f, -1f to 0f, 1f to 0f, -1f to 1f, 1f to 1f),
)
private val PIP = Color(0xFF1D1C1A)
private val ONE = Color(0xFFFF6A13)
private val EDGE = Color(0xFFCFCAC2)

/** Isometric faces in a 48-unit box: affine (a, b, c, d, e, f) maps a unit square onto the face, plus its two-stop shade. */
private class Face(val m: FloatArray, val from: Color, val to: Color, val diagonal: Boolean)
private val TOP = Face(floatArrayOf(17f, 9.5f, -17f, 9.5f, 24f, 5f), Color.White, Color(0xFFF4F2EE), true)
private val LEFT = Face(floatArrayOf(17f, 9.5f, 0f, 19f, 7f, 14.5f), Color(0xFFEBE8E3), Color(0xFFDCD8D1), false)
private val RIGHT = Face(floatArrayOf(17f, -9.5f, 0f, 19f, 24f, 24f), Color(0xFFD9D5CE), Color(0xFFC7C2BA), false)

private val OUTLINE = Path().apply {
    moveTo(24f, 5f); lineTo(41f, 14.5f); lineTo(41f, 33.5f); lineTo(24f, 43f); lineTo(7f, 33.5f); lineTo(7f, 14.5f); close()
}

private fun DrawScope.face(f: Face, pips: Int) = withTransform({
    val m = f.m
    transform(Matrix(floatArrayOf(m[0], m[1], 0f, 0f, m[2], m[3], 0f, 0f, 0f, 0f, 1f, 0f, m[4], m[5], 0f, 1f)))
}) {
    val shade = if (f.diagonal) Brush.linearGradient(listOf(f.from, f.to), Offset.Zero, Offset(1f, 1f))
        else Brush.verticalGradient(listOf(f.from, f.to), 0f, 1f)
    drawRoundRect(shade, Offset(.05f, .05f), Size(.9f, .9f), CornerRadius(.2f))
    PIPS.getValue(pips).forEach { (x, y) ->
        drawCircle(if (pips == 1) ONE else PIP, if (pips == 1) .13f else .085f, Offset(.5f + x * .25f, .5f + y * .25f))
    }
}

/** Keyframes of one hop (mockup v9, die 1): time, lift (units up), turn (degrees), x scale, y scale. */
private val HOP = listOf(
    floatArrayOf(0f, 0f, 0f, 1f, 1f), floatArrayOf(.30f, 12f, 160f, .92f, .92f), floatArrayOf(.62f, 0f, 340f, 1.06f, .9f),
    floatArrayOf(.80f, 0f, 360f, .97f, 1.03f), floatArrayOf(1f, 0f, 360f, 1f, 1f),
)

private fun hopAt(p: Float): FloatArray {
    val i = HOP.indexOfLast { it[0] <= p }.coerceIn(0, HOP.size - 2)
    val (s, e) = HOP[i] to HOP[i + 1]
    val k = FastOutSlowInEasing.transform(((p - s[0]) / (e[0] - s[0])).coerceIn(0f, 1f))
    return FloatArray(5) { s[it] + (e[it] - s[it]) * k }
}

/**
 * Mockup v9 die 1 (operator 12-10): a white rounded die drawn flat (three iso faces, the single pip orange).
 * A tap hops and spins it once and the pips change mid-air. Draws only while it moves.
 */
@Composable
fun DiceButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val still = remember { Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
    val p = remember { Animatable(1f) }
    var faces by remember { mutableStateOf(Triple(1, 3, 2)) }
    val scope = rememberCoroutineScope()
    Box(modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).clickable {
        onClick()
        val next = Triple(1 + Random.nextInt(6), 1 + Random.nextInt(6), 1 + Random.nextInt(6))
        if (still) { faces = next; return@clickable }
        scope.launch { p.snapTo(0f); p.animateTo(1f, tween(620, easing = LinearEasing)) }
        scope.launch { delay(230); faces = next }
    }.semantics { contentDescription = "아무 차나"; role = Role.Button }, Alignment.Center) {
        Canvas(Modifier.size(48.dp)) {
            val u = size.minDimension / 48f
            // floor shadow stays put while the die hops
            drawOval(Brush.radialGradient(listOf(Color(0x33000000), Color.Transparent), Offset(24f * u, 41f * u), 14f * u),
                Offset(10f * u, 37f * u), Size(28f * u, 8f * u))
            val h = hopAt(p.value)   // time, lift, turn, x scale, y scale
            withTransform({
                scale(u, u, Offset.Zero)
                translate(0f, -h[1])
                rotate(h[2], Offset(24f, 24f))
                scale(h[3], h[4], Offset(24f, 24f))
            }) {
                drawPath(OUTLINE, EDGE)
                drawPath(OUTLINE, EDGE, style = Stroke(5f, join = StrokeJoin.Round))
                face(TOP, faces.first); face(LEFT, faces.second); face(RIGHT, faces.third)
            }
        }
    }
}
