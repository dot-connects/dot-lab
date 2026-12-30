package kr.dot.sb.ui.state

import androidx.annotation.StringRes
import kr.dot.sb.R
import java.time.LocalDate
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.ImageBitmap
import kr.dot.sb.model.City
import kr.dot.sb.model.SleepSound
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * Everything the StandBy screens show, as plain values. The platform layer ([kr.dot.sb.platform]) produces it;
 * screenshot tests build it by hand. Time is minute-resolution on purpose: only the analog second hand ticks
 * per second, and it does that inside its own composable while visible (keep the app light).
 */
@Immutable
data class StandbyState(
    val now: LocalDateTime,
    val use24h: Boolean = false,
    /** 0 = day, 1 = full night red (animated by the platform layer). */
    val night: Float = 0f,
    /** Display auto-off: true renders the black "off" state. */
    val displayOff: Boolean = false,
    /** Opened from settings' 지금 보기: StandbyRoot shows the day/night button. */
    val showNow: Boolean = false,
    val media: MediaInfo? = null,
    val usage: UsageInfo? = null,
    val weather: WeatherInfo? = null,
    /** plan-r14 C2: why the first fetch failed (only while [usage] / [weather] is null; cleared on success). */
    val usageError: FeedError? = null,
    val weatherError: FeedError? = null,
    /** null = calendar permission missing; empty = no events today. */
    val agenda: List<AgendaItem>? = emptyList(),
    /** Today and the next 14 days, at most 8 (calendar card: events list, "다가오는 날"). */
    val upcoming: List<AgendaItem> = emptyList(),
    val nextAlarm: LocalDateTime? = null,
    val alarm: AlarmRinging? = null,
    val notification: BigNotification? = null,
    /** The phone's shade for the notification cards, newest first, already redacted for the lock screen. */
    val notifications: List<NotifItem> = emptyList(),
    val live: LiveActivity? = null,
    val liveExpanded: Boolean = false,
    val timers: Map<String, TimerState> = emptyMap(),
    val sleep: SleepState = SleepState(),
    /** Photos page queue (already decoded at screen size); null = no readable folder ([photoHint] says why). */
    val photos: List<Photo>? = emptyList(),
    val memory: Photo? = null,
    /** The picked folders (tree URI to name) for the photos page chips (after 전체); empty until the first load. */
    val photoFolders: List<Pair<String, String>> = emptyList(),
    /** plan-r15 B1: "폴더를 골라 주세요" / "다시 골라 주세요" in place of photos and 추억; null = fine. */
    val photoHint: String? = null,
    val permissions: Permissions = Permissions(),
    /** Fold inner screen open (book posture). */
    val unfolded: Boolean = false,
    /** Heat protection is dimming the screen (battery ≥ 42 °C until ≤ 40 °C, and the option is on). */
    val hot: Boolean = false,
    /** r14 B7: heat protection holds the value the bar asks for at [kr.dot.sb.platform.Brightness.HOT_MAX] (panel hint). */
    val brightCapped: Boolean = false,
    /** Burn-in shift offset in dp, applied to the content layer. */
    val shiftX: Int = 0,
    val shiftY: Int = 0,
    /** World face city (from AppConfig.worldCities; its dot is placed from lat/lon). */
    val worldCity: City = City("서울", 37.5665, 126.9780),
    /** IANA zone of [worldCity] ("Europe/London"); null = the system zone. */
    val worldZoneId: String? = null,
    /** 배터리 card: null = not read yet. */
    val battery: BatteryInfo? = null,
    /** 배터리 card controls (sound mode, ring volume, 방해 금지, network); null = not read yet. */
    val phone: PhoneControls? = null,
)

/**
 * The phone's battery for the 배터리 card. [watts] 0 = unknown; [leftMs] = time to full (null = the phone does not
 * know); [fullSince] epoch ms it reached 100 % on this charge; [curve] = (epoch ms, %) once a minute since plug-in.
 */
@Immutable
data class BatteryInfo(
    val pct: Int,
    val kind: kr.dot.sb.data.ChargeKind,
    val tempC: Int,
    val watts: Float = 0f,
    val leftMs: Long? = null,
    val fullSince: Long? = null,
    val curve: List<Pair<Long, Int>> = emptyList(),
)

enum class Ringer(@StringRes val label: Int) { SOUND(R.string.model_ringer_sound), VIBRATE(R.string.model_ringer_vibrate), SILENT(R.string.model_ringer_silent) }

/** [volume] = ring stream 0..1; [dndAccess] = this app may turn 방해 금지 / 무음 on (notification policy access). */
@Immutable
data class PhoneControls(val ringer: Ringer, val volume: Float, val dnd: Boolean, val dndAccess: Boolean, val network: String?)

enum class MediaKind { MUSIC, VIDEO }

@Immutable
data class MediaInfo(
    val appLabel: String, // "YouTube Music", "TVING" …
    val packageName: String,
    val kind: MediaKind,
    val title: String,
    val artist: String,
    val art: ImageBitmap?,
    val playing: Boolean,
    val positionMs: Long,
    val durationMs: Long,
    val canPrev: Boolean = true,
    val canNext: Boolean = true,
)

/** [pace] = the share an even spend would have LEFT by now (1.0 at the window's start), null when unknown. */
@Immutable
data class UsageWindow(val usedPct: Int, val resetsAtEpochSec: Long?, val pace: Double? = null)

/** A named Claude session on the PC. [state] busy | wait | idle | off; [ctx] context used %; [cacheUntil] prompt cache expiry (unix s). */
@Immutable
data class UsageSession(val name: String, val state: String, val ctx: Int?, val cacheUntil: Long?)

@Immutable
data class UsageInfo(
    val claude5h: UsageWindow?,
    val claude7d: UsageWindow?,
    val codex5h: UsageWindow?,
    val codex7d: UsageWindow?,
    val fetchedAtEpochSec: Long,
    /** true when the last fetch failed (show last values + "연결 안 됨"). */
    val offline: Boolean = false,
    /** dev, dev2, sync, lab in that order (a missing one is "off"); empty on older feeds. */
    val sessions: List<UsageSession> = emptyList(),
    /** content, trading bot state (busy | idle | off). */
    val bots: List<Pair<String, String>> = emptyList(),
)

/** plan-r14 C2: a feed with no data yet failed for want of a network, or the fetch itself failed. */
enum class FeedError { NO_NETWORK, FAILED }

/** A failed refresh: kept data turns [WeatherInfo.offline]; with none yet the card shows [e] instead of loading forever. */
fun StandbyState.weatherFailed(e: FeedError) = copy(weather = weather?.copy(offline = true), weatherError = if (weather == null) e else null)
fun StandbyState.weatherLoaded(w: WeatherInfo) = copy(weather = w, weatherError = null)
fun StandbyState.usageFailed(e: FeedError) = copy(usage = usage?.copy(offline = true), usageError = if (usage == null) e else null)
fun StandbyState.usageLoaded(u: UsageInfo) = copy(usage = u, usageError = null)

/** The PC usage feed; only the personal build has a real one (UsageFeature). Null = the fetch failed. */
interface UsageFeed {
    suspend fun fetch(): UsageInfo?
}

enum class WeatherCondition(@StringRes val label: Int) {
    CLEAR(R.string.model_wx_clear), PARTLY(R.string.model_wx_partly), CLOUDY(R.string.model_wx_cloudy), RAIN(R.string.model_wx_rain),
    SNOW(R.string.model_wx_snow), FOG(R.string.model_wx_fog), THUNDER(R.string.model_wx_thunder), NIGHT_CLEAR(R.string.model_wx_night_clear)
}

/** Weather temperatures (here and below, `…C` names) are in the phone region's unit: °C, or °F in the US (see Region). */
@Immutable
data class HourTemp(val hour: Int, val tempC: Int, val condition: WeatherCondition)

@Immutable
data class DayTemp(val date: LocalDate, val highC: Int, val lowC: Int, val condition: WeatherCondition)

@Immutable
data class WeatherInfo(
    val city: String,
    val tempC: Int,
    val condition: WeatherCondition,
    val highC: Int,
    val lowC: Int,
    val hourly: List<HourTemp>,
    val fetchedAtEpochSec: Long,
    val offline: Boolean = false,
    /** Days after today, from the daily forecast. */
    val days: List<DayTemp> = emptyList(),
    val sunrise: LocalTime? = null,
    val sunset: LocalTime? = null,
)

@Immutable
data class AgendaItem(
    val start: String, val title: String, val color: Long, val date: LocalDate? = null,
    /** When it ends (null = all day / unknown): plan-r11 B4 drops ended items each minute without a new query. */
    val end: java.time.LocalDateTime? = null,
    /** Today's timed event that already ended: only the calendar card still lists it (struck through); every other consumer ignores it. */
    val done: Boolean = false,
)

@Immutable
/** [canSnooze] / [canStop] = the clock app's notification has that action (plan-r15 C1); neither = only 닫기. */
data class AlarmRinging(val label: String, val canSnooze: Boolean = true, val canStop: Boolean = true)

@Immutable
data class BigNotification(
    val key: String,
    val appLabel: String,
    val sender: String,
    val text: String,
    val icon: ImageBitmap?,
    /** Samsung/app colour for the icon plate. */
    val plateColor: Long = 0xFF34C759,
    /** 탭할 때만 미리보기: content hidden until tapped. */
    val hidden: Boolean = false,
    val postedAtEpochMs: Long,
)

/**
 * One notification in the shade cards. Redaction happens in the listener: when [hidden], [title] is the app name and
 * [text] is empty, so private text never reaches the UI state.
 */
@Immutable
data class NotifItem(
    val key: String,
    val appLabel: String,
    val packageName: String,
    val title: String,
    val text: String,
    val postedAtEpochMs: Long,
    /** Colour icon (sender avatar or app icon) for themes A and C. */
    val icon: ImageBitmap? = null,
    /** The app's small status-bar icon (alpha mask) for theme B's monochrome rings. */
    val glyph: ImageBitmap? = null,
    /** App colour for the letter plate when there is no icon. */
    val plateColor: Long = 0xFF8E8E93,
    val hidden: Boolean = false,
    /** false = the app forbids swiping it away (FLAG_NO_CLEAR): the row snaps back. */
    val clearable: Boolean = true,
)

@Immutable
data class LiveActivity(
    val key: String,
    val appLabel: String,
    val title: String, // "배달 중"
    val value: String, // "12분"
    val detail: String,
    val progress: Float?, // 0..1
    val steps: Int = 4,
    /** Epoch ms when each step was first seen reached (null = not yet); filled by the listener (LiveTimes.stamp). */
    val stepTimes: List<Long?> = emptyList(),
    /** Epoch ms of arrival from a "N분" value, null when the value is not one. */
    val etaAt: Long? = null,
)

enum class TimerMode { FOCUS, BREAK }

@Immutable
data class TimerState(val mode: TimerMode = TimerMode.FOCUS, val leftSec: Int = 25 * 60, val totalSec: Int = 25 * 60, val running: Boolean = false)

@Immutable
data class SleepState(val playing: Boolean = false, val minutesLeft: Int? = null)

@Immutable
data class Photo(val image: ImageBitmap, val place: String, val date: String, val yearsAgo: Int? = null, val uri: String? = null, val memoryKind: kr.dot.sb.data.MemoryKind = if (yearsAgo == null) kr.dot.sb.data.MemoryKind.ANY else kr.dot.sb.data.MemoryKind.TODAY)

@Immutable
data class Permissions(
    val notifications: Boolean = true,
    val calendar: Boolean = true,
    /** Exact alarms (SCHEDULE_EXACT_ALARM, off by default on Android 14): the timer end on time. */
    val exactAlarm: Boolean = true,
)

/** What a tap or button on a StandBy screen asks the platform to do. */
interface StandbyActions {
    fun mediaPlayPause() {}
    fun mediaNext() {}
    fun mediaPrev() {}
    fun openMediaApp() {}
    /** 앱 바로가기: unlock, then open [pkg]'s launcher activity. */
    fun openApp(pkg: String) {}
    /** The media card's second tap: the full-screen Now Playing (StandbyRoot owns it). */
    fun openNowPlaying() {}
    fun timerToggle(id: String) {}
    fun timerReset(id: String) {}
    /** Timer ring long press (r15 §4): focus<->break at full length, only while not running. */
    fun timerSwitch(id: String) {}
    /** Timer card hint: the system page that allows exact alarms (after unlock). */
    fun openExactAlarm() {}
    fun sleepToggle() {}
    /** Sleep card: [sound] becomes the chosen one. [toggle] plays it (stops it if it is the one playing); else it only switches a playing sound. */
    fun sleepPick(sound: SleepSound, toggle: Boolean) {}
    /** Sleep card minutes chip: the next timer choice (a playing sound restarts its timer). */
    fun sleepMinutesNext() {}
    fun alarmSnooze() {}
    fun alarmStop() {}
    /** 닫기 on an alarm without snooze/stop actions: hides the takeover until that alarm ends (plan-r15 C1). */
    fun alarmClose() {}
    fun notificationTap(key: String) {}
    /** New-notification banner tap: the board's notification card opens expanded (StandbyRoot owns it); no card → the app. */
    fun openNotifCard(key: String) = notificationTap(key)
    /** Closes the big notification overlay (it stays in the phone's shade). */
    fun notificationDismiss(key: String) {}
    /** Removes these notifications from the phone itself (shade cards: swipe, 모두 지우기). */
    fun notificationClear(keys: List<String>) {}
    fun liveToggle() {}
    fun retryFeeds() {}
    fun openSettings(section: String? = null) {}
    /** User touched the screen (wakes from display-off, resets the 20 s timer). */
    fun userActivity() {}
    fun pageChanged(page: Int) {}
    /** Photos page: caption tap opens the photo in the gallery (after unlock). */
    fun openPhoto(uri: String) {}
    /** Photos page: chip swipe; null = every folder, else one picked folder's tree URI (a view filter). */
    fun photoTheme(folder: String?) {}
    /** Pull-down panel look preview: switch to a 내 테마 or a built-in (`switchFromPanel`, saved like a settings edit). */
    fun setLook(look: kr.dot.sb.ui.theme.Look) {}
    /** Brightness bar: 0..1 for the window, applied live. */
    fun setBrightness(value: Float) {}
    /** The unfold mood light is (not) on screen: while it is, the display stays on. */
    fun moodShowing(on: Boolean) {}
    /** The mood light's auto-off ran out: the screen sleeps until touched. */
    fun moodDone() {}
    /** 지금 보기's day/night button. */
    fun toggleNight() {}
    /** Timer ring drag (11-14 #10): set timer [id] to [minutes] (stopped = focus length, paused = time left). */
    fun timerSet(id: String, minutes: Int) {}
    /** Alarm card: the clock app's alarm list (after unlock). */
    fun openAlarmApp() {}
    /** Alarm card [빠른 알람]: set an alarm at [at] in the clock app without its UI. */
    fun setQuickAlarm(at: java.time.LocalDateTime) {}
    /** Clock card arrows (11-14 #7): card [index] of stack [slot] on board [boardId] now shows [face]. */
    fun setCardFace(boardId: String, slot: Int, index: Int, face: kr.dot.sb.model.FaceId) {}
    /** 달력 card arrows (11-30): every calendar card now draws [style]. */
    fun setCalendarStyle(style: kr.dot.sb.model.CalendarStyle) {}
    /** plan-r15 F10: a one-time tip was shown; it never shows again. */
    fun tipSeen(name: String) {}
    /** 배터리 card: 소리 / 진동 / 무음 (무음 needs 방해 금지 access). */
    fun setRinger(r: Ringer) {}
    /** 배터리 card: ring volume 0..1. */
    fun setVolume(v: Float) {}
    /** 배터리 card: 방해 금지 on/off (needs access). */
    fun setDnd(on: Boolean) {}
    /** 배터리 card: the system page that grants 방해 금지 access (after unlock). */
    fun openDndAccess() {}
    fun exit() {}

    companion object { val NONE = object : StandbyActions {} }
}

/**
 * r11 perf: the per-second values (running timers, the media position between track changes) kept out of
 * [StandbyState], so a tick recomposes only the timer / media card that reads them, not the whole board.
 * Null fields = use [StandbyState]'s own value.
 */
@Immutable
data class LiveTicks(val timers: Map<String, TimerState>? = null, val mediaPositionMs: Long? = null)

/** The holder's [LiveTicks] as a State (read `.value` inside the card); null = none (settings, previews, tests). */
val LocalLiveTicks = compositionLocalOf<State<LiveTicks>?> { null }
