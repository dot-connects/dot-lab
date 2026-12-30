package kr.dot.sb.ui.cards

import kr.dot.sb.R
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import kr.dot.sb.ui.theme.clockStyle
import androidx.compose.animation.core.tween
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.draw.alpha
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import kr.dot.sb.model.SleepSound
import kr.dot.sb.ui.icons.SoundIcon
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.min
import kr.dot.sb.model.AppConfig
import kr.dot.sb.model.CardType
import kr.dot.sb.model.FaceId
import kr.dot.sb.ui.clock.ClockFace
import kr.dot.sb.ui.state.MediaInfo
import kr.dot.sb.ui.state.MediaKind
import kr.dot.sb.ui.state.StandbyActions
import kr.dot.sb.ui.state.StandbyState
import kr.dot.sb.ui.state.TimerMode
import kr.dot.sb.ui.state.TimerState
import kr.dot.sb.ui.state.WeatherInfo
import kr.dot.sb.ui.state.FeedError
import kr.dot.sb.ui.theme.Ink
import kr.dot.sb.ui.theme.LocalInk
import kr.dot.sb.ui.theme.LocalTheme
import kr.dot.sb.ui.theme.ProvideTheme
import kr.dot.sb.ui.theme.SizeClass
import kr.dot.sb.ui.theme.Sizes
import kr.dot.sb.ui.theme.themedSurface
import kr.dot.sb.model.BoardBg
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.withStyle
import kr.dot.sb.ui.clock.rememberSecond
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.roundToInt
import kr.dot.sb.ui.theme.Themes
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.ui.text.AnnotatedString
import kr.dot.sb.ui.state.AgendaItem
import kr.dot.sb.ui.state.DayTemp
import kr.dot.sb.ui.state.HourTemp
import kr.dot.sb.ui.theme.Contrast
import androidx.compose.ui.graphics.compositeOver
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * One card filling its slot (design-system §4, mockup r5). Size class, shape and text sizes come from the slot size;
 * [look] carries the board-level rules (accent, hero, shared label size and pad). [slotId] keys per-slot state (timers).
 * Colours, fonts, sizes and the card surface come from the theme ([config].theme).
 */
@Composable
fun CardView(
    type: CardType,
    state: StandbyState,
    config: AppConfig,
    actions: StandbyActions,
    modifier: Modifier = Modifier,
    slotId: String = type.name,
    look: CardLook = CardLook.of(config),
    /** Full-screen Now Playing: no plate, the media body shows ✕ (calls this) and stays put on tap. */
    close: (() -> Unit)? = null,
    /** Clock card: a tap shows arrows through 내 시계, the pick is saved through this (null = no arrows). */
    onFace: ((FaceId) -> Unit)? = null,
) = ProvideTheme(config) {
    // Browsing is temporary; committing a face updates every clock card.
    val saved = if (type == CardType.CLOCK) kr.dot.sb.ui.clock.ClockRegistry.cardFace(config.clockCardFace ?: FaceId.DIGITAL, config.myClocks) else look.clockFace
    val sw = rememberFaceSwitch(saved)
    @Suppress("NAME_SHADOWING") val look = (sw.face ?: sw.pending ?: saved).let { if (it != look.clockFace) look.copy(clockFace = it) else look }
    if (type == CardType.CLOCK && onFace != null) SaveBrowsed(sw, saved, onFace)
    // 달력 (11-30): the same arrows step through its styles; previews (no actions) have none
    val calSw = rememberFaceSwitch(config.calendarStyle)
    val calArrows = type == CardType.CALENDAR && actions !== StandbyActions.NONE
    if (calArrows) SaveBrowsed(calSw, config.calendarStyle, actions::setCalendarStyle)
    val calStyle = calSw.face ?: calSw.pending ?: config.calendarStyle
    // r11 perf: the per-second values, read here only for the two cards that show them (Now Playing ticks its own)
    val live = kr.dot.sb.ui.state.LocalLiveTicks.current
    @Suppress("NAME_SHADOWING") val state = when {
        live == null -> state
        type == CardType.TIMER -> live.value.timers?.let { state.copy(timers = it) } ?: state
        type == CardType.MUSIC && close == null -> live.value.mediaPositionMs?.let { p -> state.media?.let { state.copy(media = it.copy(positionMs = p)) } } ?: state
        else -> state
    }
    BoxWithConstraints(modifier.fillMaxSize()) {
        val w = maxWidth
        val h = maxHeight
        val t = LocalTheme.current
        val ink = remember(state.night, look.accent, t) { Ink.of(state.night, look.accent, t) }
        val today = state.now.toLocalDate()
        val e = remember(w, h, ink, look, slotId, today, t) {
            val own = Sizes.of(w, h, r = t.ramp)
            Env(
                w, h, own.copy(label = look.labelSize ?: own.label, pad = look.pad ?: own.pad), own.label, ink, look,
                t.numerals, t.numeralsCap, slotId, today, t,
            )
        }
        // every card sits on the theme's plate (mockup "테마 전체"); the notification card wears it only while closed
        val plate = Modifier.themedSurface(t, ink, RoundedCornerShape(e.plateRadius), custom = config.boardBg != BoardBg.THEME)
        val surface = if (type.isNotif || close != null) Modifier else plate
        // r15 §2: these cards read in sizes grown with the slot (the notification card keeps the fixed ones)
        val g = remember(e) { e.grown() }
        CompositionLocalProvider(LocalTheme provides t, LocalInk provides ink) {
            val arrows = type == CardType.CLOCK && onFace != null
            Box(Modifier.fillMaxSize().then(surface).tap(if (arrows) { { sw.touch() } } else if (calArrows) { { calSw.touch() } } else null)) {
                when (type) {
                    CardType.CLOCK -> ClockCard(e, state, config)
                    CardType.MUSIC -> MediaCard(e, state, actions, close)
                    CardType.TIMER -> TimerCard(e, state, config, actions)
                    CardType.SLEEP -> SleepCard(g, state, config, actions)
                    CardType.DDAY -> DdayCard(g, config)
                    CardType.AGENDA -> AgendaCard(g, state, actions)
                    CardType.USAGE -> UsageCard(e, state, actions)
                    CardType.WEATHER -> WeatherCard(g, state, config, actions)
                    CardType.CALENDAR -> if (calStyle == kr.dot.sb.model.CalendarStyle.BIG_DATE) BigDateCalendar(e, state, config.calendarAccent, config.calendarPaper) else CalendarCard(e, state, actions)
                    CardType.MEMORIES -> MemoriesCard(e, state, actions)
                    CardType.APPS -> AppsCard(e, config.appsCard, actions, kr.dot.sb.settings.Routes.card(CardType.APPS))
                    // r9: stack and list merged into one card (boards saved with the stack still draw it)
                    CardType.NOTIF -> NotifCard(e, state, actions, plate)
                    CardType.ALARM -> AlarmCard(g, state, config, actions)
                    CardType.BATTERY -> BatteryCard(e, state, config, actions)
                }
                val ctx = androidx.compose.ui.platform.LocalContext.current
                if (arrows && sw.face != null) {
                    // a face on its own dial may be pale under a dark theme: the arrows wear a scrim there
                    val own = sw.face?.let { kr.dot.sb.ui.clock.ownBg(it, config.clockStyle(it)) } == true && state.night < 0.5f
                    FaceArrows(e, kr.dot.sb.ui.clock.ClockRegistry.boardPages(config.myClocks), sw, stringResource(R.string.card_what_clock), own) { ctx.getString(kr.dot.sb.ui.clock.spec(it).label) }
                }
                if (calArrows && calSw.face != null) {
                    FaceArrows(e, kr.dot.sb.model.CalendarStyle.entries, calSw, stringResource(R.string.card_what_calendar), calSw.face == kr.dot.sb.model.CalendarStyle.BIG_DATE && state.night < 0.5f) { ctx.getString(it.label) }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- clocks

/** How long the clock card's arrows stay after the last tap (11-14 #7, mockup option A). */
private const val FACE_ARROWS_MS = 3_000L

/** A card's arrows (clock faces, calendar styles): [face] = the one being browsed (null = hidden), [pending] = saved, not yet back from the config. */
@androidx.compose.runtime.Stable
internal class FaceSwitch<T : Any>(private val saved: () -> T) {
    var face by mutableStateOf<T?>(null)
    var pending by mutableStateOf<T?>(null)
    var touches by mutableIntStateOf(0)
        private set

    /** A tap on the card: show the arrows (or keep them up 3 s longer). */
    fun touch() { if (face == null) face = pending ?: saved(); touches++ }

    fun step(faces: List<T>, d: Int) {
        val i = faces.indexOf(face).coerceAtLeast(0)
        face = faces[(i + d + faces.size) % faces.size]; touches++
    }
}

@Composable
internal fun <T : Any> rememberFaceSwitch(saved: T): FaceSwitch<T> {
    val cur by androidx.compose.runtime.rememberUpdatedState(saved)
    return remember { FaceSwitch { cur } }
}

/** 3 s without a tap: the arrows go and the browsed pick is saved through [onPick]. */
@Composable
private fun <T : Any> SaveBrowsed(sw: FaceSwitch<T>, saved: T, onPick: (T) -> Unit) {
    val commit by androidx.compose.runtime.rememberUpdatedState(onPick)
    LaunchedEffect(sw.touches) {
        val f = sw.face ?: return@LaunchedEffect
        delay(FACE_ARROWS_MS)
        sw.face = null
        if (f != saved) { sw.pending = f; commit(f) }
    }
    // until the saved config comes back with it (or 2 s), keep showing the pick: no flash of the old one
    LaunchedEffect(sw.pending, saved) { if (sw.pending != null) { if (saved == sw.pending) sw.pending = null else { delay(2_000); sw.pending = null } } }
}

/**
 * Mockup option A: "<name> · n / N" pill on top, round chevrons inside the left and right edges, dots at the bottom.
 * [what] names the buttons ("이전 시계"). [scrim] = over a card that paints its own light picture: white marks on dark plates.
 */
@Composable
private fun <T : Any> FaceArrows(e: Env, faces: List<T>, sw: FaceSwitch<T>, what: String, scrim: Boolean, name: (T) -> String) {
    val f = sw.face ?: return
    val i = faces.indexOf(f)
    val fg = if (scrim) Color(0xFFFFFFFF) else e.ink.ink
    val plate = if (scrim) Color(0x73000000) else e.ink.ink.copy(alpha = 0.14f)
    val dotOff = if (scrim) Color(0x73000000) else e.ink.ink3
    val d = min(48.dp, e.short * 0.24f)
    val inset = max(6.dp, e.pad * 0.4f)
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.align(Alignment.TopCenter).padding(top = inset).clip(RoundedCornerShape(50)).background(plate).padding(horizontal = 12.dp, vertical = 4.dp)) {
            Txt("${name(f)} · ${i + 1} / ${faces.size}", e.meta, fg, weight = 600, num = true)
        }
        listOf(-1 to Alignment.CenterStart, 1 to Alignment.CenterEnd).forEach { (dir, at) ->
            // 48 dp to the finger, [d] to the eye
            Box(Modifier.align(at).padding(horizontal = inset).size(max(d, 48.dp)).clickable(onClickLabel = stringResource(if (dir < 0) R.string.card_prev_what else R.string.card_next_what, what)) { sw.step(faces, dir) }, Alignment.Center) {
                Box(Modifier.size(d).clip(CircleShape).background(plate))
                Canvas(Modifier.size(d * 0.5f)) {
                    val w = size.width; val h = size.height
                    val p = androidx.compose.ui.graphics.Path().apply {
                        if (dir < 0) { moveTo(w * 0.62f, h * 0.2f); lineTo(w * 0.32f, h * 0.5f); lineTo(w * 0.62f, h * 0.8f) }
                        else { moveTo(w * 0.38f, h * 0.2f); lineTo(w * 0.68f, h * 0.5f); lineTo(w * 0.38f, h * 0.8f) }
                    }
                    drawPath(p, fg, style = Stroke(width = w * 0.11f, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
                }
            }
        }
        Row(Modifier.align(Alignment.BottomCenter).padding(bottom = inset), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            faces.indices.forEach { k -> Box(Modifier.size(if (k == i) 14.dp else 6.dp, 6.dp).clip(RoundedCornerShape(50)).background(if (k == i) fg else dotOff)) }
        }
    }
}

/**
 * A board's clock card. The analog card (merged in 11-14) keeps its look until the user styles the analog face. Every
 * other face draws itself in the padded slot, its own date included (r14: DIGITAL too, with its info row). 내 시계
 * (11-14): a face the user styled draws as styled; theme defaults take the board accent, a second clock draws in ink.
 */
@Composable
private fun ClockCard(e: Env, state: StandbyState, config: AppConfig) {
    // a face removed from 내 시계 leaves every card that showed it (falls back to the first of 내 시계 that fits a slot)
    val face = kr.dot.sb.ui.clock.ClockRegistry.cardFace(e.look.clockFace, config.myClocks)
    if (face == FaceId.ANALOG && face !in config.styles) return AnalogCard(e, state)
    val custom = face in config.styles
    val style = config.clockStyle(face).let { if (custom) it else it.copy(color = e.look.accent.argbLong()) }
    // a face with its own background fills the whole card (clipped to its shape), its content still inside the pad
    val own = kr.dot.sb.ui.clock.ownBg(face, style)
    val m = if (own) Modifier.fillMaxSize().clip(RoundedCornerShape(e.plateRadius)).padding(e.pad) else Modifier.fillMaxSize().padding(e.pad)
    ClockFace(face, style, state, m, inSlot = true, hero = e.look.hero || custom, bleed = if (own) e.pad else 0.dp)
}

/** Short side of the slot; < 150 dp drops the date (spec §1 clock). */
private val Env.short: Dp get() = min(w, h)

/** "월요일 11월 9일 · 7°", weekday in the text accent (ink on a second clock), [size] × the text-size setting. */
@Composable
private fun DateLine(e: Env, state: StandbyState, size: Dp) {
    val d = e.today
    val ctx = LocalContext.current
    val rest = ctx.getString(R.string.card_sep_after_dow) + ctx.dateMd(d) + (state.weather?.let { " · ${it.tempC}°" } ?: "")
    val text = buildAnnotatedString {
        withStyle(SpanStyle(color = if (e.look.hero) e.ink.accText else e.ink.ink)) { append(ctx.dowLong(d)) }
        append(rest)
    }
    Txt(text, size, e.readInk2, weight = 500, align = TextAlign.Center, maxW = e.w)
}

/**
 * Analog clock card (spec §1, mockup "아날로그"): the iPhone widget dial in theme ink with an accent second hand; wide
 * slots (w/h ≥ 1.45) put a date block right of the dial, tall ones (≤ 0.7) a date line under it, others the dial only.
 */
@Composable
private fun AnalogCard(e: Env, state: StandbyState) {
    val pad = (e.short * 0.07f).coerceIn(8.dp, 28.dp)
    val r = e.w / e.h
    when {
        r >= 1.45f && e.h >= 140.dp -> Row(Modifier.fillMaxSize().padding(pad), verticalAlignment = Alignment.CenterVertically) {
            val d = e.h - pad * 2
            Dial(e, state, Modifier.size(d))
            Spacer(Modifier.width(pad))
            val tw = e.w - d - pad * 3
            val big = min(e.h * 0.2f, tw * 0.2f).coerceIn(18.dp, 44.dp)
            Column {
                Txt(LocalContext.current.dowLong(e.today), big * 0.55f, if (e.look.hero) e.ink.accText else e.ink.ink, maxW = tw)
                Spacer(Modifier.height(big * 0.28f))
                Txt(LocalContext.current.dateMd(e.today), big, e.ink.ink, weight = 700, maxW = tw)
                state.weather?.let {
                    Spacer(Modifier.height(big * 0.3f))
                    Txt("${stringResource(it.condition.label)} · ${it.tempC}°", big * 0.5f, e.readInk2, weight = 500, maxW = tw)
                }
            }
        }
        r <= 0.7f && e.w >= 140.dp -> Column(
            Modifier.fillMaxSize().padding(pad), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            val dl = (e.w * 0.07f).coerceIn(13.dp, 20.dp)
            Dial(e, state, Modifier.size(min(e.w - pad * 2, e.h - pad * 2 - dl * 3)))
            Spacer(Modifier.height(dl))
            DateLine(e, state, dl)
        }
        else -> Box(Modifier.fillMaxSize().padding(pad), contentAlignment = Alignment.Center) {
            Dial(e, state, Modifier.size(e.short - pad * 2))
        }
    }
}

/** The widget dial (mockup `face`): 60 ticks, 12 numerals, ink hour/minute hands, accent second hand on its own layer. */
@Composable
private fun Dial(e: Env, state: StandbyState, modifier: Modifier) {
    val ink = e.ink
    val sec = if (e.look.hero) ink.acc else ink.ink
    val tm = rememberTextMeasurer()
    val numStyle = TextStyle(fontFamily = e.num, fontWeight = FontWeight.Bold, color = ink.ink)
    val second = rememberSecond()
    val hr = state.now.hour % 12 + state.now.minute / 60f
    val mn = state.now.minute.toFloat()
    Box(modifier) {
        Canvas(Modifier.fillMaxSize()) {
            val d = size.minDimension; val rr = d / 2; val c = center
            fun pt(deg: Float, len: Float) = Math.toRadians(deg.toDouble()).let { Offset(c.x + sin(it).toFloat() * len, c.y - cos(it).toFloat() * len) }
            for (i in 0 until 60) {
                val big = i % 5 == 0
                drawLine(if (big) ink.ink2 else ink.ink3, pt(i * 6f, rr * 0.97f), pt(i * 6f, rr * if (big) 0.87f else 0.92f), d * if (big) 0.012f else 0.006f, StrokeCap.Round)
            }
            val ns = numStyle.copy(fontSize = (d * 0.1f).toSp())
            for (n in 1..12) {
                val l = tm.measure(n.toString(), ns)
                drawText(l, topLeft = pt(n * 30f, rr * 0.72f) - Offset(l.size.width / 2f, l.size.height / 2f))
            }
            drawLine(ink.ink, c, pt(hr * 30f, rr * 0.5f), d * 0.035f, StrokeCap.Round)
            drawLine(ink.ink, c, pt(mn * 6f, rr * 0.78f), d * 0.028f, StrokeCap.Round)
        }
        Canvas(Modifier.fillMaxSize()) {
            val d = size.minDimension; val rr = d / 2; val c = center
            val a = Math.toRadians(second.intValue * 6.0)
            val dir = Offset(sin(a).toFloat(), -cos(a).toFloat())
            drawLine(sec, c - dir * (rr * 0.12f), c + dir * (rr * 0.85f), d * 0.008f, StrokeCap.Round)
            drawCircle(ink.bg, d * 0.018f, c)
            drawCircle(sec, d * 0.018f, c, style = Stroke(d * 0.006f))
        }
    }
}

// ---------------------------------------------------------------- media

@Composable
private fun MediaCard(e: Env, state: StandbyState, actions: StandbyActions, close: (() -> Unit)?) {
    // r8 (operator "음악이랑 유튜브를 하나로"): one media card shows whatever plays
    val m = state.media
    if (m == null) {
        EmptyCard(e, Ic.NOTE, stringResource(R.string.card_media), stringResource(R.string.card_media_hint), actions::openMediaApp)
        return
    }
    // r9 (operator, YouTube Music / YouTube refs): one look for music and video in every theme, picked by the slot's shape
    when (mediaShape(e.w.value, e.h.value)) {
        MediaShape.TALL -> MediaTall(e, m, actions, close)
        MediaShape.COVER -> MediaCover(e, m, actions, close)
    }
}

@Composable
internal fun Art(e: Env, img: ImageBitmap?, placeholder: Ic, modifier: Modifier, radius: Dp) {
    val shape = RoundedCornerShape(radius)
    if (img != null) {
        Image(img, null, modifier.clip(shape), contentScale = ContentScale.Crop, colorFilter = nightFilter(e.ink.night))
    } else {
        Box(modifier.clip(shape).background(e.ink.ink4), contentAlignment = Alignment.Center) {
            IconView(placeholder, e.ink.ink3, Modifier.fillMaxSize(0.4f), e.ink.ink4)
        }
    }
}

internal fun progress(m: MediaInfo) = if (m.durationMs > 0) m.positionMs.toFloat() / m.durationMs else 0f

private fun mmss(ms: Long): String { val s = (ms / 1000).coerceAtLeast(0); return "%d:%02d".format(s / 60, s % 60) }

/** Text and marks over the art (cover controls): white in every theme, the candle ink at night. */
private fun overPicture(e: Env): Color = lerp(Color.White, e.ink.ink, e.ink.night)

/** Dark see-through disc behind the cover's buttons. */
private val scrimDisc = Color.Black.copy(alpha = 0.42f)

/** One transport button: [fill] disc behind the glyph; a 48 dp target at least. */
@Composable
private fun MediaBtn(ic: Ic, d: Dp, fill: Color, fg: Color, enabled: Boolean, label: String? = null, onClick: () -> Unit) {
    // r11 a11y: a named button, disabled when it cannot act (no previous / next track); [label] overrides the glyph's name
    @Suppress("NAME_SHADOWING") val label = label ?: stringResource(when (ic) { Ic.PREV -> R.string.card_media_prev; Ic.NEXT -> R.string.card_media_next; Ic.PAUSE -> R.string.card_pause; Ic.CLOSE -> R.string.card_close; else -> R.string.card_play })
    Box(
        Modifier.size(d).clip(CircleShape).background(fill)
            .semantics { contentDescription = label; role = Role.Button; if (!enabled) disabled() }
            .tap(if (enabled) onClick else null),
        contentAlignment = Alignment.Center,
    ) { IconView(ic, if (enabled) fg else fg.copy(alpha = 0.4f), Modifier.size(d * 0.5f)) }
}

/**
 * Prev / play-pause / next. [fg] glyph of the side buttons on [sideFill]; the play button is [playFg] on [playFill].
 * Slots under 140 dp keep play-pause alone. [onUse] runs on any press (keeps a revealed overlay up).
 */
@Composable
private fun MediaTransport(
    e: Env, m: MediaInfo, actions: StandbyActions, play: Dp, side: Dp, fg: Color, sideFill: Color, playFill: Color, playFg: Color,
    arrangement: Arrangement.Horizontal, modifier: Modifier, onUse: () -> Unit = {},
) {
    val one = e.w < 140.dp
    Row(modifier, horizontalArrangement = if (one) Arrangement.Center else arrangement, verticalAlignment = Alignment.CenterVertically) {
        if (!one) MediaBtn(Ic.PREV, side, sideFill, fg, m.canPrev) { onUse(); actions.mediaPrev() }
        MediaBtn(if (m.playing) Ic.PAUSE else Ic.PLAY, play, playFill, playFg, true) { onUse(); actions.mediaPlayPause() }
        if (!one) MediaBtn(Ic.NEXT, side, sideFill, fg, m.canNext) { onUse(); actions.mediaNext() }
    }
}

@Composable
private fun MediaTime(e: Env, ms: Long, c: Color) = Txt(mmss(ms), 12.dp, c, num = true)

/**
 * Tall slot (w/h <= 0.82), YouTube Music portrait: art centred on top (video: 16:9 still), title and artist
 * left-aligned under it, bar + times, then prev / ink play disc / next. Always shown. Tap opens Now Playing.
 */
@Composable
private fun MediaTall(e: Env, m: MediaInfo, actions: StandbyActions, close: (() -> Unit)?) {
    val w = e.w
    val pad = (w * 0.075f).coerceIn(12.dp, 32.dp)
    val ts = (w * 0.068f).coerceIn(15.dp, 26.dp) // text-size setting (title, artist); one line still ellipsizes
    val play = min((w * 0.19f).coerceIn(52.dp, 80.dp), w - pad * 2 - 96.dp).coerceAtLeast(48.dp) // prev + next keep 48 dp
    val gap = (w * 0.04f).coerceIn(8.dp, 18.dp)
    val video = m.kind == MediaKind.VIDEO
    val ink = e.ink.ink
    Column(Modifier.fillMaxSize().padding(pad).tap(if (close == null) actions::openNowPlaying else null)) {
        if (close != null) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) { MediaBtn(Ic.CLOSE, 48.dp, Color.Transparent, e.readInk2, true, onClick = close) }
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val ah = min(maxHeight, if (video) maxWidth * (9f / 16f) else maxWidth)
            Art(e, m.art, if (video) Ic.VIDEO else Ic.NOTE, Modifier.size(if (video) maxWidth else ah, ah), (ah * 0.05f).coerceIn(8.dp, 18.dp))
        }
        Spacer(Modifier.height(gap))
        Txt(m.title, ts, ink, weight = 700, lines = if (video) 2 else 1)
        // cap boxes end at the baseline: Hangul descends below it and rises above the cap, so leave the line's room
        Spacer(Modifier.height(ts * 0.4f))
        Txt(m.artist, ts * 0.78f, e.readInk2, weight = 500)
        Spacer(Modifier.height(gap))
        Bar(e, progress(m), ink)
        if (w >= 180.dp) Row(Modifier.fillMaxWidth().padding(top = 5.dp)) {
            MediaTime(e, m.positionMs, e.readInk2)
            Spacer(Modifier.weight(1f))
            MediaTime(e, m.durationMs, e.readInk2)
        }
        Spacer(Modifier.height(gap * 1.4f))
        // play disc = ink, glyph = the page colour (mockup: white disc + black glyph on the iPhone theme)
        val side = max(48.dp, play * 0.7f)
        MediaTransport(
            e, m, actions, play, side, ink, Color.Transparent, ink, e.ink.bg, Arrangement.SpaceBetween,
            // the inset gives way before the three buttons would squeeze the last one under 48 dp
            Modifier.fillMaxWidth().padding(horizontal = ((w - pad * 2 - play - side * 2) / 2).coerceIn(0.dp, w * 0.06f)),
        )
    }
}

/**
 * Wide or square slot, YouTube landscape: the art / still fills the slot. At rest only the picture; a tap brings the
 * scrim, title top-leading, transport centred and bar + times along the bottom for [MEDIA_CONTROLS_MS] (any button
 * keeps them up); a tap while they show opens Now Playing. Everything over the picture is white + scrim.
 */
@Composable
private fun MediaCover(e: Env, m: MediaInfo, actions: StandbyActions, close: (() -> Unit)?) {
    val s = min(e.w, e.h)
    var shown by remember { mutableStateOf(false) }
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(shown, tick) { if (shown) { delay(MEDIA_CONTROLS_MS); shown = false } }
    val a by animateFloatAsState(if (shown) 1f else 0f, tween(200), label = "media")
    val video = m.kind == MediaKind.VIDEO
    val fg = overPicture(e)
    Box(Modifier.fillMaxSize().clip(RoundedCornerShape(e.plateRadius)).tap { if (!shown) shown = true else if (close == null) actions.openNowPlaying() else shown = false }) {
        Art(e, m.art, if (video) Ic.VIDEO else Ic.NOTE, Modifier.fillMaxSize(), 0.dp)
        if (a > 0f) Box(Modifier.fillMaxSize().alpha(a)) {
            val pad = (s * 0.07f).coerceIn(12.dp, 32.dp)
            val ts = (s * 0.07f).coerceIn(13.dp, 26.dp) // text-size setting; one line still ellipsizes
            val play = (s * 0.24f).coerceIn(48.dp, 96.dp)
            val side = max(48.dp, play * 0.72f)
            val gap = ((e.w - play - side * 2) * 0.12f).coerceIn(0.dp, play * 0.9f)
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.62f), 0.35f to Color.Black.copy(alpha = 0.38f), // scrim
                        0.65f to Color.Black.copy(alpha = 0.38f), 1f to Color.Black.copy(alpha = 0.66f), // scrim
                    ),
                ),
            )
            Row(Modifier.fillMaxWidth().padding(pad)) {
                Column(Modifier.weight(1f)) {
                    Txt(m.title, ts, fg, weight = 700, lines = if (video && s >= 200.dp) 2 else 1)
                    if (s >= 150.dp) {
                        Spacer(Modifier.height(ts * 0.4f)) // Hangul overhangs the cap box (see MediaTall)
                        Txt(m.artist, ts * 0.8f, fg.copy(alpha = 0.75f), weight = 500)
                    }
                }
                if (close != null) MediaBtn(Ic.CLOSE, 48.dp, scrimDisc, fg, true) { close() }
            }
            MediaTransport(
                e, m, actions, play, side, fg, scrimDisc, scrimDisc, fg, Arrangement.spacedBy(gap, Alignment.CenterHorizontally),
                Modifier.fillMaxWidth().align(Alignment.Center).offset(y = s * 0.04f), onUse = { tick++ },
            )
            val times = s >= 180.dp
            val tc = fg.copy(alpha = 0.7f)
            Row(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = pad).padding(bottom = pad * 0.8f),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (times) { MediaTime(e, m.positionMs, tc); Spacer(Modifier.width(10.dp)) }
                Bar(e, progress(m), fg, Modifier.weight(1f), track = fg.copy(alpha = 0.25f))
                if (times) { Spacer(Modifier.width(10.dp)); MediaTime(e, m.durationMs, tc) }
            }
        }
    }
}

/** How long a tap keeps the cover's controls up. */
internal const val MEDIA_CONTROLS_MS = 3_000L

// ---------------------------------------------------------------- timer, sleep, d-day

/**
 * Timer · pomodoro (spec §1, r15 mockup §1): always a ring with the digits inside (26 % of its width), the accent arc =
 * time left on a 60-minute dial. Only the buttons move: small squares (short side < 200, w/h < 1.35) tap inside the
 * ring to start / pause and reset from a 24 dp corner chip; wide slots (w/h ≥ 1.35) put state, next time and the
 * buttons right of the ring; others one button row right under it. Buttons are rounded squares, short side × 13 %
 * (36–56 dp) tall, start/pause 1.6× wide, 48 dp to the finger. [TimerState] has no session count ("집중", not "집중 2/4").
 */
@Composable
private fun TimerCard(e: Env, state: StandbyState, config: AppConfig, actions: StandbyActions) {
    val total0 = config.focusMinutes * 60
    val t = state.timers[e.slotId] ?: TimerState(leftSec = total0, totalSec = total0)
    val mode = stringResource(if (t.mode == TimerMode.FOCUS) R.string.card_timer_focus else R.string.card_timer_break)
    val paused = !t.running && t.leftSec < t.totalSec
    val label = if (paused) stringResource(R.string.card_timer_paused, mode) else mode
    // r15 §4: focus = accent, break = the theme's green (arc and label)
    val modeColor = if (t.mode == TimerMode.FOCUS) e.ink.acc else e.ink.green
    val modeText = if (t.mode == TimerMode.FOCUS) e.ink.accText else e.ink.green
    // long press (not running) switches; for 1.5 s a pill names the new mode in place of the label
    var flash by remember(e.slotId) { mutableIntStateOf(0) }
    LaunchedEffect(flash) { if (flash != 0) { delay(1_500); flash = 0 } }
    val hold = if (t.running || (t.leftSec in 1 until t.totalSec)) null else // not while paused mid-session: it would wipe the time left
         RingHold(stringResource(if (t.mode == TimerMode.FOCUS) R.string.card_timer_to_break else R.string.card_timer_to_focus)) {
        flash = if (t.mode == TimerMode.FOCUS) 1 else 2 // 1 = now break, 2 = now focus
        actions.timerSwitch(e.slotId)
    }
    val labelView = @Composable { size: Dp, maxW: Dp ->
        if (flash == 0) Txt(label, size, modeText, weight = 700, maxW = maxW)
        else {
            val c = if (flash == 1) e.ink.green else e.ink.acc
            Box(Modifier.clip(CircleShape).background(c).padding(horizontal = size * 0.6f, vertical = size * 0.2f)) {
                Txt(stringResource(if (flash == 1) R.string.card_timer_now_break else R.string.card_timer_now_focus), size * 0.9f, e.ink.on(c), weight = 700, maxW = maxW - size * 1.2f)
            }
        }
    }
    // 11-14 #10: while not running, a drag along the ring sets the minutes (shown live, the ring filled to them)
    var drag by remember(e.slotId) { mutableStateOf<Int?>(null) }
    val ring = RingDrag(!t.running, drag ?: (t.leftSec + 59) / 60, { drag = it }) { m -> drag = null; actions.timerSet(e.slotId, m) }
    val dl = drag
    val digits = AnnotatedString(if (dl != null) "%02d:00".format(dl) else "%02d:%02d".format(t.leftSec / 60, t.leftSec % 60))
    val dc = if (paused && dl == null) e.ink.ink2 else e.ink.ink
    // r14: a Time Timer — the arc is the time left on a 60-minute dial (25 min = 5/12), shrinking to 0; same scale as the drag
    val frac = if (dl != null) dl / 60f else t.leftSec / 3600f
    val p = e.p7
    // a running timer without exact alarms may end minutes late with StandBy closed: one line under the card's content
    val hint = t.running && !state.permissions.exactAlarm
    val hintSize = max(11.dp, e.short * 0.05f)
    val hintH = if (hint) hintSize * 2.2f else 0.dp
    val iw = e.w - p * 2
    val ih = e.h - p * 2 - hintH
    val sh = e.short
    val ratio = e.w / e.h
    val toggleLabel = stringResource(if (t.running) R.string.card_pause else R.string.card_play)
    val resetLabel = stringResource(R.string.card_timer_reset)
    val toggle = { actions.timerToggle(e.slotId) }
    val bh = (sh * 0.13f).coerceIn(36.dp, 56.dp)
    val buttons = @Composable {
        Row(horizontalArrangement = Arrangement.spacedBy(bh * 0.25f), verticalAlignment = Alignment.CenterVertically) {
            TimerBtn(if (t.running) Ic.PAUSE else Ic.PLAY, bh * 1.6f, bh, e.ink.acc, e.onAcc, toggleLabel, onClick = toggle)
            TimerBtn(Ic.CLOSE, bh, bh, e.ink.ink4, e.ink.ink, resetLabel) { actions.timerReset(e.slotId) }
        }
    }
    val inDigits = @Composable { d: Dp -> Hero(e, digits, d * 0.26f * e.t.tokens.digitCap, dc, d * 0.78f) }
    Column(Modifier.fillMaxSize()) {
    Box(Modifier.fillMaxWidth().weight(1f)) {
    when {
        sh < 200.dp && ratio < 1.35f -> Box(Modifier.fillMaxSize()) {
            val d = min(iw, ih)
            Box(Modifier.fillMaxSize().padding(p), contentAlignment = Alignment.Center) {
                TimerRing(e, d, frac, modeColor, ring, hold, TimerTap(toggleLabel, toggle)) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(d * 0.05f)) {
                        labelView(d * 0.1f, d * 0.7f)
                        inDigits(d)
                        IconView(if (t.running) Ic.PAUSE else Ic.PLAY, e.ink.ink2, Modifier.size(d * 0.13f))
                    }
                }
            }
            // reset: a 24 dp chip 4 dp in from the corner, its 48 dp target inside the card
            Box(Modifier.align(Alignment.TopEnd).size(48.dp), contentAlignment = Alignment.TopEnd) {
                Box(Modifier.padding(4.dp)) { TimerBtn(Ic.CLOSE, 24.dp, 24.dp, e.ink.ink4, e.ink.ink, resetLabel, target = false) { actions.timerReset(e.slotId) } }
                Box(Modifier.matchParentSize().semantics { contentDescription = resetLabel; role = Role.Button }.tap { actions.timerReset(e.slotId) })
            }
        }
        // ring left (as tall as the slot, at most half its width), state · next time · buttons right; the group centred
        ratio >= 1.35f -> {
            val d = min(ih, iw * 0.5f)
            val gap = sh * 0.07f
            val tw = iw - d - gap
            val nextMode = stringResource(if (t.mode == TimerMode.FOCUS) R.string.card_timer_break else R.string.card_timer_focus)
            val sub = if (t.running) state.now.plusSeconds(t.leftSec.toLong()).let { stringResource(R.string.card_timer_next, it.hour, it.minute, nextMode) }
            else if (t.leftSec >= t.totalSec) stringResource(R.string.card_timer_turn_ring, t.totalSec / 60) // not started yet
            else stringResource(R.string.card_timer_left, t.totalSec / 60, t.leftSec / 60, t.leftSec % 60)
            val subSize = max(11.dp, d * 0.06f)
            Row(
                Modifier.fillMaxSize().padding(p), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(gap, Alignment.CenterHorizontally),
            ) {
                TimerRing(e, d, frac, modeColor, ring, hold) { inDigits(d) }
                Column(Modifier.widthIn(max = tw), verticalArrangement = Arrangement.spacedBy(sh * 0.045f)) {
                    labelView(d * 0.115f, tw)
                    // cap boxes end at the baseline: leave the line's room between the two
                    Txt(sub, subSize, e.readInk2, Modifier.padding(top = subSize * 0.1f), weight = 500, maxW = tw, num = true)
                    buttons()
                }
            }
        }
        // square / tall: ring and buttons as one group, the gap short side × 4.5 %
        else -> {
            val gap = sh * 0.045f
            val d = min(iw, ih - bh - gap)
            Column(
                Modifier.fillMaxSize().padding(p), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(gap, Alignment.CenterVertically),
            ) {
                TimerRing(e, d, frac, modeColor, ring, hold) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(d * 0.05f)) {
                        inDigits(d)
                        labelView(d * 0.085f, d * 0.72f)
                    }
                }
                buttons()
            }
        }
    }
    }
    if (hint) Row(
        Modifier.fillMaxWidth().height(hintH).padding(horizontal = p).semantics { role = Role.Button }.tap(actions::openExactAlarm),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.Top,
    ) {
        val allowLead = stringResource(R.string.card_timer_allow_lead)
        val allowText = stringResource(R.string.card_timer_allow)
        val line = buildAnnotatedString {
            withStyle(SpanStyle(color = e.readInk2)) { append(allowLead) }
            append(allowText)
        }
        Txt(line, hintSize, e.ink.accText, weight = 700, maxW = iw) // shrinks to fit a narrow card
    }
    }
}

/** Timer button (r15): a rounded square [w]×[h], corner 30 % of [h]; its touch target ([target]) at least 48 dp, centred. */
@Composable
private fun TimerBtn(ic: Ic, w: Dp, h: Dp, fill: Color, fg: Color, label: String, target: Boolean = true, onClick: () -> Unit) {
    val face = @Composable {
        Box(Modifier.size(w, h).clip(RoundedCornerShape(h * 0.3f)).background(fill), contentAlignment = Alignment.Center) {
            IconView(ic, fg, Modifier.size(h * 0.5f))
        }
    }
    if (!target) return face()
    Box(Modifier.size(w, h), contentAlignment = Alignment.Center) {
        Box(
            Modifier.requiredSize(max(w, 48.dp), max(h, 48.dp)).semantics { contentDescription = label; role = Role.Button }.tap(onClick),
            contentAlignment = Alignment.Center,
        ) { face() }
    }
}

/** Where a touch on the ring goes. */
internal enum class RingTouch { DRAG, TAP, HOLD, NONE }

/**
 * A touch [dist] from the ring's centre (in radii): on the band (0.93 ± 0.15) of a [settable] (stopped) timer it drags
 * the minutes; elsewhere inside the circle it toggles when the ring [tap]s (small slots), else a stopped timer only
 * takes a long press there (HOLD); else the page keeps it. A stopped timer's long press switches mode on all three.
 */
internal fun ringTouch(dist: Float, settable: Boolean, tap: Boolean): RingTouch = when {
    settable && kotlin.math.abs(dist - 0.93f) <= 0.15f -> RingTouch.DRAG
    tap && dist <= 1f -> RingTouch.TAP
    settable && dist <= 1f -> RingTouch.HOLD
    else -> RingTouch.NONE
}

/** The ring's long press (not running): [label] names it, [onHold] switches focus<->break. */
private class RingHold(val label: String, val onHold: () -> Unit)

/** The ring as the start/pause button (small slots): [label] names it, [onTap] toggles. */
private class TimerTap(val label: String, val onTap: () -> Unit)

/**
 * Ring drag (11-14 #10, a Time Timer): the touch at ([dx], [dy]) from the centre (y down) as minutes, 12 o'clock on top,
 * clockwise, a full circle = 60. Snaps to the minute, clamped 1..60; crossing 12 o'clock holds the end the drag came
 * from ([prev] near 60 stays 60, near 1 stays 1), so it never jumps across the top.
 */
internal fun ringMinutes(dx: Float, dy: Float, prev: Int): Int {
    var deg = Math.toDegrees(kotlin.math.atan2(dx.toDouble(), (-dy).toDouble()))
    if (deg < 0) deg += 360.0
    val m = (deg / 6).roundToInt()
    return when {
        prev >= 45 && (m <= 15 || m >= 60) -> 60
        prev <= 15 && (m >= 45 || m <= 0) -> 1
        else -> m.coerceIn(1, 60)
    }
}

/** The ring's drag: [on] (not running), [minutes] now, [onMove] while dragging, [onDone] on release. */
private class RingDrag(val on: Boolean, val minutes: Int, val onMove: (Int) -> Unit, val onDone: (Int) -> Unit)

/**
 * Progress ring [d] wide: ink3 track, [arc] (the mode's colour) from 12 o'clock for [frac] (time left), [inner] centred.
 * Stroke max(5 dp, 6.2 %). [tap] makes the inside of the circle the start/pause button, [hold] its long press
 * ([ringTouch] routes each touch). A press waits for up, touch slop or the long-press timeout, so it is one of tap,
 * drag or long press, never two; a stopped ring consumes the down, so the board's long press never sees it.
 */
@Composable
private fun TimerRing(
    e: Env, d: Dp, frac: Float, arc: Color, drag: RingDrag? = null, hold: RingHold? = null, tap: TimerTap? = null,
    inner: @Composable () -> Unit,
) {
    val track = e.ink.ink3
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val cur by androidx.compose.runtime.rememberUpdatedState(drag)
    val tapCur by androidx.compose.runtime.rememberUpdatedState(tap)
    val holdCur by androidx.compose.runtime.rememberUpdatedState(hold)
    val input = if (drag?.on != true && tap == null) Modifier else Modifier.pointerInput(Unit) {
        // only a drag that starts on the ring (±15 % of the radius) is the ring's; elsewhere the stack swipe keeps it
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val c = Offset(size.width / 2f, size.height / 2f)
            val r = size.width / 2f
            val kind = ringTouch((down.position - c).getDistance() / r, cur?.on == true, tapCur != null)
            if (kind == RingTouch.NONE) return@awaitEachGesture
            val h = holdCur
            // stopped: the ring owns the press (pagers still take a swipe: they do not need an unconsumed down)
            if (kind == RingTouch.DRAG || h != null) down.consume()
            var last: androidx.compose.ui.input.pointer.PointerInputChange? = null
            val decided = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                var done = false
                while (!done) {
                    val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                    last = ch
                    done = ch == null || !ch.pressed || (ch.position - down.position).getDistance() > viewConfiguration.touchSlop
                    if (!done && kind == RingTouch.DRAG) ch!!.consume()
                }
                true
            }
            if (decided == null && kind != RingTouch.DRAG) { // a finger resting on the band is not a long press
                // held still: a long press. Running (no hold) = nothing here; stopped = switch, and swallow the rest
                if (h == null) return@awaitEachGesture
                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                h.onHold()
                do { val ev = awaitPointerEvent(); ev.changes.forEach { it.consume() } } while (ev.changes.any { it.pressed })
                return@awaitEachGesture
            }
            val ch = last ?: (if (kind == RingTouch.DRAG) down else return@awaitEachGesture)
            if (!ch.pressed) {
                // released in time: a tap toggles (small rings); a tap on the band sets the minutes there
                if (ch.isConsumed && kind != RingTouch.DRAG) return@awaitEachGesture
                ch.consume()
                when (kind) {
                    RingTouch.TAP -> tapCur?.onTap?.invoke()
                    RingTouch.DRAG -> cur?.let { g -> g.onDone(ringMinutes(down.position.x - c.x, down.position.y - c.y, g.minutes)) }
                    else -> Unit
                }
                return@awaitEachGesture
            }
            if (kind != RingTouch.DRAG) return@awaitEachGesture // moved: the page's swipe
            val g = cur ?: return@awaitEachGesture
            var m = g.minutes
            fun at(p: Offset) {
                val n = ringMinutes(p.x - c.x, p.y - c.y, m)
                if (n != m && n % 5 == 0) haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                m = n; g.onMove(n)
            }
            at(down.position)
            at(ch.position); ch.consume()
            while (true) {
                val mv = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                if (!mv.pressed) break
                at(mv.position); mv.consume()
            }
            g.onDone(m)
        }
    }
    val hint = if (drag?.on == true) stringResource(R.string.card_timer_turn_hint) else null
    val label = when {
        tap != null -> Modifier.semantics {
            contentDescription = listOfNotNull(tap.label, hint).joinToString(" · "); role = Role.Button
            onClick(tap.label) { tap.onTap(); true }
            if (hold != null) onLongClick(hold.label) { hold.onHold(); true }
        }
        hint != null -> Modifier.semantics {
            contentDescription = hint
            if (hold != null) onLongClick(hold.label) { hold.onHold(); true }
        }
        else -> Modifier
    }
    Box(Modifier.size(d).then(input).then(label), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val sw = maxOf(5.dp.toPx(), size.minDimension * 0.062f)
            val tl = Offset(sw / 2, sw / 2)
            val sz = Size(size.width - sw, size.height - sw)
            drawArc(track, 0f, 360f, false, tl, sz, style = Stroke(sw))
            if (frac > 0f) drawArc(arc, -90f, 360f * frac.coerceAtMost(1f), false, tl, sz, style = Stroke(sw, cap = StrokeCap.Round))
        }
        inner()
    }
}

/**
 * Sleep sounds (spec §1, mockup "수면 소리" v3): six Control-Center tiles (plate2, a circular glyph on ink3; the playing
 * sound on the accent) in the column count with the biggest tiles, names when a tile is ≥ 78 dp; footer play/pause ·
 * "45분 뒤 꺼짐" · minutes chip. A tap plays that sound (again = stop). Short side < 150 or tiles < 48 dp: [SleepOne].
 */
@Composable
private fun SleepCard(e: Env, state: StandbyState, config: AppConfig, actions: StandbyActions) {
    val on = state.sleep.playing
    val cur = config.sleepSound
    val p = e.p7
    val iw = e.w - p * 2
    val ih = e.h - p * 2
    val foot = 48.dp
    val g = tileGrid(SleepSound.entries.size, iw.value, (ih - foot - 10.dp).value)
    val t = minOf(g.tileW, g.tileH).dp
    if (e.short < 150.dp || t < 48.dp) return SleepOne(e, state, config, actions)
    // r15 §2: a big wide slot's tiles take the whole height (no empty bands), with bigger discs
    val fill = e.w > e.h && e.short >= 300.dp
    val th = if (fill) g.tileH.dp else minOf(g.tileH, g.tileW * 1.15f).dp
    val named = t >= 78.dp
    val shape = RoundedCornerShape(if (e.plateRadius == 0.dp) 0.dp else min(22.dp, t * 0.25f))
    Column(Modifier.fillMaxSize().padding(p), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)) {
            SleepSound.entries.chunked(g.cols).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { s ->
                        val lit = on && s == cur
                        Column(
                            Modifier.width(g.tileW.dp).height(th).clip(shape).background(e.ink.plate2).tap { actions.sleepPick(s, true) },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                        ) {
                            SoundDisc(e, s, t * if (named && !fill) 0.5f else 0.6f, lit)
                            if (named) Txt(stringResource(s.label), e.meta, if (s == cur) e.ink.ink else e.readInk2, weight = if (lit) 700 else 500, maxW = g.tileW.dp - 8.dp)
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().height(foot), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (fill) TimerBtn(if (on) Ic.PAUSE else Ic.PLAY, foot * 1.6f, foot, e.ink.ink, e.ink.bg, stringResource(if (on) R.string.card_pause else R.string.card_play), onClick = actions::sleepToggle)
            else MediaBtn(if (on) Ic.PAUSE else Ic.PLAY, foot, e.ink.ink, e.ink.bg, true, onClick = actions::sleepToggle)
            Txt(sleepLine(androidx.compose.ui.platform.LocalContext.current, state, config, iw >= 320.dp), e.meta, e.readInk2, Modifier.weight(1f), weight = 500, num = true)
            Box(Modifier.height(foot).tap(actions::sleepMinutesNext), contentAlignment = Alignment.Center) {
                Box(Modifier.clip(RoundedCornerShape(if (e.plateRadius == 0.dp) 0 else 50)).background(e.ink.plate2).padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Txt(stringResource(R.string.card_dur_min, config.sleepMinutes), e.meta, e.ink.ink, weight = 600, num = true)
                }
            }
        }
    }
}

/** "빗소리 · 45분 뒤 꺼짐" while playing (the name only when [named]), "멈춤" when stopped. */
private fun sleepLine(ctx: android.content.Context, state: StandbyState, config: AppConfig, named: Boolean): String {
    val tail = if (state.sleep.playing) ctx.getString(R.string.card_sleep_off_in, state.sleep.minutesLeft ?: config.sleepMinutes) else ctx.getString(R.string.card_stopped)
    return if (named) "${ctx.getString(config.sleepSound.label)} · $tail" else tail
}

/** Glyph disc [d] wide: ink glyph on ink3, or the accent with an [Env.onAcc] glyph when [lit]. */
@Composable
private fun SoundDisc(e: Env, s: SleepSound, d: Dp, lit: Boolean, modifier: Modifier = Modifier) {
    Box(modifier.size(d).clip(CircleShape).background(if (lit) e.ink.acc else e.ink.ink3), contentAlignment = Alignment.Center) {
        SoundIcon(s, if (lit) e.onAcc else e.ink.ink, Modifier.size(d * 0.56f))
    }
}

/** Small sleep card: "수면 소리 1/6", ◀ the chosen sound's disc + name ▶ (arrows switch, the disc plays/stops), the timer line. */
@Composable
private fun SleepOne(e: Env, state: StandbyState, config: AppConfig, actions: StandbyActions) {
    val all = SleepSound.entries
    val cur = config.sleepSound
    val i = cur.ordinal
    val p = e.p7
    val ih = e.h - p * 2
    // slots narrower than two arrows + the disc keep the disc alone (it still plays; the sound is picked in settings)
    val arrows = e.w - p * 2 >= 144.dp
    val arrow = @Composable { ic: Ic, to: SleepSound ->
        Box(Modifier.size(48.dp).tap { actions.sleepPick(to, false) }, contentAlignment = Alignment.Center) { IconView(ic, e.ink.ink2, Modifier.size(16.dp)) }
    }
    Column(Modifier.fillMaxSize().padding(p), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceBetween) {
        if (ih >= 110.dp) Txt(stringResource(R.string.card_sleep_n, i + 1, all.size), e.meta, e.readInk2, weight = 500, num = true)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = if (arrows) Arrangement.SpaceBetween else Arrangement.Center) {
            if (arrows) arrow(Ic.PREV, all[(i + all.size - 1) % all.size])
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                SoundDisc(e, cur, min(56.dp, max(48.dp, ih * 0.4f)), state.sleep.playing, Modifier.tap { actions.sleepPick(cur, true) })
                Txt(stringResource(cur.label), e.meta, e.ink.ink, weight = 600, maxW = e.w - p * 2 - if (arrows) 96.dp else 0.dp)
            }
            if (arrows) arrow(Ic.NEXT, all[(i + 1) % all.size])
        }
        Txt(sleepLine(androidx.compose.ui.platform.LocalContext.current, state, config, false), e.meta, e.readInk2, weight = 500, num = true)
    }
}

/**
 * D-day (spec §1, mockup "D-day"): the name in the text accent, "D-10" in the theme's digit font as big as the slot
 * allows, the date (short side ≥ 150) and a progress bar with "시작 · 지남 · 남음" (≥ 176). Wide slots align left.
 */
@Composable
private fun DdayCard(e: Env, config: AppConfig) {
    val ctx = LocalContext.current
    // no date of the user's own yet: the next New Year's Day, so the card counts from the first look
    val own = config.ddays.filter { !it.date.isBefore(e.today) }.minByOrNull { it.date } ?: config.ddays.firstOrNull()
    val dd = own ?: kr.dot.sb.model.DDay(
        stringResource(R.string.card_dday_new_year), LocalDate.of(if (e.today.dayOfYear == 1) e.today.year else e.today.year + 1, 1, 1),
    )
    val n = ChronoUnit.DAYS.between(e.today, dd.date)
    val txt = when { n > 0 -> "D-$n"; n == 0L -> "D-DAY"; else -> "D+${-n}" }
    val p = e.p7
    val iw = e.w - p * 2
    val showDate = e.short >= 150.dp
    val showBar = e.short >= 176.dp
    // r15 §2: a big card (short side ≥ 300) is always centred, its number up to 0.33 h and its words a step larger
    val big = e.short >= 300.dp
    val words = if (big) e.read * 1.2f else e.read
    val barH = max(6.dp, e.h * 0.016f)
    val readCap = words * e.cap
    val texts = readCap + LG * 2 + (if (showDate) readCap + LG * 2 else 0.dp) + (if (showBar) p * 0.8f + barH + LG + e.metaCap else 0.dp)
    // mockup: font min(0.4 h, w / 2.7) up to 180 → cap ≈ 0.3 h, ≤ 130 (big: 0.33 h, no ceiling)
    val cap = minOf(e.h - p * 2 - texts, e.h * if (big) 0.33f else 0.3f, if (big) e.h else 130.dp)
    Column(
        Modifier.fillMaxSize().padding(p), verticalArrangement = Arrangement.Center,
        horizontalAlignment = if (e.w / e.h >= 1.6f && !big) Alignment.Start else Alignment.CenterHorizontally,
    ) {
        Txt(dd.name, words, e.ink.accText, weight = 700)
        Spacer(Modifier.height(LG * 2))
        Hero(e, AnnotatedString(txt), cap, e.ink.ink, iw)
        if (showDate) {
            Spacer(Modifier.height(LG * 2))
            Txt(ctx.dateMdDow(dd.date), words, e.readInk2, weight = 500)
        }
        if (showBar) {
            // ponytail: a fixed 100-day countdown window (DDay has no start date); store one if the operator wants it
            // (the New Year of an empty list runs over the whole year)
            val span = if (own == null) ChronoUnit.DAYS.between(dd.date.minusYears(1), dd.date) else 100L
            val start = dd.date.minusDays(span)
            fun days(plural: Int, v: Long) = ctx.resources.getQuantityString(plural, v.toInt(), v.toInt())
            val left = if (n > 0) days(R.plurals.card_dday_elapsed, (span - n).coerceAtLeast(0)) + " · " + days(R.plurals.card_dday_left, n)
                else if (n == 0L) ctx.getString(R.string.card_today) else days(R.plurals.card_dday_elapsed, -n)
            val from = if (own == null) ctx.getString(R.string.card_dday_add) else ctx.getString(R.string.card_dday_from, ctx.dateMd(start))
            Spacer(Modifier.height(p * 0.8f))
            Bar(e, (span - n) / span.toFloat(), e.ink.acc, Modifier.height(barH))
            Spacer(Modifier.height(LG))
            Row(Modifier.fillMaxWidth()) {
                if (fitsOneLine("$from    $left", e.meta, 500, iw)) {
                    Txt(from, e.meta, e.readInk2, weight = 500)
                    Spacer(Modifier.weight(1f))
                }
                Txt(left, e.meta, e.readInk2, weight = 500)
            }
        }
    }
}

// ---------------------------------------------------------------- agenda

/**
 * Today's agenda (spec §1, mockup "일정"): "월요일 9 · 남은 일정 N", then colour-bar rows (title over time) as many as
 * fit, two columns when wide, "외 N개" for the rest. No permission = a prompt in the list area; the card taps to settings.
 */
@Composable
private fun AgendaCard(e: Env, state: StandbyState, actions: StandbyActions) {
    val items = state.agenda
    if (items == null) return EmptyCard(e, Ic.CALENDAR, stringResource(R.string.model_card_agenda), stringResource(R.string.card_agenda_tap_allow)) { actions.openSettings("calendar") }
    if (items.isEmpty()) return EmptyCard(e, Ic.CALENDAR, stringResource(R.string.card_agenda_none_left), null, null)
    val p = e.p7
    val cols = if (e.w / e.h >= 1.6f || (e.w >= 560.dp && e.w / e.h >= 1.2f)) 2 else 1
    val room = e.h - p * 2 - e.metaCap - LG * 2 + 12.dp // the last row needs no gap under it
    var rows = (room / e.evStep).toInt().coerceAtLeast(1)
    if (items.size > rows * cols) rows = ((room - e.metaCap - LG) / e.evStep).toInt().coerceAtLeast(1)
    val shown = items.take(rows * cols)
    val more = items.size - shown.size
    val ctx = LocalContext.current
    val head = buildAnnotatedString {
        withStyle(SpanStyle(color = e.ink.accText)) { append(ctx.dowLong(e.today)) }
        append(" ${e.today.dayOfMonth}")
        withStyle(SpanStyle(color = e.readInk2, fontWeight = FontWeight.Medium)) { append(" · " + ctx.resources.getQuantityString(R.plurals.card_agenda_left, items.size, items.size)) }
    }
    if (e.h < 220.dp) return AgendaOne(e, items, head)
    if (items.size >= 2 && e.w >= 400.dp && e.w / e.h >= 1.2f) return AgendaWide(e, items, head)
    Column(Modifier.fillMaxSize().padding(p)) {
        Txt(head, e.meta, e.ink.ink, weight = 700)
        Spacer(Modifier.height(LG * 2))
        // r15 §2: the rows spread over the height instead of piling up at the top
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.SpaceEvenly) {
            shown.chunked(cols).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(p)) {
                    row.forEach { Box(Modifier.weight(1f)) { EventRow(e, it, it.start) } }
                    if (row.size < cols) Spacer(Modifier.weight(1f))
                }
            }
        }
        if (more > 0) Txt(stringResource(R.string.card_agenda_more, more), e.meta, e.readInk2, weight = 500)
    }
}

/**
 * r15 §2 (mockup "일정 큰 칸"): a wide slot shows the next event large on the left (time as a [Hero], title 1.5× the
 * body) and the rest spread over the height on the right, "외 N개" for what does not fit.
 */
@Composable
private fun AgendaWide(e: Env, items: List<AgendaItem>, head: AnnotatedString) {
    val p = e.p7
    val iw = e.w - p * 2
    val body = e.h - p * 2 - e.metaCap - LG * 2
    val lw = (iw - p) * (1.05f / 2.05f)
    val ev = items.first()
    val title = e.read * 1.5f
    val cap = min(body * 0.3f, lw * 0.25f)
    val rest = items.drop(1)
    val fit = (body / e.evStep).toInt().coerceAtLeast(1)
    val n = if (rest.size <= fit) rest.size else (fit - 1).coerceAtLeast(1)
    Column(Modifier.fillMaxSize().padding(p)) {
        Txt(head, e.meta, e.ink.ink, weight = 700)
        Spacer(Modifier.height(LG * 2))
        Row(Modifier.weight(1f).fillMaxWidth()) {
            Row(Modifier.width(lw).fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(max(4.dp, e.read * 0.3f)).height(cap * 1.25f + 8.dp + title * 1.3f).clip(RoundedCornerShape(50)).background(eventInk(e, ev.color)))
                Spacer(Modifier.width(e.read * 0.8f))
                val maxW = lw - e.read * 1.2f
                Column {
                    if (ev.start.first().isDigit()) Hero(e, AnnotatedString(ev.start), cap, e.ink.ink, maxW)
                    else Txt(ev.start, cap / e.cap, e.ink.ink, weight = 700, maxW = maxW)
                    Spacer(Modifier.height(title * 0.45f))
                    Txt(ev.title, title, e.ink.ink, weight = 700, maxW = maxW)
                }
            }
            Spacer(Modifier.width(p))
            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.SpaceEvenly) {
                rest.take(n).forEach { EventRow(e, it, it.start) }
                if (rest.size > n) Txt(stringResource(R.string.card_agenda_more, rest.size - n), e.meta, e.readInk2, weight = 500)
            }
        }
    }
}

/**
 * A short agenda slot (< 220 dp, r10 B2): rows of 15 dp text were unreadable at 1 m, so the next event alone goes large
 * (time as a [Hero], title 26 dp) and the rest folds into "다음 13:00 병원 예약 · 외 3개".
 */
@Composable
private fun AgendaOne(e: Env, items: List<AgendaItem>, head: AnnotatedString) {
    val p = e.p7
    val ev = items.first()
    val ih = e.h - p * 2
    val title = min(26.dp, ih * 0.15f)
    val foot = items.getOrNull(1)?.let { n -> stringResource(R.string.card_agenda_next, n.start, n.title) + if (items.size > 2) " · " + stringResource(R.string.card_agenda_more, items.size - 2) else "" }
    val cap = min(ih - e.metaCap * (if (foot != null) 2 else 1) - LG * 4 - title * 1.4f - 8.dp, ih * 0.3f)
    val maxW = e.w - p * 2 - 16.dp
    Column(Modifier.fillMaxSize().padding(p)) {
        Txt(head, e.meta, e.ink.ink, weight = 700, maxW = maxW + 16.dp)
        Spacer(Modifier.weight(1f))
        Row {
            Box(Modifier.width(4.dp).height(cap * 1.25f + 8.dp + title * 1.3f).clip(RoundedCornerShape(50)).background(eventInk(e, ev.color)))
            Spacer(Modifier.width(12.dp))
            Column {
                if (ev.start.first().isDigit()) Hero(e, AnnotatedString(ev.start), cap, e.ink.ink, maxW)
                else Txt(ev.start, cap / e.cap, e.ink.ink, weight = 700, maxW = maxW)
                Spacer(Modifier.height(8.dp))
                Txt(ev.title, title, e.ink.ink, weight = 700, maxW = maxW)
            }
        }
        Spacer(Modifier.weight(1f))
        if (foot != null) Txt(foot, e.meta, e.readInk2, weight = 500, num = true, maxW = maxW + 16.dp)
    }
}

// ---------------------------------------------------------------- weather, calendar, memories

/** Weather glyph through Ink roles: cloud in ink, sun / rain in the sun / blue roles; mono-icon themes draw it in ink. */
@Composable
internal fun WxIcon(e: Env, ic: Ic, modifier: Modifier) {
    val c2 = if (e.t.tokens.monoIcons) e.ink.ink else if (ic == Ic.RAIN) e.ink.blue else e.ink.sun
    IconView(ic, e.ink.ink, modifier, e.ink.bg, color2 = c2)
}

/** Weather / calendar inset (mockup P(s)): 7 % of the short side, 12–28 dp. */
internal val Env.p7: Dp get() = (min(w, h) * 0.07f).coerceIn(12.dp, 28.dp)
/** The high/low line of the weather card: read from across the room, so a step over the other small lines. */
private val Env.hiLo: Dp get() = meta * 1.45f

/** "최고 11° · 최저 2°" at [hiLo]; a column too narrow for the words at that size keeps the size and says "11° / 2°". */
@Composable
private fun HiLo(e: Env, wx: WeatherInfo, maxW: Dp) {
    val long = stringResource(R.string.card_wx_hi_lo, wx.highC, wx.lowC)
    Txt(if (fitsOneLine(long, e.hiLo, 600, maxW * 0.97f)) long else "${wx.highC}° / ${wx.lowC}°", e.hiLo, e.readInk2, weight = 600, num = true, maxW = maxW)
}

/** One meta line (cap height) and the gap that separates header lines from the hero number. */
private val Env.metaCap: Dp get() = meta * cap
private val LG = 8.dp
/** Hour column (label, glyph, temperature) and the per-row pitch of hour / day / event lists. */
private val Env.hourColH: Dp get() = metaCap + read * 1.6f + read * cap + 12.dp
private val Env.rowStep: Dp get() = read * 1.4f + 9.dp
private val Env.evH: Dp get() = read * cap + 8.dp + metaCap
private val Env.evStep: Dp get() = evH + 12.dp

/** Hero number in the theme's digit font, [cap] dp tall, shrunk to [maxW]. Slot-sized, never text-scaled (spec §0). */
@Composable
internal fun Hero(e: Env, text: AnnotatedString, cap: Dp, color: Color, maxW: Dp) {
    val tk = e.t.tokens
    val c = cap.coerceAtLeast(8.dp)
    Txt(text, c / tk.digitCap, color, weight = tk.digitWeight, family = tk.digitFont(tk.digitWeight), cap = tk.digitCap, tnum = true, maxW = maxW, maxCapH = c)
}

@Composable
private fun WeatherCard(e: Env, state: StandbyState, config: AppConfig, actions: StandbyActions) {
    val wx = state.weather
    val err = state.weatherError
    if (wx == null) {
        if (err == null) LoadingCard(e, Ic.ARROW, config.city.name) { WeatherLabel(e, config.city.name) }
        else FeedErrorCard(
            e, { WeatherLabel(e, config.city.name) }, stringResource(R.string.card_wx_err_title),
            stringResource(if (err == FeedError.NO_NETWORK) R.string.card_wx_err_no_net else R.string.card_wx_err_server),
            actions::retryFeeds,
        )
        return
    }
    val nowSec = state.now.atZone(ZoneId.systemDefault()).toEpochSecond()
    StaleFrame(e, wx.offline || nowSec - wx.fetchedAtEpochSec > 2 * 3600, wx.fetchedAtEpochSec, actions::retryFeeds) { ee -> WeatherBody(ee, wx, actions) }
}

@Composable
private fun WeatherBody(e: Env, wx: WeatherInfo, actions: StandbyActions) {
    val tc = e.ink.ink
    val p = e.p7
    val iw = e.w - p * 2
    val ih = e.h - p * 2
    val head = e.metaCap + e.hiLo * e.cap + LG * 2 // city line + high/low line around the number
    val hours = wx.hourly.take(5)
    val mod = Modifier.fillMaxSize().padding(p).tap(if (wx.offline) actions::retryFeeds else null)
    val now = @Composable { cap: Dp, maxW: Dp, sky: Boolean ->
        Column {
            CityLine(e, wx, sky)
            Spacer(Modifier.height(LG))
            TempRow(e, wx, cap, maxW, tc)
            Spacer(Modifier.height(LG))
            HiLo(e, wx, maxW)
        }
    }
    when (weatherShape(e.w.value, e.h.value)) {
        WeatherShape.TINY -> Column(mod, verticalArrangement = Arrangement.SpaceBetween) {
            CityLine(e, wx, sky = false)
            TempRow(e, wx, ih - head, iw, tc)
            Txt("${wx.highC}° / ${wx.lowC}°", e.hiLo, e.readInk2, weight = 600, num = true, maxW = iw)
        }
        // temperature left, 4–5 hours right (fewer than 3 hours fit: the number takes the width)
        WeatherShape.SHORT_WIDE -> {
            val hw = min(iw * 0.58f, 56.dp * hours.size)
            val n = minOf(hours.size, (hw / 44.dp).toInt()).let { if (it < 3) 0 else it }
            Row(mod, verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { now(ih - head, if (n > 0) iw - hw - p else iw, n == 0) }
                if (n > 0) {
                    Spacer(Modifier.width(p))
                    Box(Modifier.width(hw)) { HourRow(e, hours.take(n)) }
                }
            }
        }
        // narrow and tall: number, then the next hours as a list; what the list leaves goes to the number
        WeatherShape.SMALL -> {
            val step = e.read * 1.4f + 6.dp
            val n = minOf(hours.size, ((ih - head - min(iw * 0.6f, (ih - head) * 0.5f) - 12.dp) / step).toInt().coerceAtLeast(0))
            Column(mod, verticalArrangement = Arrangement.SpaceBetween) {
                now(ih - head - (if (n > 0) 12.dp + step * n else 0.dp), iw, false)
                if (n > 0) HourList(e, hours.take(n))
            }
        }
        // r10 B2: city line, the number as tall as the slot allows, high/low; no hours
        WeatherShape.BIG_TEMP -> Column(mod, verticalArrangement = Arrangement.Center) { now((ih - head) * 0.9f, iw, true) }
        // now on the left at full height, hours on the right, five days under them when tall enough
        WeatherShape.WIDE -> {
            val lw = min(iw * 0.42f, 260.dp)
            val n = minOf(hours.size, ((iw - lw - p) / 46.dp).toInt())
            val days = if (ih >= 280.dp) minOf(5, wx.days.size + 1, ((ih - e.hourColH - 30.dp) / e.rowStep).toInt()) else 0
            Row(mod) {
                Column(Modifier.width(lw).fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
                    CityLine(e, wx, true)
                    // r15 §2: the number from the height (0.28 h cap ≈ 40 % font), so the icon and ring fit beside it
                    TempRow(e, wx, minOf(ih - head, lw * 0.75f, e.h * 0.28f), lw, tc)
                    HiLo(e, wx, lw)
                }
                Spacer(Modifier.width(p))
                // r15 §2: hours on top, the days spread down to the bottom
                Column(
                    Modifier.weight(1f).fillMaxHeight(),
                    verticalArrangement = if (days > 0) Arrangement.Top else Arrangement.Center,
                ) {
                    if (n > 0) HourRow(e, hours.take(n))
                    if (days > 0) {
                        Spacer(Modifier.height(LG * 2))
                        DayRows(e, wx, days, Modifier.weight(1f), Arrangement.SpaceEvenly)
                    }
                }
            }
        }
        // square / tall: hours row + day rows as they fit, the leftover goes to the number (mockup weather v3); what the
        // capped number cannot take (tall slots) is spread evenly over every gap instead of pooling under the number
        WeatherShape.STACK -> {
            val tMax = min(180.dp, iw * 0.8f)
            var rest = ih - head
            var t = min(tMax, rest * 0.55f)
            rest -= t
            val n = minOf(hours.size, (iw / 44.dp).toInt())
            val row = n >= 3 && rest >= e.hourColH + 12.dp
            if (row) rest -= e.hourColH + 12.dp
            val days = ((rest - 10.dp) / e.rowStep).toInt().coerceIn(0, minOf(6, wx.days.size + 1))
            rest -= e.rowStep * days
            val grow = t + rest - 4.dp
            t = min(tMax, grow)
            val gaps = (if (row && days > 0) 2 else 1) + (days - 1).coerceAtLeast(0)
            val g = (grow - t) / gaps
            Column(mod, verticalArrangement = Arrangement.SpaceBetween) {
                now(t, iw, true)
                Column(verticalArrangement = Arrangement.spacedBy(12.dp + g)) {
                    if (row) HourRow(e, hours.take(n))
                    if (days > 0) DayRows(e, wx, days, arrangement = Arrangement.spacedBy(9.dp + g))
                }
            }
        }
    }
}

/** "서울 · 대체로 흐림" (stale data says "HH:MM 기준" in [StaleFrame]), city bold, the rest in the secondary ink. */
@Composable
private fun CityLine(e: Env, wx: WeatherInfo, sky: Boolean) {
    val rest = if (sky) " · ${stringResource(wx.condition.label)}" else ""
    val text = buildAnnotatedString {
        append(wx.city)
        withStyle(SpanStyle(color = e.readInk2, fontWeight = FontWeight.Medium)) { append(rest) }
    }
    Txt(text, e.meta, e.ink.ink, weight = 700)
}

/**
 * The temperature as big as [cap] (and [maxW]) allow, the sky glyph top-right of it. The degree is a drawn ring at the
 * cap top: digit fonts draw "°" anywhere from a dot to a cap-high "o".
 */
@Composable
private fun TempRow(e: Env, wx: WeatherInfo, capH: Dp, maxW: Dp, color: Color) {
    val cap = min(capH, maxW * 0.8f) // tall narrow slots: the glyph + ring alone would take the whole width
    val ico = cap * 0.4f
    val deg = cap * 0.28f
    Layout({
        Hero(e, AnnotatedString("${wx.tempC}"), cap, color, maxW - ico - deg - cap * 0.16f)
        Canvas(Modifier.fillMaxSize()) { val sw = size.minDimension * 0.17f; drawCircle(color, (size.minDimension - sw) / 2, style = Stroke(sw)) }
        WxIcon(e, weatherIc(wx.condition), Modifier.size(ico))
    }) { ms, _ ->
        // the ring is a superscript "°" of the digits as drawn (Hero shrinks to its width): 0.28 of their cap, top-aligned
        val hero = ms[0].measure(Constraints())
        val d = (hero.height * 0.28f).roundToInt().coerceAtLeast(1)
        val gap = (hero.height * 0.08f).roundToInt() // italic digits lean past their advance
        val ring = ms[1].measure(Constraints.fixed(d, d))
        val icon = ms[2].measure(Constraints())
        val ix = hero.width + gap + d + (cap * 0.08f).roundToPx()
        layout(ix + icon.width, maxOf(hero.height, icon.height)) {
            hero.place(0, 0); ring.place(hero.width + gap, 0); icon.place(ix, 0)
        }
    }
}

/** Next hours as columns: "22시" / glyph / "6°". */
@Composable
private fun HourRow(e: Env, hours: List<HourTemp>) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        hours.forEach { hr ->
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Txt(stringResource(R.string.card_hour_label, hr.hour), e.meta, e.readInk2, weight = 500, num = true)
                WxIcon(e, weatherIc(hr.condition), Modifier.size(e.read * 1.6f))
                Txt(temp(hr.tempC), e.read, e.ink.ink, weight = 700, family = e.num, cap = e.numCap, tnum = true)
            }
        }
    }
}

/** Next hours as rows: "22시 ☁ 6°" (narrow tall slots). */
@Composable
private fun HourList(e: Env, hours: List<HourTemp>) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        hours.forEach { hr ->
            Row(Modifier.fillMaxWidth().height(e.read * 1.4f), verticalAlignment = Alignment.CenterVertically) {
                Txt(stringResource(R.string.card_hour_label, hr.hour), e.meta, e.readInk2, Modifier.weight(1f), weight = 500, num = true)
                WxIcon(e, weatherIc(hr.condition), Modifier.size(e.read * 1.3f))
                Txt(temp(hr.tempC), e.read, e.ink.ink, Modifier.width(e.read * 2.2f), weight = 700, family = e.num, cap = e.numCap, tnum = true, align = TextAlign.End)
            }
        }
    }
}

/** Today + the next days: "화 ☀ 0° ━━━ 9°", the range bar placed on the shared low–high scale. */
@Composable
private fun DayRows(e: Env, wx: WeatherInfo, n: Int, modifier: Modifier = Modifier, arrangement: Arrangement.Vertical = Arrangement.spacedBy(9.dp)) {
    val days = (listOf(DayTemp(e.today, wx.highC, wx.lowC, wx.condition)) + wx.days).take(n)
    val lo = days.minOf { it.lowC }
    val span = (days.maxOf { it.highC } - lo).coerceAtLeast(1).toFloat()
    val track = e.ink.ink3
    val fill = if (e.t.tokens.monoIcons) Brush.horizontalGradient(listOf(e.ink.ink2, e.ink.ink)) else Brush.horizontalGradient(listOf(e.ink.blue, e.ink.sun))
    val numW = e.read * 2.4f
    Column(modifier, verticalArrangement = arrangement) {
        days.forEach { d ->
            Row(Modifier.fillMaxWidth().height(e.read * 1.4f), verticalAlignment = Alignment.CenterVertically) {
                Txt(if (d.date == e.today && androidx.compose.ui.res.booleanResource(R.bool.card_wx_today_word)) stringResource(R.string.card_today) else LocalContext.current.dowShort(d.date), e.read, e.ink.ink, Modifier.width(e.read * 2.6f), weight = 600)
                WxIcon(e, weatherIc(d.condition), Modifier.size(e.read * 1.3f))
                Txt("${d.lowC}°", e.read, e.readInk2, Modifier.width(numW), weight = 500, num = true, align = TextAlign.End)
                Spacer(Modifier.width(8.dp))
                Canvas(Modifier.weight(1f).height(4.dp)) {
                    val r = CornerRadius(size.height / 2)
                    drawRoundRect(track, cornerRadius = r)
                    val a = (d.lowC - lo) / span * size.width
                    val b = (d.highC - lo) / span * size.width
                    drawRoundRect(fill, Offset(a, 0f), Size((b - a).coerceAtLeast(size.height), size.height), cornerRadius = r)
                }
                Spacer(Modifier.width(8.dp))
                Txt("${d.highC}°", e.read, e.ink.ink, Modifier.width(numW), weight = 600, num = true)
            }
        }
    }
}

/** Weather label = city then arrow in every state (review X6), bold `ink` like iPhone's "Holland ➤" (review B3). */
@Composable
private fun WeatherLabel(e: Env, city: String) = LabelRow(e, Ic.ARROW, city, color = e.ink.ink, iconEnd = true, weight = 700)

/**
 * Calendar card (spec §1, mockup "달력" v3): the day number fills its block; small slots list the coming events
 * (`state.upcoming`), big ones draw the month. Without calendar permission the events area asks for it (tap = settings).
 */
@Composable
private fun CalendarCard(e: Env, state: StandbyState, actions: StandbyActions) {
    val p = e.p7
    val iw = e.w - p * 2
    val ih = e.h - p * 2
    val denied = state.agenda == null
    val events = if (denied) emptyList() else state.upcoming
    val mod = Modifier.fillMaxSize().padding(p).tap(if (denied) ({ actions.openSettings("calendar") }) else null)
    val tiny = @Composable {
        Column(mod, verticalArrangement = Arrangement.SpaceBetween) {
            CalHead(e, e.meta)
            Hero(e, AnnotatedString("${e.today.dayOfMonth}"), ih - e.metaCap - LG, e.ink.ink, iw)
        }
    }
    when (calendarShape(e.w.value, e.h.value)) {
        CalendarShape.TINY -> tiny()
        // big day left, this week + the next 1–2 events right
        CalendarShape.SHORT_WIDE -> {
            val cap = ih - e.metaCap - LG
            val lw = min(iw * 0.35f, cap * 1.6f)
            if (iw - lw - p < 18.dp * 7) return tiny()
            Row(mod) {
                Column(Modifier.width(lw).fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
                    CalHead(e, e.meta)
                    Hero(e, AnnotatedString("${e.today.dayOfMonth}"), cap, e.ink.ink, lw)
                }
                Spacer(Modifier.width(p))
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    val n = if (ih >= 170.dp) 2 else 1
                    DayGrid(e, e.today.minusDays(kr.dot.sb.data.Region.column(e.today.dayOfWeek, kr.dot.sb.data.rememberWeekStart()).toLong()), 1, events, Modifier.fillMaxWidth().weight(1f))
                    Spacer(Modifier.height(LG))
                    EventList(e, events, n, denied)
                }
            }
        }
        CalendarShape.NARROW -> Column(mod) { DayAndEvents(e, iw, ih, events, denied, e.meta, 5) }
        // big day + events left, the month right
        CalendarShape.WIDE_MONTH -> {
            val cell = (ih - e.head * 1.6f) / 6.2f
            val gw = min(cell * 7 * 1.3f, e.w * 0.6f)
            Row(mod) {
                Column(Modifier.weight(1f).fillMaxHeight()) { DayAndEvents(e, e.w - gw - p * 3, ih, events, denied, e.head, 4) }
                Spacer(Modifier.width(p))
                MonthGrid(e, events, Modifier.width(gw).fillMaxHeight())
            }
        }
        // the month, then "다가오는 날" in what is left
        CalendarShape.MONTH -> {
            val headH = e.head * e.cap
            val cell = min(iw / 7 / 1.1f, (ih - headH - 40.dp) / 6.4f)
            val left = ih - headH - LG * 2 - cell * 6.4f - e.metaCap - 10.dp
            val n = if (events.isEmpty() && !denied) 0 else ((left - 10.dp) / e.evStep).toInt().coerceIn(0, 5)
            Column(mod) {
                val text = buildAnnotatedString {
                    withStyle(SpanStyle(color = e.ink.accText)) { append(LocalContext.current.dateMonth(e.today)) }
                    withStyle(SpanStyle(color = e.readInk2)) { append(" ${e.today.year}") }
                }
                Txt(text, e.head, e.ink.ink, weight = 700)
                Spacer(Modifier.height(LG * 2))
                MonthGrid(e, events, Modifier.fillMaxWidth().weight(1f))
                if (n > 0) {
                    Spacer(Modifier.height(LG * 2))
                    Txt(stringResource(R.string.card_events), e.meta, e.readInk2, weight = 600)
                    Spacer(Modifier.height(10.dp))
                    EventList(e, events, n, denied)
                }
            }
        }
    }
}

/** "월요일 11월": weekday in the text accent, month in the secondary ink. */
@Composable
private fun CalHead(e: Env, size: Dp) {
    val ctx = LocalContext.current
    val text = buildAnnotatedString {
        withStyle(SpanStyle(color = e.ink.accText)) { append(ctx.dowLong(e.today)) }
        withStyle(SpanStyle(color = e.readInk2)) { append(" " + ctx.dateMonth(e.today)) }
    }
    Txt(text, size, e.ink.ink, weight = 700)
}

/** Head, the big day, then up to [max] coming events under it; whatever the events leave goes to the day. */
@Composable
private fun ColumnScope.DayAndEvents(e: Env, w: Dp, h: Dp, events: List<AgendaItem>, denied: Boolean, headSize: Dp, max: Int) {
    val headH = headSize * e.cap + LG
    val fit = ((h - headH - h * 0.3f - 20.dp) / e.evStep).toInt().coerceIn(1, max)
    val n = minOf(fit, events.size.coerceAtLeast(1))
    val cap = h - headH - 20.dp - e.evStep * n
    CalHead(e, headSize)
    Spacer(Modifier.height(LG))
    Hero(e, AnnotatedString("${e.today.dayOfMonth}"), cap, e.ink.ink, w)
    Spacer(Modifier.weight(1f))
    EventList(e, events, n, denied)
}

/**
 * Events: colour bar (the calendar's colour, contrast-floored) + title over the date line. Today's come first: still to
 * come = "오늘 22:30" in the accent, already over = grey "끝남 · 08:00" with the time struck (option E, 2026-11-23).
 */
@Composable
private fun EventList(e: Env, events: List<AgendaItem>, n: Int, denied: Boolean) {
    val ctx = LocalContext.current
    if (denied || events.isEmpty()) {
        Txt(stringResource(if (denied) R.string.card_agenda_tap_allow else R.string.card_events_none), e.meta, e.readInk2, weight = 500)
        return
    }
    val isToday = { ev: AgendaItem -> (ev.date ?: e.today) == e.today }
    val ordered = events.filter { isToday(it) && !it.done } + events.filter { isToday(it) && it.done } + events.filterNot(isToday)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ordered.take(n).forEach { ev ->
            when {
                !isToday(ev) -> EventRow(e, ev, whenKo(ctx, e, ev))
                ev.done -> ctx.getString(R.string.card_ev_done).let { w -> EventRow(e, ev, "$w · ${ev.start}", strikeFrom = "$w · ".length) }
                else -> EventRow(e, ev, ctx.getString(R.string.card_today_at, ev.start), e.ink.accText, 700)
            }
        }
    }
}

/** One event: colour bar + title over [time] (secondary ink by default); [strikeFrom] >= 0 strikes the time from there. */
@Composable
private fun EventRow(e: Env, ev: AgendaItem, time: String, timeInk: Color = e.readInk2, timeWeight: Int = 500, strikeFrom: Int = -1) = Row {
    Box(Modifier.width(4.dp).height(e.evH).clip(RoundedCornerShape(50)).background(eventInk(e, ev.color)))
    Spacer(Modifier.width(8.dp))
    Column {
        Txt(ev.title, e.read, e.ink.ink, weight = 600)
        Spacer(Modifier.height(8.dp))
        if (strikeFrom < 0) Txt(time, e.meta, timeInk, weight = timeWeight, num = true)
        else Txt(buildAnnotatedString {
            append(numSpans(time, LocalTheme.current.numerals, timeWeight))
            addStyle(SpanStyle(textDecoration = TextDecoration.LineThrough), strikeFrom, time.length)
        }, e.meta, timeInk, weight = timeWeight)
    }
}

/**
 * The calendar's own event colour, its lightness stepped until it reaches 3:1 on the page and plate (pastels darken on
 * light themes instead of falling back to ink); night maps it to the candle like every role. plan-r15 D4: only the
 * night map, not [Ink.safe]: a gradient page stop (하늘, 라디오) turned every bar into plain ink.
 */
private fun eventInk(e: Env, argb: Long): Color {
    val light = e.t.tokens.light && e.ink.night < 0.5f
    return lerp(Contrast.fit(Color(argb), listOf(e.ink.bg, e.ink.plate.compositeOver(e.ink.bg)), light), Ink.NIGHT_DIM, e.ink.night)
}

private fun whenKo(ctx: android.content.Context, e: Env, ev: AgendaItem): String {
    val d = ev.date ?: e.today
    if (d == e.today) return ctx.getString(R.string.card_today_at, ev.start)
    // inside a week the weekday is enough ("화 08:00"): shorter rows read on narrow phones
    if (java.time.temporal.ChronoUnit.DAYS.between(e.today, d) < 7) return "${ctx.dowShort(d)} ${ev.start}"
    return "${d.monthValue}/${d.dayOfMonth} (${ctx.dowShort(d)})" + if (ev.start != ctx.getString(R.string.sys_all_day)) " ${ev.start}" else ""
}

/** This month, from the region's first weekday, inside its own box. */
@Composable
private fun MonthGrid(e: Env, events: List<AgendaItem>, modifier: Modifier) {
    val first = e.today.withDayOfMonth(1)
    val lead = kr.dot.sb.data.Region.column(first.dayOfWeek, kr.dot.sb.data.rememberWeekStart())
    DayGrid(e, first.minusDays(lead.toLong()), (lead + e.today.lengthOfMonth() + 6) / 7, events, modifier, month = e.today.monthValue)
}

/** Ink or page colour, whichever reads better on an accent disc. */
private val Env.onAcc: Color get() = ink.onAcc

/**
 * [weeks] rows of days from [start] (the week's first day) under a weekday header: today on an accent disc, Sundays in the red
 * role, a dot in the event colour under days with events. [month] blanks days outside it. Numbers fit the cell.
 */
@Composable
private fun DayGrid(e: Env, start: LocalDate, weeks: Int, events: List<AgendaItem>, modifier: Modifier, month: Int? = null) {
    val names = kr.dot.sb.data.Region.weekNames(LocalContext.current.resources.getStringArray(R.array.card_dow_narrow), start.dayOfWeek)
    val sunCol = kr.dot.sb.data.Region.column(java.time.DayOfWeek.SUNDAY, start.dayOfWeek)
    val dots = remember(events, e.ink) { events.filter { it.date != null }.groupBy { it.date!! }.mapValues { eventInk(e, it.value.first().color) } }
    val onAcc = e.onAcc
    BoxWithConstraints(modifier) {
        // rows never taller than wide (a one-week strip stays compact); the grid sits centred in its box
        val rowH = min(maxHeight / (weeks + 0.8f), maxWidth / 7 * 1.15f)
        val d = min(rowH, maxWidth / 7) * 0.86f
        val fs = (d * 0.5f).coerceIn(11.dp, 20.dp)
        Column(Modifier.fillMaxWidth().align(Alignment.Center)) {
            Row(Modifier.fillMaxWidth().height(rowH * 0.8f), verticalAlignment = Alignment.CenterVertically) {
                names.forEachIndexed { i, s ->
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        Txt(s, fs * 0.85f, if (i == sunCol) e.ink.weekday else e.readInk2, weight = 600) // weekday header = a label
                    }
                }
            }
            for (wk in 0 until weeks) Row(Modifier.fillMaxWidth().height(rowH)) {
                for (dw in 0 until 7) {
                    val day = start.plusDays((wk * 7 + dw).toLong())
                    Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                        if (month != null && day.monthValue != month) return@Box
                        val today = day == e.today
                        if (today) Box(Modifier.size(d).clip(CircleShape).background(e.ink.acc))
                        Txt(
                            "${day.dayOfMonth}", fs, if (today) onAcc else if (dw == sunCol) e.ink.weekday else e.ink.ink,
                            weight = if (today) 700 else 500, family = e.num, cap = e.numCap, tnum = true,
                        )
                        val dot = dots[day]
                        if (dot != null) {
                            val ds = max(4.dp, d * 0.1f)
                            // today: just under the accent disc, in the accent
                            Box(Modifier.offset(y = if (today) d * 0.5f + ds * 0.6f else d * 0.36f).size(ds).clip(CircleShape).background(if (today) e.ink.acc else dot))
                        }
                    }
                }
            }
        }
    }
}

/**
 * Memories (spec §1): the photo fills the slot; "3년 전 오늘" over place · date along the bottom on a scrim, white in
 * every theme (candle ink at night). The mockup's "1 / 12" needs a photo count the state does not carry (one photo).
 */
@Composable
private fun MemoriesCard(e: Env, state: StandbyState, actions: StandbyActions) {
    val p = state.memory
    val ctx = LocalContext.current
    if (p == null) {
        val hint = state.photoHint
        if (hint != null) {
            EmptyCard(e, Ic.PHOTO, hint, stringResource(R.string.card_tap_to_pick)) { actions.openSettings("photos") }
        } else {
            EmptyCard(e, Ic.PHOTO, stringResource(R.string.card_memories), stringResource(R.string.card_mem_none), null)
        }
        return
    }
    val fg = overPicture(e)
    val pad = (e.short * 0.06f).coerceIn(10.dp, 22.dp)
    val cw = e.w - pad * 2
    Box(Modifier.fillMaxSize().clip(RoundedCornerShape(e.plateRadius))) {
        Image(p.image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, colorFilter = nightFilter(e.ink.night))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.5f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.6f)))) // scrim
        Column(Modifier.align(Alignment.BottomStart).padding(pad)) {
            val label = when (p.memoryKind) {
                kr.dot.sb.data.MemoryKind.TODAY -> ctx.resources.getQuantityString(R.plurals.card_mem_today, p.yearsAgo ?: 0, p.yearsAgo ?: 0)
                kr.dot.sb.data.MemoryKind.NEAR -> ctx.resources.getQuantityString(R.plurals.card_mem_near, p.yearsAgo ?: 0, p.yearsAgo ?: 0)
                kr.dot.sb.data.MemoryKind.ANY -> p.date
            }
            Txt(label, e.head, fg, weight = 700, maxW = cw, num = true)
            if (e.short >= 150.dp) {
                Spacer(Modifier.height(8.dp))
                // one line; the short date ("설악산 · 2023.11.9") when the long one does not fit
                val size = if (e.short >= 200.dp) e.read else e.meta
                // ANY already shows the date as its title
                val dated = p.memoryKind != kr.dot.sb.data.MemoryKind.ANY
                val long = listOf(p.place, if (dated) p.date else "").filter { it.isNotBlank() }.joinToString(" · ")
                val digits = Regex("\\d+").findAll(p.date).map { it.value }.toList()
                val short = if (dated && digits.size == 3) listOf(p.place, digits.joinToString(".")).filter { it.isNotBlank() }.joinToString(" · ") else long
                Txt(if (fitsOneLine(long, size, 500, cw)) long else short, size, fg.copy(alpha = 0.8f), weight = 500, tnum = true, maxW = cw)
            }
        }
    }
}
