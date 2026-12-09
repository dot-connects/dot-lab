package kr.dot.wherepark.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** A die face: unit normal, two in-face axes (u right, v down) and its pip count. Opposite faces add up to 7. */
private class Face(val n: FloatArray, val u: FloatArray, val v: FloatArray, val pips: Int)

private val FACES = listOf(
    Face(floatArrayOf(0f, 0f, 1f), floatArrayOf(1f, 0f, 0f), floatArrayOf(0f, -1f, 0f), 1),
    Face(floatArrayOf(0f, 0f, -1f), floatArrayOf(-1f, 0f, 0f), floatArrayOf(0f, -1f, 0f), 6),
    Face(floatArrayOf(1f, 0f, 0f), floatArrayOf(0f, 0f, -1f), floatArrayOf(0f, -1f, 0f), 2),
    Face(floatArrayOf(-1f, 0f, 0f), floatArrayOf(0f, 0f, 1f), floatArrayOf(0f, -1f, 0f), 5),
    Face(floatArrayOf(0f, 1f, 0f), floatArrayOf(1f, 0f, 0f), floatArrayOf(0f, 0f, 1f), 3),
    Face(floatArrayOf(0f, -1f, 0f), floatArrayOf(1f, 0f, 0f), floatArrayOf(0f, 0f, -1f), 4),
)

private val PIPS = mapOf(
    1 to listOf(0f to 0f), 2 to listOf(-.5f to -.5f, .5f to .5f), 3 to listOf(-.5f to -.5f, 0f to 0f, .5f to .5f),
    4 to listOf(-.5f to -.5f, .5f to -.5f, -.5f to .5f, .5f to .5f),
    5 to listOf(-.5f to -.5f, .5f to -.5f, 0f to 0f, -.5f to .5f, .5f to .5f),
    6 to listOf(-.5f to -.55f, .5f to -.55f, -.5f to 0f, .5f to 0f, -.5f to .55f, .5f to .55f),
)

/** Rest pose shows top, front and left at once; every roll lands on a quarter turn of it. */
private const val REST_X = 25f
private const val REST_Y = 35f
private val LIGHT = floatArrayOf(-.35f, .6f, .72f)
private val FACE_DARK = Color(0xFFD3CFC8)
private val PIP = Color(0xFF1D1C1A)

/** Rotate about x then y; returns the turned point (y up, z toward the viewer). */
private fun turn(p: FloatArray, rx: Float, ry: Float): FloatArray {
    val a = Math.toRadians(rx.toDouble()); val b = Math.toRadians(ry.toDouble())
    val x1 = p[0] * cos(b) + p[2] * sin(b); val z1 = -p[0] * sin(b) + p[2] * cos(b)
    val y2 = p[1] * cos(a) - z1 * sin(a); val z2 = p[1] * sin(a) + z1 * cos(a)
    return floatArrayOf(x1.toFloat(), y2.toFloat(), z2.toFloat())
}

/**
 * Mockup "주사위 버튼" round 3, variant 2: the button is a white die that tumbles to a new pose on each tap.
 * Drawn as a projected cube (back faces culled, each face lit by its angle to the light), 46 dp.
 */
@Composable
fun DiceButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val rx = remember { Animatable(REST_X) }
    val ry = remember { Animatable(REST_Y) }
    val scope = rememberCoroutineScope()
    Box(modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).clickable {
        onClick()
        val sign = if (Random.nextBoolean()) 1 else -1
        val tx = rx.targetValue + 90f * (2 + Random.nextInt(3)) * sign
        val ty = ry.targetValue + 90f * (2 + Random.nextInt(3))
        val ease = tween<Float>(650, easing = CubicBezierEasing(.2f, .8f, .25f, 1f))
        scope.launch { rx.animateTo(tx, ease) }
        scope.launch { ry.animateTo(ty, ease) }
    }.semantics { contentDescription = "아무 차나"; role = Role.Button }, Alignment.Center) {
        Canvas(Modifier.size(46.dp)) {
            val c = Offset(size.width / 2, size.height / 2)
            val half = size.minDimension * .25f
            // soft floor shadow
            drawOval(Brush.radialGradient(listOf(Color(0x33000000), Color.Transparent), Offset(c.x, c.y + half * 1.45f), half * 1.3f),
                Offset(c.x - half * 1.3f, c.y + half * 1.05f), Size(half * 2.6f, half * .8f))
            fun proj(p: FloatArray): Offset {
                val k = 4.2f / (4.2f - p[2])   // mild perspective
                return Offset(c.x + p[0] * half * k, c.y - p[1] * half * k)
            }
            val corner = PathEffect.cornerPathEffect(half * .28f)
            FACES.map { f -> f to turn(f.n, rx.value, ry.value) }.filter { it.second[2] > 0.02f }.sortedBy { it.second[2] }.forEach { (f, n) ->
                fun at(du: Float, dv: Float) = proj(turn(FloatArray(3) { f.n[it] + f.u[it] * du + f.v[it] * dv }, rx.value, ry.value))
                val path = Path().apply {
                    val q = listOf(at(-1f, -1f), at(1f, -1f), at(1f, 1f), at(-1f, 1f))
                    moveTo(q[0].x, q[0].y); q.drop(1).forEach { lineTo(it.x, it.y) }; close()
                }
                val lit = (n[0] * LIGHT[0] + n[1] * LIGHT[1] + n[2] * LIGHT[2]).coerceIn(0f, 1f)
                drawPath(path, lerp(FACE_DARK, Color.White, .35f + .65f * lit), style = androidx.compose.ui.graphics.drawscope.Fill)
                drawPath(path, Color(0x22000000), style = Stroke(width = 1.dp.toPx(), pathEffect = corner))
                val r = half * .17f * (.55f + .45f * n[2])
                PIPS.getValue(f.pips).forEach { (u, v) -> drawCircle(PIP, r, at(u * 1.1f, v * 1.1f)) }
            }
        }
    }
}
