package kr.dot.sb.ui.cards

import kr.dot.sb.R
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import kr.dot.sb.data.Region
import kr.dot.sb.data.rememberWeekStart
import kr.dot.sb.model.FontId
import kr.dot.sb.ui.clock.FaceCanvas
import kr.dot.sb.ui.clock.capRatio
import kr.dot.sb.ui.clock.rememberClockTypeface
import kr.dot.sb.ui.clock.rememberUi
import kr.dot.sb.ui.clock.uiPaint
import kr.dot.sb.ui.state.StandbyState
import kr.dot.sb.ui.theme.Hsl
import java.time.DayOfWeek
import kotlin.math.max
import kotlin.math.min

/** Whether the 큰 날짜 month fits a [w] x [h] dp content box with [weeks] rows: 12 dp digits (19.5 dp cells, 19 dp rows) under a head line. */
internal fun bigDateGrid(w: Float, h: Float, weeks: Int): Boolean = w / 7 >= 19.5f && h / (weeks + 2.1f) >= 19f

/**
 * 달력 · 큰 날짜 (mockups/homeview-faces.src.html `.cal4`, 11-30): on the card's own plate (or an optional pale paper one), the day as a huge tinted number
 * behind this month's grid (from the region's first weekday; Sundays red, Saturdays blue, the neighbouring months' days grey, today on a red disc), a
 * dot under days with events. Head: "11월 2026" and the weekday. A slot too small for 12 dp digits keeps the head and
 * the big number (a wide one adds this week beside it). Night: the theme's night plate, everything in the night ink.
 */
@Composable
internal fun BigDateCalendar(e: Env, state: StandbyState, accent: Long? = null, paper: Boolean = false) {
    val n = e.ink.night
    // ground: the card's own plate (a dark board or a light theme), or the optional pale paper plate
    val g = if (paper) 0 else if (e.ink.tokens.light) 1 else 2
    val hue = Hsl.toHsl(Color(accent ?: 0xFF4FB2E6))[0].let { if (accent == null) 203f else it }
    fun hs(s: Float, l: Float, hh: Float = hue) = Color.hsl((hh % 360f + 360f) % 360f, s, l)
    fun pick(own: Color, light: Color, dark: Color, night: Long): Color = lerp(when (g) { 0 -> own; 1 -> light; else -> dark }, Color(night), n)
    val nun = rememberClockTypeface(FontId.ROUNDED, 800)
    val num = remember(nun) { uiPaint(nun, 700).apply { fontFeatureSettings = "tnum" } }
    val big = remember(nun) { uiPaint(nun, 900).apply { letterSpacing = -0.045f } }
    val ui = rememberUi(700)
    val today = e.today
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val ws = rememberWeekStart()
    val DOW = Region.weekNames(ctx.resources.getStringArray(R.array.card_dow_narrow), ws)
    val sunCol = Region.column(DayOfWeek.SUNDAY, ws); val satCol = Region.column(DayOfWeek.SATURDAY, ws)
    val first = today.withDayOfMonth(1)
    val lead = Region.column(first.dayOfWeek, ws)
    val days = today.lengthOfMonth()
    val weeks = (lead + days + 6) / 7
    val prevDays = first.minusDays(1).dayOfMonth
    val marked = remember(state.upcoming, today) { state.upcoming.mapNotNull { it.date }.filter { it.month == today.month && it.year == today.year }.map { it.dayOfMonth }.toSet() }
    val radius = e.plateRadius
    val pad = e.p7

    FaceCanvas(Modifier.fillMaxSize()) {
        val w = size.width; val h = size.height; val dp = 1.dp.toPx()
        val p = pad.toPx(); val iw = w - 2 * p; val ih = h - 2 * p
        val r = radius.toPx()
        val clip = Path().apply { addRoundRect(0f, 0f, w, h, r, r, Path.Direction.CW) }
        val paper = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, 0f, h, Color(0xFFF8F9FB).copy(alpha = 1f - n).toArgb(), Color(0xFFE8ECF1).copy(alpha = 1f - n).toArgb(), Shader.TileMode.CLAMP)
        }
        val grid = bigDateGrid(iw / dp, ih / dp, weeks)
        val dayText = today.dayOfMonth.toString()
        val wk = ctx.dowLong(today); val month = ctx.dateMonth(today); val year = " ${today.year}"

        // ---- sizes
        // rows: head 1.25, weekday letters 0.85, then the weeks
        val rowH = if (grid) min(ih / (weeks + 2.1f), iw / 7 * 1.15f) else 0f
        val gw = if (grid) min(iw, 7 * rowH * 1.45f) else iw
        val cell = gw / 7
        val fs = min(rowH / 1.6f, cell * 0.62f)
        val headF = if (grid) fs * 1.05f else (0.12f * min(w, h)).coerceIn(13 * dp, 22 * dp)
        ui.textSize = headF
        val headCap = ui.capRatio() * headF
        val gx = (w - gw) / 2
        val gridH = if (grid) rowH * (weeks + 2.1f) else 0f
        val gy = (h - gridH) / 2
        // the big day: behind the grid (cap 78 % of the card), or the card's content when there is no grid
        big.textSize = 100f
        val bigCapR = big.capRatio(); val bigEm = big.measureText(if (dayText.length == 1) "0" else "00") / 100f
        val bigTop = if (grid) 0f else p + headCap + 0.6f * headF
        val bigF = if (grid) min(0.78f * h / bigCapR, 0.94f * w / bigEm) else min((h - p - bigTop) / bigCapR, iw / bigEm)
        big.textSize = bigF
        val bigCap = bigCapR * bigF
        val bigBase = if (grid) 0.54f * h + bigCap / 2 else bigTop + bigCap + (h - p - bigTop - bigCap) / 2
        val bigX = if (grid) (w - big.measureText(dayText)) / 2 else p - 0.04f * bigF
        val bigHi = pick(hs(0.88f, 0.88f), hs(0.70f, 0.84f), hs(0.60f, 0.34f), 0xFF3A0000)
        val bigLo = pick(hs(0.80f, 0.77f), hs(0.62f, 0.72f), hs(0.62f, 0.26f), 0xFF3A0000)
        big.shader = LinearGradient(0f, bigBase - bigCap, 0f, bigBase, bigHi.toArgb(), bigLo.toArgb(), Shader.TileMode.CLAMP)

        val night2 = 0xFFA80000
        val ink = pick(Color(0xFF24242A), Color(0xFF1B2238), Color(0xFFF1F0EC), 0xFFFC0000).toArgb(); val head = ink
        val blue = pick(hs(0.65f, 0.40f), hs(0.65f, 0.40f), hs(0.75f, 0.70f), night2).toArgb()
        val sat = pick(hs(0.72f, 0.40f, 212f), hs(0.72f, 0.40f, 212f), hs(0.85f, 0.72f, 212f), night2).toArgb()
        val red = pick(Color(0xFFD0382D), Color(0xFFD0382D), Color(0xFFFF6B5E), night2).toArgb()
        val grey = pick(Color(0xFF6D727A), Color(0xFF6D727A), Color(0xFF9A9AA2), night2).toArgb()
        val other = pick(Color(0xFF24242A).copy(alpha = 0.26f), Color(0xFF1B2238).copy(alpha = 0.28f), Color.White.copy(alpha = 0.24f), 0x73A80000).toArgb()
        val discC = lerp(Color(accent ?: 0xFFD0382D), Color(0xFFFC0000), n)
        val disc = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = discC.toArgb()
            if (n < 0.5f) setShadowLayer(0.16f * rowH, 0f, 0.06f * rowH, discC.copy(alpha = 0.35f).toArgb())
        }
        val onDisc = lerp(Color(0xFFFFFFFF), Color(0xFF000000), n).toArgb()
        val dot = Paint(Paint.ANTI_ALIAS_FLAG)

        return@FaceCanvas draw@{
            save(); clipPath(clip)
            if (g == 0 && n < 1f) drawRect(0f, 0f, w, h, paper)
            drawText(dayText, bigX, bigBase, big)
            restore()
            ui.textSize = headF
            if (!grid) {
                // head only: "11월 월요일", the weekday alone when both do not fit
                val both = ui.measureText("$month $wk") <= iw
                var x = p
                if (both) { ui.color = head; drawText(month, x, p + headCap, ui); x += ui.measureText("$month ") }
                ui.color = blue; drawText(wk, x, p + headCap, ui)
                // a wide slot: this week beside the number (letters over days, today on its disc)
                val sx = bigX + big.measureText(dayText) + 0.12f * bigF
                val sc = (w - p - sx) / 7
                if (sc >= 20 * dp && bigCap >= 44 * dp) {
                    val sf = min(sc * 0.56f, 0.3f * bigCap)
                    val sr = sf * 1.7f
                    val sy = bigBase - bigCap / 2 - sr * 0.9f
                    val start = today.minusDays(Region.column(today.dayOfWeek, ws).toLong())
                    num.textSize = sf; ui.textSize = sf * 0.72f
                    val nc = num.capRatio() * sf; val lc = ui.capRatio() * ui.textSize
                    for (i in 0 until 7) {
                        val d = start.plusDays(i.toLong()); val cx = sx + sc * i + sc / 2
                        ui.color = if (i == sunCol) red else if (i == satCol) sat else grey
                        drawText(DOW[i], cx - ui.measureText(DOW[i]) / 2, sy + (0.8f * sr + lc) / 2, ui)
                        val cy = sy + 0.8f * sr + sr / 2
                        val s = d.dayOfMonth.toString()
                        if (d == today) { drawCircle(cx, cy, min(sr, sc) * 0.46f, disc); num.color = onDisc; num.isFakeBoldText = true }
                        else { num.isFakeBoldText = false; num.color = if (d.month != today.month) other else if (i == sunCol) red else if (i == satCol) sat else ink }
                        drawText(s, cx - num.measureText(s) / 2, cy + nc / 2, num)
                    }
                    num.isFakeBoldText = false
                }
                return@draw
            }
            // head line, on the grid's own edges (half a cell in: over the first and last columns' digits)
            val hx = gx + (cell - fs * 0.62f) / 2 - 0.1f * fs; val hr = gx + gw - (cell - fs * 0.62f) / 2 + 0.1f * fs
            val headBase = gy + (1.25f * rowH + headCap) / 2 - 0.1f * rowH
            ui.color = head; drawText(month, hx, headBase, ui)
            ui.color = blue; drawText(year, hx + ui.measureText(month), headBase, ui)
            drawText(wk, hr - ui.measureText(wk), headBase, ui)
            // weekday letters
            ui.textSize = fs * 0.72f
            val letterCap = ui.capRatio() * ui.textSize
            val ly = gy + 1.25f * rowH
            for ((i, s) in DOW.withIndex()) {
                ui.color = if (i == sunCol) red else if (i == satCol) sat else grey
                drawText(s, gx + cell * i + (cell - ui.measureText(s)) / 2, ly + (0.85f * rowH + letterCap) / 2, ui)
            }
            // days, with the neighbouring months filling the first and last week
            num.textSize = fs
            val cap = num.capRatio() * fs
            val top = ly + 0.85f * rowH
            for (k in 0 until weeks * 7) {
                val d = k - lead + 1
                val col = k % 7; val row = k / 7
                val cx = gx + cell * col + cell / 2; val cy = top + rowH * row + rowH / 2
                val t = when { d < 1 -> prevDays + d; d > days -> d - days; else -> d }.toString()
                val inMonth = d in 1..days
                if (inMonth && d == today.dayOfMonth) {
                    drawCircle(cx, cy, min(rowH, cell) * 0.46f, disc)
                    num.color = onDisc; num.isFakeBoldText = true
                } else {
                    num.isFakeBoldText = false
                    num.color = if (!inMonth) other else if (col == sunCol) red else if (col == satCol) sat else ink
                }
                drawText(t, cx - num.measureText(t) / 2, cy + cap / 2, num)
                if (inMonth && d != today.dayOfMonth && d in marked) {
                    dot.color = if (col == sunCol) red else sat
                    drawCircle(cx, cy + cap / 2 + max(2.5f * dp, 0.16f * fs), max(1.5f * dp, 0.07f * fs), dot)
                }
            }
            num.isFakeBoldText = false
        }
    }
}

