package kr.dot.wherepark.ui

import android.annotation.SuppressLint
import android.content.Context
import android.provider.Settings
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text
import androidx.compose.ui.text.font.FontWeight
import kotlinx.coroutines.launch
import kr.dot.wherepark.core.Look
import kr.dot.wherepark.ads.AdAsk
import kr.dot.wherepark.ads.AdGate
import kr.dot.wherepark.ads.AdSheet
import kr.dot.wherepark.ads.AdTicket
import kr.dot.wherepark.ads.SHAPE_NAMES
import kr.dot.wherepark.ads.Unlocks
import kr.dot.wherepark.ads.shapeName
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.key
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import kotlin.math.abs
import kotlin.math.sign
import kotlin.random.Random

object CarArt {
    private val ids = HashMap<String, Int>()

    /** The look's drawable (res/drawable-nodpi/car_*.webp, kept by res/raw/keep_looks.xml), or 0 when missing. */
    /** The look this phone draws [car] with: this phone's own pick for someone else's car, else the owner's. */
    fun lookOf(ctx: Context, car: kr.dot.wherepark.core.Car): Look =
        AppPrefs.lookOverride(ctx, car.id)?.let(Look::fromColor) ?: Look.fromColor(car.color)

    @SuppressLint("DiscouragedApi")   // 72 generated names; a when-table would just repeat Look's lists
    @DrawableRes fun res(ctx: Context, look: Look): Int = synchronized(ids) {
        ids.getOrPut(look.res) { ctx.resources.getIdentifier(look.res, "drawable", ctx.packageName) }
    }
}

/** A car look, fitted into [modifier]'s box (pictures are 640x400 with one baseline, so every look reads the same size). [dim] = a locked shape. */
@Composable
fun CarImage(look: Look, modifier: Modifier = Modifier, dim: Boolean = false) {
    val id = CarArt.res(LocalContext.current, look)
    if (id != 0) Image(painterResource(id), null, modifier, contentScale = ContentScale.Fit,
        alpha = if (dim) .45f else 1f, colorFilter = if (dim) ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(.4f) }) else null)
}

private fun chip(paint: String): Brush {
    val (body, roof) = Look.PAINT_COLORS.getValue(paint)
    return Brush.verticalGradient(0f to Color(roof), .44f to Color(roof), .44f to Color(body), 1f to Color(body))
}

/**
 * Pick a car (design v11): shapes slide sideways without end, the shape's 4 paints sit under it, and the dice jumps
 * to any shape in any paint. No names, no page dots.
 * plan-v5: shapes outside [Unlocks.FREE] are locked until one rewarded ad; a locked shape is shown dimmed with a badge and
 * an orange "광고 보고 이 모양 열기" button under the card. The "잠긴 차 숨기기" chip takes locked shapes out of the pager and the dice.
 */
/** [freeOnly] = first run: only the shapes that are open from the start, no locks and no ads (r61 W4). */
@Composable
fun CarPicker(look: Look, onChange: (Look) -> Unit, modifier: Modifier = Modifier, freeOnly: Boolean = false) {
    val ctx = LocalContext.current
    val n = Look.SHAPES.size
    // paint chosen per shape while browsing, so sliding back keeps it
    val paints = remember { IntArray(n).also { it[look.shape] = look.paint } }
    // the dice avoids the last few looks and shapes, so it feels random instead of circling the same cars
    val recent = remember { ArrayDeque<Look>() }
    val gate = remember { AdGate() }
    val hide = Unlocks.hide(ctx)
    val open = Unlocks.openSet(ctx)
    val anyLocked = !freeOnly && open.size < Look.SHAPES.size
    val vis = Look.SHAPES.indices.filter { if (freeOnly) Look.SHAPES[it] in Unlocks.FREE else !hide || it in open }
    val locked = look.shape !in open
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        WCard(pad = 0.dp) {
            key(vis) { PickerBody(look, onChange, vis, open, paints, recent, ctx, hide && !freeOnly, anyLocked) }
        }
        if (locked) {
            Btn("광고 보고 이 모양 열기", BtnKind.ACC, lead = { Ic("play", 16.dp, Wp.ON_ACC, stroke = 2.2f) }) {
                val s = look.shape
                gate.request(ctx, AdAsk.shape(look, shapeName(s)) { Unlocks.unlock(ctx, s); AdTicket.use(ctx, "shape:$s") })
            }
            Text("${Unlocks.FREE.joinToString("·") { SHAPE_NAMES[it] ?: it }}은 바로 쓸 수 있어요", Modifier.fillMaxWidth(),
                style = ts(13.sp, color = Wp.MU), textAlign = TextAlign.Center)
        }
    }
    AdSheet(gate)
}

@Composable
private fun PickerBody(look: Look, onChange: (Look) -> Unit, vis: List<Int>, open: Set<Int>, paints: IntArray, recent: ArrayDeque<Look>, ctx: Context,
                       hide: Boolean, anyLocked: Boolean) {
    val m = vis.size
    val at = vis.indexOf(look.shape).coerceAtLeast(0)
    val start = remember { Int.MAX_VALUE / 2 - (Int.MAX_VALUE / 2) % m }
    val pager = rememberPagerState(initialPage = start + at) { Int.MAX_VALUE }
    val scope = rememberCoroutineScope()
    val cur by rememberUpdatedState(look)
    val change by rememberUpdatedState(onChange)
    LaunchedEffect(pager) {
        snapshotFlow { vis[pager.settledPage % m] }.collect { s -> if (s != cur.shape) change(Look(s, paints[s])) }
    }
    Box(Modifier.fillMaxWidth().height(170.dp)) {
        HorizontalPager(pager, Modifier.fillMaxWidth().height(170.dp).padding(horizontal = 40.dp), beyondViewportPageCount = 1) { page ->
            val s = vis[page % m]
            val lk = s !in open
            Box(Modifier.fillMaxWidth().height(160.dp), Alignment.Center) {
                CarImage(Look(s, if (s == look.shape) look.paint else paints[s]), Modifier.fillMaxWidth().height(160.dp).padding(8.dp), dim = lk)
                if (lk) Row(Modifier.clip(CircleShape).background(Wp.FG).padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Ic("lock", 14.dp, Color.White, stroke = 2.2f)
                    Text("잠긴 모양", style = ts(13.sp, FontWeight.Bold, Color.White, lh = 1.2f))
                }
            }
        }
        Arrow("‹", Modifier.align(Alignment.CenterStart).padding(start = 6.dp)) { scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } }
        Arrow("›", Modifier.align(Alignment.CenterEnd).padding(end = 6.dp)) { scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } }
        // "잠긴 차 숨기기" chip (round 2, variant 2): only while something is locked
        if (anyLocked || hide) Box(Modifier.align(Alignment.TopEnd).padding(top = 4.dp, end = 4.dp).heightIn(min = 44.dp).clip(CircleShape)
            .clickable {
                val on = !hide
                if (on && look.shape !in open) open
                    .minByOrNull { (it - look.shape + Look.SHAPES.size) % Look.SHAPES.size }?.let { onChange(Look(it, paints[it])) }
                Unlocks.setHide(ctx, on)
            }.semantics { role = Role.Switch; stateDescription = if (hide) "켜짐" else "꺼짐" }.padding(6.dp), Alignment.Center) {
            Row(Modifier.height(32.dp).clip(CircleShape).background(if (hide) Wp.FG else Wp.BG).padding(start = 8.dp, end = 11.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Ic(if (hide) "lockx" else "lock", 15.dp, if (hide) Color.White else Wp.MU)
                Text(if (hide) "잠긴 차 숨김" else "잠긴 차 숨기기", style = ts(12.5.sp, FontWeight.Bold, if (hide) Color.White else Wp.MU, lh = 1.2f))
            }
        }
    }
    Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Look.PAINTS_OF[look.shape].forEachIndexed { i, p ->
            val on = i == look.paint
            Box(Modifier.size(36.dp).clip(CircleShape).border(2.dp, if (on) Wp.FG else Color.Transparent, CircleShape).padding(4.dp)
                .clip(CircleShape).background(chip(p)).border(1.dp, Color(0x1F000000), CircleShape)
                .clickable { paints[look.shape] = i; onChange(Look(look.shape, i)) }
                .semantics { contentDescription = "색 ${i + 1}" })
        }
        Spacer(Modifier.weight(1f))
        DiceButton({
            recent.addLast(look); while (recent.size > 8) recent.removeFirst()
            val avoidShapes = recent.takeLast(3).map { it.shape }.toSet()
            // locked shapes come up too unless they are hidden (plan-v5); the pool is what the pager shows
            val pool = vis.flatMap { s -> Look.PAINTS_OF[s].indices.map { Look(s, it) } }
            val avoid = recent.map { it.id }.toSet()
            val next = pool.filter { it.id !in avoid && it.shape !in avoidShapes }.ifEmpty { pool.filter { it.id != look.id } }.ifEmpty { pool }
                .random(Random.Default)
            paints[next.shape] = next.paint
            onChange(next)
            scope.launch {
                val c = pager.currentPage % m
                val d = (vis.indexOf(next.shape) - c + m) % m
                pager.animateScrollToPage(pager.currentPage + if (d > m / 2) d - m else d)
            }
        })
    }
}

@Composable
private fun Arrow(text: String, modifier: Modifier, onClick: () -> Unit) =
    Box(modifier.size(32.dp).clip(CircleShape).background(Wp.BG).clickable(onClick = onClick), Alignment.Center) {
        Text(text, style = ts(18.sp, FontWeight.Bold))
    }

/**
 * Start screen (design v11): expensive cars drift left without end. A drag moves the row, a fling speeds it up and
 * the row keeps the fling's direction, easing back to the cruise speed. Still when the system turns animations off.
 */
@Composable
fun Parade(looks: List<Look>, modifier: Modifier = Modifier, carH: Dp = 66.dp, gap: Dp = 22.dp) {
    val ctx = LocalContext.current
    val still = remember { Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
    val px = with(LocalDensity.current) { 1.dp.toPx() }
    val cruise = 34f * px
    var x by remember { mutableFloatStateOf(0f) }
    var span by remember { mutableFloatStateOf(1f) }        // width of one copy of the row
    var v by remember { mutableFloatStateOf(-cruise) }
    var dir by remember { mutableFloatStateOf(-1f) }
    var dragging by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(still) {
        var last = 0L
        while (true) withFrameNanos { t ->
            val dt = if (last == 0L) 0f else ((t - last) / 1e9f).coerceAtMost(.05f)
            last = t
            if (dragging == 0f) {
                val target = if (still) 0f else dir * cruise
                v += (target - v) * (dt * 1.6f).coerceAtMost(1f)
                x += v * dt
            }
            if (span > 1f) x = ((x % span) - span) % span
        }
    }
    val carW = carH * 1.6f
    Box(modifier.fillMaxWidth().height(carH + 20.dp).clipToBounds()
        .drawWithContent {
            drawContent()   // ends fade into the page colour (an offscreen DstIn mask left hairlines at the layer edges)
            drawRect(Brush.horizontalGradient(0f to Wp.BG, .12f to Wp.BG.copy(alpha = 0f), .88f to Wp.BG.copy(alpha = 0f), 1f to Wp.BG))
        }
        .pointerInput(Unit) {
            val tracker = VelocityTracker()
            detectHorizontalDragGestures(
                onDragStart = { dragging = 1f; tracker.resetTracking() },
                onDragEnd = {
                    val vel = tracker.calculateVelocity().x.coerceIn(-1600f * px, 1600f * px)
                    v = vel; if (abs(vel) > 20f * px) dir = sign(vel); dragging = 0f
                },
                onDragCancel = { dragging = 0f },
            ) { change, dx -> tracker.addPosition(change.uptimeMillis, change.position); x += dx }
        }) {
        Row(Modifier.wrapContentWidth(Alignment.Start, unbounded = true).graphicsLayer { translationX = x }.onSizeChanged { span = it.width / 2f }, verticalAlignment = Alignment.Bottom) {
            repeat(2) { looks.forEach { l -> CarImage(l, Modifier.width(carW).height(carH)); Spacer(Modifier.width(gap)) } }
        }
    }
}
