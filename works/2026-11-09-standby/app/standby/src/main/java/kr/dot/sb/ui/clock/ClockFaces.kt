package kr.dot.sb.ui.clock

/*
 * Public API of the clock area (OWNER: clock agent).
 *
 *   @Composable fun ClockFace(face: FaceId, style: ClockStyle, state: StandbyState, modifier: Modifier = Modifier,
 *                             inSlot: Boolean = false, hero: Boolean = true, analog: AnalogStyle = ROUND)
 *       A whole face filling [modifier]'s box: full screen, or fitted into a board slot when [inSlot] (no side column,
 *       date row below in slot label size, no background except Solar's rounded plate; XS slot = digits only).
 *       [analog] = `AppConfig.analogStyle` (full screen only; a slot always gets the round dial).
 *       [bleed] (slot, [ownBg] faces): the face lays out in [modifier]'s box but paints its background this far beyond
 *       it on every side, square-cornered; the caller clips it (a clock card: to the card shape).
 *       [hero] = false: a second clock on a board (design-system §5.1) — digits in white `ink`, no effects.
 *       [photo] (PHOTOS_TIME only): draw a photo of `state.photos` behind the time ([PhotoBackdrop]); null = the
 *       caller draws the photos (the photos page).
 *       PHOTOS_TIME is given the whole photo screen and places the time itself (right edge 92 % W, cap-top 10 % H,
 *       cap 15 % H, autosized inside x 72-92 %, y 10-28 %).
 *       Night = state.night (candle night). displayOff = draws nothing and stops the analog ticker.
 *       Hero size depends only on the hour-digit count (§2.3.1): it changes at 9:59→10:00 and 12:59→1:00 with a
 *       400 ms crossfade, never per minute.
 *
 *   @Composable fun StyledTime(text: String, style: ClockStyle, ink: Ink, modifier: Modifier = Modifier,
 *                              color: Color = Color(style.color), effects: Boolean = true, widest: String? = null,
 *                              align: Alignment.Horizontal = Alignment.CenterHorizontally)
 *       Any digits ("9:41", "18:24", "D-10") in the user's clock font/weight/width/numerals, autosized to fit the box
 *       (width and height) and drawn centred vertically on the digit ink. [ink] gives the night mapping; [color] the
 *       day colour (accent for a hero, ink.ink day colour for white text). [effects] = false for non-hero cards
 *       (design-system §5.1: effects stay on the hero). [widest] = the string to size against so the size never
 *       changes per minute; null = every digit position takes the widest digit. Tabular digits (board numerals).
 *
 * Lightness: faces recompose only when their minute-level inputs change; layout is cached per size/style in
 * drawWithCache. Per-frame work happens only in the twice-a-day size crossfade (400 ms) and
 * the analog second hand (1 Hz, its own layer).
 */

import kr.dot.sb.ui.cards.dateDowMd
import kr.dot.sb.ui.cards.dateMdDow
import kr.dot.sb.ui.cards.dateMonth
import kr.dot.sb.ui.cards.dateMd
import kr.dot.sb.ui.cards.dowLong
import kr.dot.sb.ui.cards.dowShort
import kr.dot.sb.R
import androidx.compose.ui.res.stringResource
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kr.dot.sb.model.AnalogStyle
import kr.dot.sb.model.City
import kr.dot.sb.model.ClockStyle
import kr.dot.sb.model.Background
import kr.dot.sb.model.Effect
import kr.dot.sb.model.FaceId
import kr.dot.sb.ui.state.StandbyState
import kr.dot.sb.ui.theme.Ink
import kr.dot.sb.ui.theme.LocalTheme
import kr.dot.sb.ui.theme.Motion
import java.time.LocalDateTime
import java.time.ZoneId

/** Full-screen face, or the same face fitted into a board slot when [inSlot]. */
@Composable
fun ClockFace(
    face: FaceId, style: ClockStyle, state: StandbyState, modifier: Modifier = Modifier, inSlot: Boolean = false, hero: Boolean = true,
    analog: AnalogStyle = AnalogStyle.ROUND, bleed: Dp = 0.dp,
    photo: PhotoBack? = PhotoBack(),
) {
    if (state.displayOff) { Box(modifier); return }
    val ctx0 = androidx.compose.ui.platform.LocalContext.current
    val data = FaceData.of(state, ctx0)
    val next = remember(face, state.agenda, state.upcoming, data.now) { if (face == FaceId.DAY_BAR) nextEvent(state, ctx0) else null }
    // §5.1: a second clock draws its numerals in ink (white by day) without effects; Analog keeps its own colours.
    val st = if (hero || face == FaceId.ANALOG) style else style.copy(color = 0xFFFFFFFF, effect = Effect.SOLID)
    val th = LocalTheme.current
    // D4: a clock with its own background checks bypassing colours against it, not the page
    val own = when (st.background) {
        Background.BLACK -> null
        Background.COLOR -> listOf(Color(st.bgColor))
        Background.GRADIENT -> listOf(Color(st.bgColor), Color(st.bgColor2))
    }
    val ink = remember(state.night, st, th) { Ink.of(state.night, Color(st.color), th, own) }
    val m = modifier.semantics { contentDescription = "${data.ampm} ${data.h}:${data.m}" }
    val body: @Composable (FaceData, Modifier) -> Unit = { d, mod ->
        when (face) {
            // FLOAT: legacy id of r13 and older, drawn as DIGITAL (plan-r14 A1)
            FaceId.DIGITAL, FaceId.FLOAT -> DigitalFace(st, d, ink, inSlot, mod)
            FaceId.FLIP -> FlipFace(st, d, ink, inSlot, mod)
            FaceId.LED -> SevenSegmentFace(st, d, ink, inSlot, false, mod)
            FaceId.LCD -> SevenSegmentFace(st, d, ink, inSlot, true, mod)
            FaceId.DOT_MATRIX -> DotMatrixFace(st, d, ink, inSlot, mod)
            FaceId.WALL -> WallFace(st, d, ink, inSlot, mod)
            FaceId.CALENDAR -> CalendarFace(st, d, ink, inSlot, mod)
            FaceId.HANGUL -> HangulFace(st, d, ink, inSlot, mod)
            FaceId.THIN -> ThinFace(st, d, ink, inSlot, mod)
            FaceId.SPLIT -> SplitFace(st, d, ink, inSlot, mod)
            FaceId.COLOR_BLOCK -> ColorBlockFace(st, d, ink, inSlot, mod, bleed)
            FaceId.STICKER -> StickerFace(st, d, ink, inSlot, mod, bleed)
            FaceId.BALLS -> BallsFace(st, d, ink, inSlot, mod)
            FaceId.DAY_BAR -> DayBarFace(st, d, ink, inSlot, state.weather, state.nextAlarm, next, mod)
            FaceId.RIM -> RimFace(st, d, ink, inSlot, mod)
            FaceId.RELIEF -> ReliefFace(st, d, ink, inSlot, mod, bleed)
            FaceId.RELIEF_SQUARE -> ReliefSquareFace(st, d, ink, inSlot, mod, bleed)
            FaceId.RELIEF_DIGITAL -> ReliefDigitalFace(st, d, ink, inSlot, mod, bleed)
            FaceId.BIG_ANALOG -> BigAnalogFace(st, d, ink, inSlot, mod, bleed)
            FaceId.FADE -> FadeFace(st, d, ink, inSlot, mod, bleed)
            FaceId.GLASS_PHOTO -> GlassPhotoFace(st, d, ink, inSlot, state, photo ?: PhotoBack(), mod, bleed)
            FaceId.MODULAR -> ModularFace(st, d, ink, inSlot, state.weather, mod, bleed)
            FaceId.DESK -> DeskFace(st, d, ink, inSlot, mod)
            FaceId.SOLAR -> SolarFace(st, d, ink, inSlot, mod, bleed)
            FaceId.ANALOG -> AnalogFace(st, d, ink, inSlot, mod, analog)
            FaceId.WORLD -> WorldFace(st, d, ink, inSlot, mod)
            FaceId.PHOTOS_TIME -> if (photo == null) PhotosTime(st, d, ink, mod) else Box(mod) {
                PhotoBackdrop(state, photo, ink)
                PhotosTime(st, d, ink, Modifier.fillMaxSize())
            }
        }
    }
    // Analog and World never change size with the hour; the others crossfade only when the hour-digit class changes.
    if (face == FaceId.ANALOG || face == FaceId.WALL || face == FaceId.WORLD || face == FaceId.DAY_BAR || face == FaceId.RIM || face in Relief.FACES || face in Home.FACES || face == FaceId.GLASS_PHOTO) body(data, m)
    else {
        // Crossfade only when the hour-digit class changes (twice a day); every other minute is a plain recomposition.
        val cls = data.h.length
        val last = remember { arrayOfNulls<FaceData>(1) }
        val from = remember(cls) { last[0]?.takeIf { it.h.length != cls } }
        last[0] = data
        val fade = remember(cls) { Animatable(if (from == null) 1f else 0f) }
        LaunchedEffect(cls) { fade.animateTo(1f, tween(Motion.FLOAT_ROLL_MS)) }
        Box(m) {
            if (from != null && fade.value < 1f) body(from, Modifier.graphicsLayer { alpha = 1f - fade.value })
            body(data, Modifier.graphicsLayer { alpha = fade.value })
        }
    }
}

/** Minute-level inputs of the faces, so a face skips recomposition when unrelated state (media position…) changes. */
@Immutable
internal data class FaceData(
    val now: LocalDateTime,
    val h: String,
    val m: String,
    val use24h: Boolean,
    /** "오전" / "오후" (World only shows it). */
    val ampm: String,
    /** "월" / "Mon" */
    val weekday: String,
    /** "월요일" / "Monday" */
    val weekdayLong: String,
    /** "11월 5일" / "Nov 5" */
    val dateMd: String,
    /** "11월" / "Nov" */
    val monthText: String,
    /** "11월 5일 목요일" / "Nov 5, Thursday" */
    val dateLong: String,
    /** "월요일 11월 5일" / "Monday, Nov 5" */
    val dateDowMd: String,
    /** Words around the faces ("오전" / "AM", "알람" / "Alarm" …), resolved once per minute with the rest. */
    val amWord: String,
    val pmWord: String,
    val alarmWord: String,
    val noneWord: String,
    val weatherWord: String,
    val musicWord: String,
    val nothingPlayingWord: String,
    val sunriseWord: String,
    val sunsetWord: String,
    /** "하루의 37%" / "37% of the day". */
    val dayPct: String,
    /** "다음 알람 · 내일" / "Next alarm · Tomorrow"; null without an alarm. */
    val nextAlarmLabel: String?,
    /** "알람 6:30" / "Alarm 6:30"; null without an alarm. */
    val alarmShortLabel: String?,
    /** "11월 5일 월" / "Nov 5, Mon" */
    val dateShort: String,
    val day: Int,
    val month: Int,
    /** The "9일 (월)" / "Mon 9" of an info line, cut into runs; the odd ones are the weekday (accent). */
    val dayRuns: List<String>,
    val temp: String?,
    /** "서울 7°": a bare number does not say where. */
    val tempPlace: String?,
    /** Weather condition (theme C pills draw its glyph). */
    val cond: kr.dot.sb.ui.state.WeatherCondition? = null,
    val weatherLine: String?,
    val city: String?,
    /** Next alarm time "6:30" / "06:30" and its day word "오늘" / "내일" / "11월 12일" (Desk's full form). */
    val alarm: String?,
    val alarmDay: String?,
    val alarmAmPm: String?,
    /** Compact alarm (review X2), drawn after the alarm glyph: 12 h "6:30" (no 오전/오후), 24 h "H:mm". */
    val alarmShort: String?,
    val mediaApp: String?,
    val mediaLine: String?,
    /** World: the city chosen in settings and the time there. */
    val worldCity: City,
    val worldTime: String,
    val worldAmPm: String,
) {
    companion object {
        fun of(s: StandbyState, ctx: android.content.Context): FaceData {
            val (h, m) = timeParts(s.now, s.use24h)
            val a = s.nextAlarm
            val wt = s.worldZoneId?.let { z ->
                runCatching { s.now.atZone(ZoneId.systemDefault()).withZoneSameInstant(ZoneId.of(z)).toLocalDateTime() }.getOrNull()
            } ?: s.now
            return FaceData(
                now = s.now.withSecond(0).withNano(0),
                h = h, m = m, use24h = s.use24h,
                ampm = ctx.getString(if (s.now.hour < 12) R.string.card_am else R.string.card_pm),
                weekday = ctx.dowShort(s.now.toLocalDate()),
                weekdayLong = ctx.dowLong(s.now.toLocalDate()),
                dateMd = ctx.dateMd(s.now.toLocalDate()),
                monthText = ctx.dateMonth(s.now.toLocalDate()),
                dateLong = ctx.dateMdDow(s.now.toLocalDate()),
                dateDowMd = ctx.dateDowMd(s.now.toLocalDate()),
                amWord = ctx.getString(R.string.card_am), pmWord = ctx.getString(R.string.card_pm),
                alarmWord = ctx.getString(R.string.card_alarm_word), noneWord = ctx.getString(R.string.card_none_word),
                weatherWord = ctx.getString(R.string.card_weather_word), musicWord = ctx.getString(R.string.card_music_word),
                nothingPlayingWord = ctx.getString(R.string.card_nothing_playing),
                sunriseWord = ctx.getString(R.string.card_sunrise), sunsetWord = ctx.getString(R.string.card_sunset),
                dayPct = ctx.getString(R.string.card_day_pct, (barPosition(s.now.toLocalTime().withSecond(0).withNano(0)) * 100).toInt()),
                nextAlarmLabel = a?.let { al ->
                    val d = al.toLocalDate(); val today = s.now.toLocalDate()
                    ctx.getString(R.string.card_next_alarm_day, when (d) { today -> ctx.getString(R.string.card_today); today.plusDays(1) -> ctx.getString(R.string.card_tomorrow); else -> ctx.dateMd(d) })
                },
                alarmShortLabel = a?.let { ctx.getString(R.string.card_alarm_short, if (s.use24h) "${it.hour}:${timeParts(it, true).second}" else timeParts(it, false).let { (ah, am) -> "$ah:$am" }) },
                dateShort = ctx.dateMdDow(s.now.toLocalDate(), ctx.dowShort(s.now.toLocalDate())),
                day = s.now.dayOfMonth, month = s.now.monthValue,
                dayRuns = ctx.getString(R.string.card_info_day, s.now.dayOfMonth, ctx.dowShort(s.now.toLocalDate())).split('|'),
                temp = s.weather?.let { "${it.tempC}°" },
                tempPlace = s.weather?.let { "${it.city} ${it.tempC}°".trim() },
                cond = s.weather?.condition,
                weatherLine = s.weather?.let { "${it.tempC}° ${ctx.getString(it.condition.label)}" },
                city = s.weather?.city,
                alarm = a?.let { timeParts(it, s.use24h).let { (ah, am) -> "$ah:$am" } },
                alarmDay = a?.let {
                    val d = it.toLocalDate(); val today = s.now.toLocalDate()
                    when (d) { today -> ctx.getString(R.string.card_today); today.plusDays(1) -> ctx.getString(R.string.card_tomorrow); else -> ctx.dateMd(d) }
                },
                alarmAmPm = a?.let { if (s.use24h) "" else ctx.getString(if (it.hour < 12) R.string.card_am else R.string.card_pm) + " " },
                alarmShort = a?.let { if (s.use24h) "${it.hour}:${timeParts(it, true).second}" else timeParts(it, false).let { (ah, am) -> "$ah:$am" } },
                mediaApp = s.media?.appLabel,
                mediaLine = s.media?.let { if (it.artist.isBlank()) it.title else "${it.title} · ${it.artist}" },
                worldCity = s.worldCity,
                worldTime = timeParts(wt, s.use24h).let { (wh, wm) -> "$wh:$wm" },
                worldAmPm = ctx.getString(if (wt.hour < 12) R.string.card_am else R.string.card_pm),
            )
        }
    }
}

/** A time (or any digits) in the user's clock style, autosized to the box. See the file header. */
@Composable
fun StyledTime(
    text: String,
    style: ClockStyle,
    ink: Ink,
    modifier: Modifier = Modifier,
    color: Color = Color(style.color),
    effects: Boolean = true,
    widest: String? = null,
    align: Alignment.Horizontal = Alignment.CenterHorizontally,
    /** Glow strength for [Effect.GLOW] (the theme's ThemeTokens.digitGlow). */
    glow: Float = 1f,
) = StyledTimeImpl(text, style, ink, modifier, color, effects, widest, align, glow)
