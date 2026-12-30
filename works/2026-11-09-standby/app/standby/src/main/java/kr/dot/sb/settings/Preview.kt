package kr.dot.sb.settings

import kr.dot.sb.ui.board.currentFace
import androidx.compose.ui.res.stringResource
import kr.dot.sb.R
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kr.dot.sb.model.AppConfig
import kr.dot.sb.ui.state.AgendaItem
import kr.dot.sb.ui.state.HourTemp
import kr.dot.sb.ui.state.MediaInfo
import kr.dot.sb.ui.state.MediaKind
import kr.dot.sb.ui.state.Photo
import kr.dot.sb.ui.state.StandbyState
import kr.dot.sb.ui.state.TimerState
import kr.dot.sb.ui.state.UsageInfo
import kr.dot.sb.ui.state.UsageWindow
import kr.dot.sb.ui.state.WeatherCondition
import kr.dot.sb.ui.state.WeatherInfo
import java.time.LocalDateTime
import kotlin.math.min
import kotlin.math.roundToInt
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.min
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.layout.FlowRow
import kr.dot.sb.data.NightRules
import kr.dot.sb.model.DisplayOff
import kr.dot.sb.ui.board.BoardView
import kr.dot.sb.ui.clock.ClockFace
import kr.dot.sb.ui.clock.ClockRegistry
import kr.dot.sb.ui.state.StandbyActions
import kr.dot.sb.ui.theme.clockStyle
import kr.dot.sb.ui.theme.baseTheme

/** This phone's kind: a hinge phone gets the preview's 커버|안쪽 toggle, a bar phone has one screen (r10: no device menu). */
enum class Phone { FOLD, FLIP, BAR }

/** The screens a board can be previewed on (design-system §3.3). Sizes are landscape dp. */
enum class PreviewDevice(val ko: String, val w: Int, val h: Int, val cover: Boolean) {
    FOLD_COVER("폴드 커버", 751, 475, true),
    FOLD_INNER("폴드 펼침", 932, 704, false),
    BAR("바형", 780, 360, false),
    FLIP("플립", 400, 362, false);

    fun width(portrait: Boolean) = if (portrait) minOf(w, h) else maxOf(w, h)
    fun height(portrait: Boolean) = if (portrait) maxOf(w, h) else minOf(w, h)

    companion object {
        /** The preview follows the phone: Fold 커버/안쪽, Flip 커버/안쪽 (the inner screen is a bar-sized screen), bar = itself. */
        fun of(phone: Phone, inner: Boolean) = when (phone) {
            Phone.FOLD -> if (inner) FOLD_INNER else FOLD_COVER
            Phone.FLIP -> if (inner) BAR else FLIP
            Phone.BAR -> BAR
        }
    }
}

/**
 * Draws [content] at the real device dp size and scales it to fit [maxHeight] / the available width, so a preview is
 * exactly the composable the dream shows. [overlay] is drawn on top in unscaled coordinates (multiply by `scale`).
 */
@Composable
fun PreviewFrame(
    w: Int,
    h: Int,
    modifier: Modifier = Modifier,
    maxHeight: Dp = Dp.Infinity,
    radius: Dp = 12.dp,
    /** Night fraction of the page behind [content] (the pull-down panel's previews follow the screen). */
    night: Float = 0f,
    overlay: @Composable BoxScope.(scale: Float) -> Unit = {},
    content: @Composable BoxScope.() -> Unit,
) {
    BoxWithConstraints(modifier, contentAlignment = Alignment.TopCenter) {
        // two-pane page (review S1): the preview takes the pane width, capped by the pane height instead of the phone cap
        val cap = LocalPreviewPane.current ?: maxHeight
        val scale = min(maxWidth.value / w, cap.value / h)
        val shape = RoundedCornerShape(radius)
        val edge = if (LocalOnStage.current) Modifier else Modifier.border(1.dp, SK.line, shape)
        Box(Modifier.size((w * scale).dp, (h * scale).dp).clip(shape).then(edge)) {
            val (bg, custom) = kr.dot.sb.ui.theme.LocalBoardBg.current
            kr.dot.sb.ui.theme.ThemeBackground(kr.dot.sb.ui.theme.LocalTheme.current, night, bg = bg, custom = custom)
            Box(
                Modifier.layout { measurable, _ ->
                    val pw = w.dp.roundToPx()
                    val ph = h.dp.roundToPx()
                    val p = measurable.measure(Constraints.fixed(pw, ph))
                    layout((pw * scale).roundToInt(), (ph * scale).roundToInt()) {
                        p.placeWithLayer(0, 0) { scaleX = scale; scaleY = scale; transformOrigin = TransformOrigin(0f, 0f) }
                    }
                },
            ) { content() }
            Box(Modifier.size((w * scale).dp, (h * scale).dp)) { overlay(scale) }
        }
    }
}

/** A fixed, fully-populated state for previews (the real feeds are not needed in settings). */
object Sample {
    // Sample data is built outside composition (no Context), so it follows the default locale: Korean text is the
    // original literal, anything else gets the English one.
    private fun loc(ko: String, en: String) = if (java.util.Locale.getDefault().language == "ko") ko else en

    /** Sample weather in °F: set from the phone's region when the settings open (no Context here). */
    @Volatile var fahrenheit = false
    private fun t(c: Int) = if (fahrenheit) Math.round(c * 1.8f + 32) else c

    private val now: LocalDateTime = LocalDateTime.of(2026, 11, 9, 21, 41)

    private fun gradient(w: Int, h: Int, top: Int, bottom: Int, ridge: Int) = run {
        val bmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(bmp)
        val p = android.graphics.Paint()
        p.shader = android.graphics.LinearGradient(0f, 0f, 0f, h.toFloat(), top, bottom, android.graphics.Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
        p.shader = null; p.color = ridge
        val path = android.graphics.Path().apply {
            moveTo(0f, h.toFloat())
            for (x in 0..w step 8) lineTo(x.toFloat(), h * 0.68f - h * 0.09f * kotlin.math.sin(x / w.toFloat() * 7f))
            lineTo(w.toFloat(), h.toFloat()); close()
        }
        c.drawPath(path, p)
        bmp.asImageBitmap()
    }

    private val art by lazy { gradient(240, 240, 0xFF7FB3FF.toInt(), 0xFFF4B8D4.toInt(), 0xFFFFF1C4.toInt()) }
    private val photo by lazy { gradient(640, 420, 0xFF3F6D8C.toInt(), 0xFFE8E2C8.toInt(), 0xFF2F4A36.toInt()) }

    fun state(c: AppConfig, night: Float = 0f): StandbyState = StandbyState(
        now = now,
        use24h = c.use24h ?: false,
        night = night,
        media = MediaInfo("YouTube Music", "com.google.android.apps.youtube.music", MediaKind.MUSIC, "Ditto", "NewJeans", art, true, 72_000, 186_000),
        usage = UsageInfo(UsageWindow(20, 1794230400), UsageWindow(49, 1794308400), UsageWindow(0, 1794192419), UsageWindow(9, 1794574925), 1794228000),
        weather = WeatherInfo(
            c.city.name, t(7), WeatherCondition.CLOUDY, t(11), t(2),
            listOf(HourTemp(22, t(6), WeatherCondition.CLOUDY), HourTemp(23, t(5), WeatherCondition.CLOUDY), HourTemp(0, t(5), WeatherCondition.NIGHT_CLEAR), HourTemp(1, t(4), WeatherCondition.NIGHT_CLEAR), HourTemp(2, t(4), WeatherCondition.FOG)),
            1794228000,
            days = listOf(kr.dot.sb.ui.state.DayTemp(now.toLocalDate().plusDays(2), t(8), t(3), WeatherCondition.RAIN)),
            sunrise = java.time.LocalTime.of(7, 5), sunset = java.time.LocalTime.of(17, 25),
        ),
        agenda = listOf(AgendaItem("09:30", loc("팀 회의", "Team meeting"), 0xFF4D9BEF), AgendaItem("13:00", loc("병원 예약", "Doctor appointment"), 0xFFFF9C56), AgendaItem("19:00", loc("헬스", "Gym"), 0xFF6FDC86)),
        nextAlarm = LocalDateTime.of(2026, 11, 10, 6, 30),
        timers = mapOf("desk-1" to TimerState(leftSec = 18 * 60 + 24, running = true)),
        photos = listOf(Photo(photo, loc("설악산", "Mountains"), loc("2025년 10월 18일", "Oct 18, 2025"))),
        memory = Photo(photo, loc("설악산", "Mountains"), loc("2023년 11월 9일", "Nov 9, 2023"), yearsAgo = 3),
        notifications = sampleNotifs(),
        battery = sampleBattery(),
        phone = kr.dot.sb.ui.state.PhoneControls(kr.dot.sb.ui.state.Ringer.VIBRATE, 0.55f, dnd = false, dndAccess = true, network = loc("와이파이", "Wi-Fi")),
    )

    /** 배터리 card preview: 68 % on a 15 W charger since 14:02 (23 %), full in 1 h 12 min (mockup round 3 "충전 중"). */
    fun sampleBattery(at: LocalDateTime = now): kr.dot.sb.ui.state.BatteryInfo {
        val z = java.time.ZoneId.systemDefault()
        val start = at.minusMinutes(90)
        val curve = (0..90 step 3).map { m -> start.plusMinutes(m.toLong()).atZone(z).toInstant().toEpochMilli() to (23 + 45 * (1 - Math.pow(1 - m / 90.0, 1.6))).toInt() }
        return kr.dot.sb.ui.state.BatteryInfo(68, kr.dot.sb.data.ChargeKind.FAST, 31, 15f, leftMs = 72 * 60_000L, curve = curve)
    }

    /** Picker preview of the notification cards (sample text, never the phone's own). */
    private fun sampleNotifs(): List<kr.dot.sb.ui.state.NotifItem> {
        val t = now.atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        return listOf(
            kr.dot.sb.ui.state.NotifItem("p1", loc("카카오톡", "Messages"), "com.kakao.talk", loc("엄마", "Mom"), loc("저녁 먹었어?", "Dinner at 7?"), t, plateColor = 0xFFF5D000),
            kr.dot.sb.ui.state.NotifItem("p2", loc("쿠팡", "Shopping"), "com.coupang.mobile", loc("배송 완료", "Delivered"), loc("문 앞에 도착했습니다", "Left at your door"), t - 12 * 60_000, plateColor = 0xFFE1393B),
            kr.dot.sb.ui.state.NotifItem("p3", loc("캘린더", "Calendar"), "com.samsung.android.calendar", loc("팀 회의", "Team meeting"), loc("10:30 · 3층 회의실", "10:30 · Room 3F"), t - 20 * 60_000, plateColor = 0xFF3478F6),
        )
    }
}

// ---- r10 preview shell: one preview per screen, full at the top of the list, a 96 dp mini once it scrolls away --------

/** What a slide draws for: the device, its orientation, and the sample state (night already decided). */
class PreviewLook(
    val device: PreviewDevice, val portrait: Boolean, val night: Float, val state: StandbyState,
    /** r5: the screen this preview stands for, (long side, short side) in dp: this phone's own display. */
    val long: Int = device.w, val short: Int = device.h,
) {
    fun width() = if (portrait) short else long
    fun height() = if (portrait) long else short

    /** Night only: how much darker the night brightness cap makes the screen (mockup `0.4 + nBright/50`, dimming only). */
    var dim: Float = 0f
        internal set
}

/** One slide: [name] under the frame, [draw] = the StandBy content at real device size. [start] = the "처음" page (home). */
class Slide(val name: String, val start: Boolean = false, val route: String? = null, val draw: @Composable BoxScope.(PreviewLook) -> Unit)

/**
 * A screen's preview (mockup `pv()`): [slides] swipe sideways (page dots under them), the first is the screen's own view.
 * plan-r15 F2: no device/orientation bar; the device and orientation follow the settings window. [fixed] = one device
 * (폴드 펼침 for the unfold mood light). [dayNight] = the 낮|밤 pill (밤 화면, 꾸미기 of light themes and LUME clocks).
 */
class Preview(
    val config: AppConfig,
    val slides: List<Slide>,
    val caption: String? = null,
    val fixed: PreviewDevice? = null,
    /** The pill starts on 밤 (밤 화면). */
    val night: Boolean = false,
    val dayNight: Boolean = night,
    /** false = taps reach the slide (the page editor's slots) instead of opening full screen. */
    val full: Boolean = true,
    /** The slide the pager opens on. */
    val initial: Int = 0,
    /** A page's own settings: the swipe settled on slide i (not [initial]), whose [Slide.route] opens instead. */
    val onSettle: ((Int) -> Unit)? = null,
)

/** The 낮|밤 choice, shared by the full preview and the mini (saved across rotation). */
@Stable
class PreviewState(night: Boolean = false, portrait: Boolean = false) {
    var night by mutableStateOf(night)

    /** Operator 2026-11-18: landscape by default (StandBy is mostly used lying down); 가로|세로 flips it per screen. */
    var portrait by mutableStateOf(portrait)

    companion object {
        val Saver = listSaver<PreviewState, Boolean>({ listOf(it.night, it.portrait) }, { PreviewState(it[0], it.getOrElse(1) { false }) })
    }
}

/** 밤 shows the night look only where the dream would: the holder's rule, with "it is dark and late". */
private fun AppConfig.nightApplies(): Boolean =
    NightRules.on(nightMode, displayOff, scheduled = true, auto = true, forceNight = baseTheme().tokens.light)

/**
 * plan-r15 F2: the screen this window is on and whether it stands upright. A Fold's inner screen and a Flip's inner
 * screen are the big ones (shortest side >= 600 dp on a Fold, longest >= 600 dp on a Flip); a square window counts as
 * landscape.
 */
internal fun windowDevice(phone: Phone, wDp: Int, hDp: Int): Pair<PreviewDevice, Boolean> {
    val inner = when (phone) {
        Phone.FOLD -> minOf(wDp, hDp) >= 600
        Phone.FLIP -> maxOf(wDp, hDp) >= 600
        Phone.BAR -> false
    }
    return PreviewDevice.of(phone, inner) to (hDp > wDp)
}

@Composable
private fun rememberLook(p: Preview, st: PreviewState, phone: Phone): PreviewLook {
    val cfg = LocalConfiguration.current
    val (win, _) = windowDevice(phone, cfg.screenWidthDp, cfg.screenHeightDp)
    val dev = p.fixed ?: win
    val portrait = p.fixed == null && st.portrait
    val night = if (st.night && p.config.nightApplies()) 1f else 0f
    val state = remember(p.config, night) { Sample.state(p.config, night) }
    // r5: the phone's own proportions (a Fold inner screen is near square); a fixed device keeps its own
    val (long, short) = if (p.fixed != null) maxOf(dev.w, dev.h) to minOf(dev.w, dev.h) else screenDp()
    return PreviewLook(dev, portrait, night, state, long, short).also { if (night > 0f) it.dim = 1f - (0.4f + p.config.nightMaxBrightness * 2f).coerceAtMost(1f) }
}

/** Two-way switch (낮|밤, 가로|세로): a navy-outlined square control, the pick filled navy; 30 dp to the eye, 48 dp to the finger. */
@Composable
private fun Pick(a: String, b: String, second: Boolean, onPick: (Boolean) -> Unit) {
    Row(Modifier.height(48.dp), verticalAlignment = Alignment.CenterVertically) {
        val shape = RoundedCornerShape(6.dp)
        Row(Modifier.height(30.dp).clip(shape).border(1.dp, SK.sel, shape)) {
            listOf(a to false, b to true).forEach { (t, v) ->
                val on = v == second
                Box(Modifier.fillMaxHeight().widthIn(min = 40.dp).background(if (on) SK.sel else Color.Transparent).clickable { onPick(v) }.padding(horizontal = 10.dp), Alignment.Center) {
                    T(t, 12.sp, if (on) 700 else 600, if (on) SK.onSel else SK.text, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun DayNight(st: PreviewState) = Pick(stringResource(R.string.clock_day), stringResource(R.string.clock_night), st.night) { st.night = it }

/**
 * One slide in its frame. In the phone list: landscape up to 250 dp tall, portrait 300 dp (mockup `.pv`), and never more
 * than half the screen (plan-r13 C3: a 320 dp landscape phone keeps rows in view).
 */
@Composable
private fun SlideFrame(
    s: Slide, look: PreviewLook, modifier: Modifier = Modifier,
    maxHeight: Dp = min(if (look.portrait) 300.dp else 250.dp, LocalConfiguration.current.screenHeightDp.dp * 0.5f), radius: Dp = 6.dp,
) {
    PreviewFrame(
        look.width(), look.height(), modifier, maxHeight = maxHeight, radius = radius, night = look.night,
        overlay = { if (look.dim > 0f) Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = look.dim))) /* literal-ok: dims the preview */ },
    ) { s.draw(this, look) }
}

/** Page dots under a multi-slide pager (plan-r15 F1/F2: they replace the page names and the "옆으로 넘기면" caption). */
@Composable
internal fun PageDots(count: Int, current: Int, modifier: Modifier = Modifier) {
    val acc = SK.sel
    Row(modifier.fillMaxWidth().height(20.dp), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
        repeat(count) { i -> Box(Modifier.size(if (i == current) 8.dp else 6.dp).clip(RoundedCornerShape(50)).background(if (i == current) acc else SK.line)) }
    }
}

/** The full preview: 낮|밤 (where it applies), swipeable slides, dots, caption. Tapping a slide asks for full screen ([onFull]). */
@Composable
internal fun FullPreview(p: Preview, st: PreviewState, pager: PagerState, phone: Phone, onFull: (Int) -> Unit) {
    val look = rememberLook(p, st, phone)
    Column(Modifier.fillMaxWidth()) {
        if (p.dayNight && p.fixed == null) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { DayNight(st) }
        // r5: the preview is this phone on a stand; 세로로/가로로 sits on its frame
        val cap = min(if (look.portrait) 340.dp else 290.dp, LocalConfiguration.current.screenHeightDp.dp * 0.56f)
        val fullDesc = stringResource(R.string.clock_view_full)
        HorizontalPager(pager, Modifier.fillMaxWidth(), pageSpacing = 10.dp, verticalAlignment = Alignment.Top) { i ->
            DeviceStand(
                look.width(), look.height(), Modifier.fillMaxWidth(), maxHeight = cap, portrait = look.portrait, night = look.night,
                rotate = if (p.fixed == null) ({ st.portrait = !st.portrait }) else null,
                overlay = { if (look.dim > 0f) Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = look.dim))) /* literal-ok: dims the preview */ },
            ) {
                p.slides[i].draw(this, look)
                val name = stringResource(R.string.a11y_clock_preview, i + 1, p.slides.size)
                if (p.full) Box(Modifier.matchParentSize().clickable(onClickLabel = fullDesc) { onFull(i) }.semantics { contentDescription = name })
            }
        }
        if (p.slides.size > 1) PageDots(p.slides.size, pager.currentPage, Modifier.padding(top = 6.dp))
        if (p.caption != null) T(
            p.caption, 12.sp, 400, SK.muted,
            Modifier.fillMaxWidth().padding(top = 6.dp, start = 4.dp, end = 4.dp), align = TextAlign.Center, lineHeight = 16.sp,
        )
    }
}

/**
 * The mini preview (mockup `.mini`): the current slide at 96 dp + 낮|밤 + [actions], over the top of the list. It only
 * overlays (no height change), so showing it never moves the content; a tap scrolls back to the full preview.
 */
@Composable
internal fun MiniPreview(p: Preview, st: PreviewState, pager: PagerState, phone: Phone, onTop: () -> Unit, actions: (@Composable () -> Unit)?, size: Dp = 96.dp) {
    val look = rememberLook(p, st, phone)
    val s = p.slides[pager.currentPage.coerceIn(0, p.slides.lastIndex)]
    val ratio = look.width().toFloat() / look.height()
    val none = remember { MutableInteractionSource() }
    val dn = p.dayNight && p.fixed == null
    Row(
        Modifier.fillMaxWidth().shadow(8.dp).background(SK.bg)
            .drawBehind { drawLine(SK.line, Offset(0f, this.size.height), Offset(this.size.width, this.size.height), 1.dp.toPx()) }
            .clickable(interactionSource = none, indication = null, onClickLabel = stringResource(R.string.clock_scroll_to_preview), onClick = onTop)
            .padding(horizontal = 16.dp, vertical = if (size < 96.dp) 4.dp else 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(size * ratio, size)) { SlideFrame(s, look, Modifier.matchParentSize(), maxHeight = size, radius = 6.dp) }
        // the 56 dp mini (short screens) puts 낮|밤 and the actions on one line
        if (size < 96.dp) Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
            if (dn) DayNight(st)
            Box(Modifier.weight(1f, fill = false)) { actions?.invoke() }
        } else Column(Modifier.weight(1f), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (dn) DayNight(st)
            actions?.invoke()
        }
    }
}

/** Full screen: the slide at the device's own proportions on black; any tap closes. */
@Composable
internal fun FullScreenPreview(p: Preview, st: PreviewState, phone: Phone, index: Int, onClose: () -> Unit) {
    val look = rememberLook(p, st, phone)
    val none = remember { MutableInteractionSource() }
    BoxWithConstraints(
        Modifier.fillMaxSize().background(Color.Black /* literal-ok: behind the preview */).clickable(interactionSource = none, indication = null, onClick = onClose),
        contentAlignment = Alignment.Center,
    ) {
        SlideFrame(p.slides[index.coerceIn(0, p.slides.lastIndex)], look, Modifier.fillMaxWidth(), maxHeight = maxHeight, radius = 0.dp)
        Box(Modifier.align(Alignment.BottomCenter).systemBarsPadding().padding(bottom = 16.dp).clip(RoundedCornerShape(50)).background(SK.scrim).padding(horizontal = 14.dp, vertical = 8.dp)) {
            T(stringResource(R.string.clock_tap_close), 13.sp, 500, SK.text)
        }
    }
}

/**
 * The StandBy pages that are on ([Pages.visible]) as preview slides in pager order, the start page marked, each with
 * its settings route. [include] = a page index shown even when it is off (its own settings screen).
 */
fun pageSlides(config: AppConfig, include: Int? = null): List<Slide> {
    val widgets = widgetsBoard(config)
    val pages = pagesWith(config, include)
    val start = Pages.visible(config).getOrNull(Pages.start(config))?.index
    return pages.map { p ->
        val r = pageRoute(p)
        when (p.index) {
            0 -> Slide(kr.dot.sb.model.NewNames.widgetsPage, start == 0, r) { l -> BoardView(widgets, l.state, config, StandbyActions.NONE, Modifier.fillMaxSize()) }
            1 -> Slide(kr.dot.sb.model.NewNames.photosPage, start == 1, r) { l ->
                val ink = kr.dot.sb.ui.theme.Ink.of(l.night, androidx.compose.ui.graphics.Color(config.clockStyle(kr.dot.sb.model.FaceId.DIGITAL).color), kr.dot.sb.ui.theme.LocalTheme.current)
                androidx.compose.runtime.CompositionLocalProvider(kr.dot.sb.ui.theme.LocalInk provides ink) {
                    kr.dot.sb.ui.screens.PhotosPage(l.state, config, StandbyActions.NONE, active = false)
                }
            }
            Pages.CLOCK -> Slide(kr.dot.sb.model.NewNames.clockPage, start == Pages.CLOCK, r) { l ->
                val face = currentFace(config)
                ClockFace(face, config.clockStyle(face), l.state, Modifier.fillMaxSize(), analog = config.analogStyle)
            }
            else -> Slide(p.board!!.name, start == p.index, r) { l -> BoardView(p.board, l.state, config, StandbyActions.NONE, Modifier.fillMaxSize()) }
        }
    }
}

/** The pages that are on, plus page [include] even when it is off, in pager order. */
internal fun pagesWith(config: AppConfig, include: Int?): List<PageRef> = Pages.all(config).filter { Pages.isOn(config, it) || it.index == include }

/** Where 페이지 구성 (and a swipe on a page's settings preview) opens page [p]. */
internal fun pageRoute(p: PageRef): String = when (p.index) {
    0 -> Routes.WIDGETS
    1 -> Routes.PHOTOS
    Pages.CLOCK -> Routes.CLOCKS
    else -> Routes.board(p.board!!.id)
}

/**
 * A page's own settings preview (11-14): every page in pager order with [own] drawn for page [index] (shown even when
 * off), opening on it; a swipe that settles on another page opens that page's settings in place (no back step).
 */
internal fun pagePreview(config: AppConfig, index: Int, own: Slide, nav: Nav, caption: String? = null, full: Boolean = true): Preview {
    val all = pageSlides(config, include = index)
    val at = pagesWith(config, index).indexOfFirst { it.index == index }
    val slides = all.mapIndexed { i, s -> if (i == at) Slide(own.name, s.start, s.route, own.draw) else s }
    return Preview(config, slides, caption = caption, full = full, initial = at, onSettle = { i -> slides[i].route?.let(nav::replace) })
}

/** One slide on a black hero (first run): [slide] at the window's device, the day look, no cream edge. */
@Composable
internal fun StageFrame(config: AppConfig, slide: Slide, modifier: Modifier = Modifier) {
    val look = rememberLook(Preview(config, emptyList()), remember { PreviewState() }, LocalSettingsEnv.current.phone)
    val cap = min(280.dp, LocalConfiguration.current.screenHeightDp.dp * 0.42f)
    DeviceStand(look.width(), look.height(), modifier, maxHeight = cap, portrait = false) { slide.draw(this, look) }
}
