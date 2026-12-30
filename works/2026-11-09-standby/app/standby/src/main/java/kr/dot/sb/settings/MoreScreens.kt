@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package kr.dot.sb.settings

import kr.dot.sb.ui.board.currentFace
import androidx.annotation.StringRes
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import kr.dot.sb.R
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.abs
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import kr.dot.sb.data.UsageFeature
import kr.dot.sb.model.AppConfig
import kr.dot.sb.model.City
import kr.dot.sb.model.DDay
import kr.dot.sb.model.DisplayOff
import kr.dot.sb.model.MOOD_AUTO_OFF_MIN
import kr.dot.sb.model.MOOD_COLORS
import kr.dot.sb.model.Mood
import kr.dot.sb.model.MoodEffect
import kr.dot.sb.model.NightMode
import kr.dot.sb.model.SLEEP_MINUTES
import kr.dot.sb.model.SleepSound
import kr.dot.sb.model.TimerAlert
import kr.dot.sb.model.UnfoldAction
import kr.dot.sb.ui.screens.RootImpl
import kr.dot.sb.ui.screens.RootStart
import kr.dot.sb.ui.state.AlarmRinging
import kr.dot.sb.ui.state.BigNotification
import kr.dot.sb.ui.state.StandbyActions
import kr.dot.sb.ui.theme.baseTheme
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit


/** The whole StandBy surface at [state] on page [page] (notification and alarm previews draw the real overlays). */
private fun rootSlide(name: String, config: AppConfig, page: Int = Pages.CLOCK, state: (kr.dot.sb.ui.state.StandbyState) -> kr.dot.sb.ui.state.StandbyState) = Slide(name) { l ->
    RootImpl(state(l.state), config.copy(startPage = page), StandbyActions.NONE, Modifier.fillMaxSize(), { _, _ -> }, RootStart(face = currentFace(config)))
}

/** A stand-in where StandBy draws nothing of its own (mockup `.stand`). */
@Composable
private fun Stand(text: String) = Box(Modifier.fillMaxSize().background(SK.surface), Alignment.Center) { T(text, 40.sp, 600, SK.muted) }

@Composable
private fun sampleNotif() = BigNotification(
    "pv", stringResource(R.string.more_sample_app), stringResource(R.string.more_sample_sender), stringResource(R.string.more_sample_text),
    null, plateColor = 0xFFF5D000, postedAtEpochMs = 0,
)

/** A date/time formatter from a pattern resource, in the current app locale (ko keeps today's exact pattern). */
@Composable
private fun dateFmt(@StringRes id: Int): DateTimeFormatter {
    val pattern = stringResource(id)
    val locale = LocalConfiguration.current.locales[0]
    return remember(pattern, locale) { DateTimeFormatter.ofPattern(pattern, locale) }
}

@Composable
private fun minText(n: Int) = pluralStringResource(R.plurals.more_minutes, n, n)

@Composable
private fun secText(n: Int) = pluralStringResource(R.plurals.more_seconds, n, n)

// ---- 알림과 알람 (plan-r15 F1/F1b: the old 알림 and 알람 screens, plus the four Fold alarm rows) ---------------------

@Composable
private fun glows() = listOf(
    stringResource(R.string.model_moodcolor_orange) to 0xFFFFB36BL, stringResource(R.string.model_moodcolor_amber) to 0xFFFFA81FL,
    stringResource(R.string.model_moodcolor_red) to 0xFFFF453AL, stringResource(R.string.model_moodcolor_mint) to 0xFF85D4BAL,
    stringResource(R.string.model_moodcolor_white) to 0xFFFFFFFFL,
)

@Composable
fun AlertsScreen(config: AppConfig, update: Update, env: SettingsEnv, back: () -> Unit, alarm: Boolean) {
    val fold = env.phone == Phone.FOLD
    val sample = sampleNotif()
    val notifName = stringResource(R.string.model_card_notif)
    val alarmName = stringResource(R.string.model_card_alarm)
    val standText = stringResource(R.string.more_alarm_stand)
    val startPage = Pages.visible(config).getOrNull(Pages.start(config))?.index ?: Pages.CLOCK
    val notif = rootSlide(notifName, config, startPage) { st ->
        // posted "now" in the sample's clock (epoch 0 read "20766일 전")
        val at = st.now.atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        if (config.showNotifications) st.copy(notification = sample.copy(postedAtEpochMs = at)) else st
    }
    val alarmSlide = if (config.alarmScreen) rootSlide(alarmName, config) { it.copy(alarm = AlarmRinging(alarmName)) } else Slide(alarmName) { Stand(standText) }
    val offsets = listOf(0, 5, 10, 15)
    // operator 2026-11-19: 알림 and 알람 are separate screens (카드 › 알림, 카드 › 알람)
    Page(if (alarm) alarmName else notifName, back,
        preview = if (alarm) Preview(config, listOf(alarmSlide)) else Preview(config, listOf(notif), caption = if (config.showNotifications) null else stringResource(R.string.more_notif_caption))) {
        if (!alarm) Section(null) {
            item {
                Column {
                    SwitchRow(stringResource(R.string.more_notif_show), config.showNotifications, { v -> update { it.copy(showNotifications = v) } }, subtitle = stringResource(R.string.more_notif_show_sub))
                    if (config.showNotifications) PermLine(Perm.NOTIFICATIONS)
                }
            }
            item {
                SwitchRow(
                    stringResource(R.string.more_notif_tap_only), config.previewOnTapOnly, { v -> update { it.copy(previewOnTapOnly = v) } },
                    subtitle = stringResource(R.string.more_notif_tap_only_sub), enabled = config.showNotifications, why = stringResource(R.string.more_notif_tap_only_why),
                )
            }
        }
        if (alarm) Section(null, footer = stringResource(R.string.more_alarm_footer)) {
            item {
                Column {
                    ControlRow(stringResource(R.string.more_alarm_when), note = if (config.alarmScreen) stringResource(R.string.more_alarm_when_big) else stringResource(R.string.more_alarm_when_orig)) {
                        Segmented(listOf(stringResource(R.string.more_alarm_opt_big), stringResource(R.string.more_alarm_opt_orig)), if (config.alarmScreen) 0 else 1, { i -> update { it.copy(alarmScreen = i == 0) } })
                    }
                    // plan-r15 F3: the alarm is seen through the listener (once, when 알림 보기 does not already show it)
                    if (config.alarmScreen && !config.showNotifications) PermLine(Perm.NOTIFICATIONS)
                    // one line for both users of it (the alarm screen and the inner-screen glow)
                    if (config.alarmScreen || (fold && config.alarmGlow)) PermLine(Perm.FULL_SCREEN)
                }
            }
            // plan-r13 B3: the inner-screen rows exist only on a Fold
            if (fold) item {
                SwitchRow(stringResource(R.string.more_alarm_glow), config.alarmGlow, { v -> update { it.copy(alarmGlow = v) } }, subtitle = stringResource(R.string.more_alarm_glow_sub))
            }
            if (fold) item {
                Column {
                    ControlRow(stringResource(R.string.more_alarm_early), note = stringResource(R.string.more_alarm_early_note)) {
                        Segmented(offsets.map { if (it == 0) stringResource(R.string.model_off) else minText(it) }, offsets.indexOf(config.glowStartMinBefore).coerceAtLeast(0), { i -> update { it.copy(glowStartMinBefore = offsets[i]) } })
                    }
                    if (config.glowStartMinBefore > 0) PermLine(Perm.EXACT_ALARM)
                }
            }
        }
        if (alarm && fold) More {
            Section(null) {
                item {
                    ControlRow(stringResource(R.string.more_alarm_ramp), value = secText(config.glowRampSec)) {
                        SliderControl(config.glowRampSec.toFloat(), 2f..20f, { v -> update { it.copy(glowRampSec = v.toInt()) } }, steps = 17)
                    }
                }
                // plan-r15 E8: the unfold mood light has its own colour (자동으로 켜기·끄기); this one is the alarm glow's
                item { ControlRow(stringResource(R.string.more_alarm_glow_color), note = stringResource(R.string.more_alarm_glow_color_note)) { NamedSwatches(glows(), config.glowColor) { c -> update { it.copy(glowColor = c) } } } }
            }
        }
    }
}

// ---- 밤 화면 --------------------------------------------------------------------------------------------------------

/** plan-r15 F6 밤 감지: one slider; the exit threshold follows at enter + 2 lx (the old second slider is gone). */
internal object NightDetect {
    fun set(c: AppConfig, level: Float): AppConfig = DarkLevel.lux(level).let { lux -> c.copy(nightEnterLux = lux, nightExitLux = lux + 2f) }
}

@Composable
fun NightScreen(config: AppConfig, update: Update, nav: Nav, env: SettingsEnv, back: () -> Unit) {
    val never = config.displayOff == DisplayOff.NEVER
    val th = config.baseTheme()
    val light = th.tokens.light
    // a light theme always goes dark at night: a stored 끔 reads as 방이 어두워지면 (the stored value comes back on a dark theme)
    val mode = if (light && config.nightMode == NightMode.OFF) NightMode.AUTO else config.nightMode
    val neverWhy = stringResource(R.string.more_night_never_why)
    Page(stringResource(R.string.more_night_title), back, preview = Preview(config, pageSlides(config), night = true, initial = Pages.start(config))) {
        if (never) NeverBanner { nav.push(Routes.ONOFF) }
        Section(null, footer = stringResource(R.string.more_night_footer)) {
            fun set(m: NightMode) = update { it.copy(nightMode = m) }
            item {
                RadioRow(
                    stringResource(R.string.model_off), if (light && !never) null else stringResource(R.string.more_night_off_sub), mode == NightMode.OFF, { set(NightMode.OFF) },
                    enabled = !never && !light, why = if (never) null else stringResource(R.string.more_night_light_why, stringResource(config.theme.label)),
                )
            }
            item { RadioRow(stringResource(R.string.model_night_auto), stringResource(R.string.more_night_auto_sub), mode == NightMode.AUTO, { set(NightMode.AUTO) }, enabled = !never) }
            item { RadioRow(stringResource(R.string.model_night_schedule), stringResource(R.string.more_time_range, hourWords(config.nightStartHour), hourWords(config.nightEndHour)), mode == NightMode.SCHEDULE, { set(NightMode.SCHEDULE) }, enabled = !never) }
        }
        if (mode == NightMode.SCHEDULE) Section(stringResource(R.string.more_time)) {
            item { HourSlider(stringResource(R.string.more_start), config.nightStartHour, !never, neverWhy) { h -> update { it.copy(nightStartHour = h) } } }
            item { HourSlider(stringResource(R.string.more_end), config.nightEndHour, !never, neverWhy) { h -> update { it.copy(nightEndHour = h) } } }
        }
        if (mode != NightMode.OFF) Section(null) {
            item {
                WordSlider(stringResource(R.string.more_night_brightness), stringResource(R.string.more_dimmer), stringResource(R.string.more_brighter), config.nightMaxBrightness, { v -> if (!never) update { it.copy(nightMaxBrightness = (v * 20).toInt() / 20f) } },
                    range = 0.05f..1f, note = stringResource(R.string.more_night_brightness_note), enabled = !never, why = neverWhy)
            }
            if (mode == NightMode.AUTO) {
                item { LuxRow(env.lux, config) }
                // plan-r13 B4 scale (right = darker); the stored lux keep their meaning
                item {
                    WordSlider(stringResource(R.string.more_night_threshold), stringResource(R.string.more_night_threshold_lo), stringResource(R.string.more_night_threshold_hi), DarkLevel.of(config.nightEnterLux), { v -> if (!never) update { NightDetect.set(it, v) } },
                        range = DarkLevel.of(20f)..20f, enabled = !never, why = neverWhy)
                }
            }
        }
    }
}

@Composable
private fun HourSlider(title: String, hour: Int, enabled: Boolean, why: String, onChange: (Int) -> Unit) =
    ControlRow(title, value = hourWords(hour), enabled = enabled, why = why) {
        SliderControl(hour.toFloat(), 0f..23f, { v -> if (enabled) onChange(v.toInt()) }, steps = 22)
    }

/** "지금은 밤 화면을 쓸 수 없어요" + link to 자동으로 켜기·끄기 (mockup, 화면 끄기 = 끄지 않기). */
@Composable
private fun NeverBanner(onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(6.dp)).background(SK.surface).clickable(onClick = onClick)
            .padding(start = 16.dp, end = 12.dp, top = 14.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            T(stringResource(R.string.more_night_banner_title), 15.sp, 700, SK.why)
            T(stringResource(R.string.more_night_banner_body), 13.sp, 400, SK.muted, Modifier.padding(top = 2.dp))
        }
        Icon(Ic.CHEVRON, SK.muted, 20.dp)
    }
}

/** 지금 방 밝기: only 밤 / 낮 / 중간 against the current threshold (plan-r15 F6: no number). */
@Composable
private fun LuxRow(lux: Float?, config: AppConfig) {
    val dark = lux != null && lux <= config.nightEnterLux
    val bright = lux != null && lux >= config.nightExitLux
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        T(stringResource(R.string.more_lux_now), 16.sp, 500, SK.text, Modifier.weight(1f))
        if (lux == null) T("—", 16.sp, 500, SK.muted)
        else Pill(stringResource(if (dark) R.string.more_lux_night else if (bright) R.string.more_lux_day else R.string.more_lux_mid), if (dark) SK.text else SK.muted)
    }
}

// ---- 자동으로 켜기·끄기 (plan-r15 F1b: with 펼쳤을 때 on a Fold) ----------------------------------------------------

@Composable
fun OnOffScreen(config: AppConfig, update: Update, nav: Nav, env: SettingsEnv, back: () -> Unit) {
    val never = config.displayOff == DisplayOff.NEVER
    // plan-r16: off = the panel really goes off (at the phone's own screen timeout), so say how it comes back
    val wake = stringResource(R.string.more_onoff_wake)
    val notes = listOf(
        // operator 2026-11-21: on a charger it never goes off by itself (NightRules.wantOff)
        stringResource(R.string.more_onoff_note_dark) + " " + wake,
        stringResource(R.string.more_onoff_note_20s) + " " + wake,
        stringResource(R.string.more_onoff_note_never),
    )
    Page(stringResource(R.string.more_onoff_title), back) {
        Section(null) {
            item {
                Column {
                    SwitchRow(stringResource(R.string.more_onoff_charge), config.startOnCharge, { v -> update { it.copy(startOnCharge = v) } }, subtitle = stringResource(R.string.more_onoff_charge_sub))
                    // what stops the charge start first, then the screen saver warning, then what only makes it quicker
                    if (config.startOnCharge) {
                        PermLine(Perm.START_NEEDS)
                        PermLine(Perm.SCREEN_SAVER)
                        PermHint(Perm.NOTIFICATIONS, stringResource(R.string.clock_perm_notif_start))
                    }
                }
            }
            item {
                SwitchRow(
                    stringResource(R.string.more_onoff_wireless), config.chargeWirelessOnly, { v -> update { it.copy(chargeWirelessOnly = v) } },
                    subtitle = stringResource(R.string.more_onoff_wireless_sub), enabled = config.startOnCharge, why = stringResource(R.string.more_onoff_wireless_why),
                )
            }
            item {
                // plan-r15 C2: a separate check, only under 무선 충전일 때만
                SwitchRow(
                    stringResource(R.string.more_onoff_landscape), config.startLandscapeOnly, { v -> update { it.copy(startLandscapeOnly = v) } },
                    subtitle = stringResource(R.string.more_onoff_landscape_sub), enabled = config.startOnCharge && config.chargeWirelessOnly,
                    why = stringResource(R.string.more_onoff_landscape_why),
                )
            }
            item {
                ControlRow(stringResource(R.string.more_screen_off), note = notes[config.displayOff.ordinal]) {
                    Segmented(listOf(stringResource(R.string.model_displayoff_auto), stringResource(R.string.model_displayoff_20s), stringResource(R.string.model_displayoff_never)), config.displayOff.ordinal, { i -> update { it.copy(displayOff = DisplayOff.entries[i]) } })
                }
            }
            // plan-r16 T5: 움직이면 켜기 is gone (a sensor offset kept the screen on all night); motionToWake stays in the codec
            item {
                SwitchRow(
                    stringResource(R.string.more_onoff_notif_wake), NightWake.shown(config), { v -> update { NightWake.set(it, v) } },
                    subtitle = stringResource(R.string.more_onoff_notif_wake_sub), enabled = !never, why = stringResource(R.string.more_onoff_notif_wake_why),
                )
            }
            // plan-r15 F3: battery optimisation lives here (a stopped app misses the plug-in)
            if (env.granted[Perm.BATTERY] != true) item { PermLine(Perm.BATTERY) }
        }
        TipLine(Tip.SIDE_KEY.line)
        // operator 2026-11-18: the fold rows live one level down so this screen stays short
        if (env.phone == Phone.FOLD) Section(null) {
            item { NavRow(stringResource(R.string.more_unfold_title), { nav.push(Routes.FOLD) }, value = stringResource(if (config.onUnfold == UnfoldAction.MOOD_LIGHT) R.string.model_unfold_mood else R.string.model_unfold_board)) }
        }
        More {
            Section(null) {
                item { SwitchRow(stringResource(R.string.more_heat_dim), config.heatProtect, { v -> update { it.copy(heatProtect = v) } }, subtitle = stringResource(R.string.more_heat_dim_sub)) }
                item { SwitchRow(stringResource(R.string.more_burn_in), config.burnInShift, { v -> update { it.copy(burnInShift = v) } }, subtitle = stringResource(R.string.more_burn_in_sub)) }
            }
        }
    }
}

/** 펼쳤을 때, one level under 자동으로 켜기·끄기 (operator 2026-11-18). */
@Composable
fun FoldScreen(config: AppConfig, update: Update, env: SettingsEnv, back: () -> Unit) {
    Page(stringResource(R.string.more_unfold_title), back) { UnfoldSection(config, update, env) }
}

/** 펼쳤을 때 (the old 폴드를 펼쳤을 때 screen, plan-r15 F1b): 펼친 화면 / 무드등 and the mood light's options. */
@Composable
private fun UnfoldSection(config: AppConfig, update: Update, env: SettingsEnv) {
    val moodOn = config.onUnfold == UnfoldAction.MOOD_LIGHT
    Section(null) {
        item {
            Column {
                ControlRow(stringResource(R.string.more_unfold_when), note = stringResource(if (moodOn) R.string.more_unfold_note_mood else R.string.more_unfold_note_board) +
                    // a new install has that page off until it has photos to show
                    if (!moodOn && "book" in config.pagesWaiting && config.photoFolders.isEmpty()) " " + stringResource(R.string.more_unfold_wait) else "") {
                    Segmented(listOf(stringResource(R.string.model_unfold_board), stringResource(R.string.model_unfold_mood)), config.onUnfold.ordinal, { i -> update { it.copy(onUnfold = UnfoldAction.entries[i]) } })
                }
                PermLine(Perm.FULL_SCREEN)
            }
        }
        if (moodOn) {
            val m = config.mood
            fun mood(f: (Mood) -> Mood) = update { it.copy(mood = f(it.mood)) }
            item { WordSlider(stringResource(R.string.more_brightness), stringResource(R.string.more_dimmer), stringResource(R.string.more_brighter), m.bright, { v -> mood { it.copy(bright = v) } }) }
            item { ControlRow(stringResource(R.string.more_color)) { NamedSwatches(MOOD_COLORS.map { stringResource(it.first) to it.second }, m.color) { c -> mood { it.copy(color = c) } } } }
            item {
                Column {
                    ControlRow(stringResource(R.string.more_effect)) { Segmented(MoodEffect.entries.map { stringResource(it.label) }, m.effect.ordinal, { i -> mood { it.copy(effect = MoodEffect.entries[i]) } }) }
                    if (m.effect != MoodEffect.STILL) WordSlider(stringResource(R.string.more_speed), stringResource(R.string.more_slow), stringResource(R.string.more_fast), m.speed, { v -> mood { it.copy(speed = v) } })
                }
            }
            // E7: dual screen exists only on a Fold
            item {
                SwitchRow(stringResource(R.string.more_mood_tent_clock), config.tentClock, { v -> update { it.copy(tentClock = v) } }, subtitle = stringResource(R.string.more_mood_tent_clock_sub))
            }
            item {
                ControlRow(stringResource(R.string.more_mood_auto_off), note = stringResource(R.string.more_mood_auto_off_note)) {
                    Segmented(MOOD_AUTO_OFF_MIN.map { if (it == 0) stringResource(R.string.more_never) else minText(it) }, MOOD_AUTO_OFF_MIN.indexOf(config.moodAutoOffMin).coerceAtLeast(0), { i -> update { it.copy(moodAutoOffMin = MOOD_AUTO_OFF_MIN[i]) } })
                }
            }
        }
    }
    if (moodOn) TipLine(Tip.TENT.line)
    Gap(8.dp)
    ActionButton(stringResource(R.string.more_mood_try), env.onGlowTest, Modifier.fillMaxWidth(), primary = false)
    T(stringResource(R.string.more_mood_try_note), 13.sp, 400, SK.muted, Modifier.padding(top = 8.dp, start = 4.dp))
}

// ---- 수면 소리 (card gear) ------------------------------------------------------------------------------------------

@Composable
internal fun SoundSection(config: AppConfig, update: Update, env: SettingsEnv) {
    var playing by remember { mutableStateOf<SleepSound?>(null) }
    LaunchedEffect(playing) { if (playing != null) { delay(3_000); playing = null } }
    val minutes = SLEEP_MINUTES
    Section(null, footer = stringResource(R.string.more_sound_footer)) {
        item {
            val acc = LocalAccent.current
            ControlRow(stringResource(R.string.more_sound)) {
                ChipFlow(SleepSound.entries.map { stringResource(it.label) }, config.sleepSound.ordinal, { i ->
                    val s = SleepSound.entries[i]
                    update { it.copy(sleepSound = s) }
                    env.playSample(s)
                    playing = s
                })
                val p = playing
                T(if (p != null) stringResource(R.string.more_sound_playing, stringResource(p.label), stringResource(p.label).obj()) else stringResource(R.string.more_sound_tap), 13.sp, 400, if (p != null) SK.accentText else SK.muted, Modifier.padding(top = 8.dp))
            }
        }
        item { ControlRow(stringResource(R.string.more_sleep_after)) { ChipFlow(minutes.map { minText(it) }, minutes.indexOf(config.sleepMinutes), { i -> update { it.copy(sleepMinutes = minutes[i]) } }) } }
    }
}

// ---- 날씨와 도시 ----------------------------------------------------------------------------------------------------

/** 세계 시계 도시 (11-14: on 시계): chips with ✕ and [도시 추가], which asks [onAdd] for the city sheet. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WorldCitiesSection(config: AppConfig, update: Update, onAdd: () -> Unit) =
    Section(stringResource(R.string.more_world_cities), footer = stringResource(R.string.more_world_cities_footer)) {
        item {
            ControlRow(null) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val many = config.worldCities.size > 1
                    config.worldCities.forEach { c ->
                        Row(
                            Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(50)).background(SK.surface2).padding(start = 16.dp, end = if (many) 0.dp else 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            T(c.name, 14.sp, 500, SK.text)
                            if (many) Box(
                                Modifier.size(48.dp).clip(CircleShape).clickable(onClickLabel = stringResource(R.string.more_remove_item, c.name)) { update { s -> s.copy(worldCities = s.worldCities.filter { it != c }) } },
                                Alignment.Center,
                            ) { Icon(Ic.CLOSE, SK.muted, 18.dp) }
                        }
                    }
                    Row(
                        Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(50)).border(1.dp, SK.line, RoundedCornerShape(50)).clickable(onClick = onAdd).padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) { Icon(Ic.PLUS, SK.accentText, 16.dp); T(stringResource(R.string.more_add_city), 14.sp, 600, SK.accentText, Modifier.padding(start = 6.dp)) }
                }
            }
        }
    }

/** One city search sheet for both the weather city and the world-clock cities. */
@Composable
internal fun CitySheet(title: String, taken: Set<String>, onDismiss: () -> Unit, onPick: (City) -> Unit) {
    var q by remember { mutableStateOf("") }
    val ctx = LocalContext.current
    val lang = remember(ctx) { AppLanguage.lang(ctx) }
    // the built-in list answers at once (offline too, and Korean users see the same cities first as before 12-05);
    // a typed name also asks Open-Meteo's city search, and its other places are added below
    var online by remember { mutableStateOf<List<CityHit>?>(null) }
    var offline by remember { mutableStateOf(false) }
    LaunchedEffect(q) {
        online = null; offline = false
        if (q.trim().length < 2) return@LaunchedEffect
        delay(400)
        online = try {
            withContext(Dispatchers.IO) { CityGeo.parse(kr.dot.sb.data.Feeds.get(CityGeo.url(q, lang), 6000, null)) }
        } catch (e: Exception) {
            offline = true; null
        }
    }
    Sheet(title, onDismiss) {
        Field(q, { q = it }, stringResource(R.string.more_city_search))
        val builtIn = Cities.search(q, lang)
        val more = online.orEmpty().filter { h -> builtIn.none { abs(it.lat - h.city.lat) < 0.3 && abs(it.lon - h.city.lon) < 0.3 } }
        val rows = builtIn.map { CityHit(it, "") } + more
        if (rows.isEmpty() && (online != null || offline || q.trim().length < 2)) T(stringResource(R.string.more_city_none), 13.sp, 400, SK.muted, Modifier.padding(8.dp))
        if (offline) T(stringResource(R.string.city_place_offline), 13.sp, 400, SK.muted, Modifier.padding(8.dp))
        Group(Modifier.padding(top = 12.dp)) {
            rows.forEach { (c, place) ->
                item {
                    val dup = c.name in taken
                    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(enabled = !dup) { onPick(c) }.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            T(if (dup) stringResource(R.string.more_city_taken, c.name) else c.name, 16.sp, 500, if (dup) SK.muted else SK.text)
                            if (place.isNotEmpty()) T(place, 13.sp, 400, SK.muted, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

// ---- card settings sections (a card's gear in 페이지와 카드) ------------------------------------------------------

/** D-day 카드: the list + add row. [date] = the add row's date; [onDate] opens the date sheet. Delete asks once (F5). */
@Composable
internal fun DDaySection(config: AppConfig, update: Update, env: SettingsEnv, date: LocalDate, onDate: () -> Unit) {
    var deleting by remember { mutableStateOf<DDay?>(null) }
    val fullDate = dateFmt(R.string.more_date_full)
    Section("D-day", footer = stringResource(R.string.more_dday_footer)) {
        config.ddays.forEach { d ->
            item {
                val delDesc = stringResource(R.string.more_delete_item, d.name)
                Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        T(d.name, 16.sp, 500, SK.text, maxLines = 1)
                        T(d.date.format(fullDate), 13.sp, 400, SK.muted)
                    }
                    T(ddayText(env.today(), d.date), 16.sp, 700, SK.accentText)
                    IconBtn(Ic.CLOSE, { deleting = d }, modifier = Modifier.semantics { contentDescription = delDesc })
                }
            }
        }
        item { DDayAdd(date, onDate) { d -> update { it.copy(ddays = it.ddays + d) } } }
    }
    deleting?.let { d -> DeleteDialog(stringResource(R.string.more_dday_delete_q, d.name), { deleting = null }) { update { s -> s.copy(ddays = s.ddays - d) } } }
}

/** 집중 타이머 카드: 집중 · 휴식 minutes, and the end alert (r15 §5; a tap also plays it once). */
@Composable
internal fun FocusSection(config: AppConfig, update: Update) {
    Section(stringResource(R.string.more_focus_title), footer = stringResource(R.string.more_focus_footer)) {
        item { SliderRow(stringResource(R.string.more_focus), minText(config.focusMinutes), config.focusMinutes.toFloat(), 5f..60f, { v -> update { it.copy(focusMinutes = v.toInt()) } }, steps = 54) }
        item { SliderRow(stringResource(R.string.more_break), minText(config.breakMinutes), config.breakMinutes.toFloat(), 1f..30f, { v -> update { it.copy(breakMinutes = v.toInt()) } }, steps = 28) }
    }
    TipLine(Tip.TIMER_HOLD.line)
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val player = remember { kr.dot.sb.platform.DeviceTimerAlerts(ctx) }
    Section(stringResource(R.string.more_alert_title), footer = stringResource(R.string.more_alert_footer)) {
        for (a in TimerAlert.entries) item {
            val sub = when (a) {
                TimerAlert.TWO_TONE -> stringResource(R.string.more_alert_two_tone)
                TimerAlert.BELL -> stringResource(R.string.more_alert_bell)
                TimerAlert.RISING -> stringResource(R.string.more_alert_rising)
                TimerAlert.VIBRATE -> stringResource(R.string.more_alert_vibrate)
                TimerAlert.OFF -> null
            }
            RadioRow(stringResource(a.label), sub, config.timerAlert == a, { update { it.copy(timerAlert = a) }; player.stop(); player.play(a, falling = false, times = 1) })
        }
    }
}

/** The group a calendar is listed under (plan-r15 F12): this phone, each account, or subscribed (holidays, birthdays). */
internal fun calendarGroup(c: kr.dot.sb.data.CalendarInfo, subscribed: String, thisPhone: String): String {
    val n = c.name.lowercase()
    return when {
        listOf("공휴일", "휴일", "holiday", "생일", "birthday", "contacts").any { it in n } -> subscribed
        c.accountName.isBlank() || c.accountType.equals("LOCAL", ignoreCase = true) -> thisPhone
        else -> c.accountName
    }
}


private val HM = DateTimeFormatter.ofPattern("HH:mm")

/**
 * 오늘 일정 · 달력 카드 (plan-r15 F12, option B): one line "켠 캘린더의 이번 주 일정 N개", calendars grouped by account
 * with a colour dot, name, "이번 주 N개" and a switch; a row opens that calendar's next 7 days; 모두 끄기/켜기 per group.
 */
@Composable
internal fun CalendarSection(config: AppConfig, update: Update, env: SettingsEnv) {
    val granted = env.granted[Perm.CALENDAR]
    val dayFmt = dateFmt(R.string.more_date_day)
    val subscribedLabel = stringResource(R.string.more_cal_subscribed)
    val phoneLabel = stringResource(R.string.more_cal_phone)
    val calendars = remember(granted) { env.calendars() }
    val week by androidx.compose.runtime.produceState<List<kr.dot.sb.data.WeekEvent>?>(null, granted) {
        value = kotlinx.coroutines.withContext(env.io) { env.weekEvents() }
    }
    var open by rememberSaveable { mutableStateOf<Long?>(null) }
    if (calendars == null) {
        Section(stringResource(R.string.more_cal_title)) { item { Column { T(stringResource(R.string.more_cal_need_perm), 15.sp, 500, SK.muted, Modifier.padding(16.dp)); PermLine(Perm.CALENDAR) } } }
        return
    }
    val byCal = week.orEmpty().groupBy { it.calendarId }
    val onCount = calendars.filter { it.key !in config.excludedCalendars }.sumOf { byCal[it.id]?.size ?: 0 }
    T(pluralStringResource(R.plurals.more_cal_on_count, onCount, onCount), 15.sp, 600, SK.text, Modifier.padding(start = 4.dp, top = 24.dp))
    if (calendars.isEmpty()) Section(null) { item { T(stringResource(R.string.more_cal_none), 15.sp, 500, SK.muted, Modifier.padding(16.dp)) } }
    calendars.groupBy { calendarGroup(it, subscribedLabel, phoneLabel) }.forEach { (group, list) ->
        val allOn = list.all { it.key !in config.excludedCalendars }
        Column(Modifier.fillMaxWidth().padding(top = 20.dp)) {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                T(group, 13.sp, 600, SK.muted, Modifier.weight(1f), maxLines = 1)
                Box(Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(12.dp)).clickable {
                    val keys = list.map { it.key }.toSet()
                    update { it.copy(excludedCalendars = if (allOn) it.excludedCalendars + keys else it.excludedCalendars - keys) }
                }.padding(horizontal = 12.dp), Alignment.Center) { T(stringResource(if (allOn) R.string.more_cal_all_off else R.string.more_cal_all_on), 13.sp, 600, SK.accentText) }
            }
            Group {
                list.forEach { cal ->
                    item {
                        val on = cal.key !in config.excludedCalendars
                        val events = byCal[cal.id].orEmpty()
                        Column {
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = 60.dp).clickable(onClickLabel = stringResource(R.string.more_cal_show_week, cal.name)) { open = if (open == cal.id) null else cal.id }
                                    .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(Modifier.size(12.dp).clip(CircleShape).background(androidx.compose.ui.graphics.Color(cal.color or 0xFF000000)))
                                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                    T(cal.name, 16.sp, 500, if (on) SK.text else SK.muted, maxLines = 1)
                                    T(if (week == null) " " else pluralStringResource(R.plurals.more_cal_week_count, events.size, events.size), 13.sp, 400, SK.muted)
                                }
                                androidx.compose.material3.Switch(on, { v ->
                                    update { it.copy(excludedCalendars = if (v) it.excludedCalendars - cal.key else it.excludedCalendars + cal.key) }
                                }, colors = accentSwitch())
                            }
                            if (open == cal.id) Column(Modifier.fillMaxWidth().padding(start = 40.dp, end = 16.dp, bottom = 12.dp)) {
                                if (events.isEmpty()) T(stringResource(R.string.more_cal_no_events), 13.sp, 400, SK.muted)
                                events.forEach { e ->
                                    T("${e.at.format(dayFmt)} · ${e.title} · ${if (e.allDay) stringResource(R.string.sys_all_day) else e.at.format(HM)}", 13.sp, 400, if (on) SK.text else SK.muted, Modifier.padding(vertical = 3.dp), maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    T(stringResource(R.string.more_cal_footer), 13.sp, 400, SK.muted, Modifier.padding(horizontal = 16.dp, vertical = 8.dp), lineHeight = 18.sp)
}

/** Claude·Codex 사용량 카드 (personal build only). */
@Composable
internal fun UsageSection(config: AppConfig, update: Update) {
    if (UsageFeature.enabled) Section(null) {
        item { SwitchRow("Claude·Codex 사용량", config.usageEnabled, { v -> update { it.copy(usageEnabled = v) } }, subtitle = "사용량 카드에 보여요 · 개인용 빌드에만 있어요") }
    }
}

private fun ddayText(today: LocalDate, date: LocalDate): String {
    val n = ChronoUnit.DAYS.between(today, date)
    return if (n >= 0) "D-$n" else "D+${-n}"
}

@Composable
private fun DDayAdd(date: LocalDate, onDate: () -> Unit, onAdd: (DDay) -> Unit) {
    var name by remember { mutableStateOf("") }
    val fullDate = dateFmt(R.string.more_date_full)
    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Field(name, { name = it }, stringResource(R.string.more_dday_name_hint))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).background(SK.surface2).clickable(onClick = onDate).padding(horizontal = 14.dp), Alignment.CenterStart) {
                T(date.format(fullDate), 16.sp, 500, SK.text, maxLines = 1)
            }
            ActionButton(stringResource(R.string.more_add), { onAdd(DDay(name.trim(), date)); name = "" }, enabled = name.isNotBlank())
        }
    }
}

/** [day] in [year]/[month], pulled back to the month's last day when it has fewer (1/31 → 2월 = 2/28, 2/29 in a leap year). */
internal fun ddayDate(year: Int, month: Int, day: Int): LocalDate =
    java.time.YearMonth.of(year, month).let { it.atDay(day.coerceIn(1, it.lengthOfMonth())) }

/**
 * plan-r13 C2: the D-day date as year (this year −30 … +10, so a past date counts up as D+) / month / day wheels (the alarm card's wheel), the day clamped when
 * the month or year moves. Wide sheets put the date and [확인] beside the wheels so a 320 dp landscape phone shows both.
 */
@Composable
internal fun DDayDateSheet(today: LocalDate, initial: LocalDate, onDismiss: () -> Unit, onDone: (LocalDate) -> Unit) {
    var d by rememberSaveable { mutableStateOf(initial) }
    val y0 = today.year - 30
    val fullDate = dateFmt(R.string.more_date_full)
    Sheet(stringResource(R.string.more_dday_date_title), onDismiss) {
        val wheels = @Composable { m: Modifier ->
            Row(m, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val item = 44.dp
                kr.dot.sb.ui.cards.NumberWheel(41, (d.year - y0).coerceIn(0, 40), item, SK.surface2, Modifier.weight(1.3f), wrap = false,
                    onPick = { y -> d = ddayDate(y0 + y, d.monthValue, d.dayOfMonth) }) { v, on -> WheelText(stringResource(R.string.more_year_fmt, y0 + v), on) }
                kr.dot.sb.ui.cards.NumberWheel(12, d.monthValue - 1, item, SK.surface2, Modifier.weight(1f),
                    onPick = { mo -> d = ddayDate(d.year, mo + 1, d.dayOfMonth) }) { v, on -> WheelText(stringArrayResource(R.array.more_months)[v], on) }
                // a month of another length is a new wheel, opened on the clamped day
                androidx.compose.runtime.key(d.lengthOfMonth()) {
                    kr.dot.sb.ui.cards.NumberWheel(d.lengthOfMonth(), d.dayOfMonth - 1, item, SK.surface2, Modifier.weight(1f),
                        onPick = { dd -> d = ddayDate(d.year, d.monthValue, dd + 1) }) { v, on -> WheelText(stringResource(R.string.more_day_fmt, v + 1), on) }
                }
            }
        }
        val done = @Composable { m: Modifier ->
            Column(m, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                T(d.format(fullDate) + " · " + ddayText(today, d), 15.sp, 600, SK.accentText, maxLines = 2)
                ActionButton(stringResource(R.string.more_ok), { onDone(d) }, Modifier.fillMaxWidth())
            }
        }
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            if (maxWidth >= 480.dp) Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                wheels(Modifier.weight(2f))
                done(Modifier.weight(1f))
            } else Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                wheels(Modifier.fillMaxWidth())
                done(Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun WheelText(text: String, on: Boolean) = T(text, 17.sp, if (on) 700 else 500, if (on) SK.text else SK.muted, maxLines = 1)

// ---- 권한 (정보 › 권한) ---------------------------------------------------------------------------------------------

/** Checklist (consensus): the missing ones first with a big button each and a plain reason, the allowed ones as one line. */
@Composable
fun PermsScreen(config: AppConfig, env: SettingsEnv, back: () -> Unit) {
    val perms = Perms.forConfig(config)
    val need = perms.filter { env.granted[it] != true }
    val ok = perms.filter { env.granted[it] == true }
    Page(stringResource(R.string.more_perms_title), back) {
        T(stringResource(if (need.isEmpty()) R.string.more_perms_all_ok else R.string.more_perms_need), 15.sp, 500, if (need.isEmpty()) SK.ok else SK.muted, Modifier.padding(start = 4.dp, top = 4.dp))
        // plan-r13 B1: one button walks every missing one in turn (each system page or question once)
        if (need.isNotEmpty()) {
            ActionButton(stringResource(R.string.more_perms_walk), { env.onPermWalkOf(perms) }, Modifier.fillMaxWidth().padding(top = 16.dp))
            T(stringResource(R.string.more_perms_walk_note), 13.sp, 400, SK.muted, Modifier.padding(start = 4.dp, top = 8.dp))
        }
        need.forEach { p ->
            Column(Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(6.dp)).background(SK.surface).padding(16.dp)) {
                T(p.ko, 16.sp, 600)
                T(p.why, 13.sp, 400, SK.muted, Modifier.padding(top = 4.dp, bottom = 12.dp), lineHeight = 18.sp)
                ActionButton(p.button, { env.onPerm(p) }, Modifier.fillMaxWidth())
            }
        }
        if (ok.isNotEmpty()) Section(stringResource(R.string.more_perms_allowed)) {
            ok.forEach { p ->
                item {
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { env.onPerm(p) }.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Ic.CHECK, SK.ok, 18.dp)
                        Column(Modifier.padding(start = 10.dp)) {
                            T(p.ko, 15.sp, 500, SK.text)
                            T(p.why, 12.sp, 400, SK.muted, lineHeight = 16.sp)
                        }
                    }
                }
            }
        }
    }
}

// ---- 정보 (plan-r15 F8) ---------------------------------------------------------------------------------------------

private val FONT_NAMES = mapOf(
    "inter" to "Inter", "nunito" to "Nunito", "pretendard" to "Pretendard", "sourceserif4" to "Source Serif 4", "robotoslab" to "Roboto Slab",
    "sofiasansextracondensed" to "Sofia Sans Extra Condensed", "mplusrounded1c" to "M PLUS Rounded 1c", "bagelfatone" to "Bagel Fat One",
    "barlowcondensed" to "Barlow Condensed", "bigshouldersdisplay" to "Big Shoulders Display", "fredoka" to "Fredoka", "gowunbatang" to "Gowun Batang",
    "ibmplexmono" to "IBM Plex Mono", "jost" to "Jost", "jua" to "Jua", "nanumpenscript" to "Nanum Pen Script",
    "oswald" to "Oswald", "outfit" to "Outfit", "playfairdisplay" to "Playfair Display", "titanone" to "Titan One",
)

/** 정보: 권한, 개인정보 처리방침, 버전, (personal) 문제 해결, 글꼴 라이선스, then 처음 설정으로 behind one question. */
@Composable
fun AboutScreen(config: AppConfig, nav: Nav, env: SettingsEnv, back: () -> Unit) {
    var resetting by rememberSaveable { mutableStateOf(false) }
    val missing = Perms.wanted(config, env.granted)
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val adConsent = remember { kr.dot.sb.data.AdGate.consentAsked(ctx) }
    Page(stringResource(R.string.more_about_title), back) {
        Section(stringResource(R.string.lang_title)) { item { LanguagePicker(Modifier.fillMaxWidth().padding(16.dp)) } }
        Section(null, footer = stringResource(R.string.more_about_footer)) {
            item { NavRow(stringResource(R.string.more_perms_title), { nav.push(Routes.PERMS) }, badge = if (missing.isEmpty()) stringResource(R.string.more_perms_badge_ok) else pluralStringResource(R.plurals.more_perms_needed, missing.size, missing.size), badgeOk = missing.isEmpty()) }
            item { val uri = androidx.compose.ui.platform.LocalUriHandler.current; NavRow(stringResource(R.string.more_privacy), { runCatching { uri.openUri(PRIVACY_URL) } }) }
            if (adConsent) item {
                NavRow(stringResource(R.string.more_ad_consent), {
                    kr.dot.sb.data.AdGate.openConsent(ctx) { android.widget.Toast.makeText(ctx, R.string.more_ad_consent_failed, android.widget.Toast.LENGTH_LONG).show() }
                })
            }
            // Open-Meteo's licence (CC BY 4.0) asks for a visible link next to the data's use
            item { val uri = androidx.compose.ui.platform.LocalUriHandler.current; NavRow(stringResource(R.string.more_weather_source), { runCatching { uri.openUri("https://open-meteo.com/") } }) }
            item { val uri = androidx.compose.ui.platform.LocalUriHandler.current; NavRow(stringResource(R.string.more_rate), { runCatching { uri.openUri("https://play.google.com/store/apps/details?id=kr.dot.standscreen") } }) }
            item { Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) { T(stringResource(R.string.more_version), 16.sp, 500, SK.text, Modifier.weight(1f)); T(env.versionName, 16.sp, 500, SK.muted) } }
        }
        // r14 B8: the trail is for the operator (no adb); the public build writes it but does not show it
        if (kr.dot.sb.BuildConfig.FLAVOR == "personal") {
            Section("문제 해결", footer = "충전기를 꽂으면 최근 켜짐 기록이 여기에 남아요.") {
                item {
                    val trail = remember { env.chargeTrail() }
                    Column(Modifier.fillMaxWidth().padding(16.dp)) {
                        T("최근 켜짐 기록", 16.sp, 500, SK.text)
                        T(if (trail.isEmpty()) "아직 기록이 없어요" else trail.joinToString("\n"), 14.sp, 400, SK.muted, Modifier.padding(top = 6.dp), lineHeight = 22.sp)
                    }
                }
                // plan-r15 Order step 2: the measurement round's log, read-only, newest first; 복사 for sending it on
                item {
                    var lines by remember { mutableStateOf(env.measureLog()) }
                    val clip = androidx.compose.ui.platform.LocalClipboardManager.current
                    val ctx = androidx.compose.ui.platform.LocalContext.current
                    Column(Modifier.fillMaxWidth().padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            T("측정 기록", 16.sp, 500, SK.text, Modifier.weight(1f))
                            if (lines.isNotEmpty()) {
                                ActionButton("복사", { clip.setText(androidx.compose.ui.text.AnnotatedString(lines.joinToString("\n"))) }, primary = false)
                                androidx.compose.foundation.layout.Spacer(Modifier.width(8.dp))
                                ActionButton("지우기", { kr.dot.sb.platform.Measure.clear(ctx); lines = emptyList() }, primary = false)
                            }
                        }
                        T(if (lines.isEmpty()) "아직 기록이 없어요" else lines.joinToString("\n"), 12.sp, 400, SK.muted, Modifier.padding(top = 6.dp), lineHeight = 17.sp)
                    }
                }
            }
        }
        Section(stringResource(R.string.more_fonts_title), footer = stringResource(R.string.more_fonts_footer)) {
            env.licenseNames.forEach { file ->
                item {
                    var open by remember { mutableStateOf(false) }
                    val key = file.removeSuffix(".txt").substringAfter('-').lowercase()
                    Column(Modifier.fillMaxWidth().clickable { open = !open }.padding(horizontal = 16.dp, vertical = 14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            T(FONT_NAMES[key] ?: key, 16.sp, 500, SK.text, Modifier.weight(1f))
                            Icon(if (open) Ic.UP else Ic.DOWN, SK.muted, 20.dp)
                        }
                        if (open) T(env.licenseText(file).trim(), 12.sp, 400, SK.muted, Modifier.padding(top = 10.dp), lineHeight = 17.sp)
                    }
                }
            }
        }
        Gap(24.dp)
        ActionButton(stringResource(R.string.more_reset), { resetting = true }, Modifier.fillMaxWidth(), danger = true)
    }
    if (resetting) androidx.compose.material3.AlertDialog(
        shape = RoundedCornerShape(8.dp),
        onDismissRequest = { resetting = false },
        containerColor = SK.surface,
        title = { T(stringResource(R.string.more_reset_q), 18.sp, 700) },
        text = { T(stringResource(R.string.more_reset_body), 15.sp, 400, SK.muted, lineHeight = 21.sp) },
        confirmButton = { ActionButton(stringResource(R.string.more_reset_go), { resetting = false; env.onReset() }, danger = true) },
        dismissButton = { ActionButton(stringResource(R.string.more_cancel), { resetting = false }, primary = false) },
    )
}

/** plan-r13 B5 "밤에도 알림 오면 화면 켜기": the inverse of the stored [AppConfig.nightNotifQuiet]; off while 끄지 않기. */
internal object NightWake {
    fun shown(c: AppConfig): Boolean = !c.nightNotifQuiet && c.displayOff != DisplayOff.NEVER
    fun set(c: AppConfig, on: Boolean): AppConfig = c.copy(nightNotifQuiet = !on)
}

/** plan-r13 B4 어두움 정도: a lux threshold on a 1 (bright, [HI] lx) .. 20 (dark, [LO] lx) log scale; stored as lux. */
internal object DarkLevel {
    const val LO = 1f
    const val HI = 40f
    private val span = kotlin.math.ln(HI / LO)

    fun of(lux: Float): Float = 1f + 19f * kotlin.math.ln(HI / lux.coerceIn(LO, HI)) / span

    /** Rounded to 0.1 lx (the stored value). */
    fun lux(level: Float): Float = (HI * kotlin.math.exp(-span * (level.coerceIn(1f, 20f) - 1f) / 19f) * 10f).let { kotlin.math.round(it) / 10f }
}
