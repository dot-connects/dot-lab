package kr.dot.sb.settings

import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import kr.dot.sb.R
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kr.dot.sb.data.UsageFeature
import kr.dot.sb.model.AppConfig
import kr.dot.sb.model.Board
import kr.dot.sb.model.CardType
import kr.dot.sb.model.Layout
import kr.dot.sb.ui.board.BoardView
import kr.dot.sb.ui.state.StandbyActions

/** Shared settings destinations for card types. */
internal fun cardRoute(t: CardType): String = when (t) {
    CardType.NOTIF -> Routes.NOTIF
    CardType.ALARM -> Routes.ALARM
    CardType.MEMORIES -> Routes.PHOTOS
    // 오늘 일정 and 달력 share one screen (the calendar picker)
    CardType.AGENDA -> Routes.card(CardType.CALENDAR)
    else -> Routes.card(t)
}

/** Cards with settings are enabled in the card list. */
internal fun hasCardSettings(t: CardType): Boolean = when (t) {
    CardType.APPS -> true
    CardType.USAGE -> UsageFeature.enabled
    CardType.CLOCK, CardType.WEATHER, CardType.NOTIF, CardType.ALARM, CardType.SLEEP, CardType.AGENDA, CardType.CALENDAR,
    CardType.DDAY, CardType.TIMER, CardType.MUSIC, CardType.MEMORIES -> true
    else -> false
}

/** Validate saved per-instance app routes before opening the shared settings. */
internal fun legacyCardRoute(route: String, config: AppConfig): String? {
    val parts = route.split(':')
    if (parts.size != 4 || parts[0] != "apps") return null
    val slots = if (parts[1] == BoardOps.WIDGETS) listOf(config.widgetLeft, config.widgetRight)
        else config.boards.firstOrNull { it.id == parts[1] }?.slots ?: return null
    val slot = parts[2].toIntOrNull() ?: return null
    val index = parts[3].toIntOrNull() ?: return null
    return Routes.card(CardType.APPS).takeIf { slots.getOrNull(slot)?.getOrNull(index) == CardType.APPS }
}

@Composable
fun CardListScreen(config: AppConfig, nav: Nav, back: () -> Unit) {
    Page(stringResource(R.string.board_cards), back) {
        Section(null) {
            // operator 2026-11-19: no 시계 row (시계 has its own home row), 오늘 일정 and 달력 are one row
            // the usage card exists only in the personal build
            CardType.entries.filter { it != CardType.CLOCK && it != CardType.AGENDA && (it != CardType.USAGE || UsageFeature.enabled) }.forEach { type ->
                item {
                    val enabled = hasCardSettings(type)
                    // operator 2026-11-18: 추억 is where the photo folders live (photos page, 사진 위 시간, 사진 흐림 use them too)
                    val photos = type == CardType.MEMORIES
                    val needPhotos = photos && config.photoFolders.isEmpty() && (kr.dot.sb.data.Needs.photos(config) || kr.dot.sb.data.Needs.memory(config))
                    NavRow(if (photos) stringResource(R.string.board_memories_photos) else if (type == CardType.CALENDAR) stringResource(R.string.board_agenda_calendar) else stringResource(type.label), { nav.push(Routes.card(type)) }, enabled = enabled,
                        subtitle = if (!enabled) stringResource(R.string.board_nothing_to_set) else if (photos) stringResource(R.string.board_memories_sub) else null,
                        value = if (photos && !needPhotos) pluralStringResource(R.plurals.board_folders_count, config.photoFolders.size, config.photoFolders.size) else null,
                        badge = if (needPhotos) stringResource(R.string.board_setup_needed) else null,
                        lead = {
                            val icon = when (type) {
                                CardType.CLOCK, CardType.ALARM -> kr.dot.sb.ui.cards.Ic.ALARM
                                CardType.MUSIC -> kr.dot.sb.ui.cards.Ic.NOTE
                                CardType.TIMER -> kr.dot.sb.ui.cards.Ic.TIMER
                                CardType.SLEEP -> kr.dot.sb.ui.cards.Ic.SOUND
                                CardType.DDAY, CardType.AGENDA, CardType.CALENDAR -> kr.dot.sb.ui.cards.Ic.CALENDAR
                                CardType.USAGE -> kr.dot.sb.ui.cards.Ic.USAGE
                                CardType.WEATHER -> kr.dot.sb.ui.cards.Ic.SUN
                                CardType.MEMORIES -> kr.dot.sb.ui.cards.Ic.PHOTO
                                CardType.NOTIF -> kr.dot.sb.ui.cards.Ic.BELL
                                CardType.BATTERY -> kr.dot.sb.ui.cards.Ic.BATT
                                CardType.APPS -> null
                            }
                            if (icon == null) Icon(Ic.PAGES, LocalAccent.current, 22.dp)
                            else kr.dot.sb.ui.cards.IconView(icon, SK.text, Modifier.size(22.dp), bg = SK.surface, stroke = true)
                        })
                }
            }
        }
    }
}

/** One card's settings (route "card:TYPE"): the card alone as the preview, then its sections. */
@Composable
fun CardScreen(type: CardType, config: AppConfig, update: Update, nav: Nav, env: SettingsEnv, back: () -> Unit) {
    val title = if (type == CardType.CALENDAR) stringResource(R.string.board_agenda_calendar) else stringResource(type.label)
    val slide = Slide(stringResource(type.label)) { l -> BoardView(Board("card", stringResource(type.label), Layout.ONE, listOf(listOf(type))), l.state, config, StandbyActions.NONE, Modifier.fillMaxSize()) }
    // D-day: the add row's date and its wheel sheet (over the page, not inside its scroll)
    var date by rememberSaveable { mutableStateOf(env.today()) }
    var picking by rememberSaveable { mutableStateOf(false) }
    var city by rememberSaveable { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
    Page(title, back, preview = Preview(config, listOf(slide))) {
        when (type) {
            CardType.CLOCK -> Section(null, footer = stringResource(R.string.board_clock_footer)) {
                item {
                    val faces = kr.dot.sb.ui.clock.ClockRegistry.boardPages(config.myClocks)
                    val selected = kr.dot.sb.ui.clock.ClockRegistry.cardFace(config.clockCardFace ?: kr.dot.sb.model.FaceId.DIGITAL, config.myClocks)
                    ControlRow(stringResource(R.string.board_clock_style)) {
                        ChipFlow(faces.map { stringResource(kr.dot.sb.ui.clock.spec(it).label) }, faces.indexOf(selected), { i -> update { it.copy(clockCardFace = faces[i]) } })
                    }
                }
                item { NavRow(stringResource(R.string.board_clock_customize), { nav.push(Routes.clock(kr.dot.sb.ui.clock.ClockRegistry.cardFace(config.clockCardFace ?: kr.dot.sb.model.FaceId.DIGITAL, config.myClocks))) }) }
            }
            CardType.TIMER -> FocusSection(config, update)
            CardType.DDAY -> DDaySection(config, update, env, date) { picking = true }
            CardType.CALENDAR, CardType.AGENDA -> {
                // 11-30: the card arrows on the board switch this too
                if (type == CardType.CALENDAR) Section(null, footer = stringResource(R.string.board_calendar_footer)) {
                    item {
                        val styles = kr.dot.sb.model.CalendarStyle.entries
                        ControlRow(stringResource(R.string.board_calendar_style)) { Segmented(styles.map { stringResource(it.label) }, config.calendarStyle.ordinal, { i -> update { it.copy(calendarStyle = styles[i]) } }) }
                    }
                    if (config.calendarStyle == kr.dot.sb.model.CalendarStyle.BIG_DATE) {
                        item { ColorRow(stringResource(R.string.board_accent_color), config.calendarAccent ?: 0xFFD0382D) { v -> update { it.copy(calendarAccent = v) } } }
                        item { SwitchRow(stringResource(R.string.board_calendar_paper), config.calendarPaper, { v -> update { it.copy(calendarPaper = v) } }, subtitle = stringResource(R.string.board_calendar_paper_sub)) }
                    }
                }
                CalendarSection(config, update, env)
            }
            CardType.USAGE -> UsageSection(config, update)
            CardType.SLEEP -> SoundSection(config, update, env)
            CardType.WEATHER -> Section(null, footer = stringResource(R.string.board_weather_footer)) {
                item { NavRow(stringResource(R.string.board_weather_region), { city = true }, value = config.city.name) }
            }
            CardType.MUSIC -> Section(null, footer = stringResource(R.string.board_music_footer)) { item { PermLine(Perm.NOTIFICATIONS) } }
            else -> T(stringResource(R.string.board_card_ready), 15.sp, 500, SK.muted, Modifier.fillMaxWidth().padding(top = 24.dp, start = 16.dp))
        }
    }
    if (picking) DDayDateSheet(env.today(), date, { picking = false }) { date = it; picking = false }
    if (city) CitySheet(stringResource(R.string.board_weather_region), taken = emptySet(), onDismiss = { city = false }) { c -> update { it.copy(city = c) }; city = false }
    }
}
