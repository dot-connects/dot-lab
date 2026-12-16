package kr.dot.sb.settings

import androidx.compose.ui.res.stringResource
import kr.dot.sb.R
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.aspectRatio
import kr.dot.sb.ui.theme.clockStyle
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kr.dot.sb.model.AppConfig
import kr.dot.sb.model.Board
import kr.dot.sb.model.BoardBg
import kr.dot.sb.model.DisplayOff
import kr.dot.sb.model.Layout
import kr.dot.sb.model.NightMode
import kr.dot.sb.model.Theme
import kr.dot.sb.model.UnfoldAction
import kr.dot.sb.ui.board.BoardView
import kr.dot.sb.ui.state.StandbyActions
import kr.dot.sb.ui.theme.withBoardBg
import kr.dot.sb.ui.theme.withTheme
import kr.dot.sb.ui.theme.withThemeEdit
import kr.dot.sb.ui.theme.applyMyTheme
import kr.dot.sb.ui.theme.Look
import kr.dot.sb.ui.theme.StripPick
import kr.dot.sb.ui.theme.switchLook
import kr.dot.sb.ui.theme.renameMyTheme
import kr.dot.sb.ui.theme.deleteMyTheme
import kr.dot.sb.model.MyTheme
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.foundation.gestures.detectTapGestures

/** The fixed first three pages (spec §1c) plus user boards, as the editor and the carousel list them. */
internal fun widgetsBoard(c: AppConfig) = BoardOps.fit(Board(BoardOps.WIDGETS, kr.dot.sb.model.NewNames.widgetsPage, Layout.TWO, listOf(c.widgetLeft, c.widgetRight)))

/** plan-r15 B2: the privacy policy, published from the dot-lab repo (GitHub Pages). */
internal const val PRIVACY_URL = "https://dot-connects.github.io/dot-lab/works/2026-11-09-standby/page/privacy.html"

/**
 * Home (r5 "받침대 위의 물건", mockups/redesign-r5/obj.html): the title with [지금 보기] beside it, this phone on its stand
 * showing the pages that are on, then 보이는 모습 (시계 · 테마 · 페이지 as picture cards) and 켜지는 방식 (자동으로
 * 켜기·끄기 with the screen-saver warning inside it, 밤 화면, 카드), then 팁 and 정보 as two links.
 */
@Composable
fun HomeScreen(config: AppConfig, nav: Nav, env: SettingsEnv) {
    val missing = env.missing
    val need = stringResource(R.string.clock_need_setup)
    Page(
        stringResource(R.string.app_name), null, preview = Preview(config, pageSlides(config), initial = Pages.start(config)),
        action = { PlayPill(stringResource(R.string.clock_show_now), env.onShowNow) },
    ) {
        HomeHeading(stringResource(R.string.clock_home_look))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ClockCard(config, Modifier.weight(1.12f)) { nav.push(Routes.CLOCKS) }
            ThemeCard(config, Modifier.weight(1f)) { nav.push(Routes.THEME) }
        }
        PagesCard(config, Modifier.padding(top = 10.dp)) { nav.push(Routes.PAGES) }
        HomeHeading(stringResource(R.string.clock_home_start))
        Group {
            item {
                val saver = Perm.SCREEN_SAVER in missing
                val badge = if (config.startOnCharge && Perm.CHARGE_START.any { it in missing }) need else null
                val v = stringResource(if (config.startOnCharge) R.string.clock_on_charge else R.string.clock_manual)
                HowRow(
                    stringResource(R.string.clock_auto_onoff), if (saver) stringResource(R.string.clock_saver_warn) else v, Ic.BOLT, { nav.push(Routes.ONOFF) },
                    alert = saver || badge != null,
                ) {
                    if (saver) AccentPill(Perm.SCREEN_SAVER.button) { env.onPerm(Perm.SCREEN_SAVER) }
                    else if (badge != null) Pill(badge, SK.danger)
                }
            }
            item { HowRow(stringResource(R.string.clock_night_screen), nightValue(config), null, { nav.push(Routes.NIGHT) }, glyph = { HomeIcon(kr.dot.sb.ui.cards.Ic.MOON) }) }
            item {
                // operator 2026-11-18: 사진 (the folders) moved into 카드 › 추억; its "설정 필요" shows on 카드
                val used = kr.dot.sb.data.Needs.photos(config) || kr.dot.sb.data.Needs.memory(config)
                // operator 2026-11-19: 알림·알람 live in 카드 now, so their missing permission shows here too
                val alerts = (config.showNotifications || config.alarmScreen) && Perm.NOTIFICATIONS in missing
                val badge = alerts || used && config.photoFolders.isEmpty()
                HowRow(stringResource(R.string.clock_cards), stringResource(R.string.clock_cards_sub), Ic.GEAR, { nav.push(Routes.CARD_LIST) }) { if (badge) Pill(need, SK.danger) }
            }
        }
        // 팁 and 정보: two quiet links at the foot (operator 2026-11-18: 정보 shows "권한 n개 필요" while one is missing)
        Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val res = androidx.compose.ui.platform.LocalContext.current.resources
            val fresh = Tip.entries.count { it.name !in config.tipsSeen }
            FootLink(Ic.TIP, stringResource(R.string.clock_tips_title), if (fresh > 0) res.getQuantityString(R.plurals.clock_new_tips, fresh, fresh) else null, false) { nav.push(Routes.TIPS) }
            val perms = Perms.forConfig(config).count { env.granted[it] != true }
            FootLink(Ic.INFO, stringResource(R.string.clock_about), if (perms > 0) res.getQuantityString(R.plurals.clock_perms_needed, perms, perms) else env.versionName.ifEmpty { null }, perms > 0) { nav.push(Routes.ABOUT) }
        }
    }
}

/** A Home group heading: 18 sp, heavy, more air above than below. */
@Composable
private fun HomeHeading(text: String) = T(text, 18.sp, 800, SK.text, Modifier.padding(start = 6.dp, top = 30.dp, bottom = 12.dp))

/** The coral 지금 보기 pill in the title bar (the one confident accent on Home). */
@Composable
private fun PlayPill(text: String, onClick: () -> Unit) {
    Row(
        Modifier.heightIn(min = 48.dp).padding(vertical = 4.dp).clip(RoundedCornerShape(50)).background(SK.accent).clickable(onClick = onClick).padding(start = 12.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.foundation.Canvas(Modifier.size(14.dp)) {
            val s = size.minDimension
            drawPath(androidx.compose.ui.graphics.Path().apply { moveTo(s * 0.18f, s * 0.08f); lineTo(s * 0.92f, s * 0.5f); lineTo(s * 0.18f, s * 0.92f); close() }, SK.onAccent)
        }
        T(text, 14.sp, 800, SK.onAccent, Modifier.padding(start = 7.dp), maxLines = 1)
    }
}

/** A small coral action inside a row (끄러 가기). */
@Composable
private fun AccentPill(text: String, onClick: () -> Unit) {
    Box(Modifier.heightIn(min = 36.dp).clip(RoundedCornerShape(50)).background(SK.accent).clickable(onClick = onClick).padding(horizontal = 13.dp), Alignment.Center) {
        T(text, 13.sp, 800, SK.onAccent, maxLines = 1)
    }
}

/** A white card that opens [onClick]; [title] and [sub] under the picture. */
@Composable
private fun LookCard(title: String, sub: String, modifier: Modifier, onClick: () -> Unit, picture: @Composable () -> Unit) {
    Column(modifier.clip(RoundedCornerShape(26.dp)).background(SK.surface).clickable(onClickLabel = stringResource(R.string.clock_open, title), onClick = onClick).padding(12.dp)) {
        Box(Modifier.fillMaxWidth().clearAndSetSemantics {}) { picture() }   // reads as its title and sub, not "9:41" per card
        T(title, 16.sp, 800, SK.text, Modifier.padding(start = 4.dp, top = 12.dp), maxLines = 1)
        T(sub, 12.5.sp, 500, SK.muted, Modifier.padding(start = 4.dp, top = 2.dp), maxLines = 1)
    }
}

/** The look of this phone's own screen for a small picture (landscape, its real proportions). */
@Composable
private fun miniLook(config: AppConfig): PreviewLook {
    val (long, short) = screenDp()
    val state = remember(config) { Sample.state(config) }
    return PreviewLook(PreviewDevice.BAR, false, 0f, state, long, short)
}

@Composable
private fun ClockCard(config: AppConfig, modifier: Modifier, onClick: () -> Unit) {
    val face = config.myClocks.firstOrNull() ?: kr.dot.sb.model.FaceId.DIGITAL
    val look = miniLook(config)
    val more = config.myClocks.size - 1
    val faceName = stringResource(kr.dot.sb.ui.clock.spec(face).label)
    LookCard(stringResource(R.string.clock_title), if (more > 0) stringResource(R.string.clock_and_more, faceName, more) else faceName, modifier, onClick) {
        PreviewFrame(look.long, look.short, Modifier.fillMaxWidth(), radius = 12.dp) {
            kr.dot.sb.ui.clock.ClockFace(face, config.clockStyle(face), look.state, Modifier.fillMaxSize(), analog = config.analogStyle)
        }
    }
}

/** 테마: the picked look and two others fanned like cards on a table. */
@Composable
private fun ThemeCard(config: AppConfig, modifier: Modifier, onClick: () -> Unit) {
    val look = miniLook(config)
    val name = (StripPick.of(config) as? Look.Mine)?.my?.name ?: if (StripPick.of(config) == StripPick.Custom) stringResource(R.string.clock_custom_theme) else stringResource(config.theme.label)
    val others = Theme.entries.filter { it != config.theme }.take(2)
    LookCard(stringResource(R.string.clock_theme), name, modifier, onClick) {
        Box(Modifier.fillMaxWidth().aspectRatio(look.long.toFloat() / look.short / 1.12f)) {
            others.forEachIndexed { i, th ->
                val cfg = remember(config, th) { config.withTheme(th).withThemeEdit(th, null) }
                FanCard(cfg, look, Modifier.align(if (i == 0) Alignment.CenterStart else Alignment.CenterEnd), if (i == 0) -9f else 8f)
            }
            FanCard(config, look, Modifier.align(Alignment.Center), -1f, top = true)
        }
    }
}

@Composable
private fun FanCard(cfg: AppConfig, look: PreviewLook, modifier: Modifier, deg: Float, top: Boolean = false) {
    Box(
        modifier.fillMaxWidth(0.72f).graphicsLayer { rotationZ = deg }
            .shadow(if (top) 8.dp else 4.dp, RoundedCornerShape(9.dp)).clip(RoundedCornerShape(9.dp))
            .then(if (top) Modifier.border(2.dp, SK.surface, RoundedCornerShape(9.dp)) else Modifier),
    ) {
        kr.dot.sb.ui.theme.ProvideTheme(cfg) {
            PreviewFrame(look.long, look.short, Modifier.fillMaxWidth(), radius = 9.dp) {
                kr.dot.sb.ui.clock.ClockFace(kr.dot.sb.model.FaceId.DIGITAL, cfg.clockStyle(kr.dot.sb.model.FaceId.DIGITAL), look.state, Modifier.fillMaxSize(), analog = cfg.analogStyle)
            }
        }
    }
}

/** 페이지: the pages that are on as a strip of little screens, in pager order. */
@Composable
private fun PagesCard(config: AppConfig, modifier: Modifier, onClick: () -> Unit) {
    val look = miniLook(config)
    val slides = pageSlides(config).take(6)
    val all = Pages.all(config).size
    LookCard(stringResource(R.string.clock_pages), stringResource(R.string.clock_pages_on, Pages.visible(config).size, all), modifier.fillMaxWidth(), onClick) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            slides.forEach { s ->
                Box(Modifier.weight(1f)) {
                    PreviewFrame(look.long, look.short, Modifier.fillMaxWidth(), radius = 6.dp) { s.draw(this, look) }
                }
            }
            repeat(6 - slides.size) { androidx.compose.foundation.layout.Spacer(Modifier.weight(1f)) }
        }
    }
}

/** A 켜지는 방식 row: a 40 dp icon tile, title and its state, [end] (a pill or an action), a chevron. [alert] tints it coral. */
@Composable
private fun HowRow(
    title: String, sub: String, ic: Ic?, onClick: () -> Unit, alert: Boolean = false,
    glyph: (@Composable () -> Unit)? = null, end: @Composable () -> Unit = {},
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 68.dp).clickable(onClick = onClick).padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(14.dp)).background(if (alert) SK.alertTint else SK.bg), Alignment.Center) {
            if (glyph != null) glyph() else if (ic != null) Icon(ic, if (alert) SK.danger else SK.text, 21.dp)
        }
        Column(Modifier.weight(1f).padding(start = 14.dp, end = 8.dp)) {
            T(title, 15.5.sp, 700, SK.text, maxLines = 1)
            T(sub, 12.5.sp, 500, if (alert) SK.danger else SK.muted, Modifier.padding(top = 2.dp), maxLines = 2, lineHeight = 17.sp)
        }
        end()
        Icon(Ic.CHEVRON, SK.muted.copy(alpha = 0.7f), 18.dp, Modifier.padding(start = 6.dp))
    }
}


/** 팁 / 정보 at the foot: a quiet pill link; [alert] = a missing permission (red text). */
@Composable
private fun androidx.compose.foundation.layout.RowScope.FootLink(ic: Ic, title: String, value: String?, alert: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.weight(1f).heightIn(min = 52.dp).clip(RoundedCornerShape(18.dp)).background(SK.surface).clickable(onClick = onClick).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(ic, SK.text, 19.dp)
        T(title, 14.5.sp, 700, SK.text, Modifier.padding(start = 8.dp), maxLines = 1)
        if (value != null) T(value, 12.5.sp, 600, if (alert) SK.danger else SK.muted, Modifier.weight(1f).padding(start = 8.dp), maxLines = 1, align = TextAlign.End)
    }
}

/** 밤 화면's value on Home and in its own radios: 끔 / 방이 어두워지면 / 밤 10시~아침 7시. */
@Composable
internal fun nightValue(c: AppConfig): String = when (c.nightMode) {
    NightMode.OFF -> stringResource(R.string.model_off)
    NightMode.AUTO -> stringResource(R.string.clock_night_dark)
    NightMode.SCHEDULE -> stringResource(R.string.clock_night_range, hourWords(c.nightStartHour), hourWords(c.nightEndHour))
}

/** An hour in words (plan-r15 F7): 22 -> night 10, 7 -> morning 7, 13 -> day 1, 0 -> night 12 (Korean day-part words; English AM/PM). */
@Composable
internal fun hourWords(h: Int): String {
    val twelve = (h % 12).let { if (it == 0) 12 else it }
    val res = when (h) {
        in 5..9 -> R.string.clock_hour_morning
        in 10..11 -> R.string.clock_hour_day_am
        in 12..16 -> R.string.clock_hour_day_pm
        in 17..19 -> R.string.clock_hour_evening
        in 20..23 -> R.string.clock_hour_night_pm
        else -> R.string.clock_hour_night_am
    }
    return stringResource(res, twelve)
}

/** A cards-set glyph as a settings row icon (outlined, in the accent). */
@Composable
private fun HomeIcon(ic: kr.dot.sb.ui.cards.Ic) =
    kr.dot.sb.ui.cards.IconView(ic, SK.text, Modifier.size(22.dp), bg = SK.surface, stroke = true)

/**
 * 테마 (mockup SCREENS.theme, plan-r13 A4, plan-r15 F1): the theme strip (내 테마 · built-ins · ＋ 직접 만들기), 배경,
 * the pull-down tip. The preview swipes on to every page. Colours and shapes live in 직접 만들기.
 */
@Composable
fun ThemeScreen(config: AppConfig, update: Update, nav: Nav, back: () -> Unit) {
    Page(stringResource(R.string.clock_theme), back, preview = Preview(config, pageSlides(config), initial = Pages.start(config))) {
        ThemePicker(config, update, { nav.push(Routes.THEME_CUSTOM) }) { name -> nav.push(Routes.themeEdit(name)) }
        TipLine(Tip.PULL_DOWN.line)
        Section(stringResource(R.string.clock_background), footer = stringResource(R.string.clock_background_footer)) {
            item {
                ControlRow(null) {
                    // 단색 is folded into 직접 만들기's colours: its chip shows only while it is the stored choice
                    val bgs = BoardBg.entries.filter { it != BoardBg.SOLID || it == config.boardBg }
                    ChipFlow(bgs.map { stringResource(it.label) }, bgs.indexOf(config.boardBg), { i -> update { it.withBoardBg(bgs[i]) } })
                    // plan-r15 B1: 내 사진 흐리게 draws the picked folders' photos; none picked = the plain ground
                    if (config.boardBg == BoardBg.PHOTO_BLUR && config.photoFolders.isEmpty()) {
                        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            T(stringResource(R.string.clock_choose_folder), 14.sp, 500, SK.muted, Modifier.weight(1f))
                            ActionButton(stringResource(R.string.clock_choose), { nav.push(Routes.PHOTOS) }, primary = false)
                        }
                    }
                    if (config.boardBg == BoardBg.SOLID) {
                        ColorPalette(config.boardBgColor, { c -> update { it.withBoardBg(BoardBg.SOLID, c) } }, BG_SWATCHES, Modifier.padding(top = 8.dp))
                    }
                }
            }
        }
    }
}

/** Dark picks for the "단색" board background (light ones would fight the dark themes' ink); the picker does the rest. */
internal val BG_SWATCHES = listOf(0xFF1A1430, 0xFF101C2A, 0xFF13241A, 0xFF2A1A12, 0xFF26142A, 0xFF1E1E20)

/**
 * "테마" row (spec-r9 §2): every [Theme] as the real widgets page drawn in it with its name under it (operator 11-14:
 * names on), in a horizontal scroll, so what you tap is what StandBy shows. r11: 내 테마 come first with their names.
 * plan-r15 F9: each 내 테마 has a visible ⋯ (이름 바꾸기 / 지우기) instead of a long-press menu. r13 (plan-r13 A1): the
 * marked tile is [StripPick]; built-in tiles show the theme unedited; [＋ 직접 만들기] at the end ([onCustom]) is marked
 * "저장 전" while the look holds an edit saved nowhere, and every tap first asks then ([UnsavedGuard]). r14 B5: the marked
 * 내 테마 wears a veil and a pencil; tapping it opens 직접 만들기 in 꾸미기 mode for it ([onEdit]).
 */
@Composable
private fun ThemePicker(config: AppConfig, update: Update, onCustom: () -> Unit, onEdit: (String) -> Unit) {
    val state = remember(config.city, config.use24h) { Sample.state(config) }
    val board = remember(config.widgetLeft, config.widgetRight) { widgetsBoard(config) }
    val acc = LocalAccent.current
    val pick = StripPick.of(config)
    var guard by remember { mutableStateOf<Look?>(null) }
    var menu by remember { mutableStateOf<MyTheme?>(null) }
    var renaming by remember { mutableStateOf<MyTheme?>(null) }
    var deleting by remember { mutableStateOf<MyTheme?>(null) }
    fun tap(to: Look) {
        menu = null
        if (pick == StripPick.Custom) guard = to else update { it.switchLook(to) }
    }
    Column(Modifier.fillMaxWidth().padding(top = 26.dp)) {
        T(stringResource(R.string.clock_theme), 18.sp, 800, SK.text, Modifier.padding(start = 6.dp, bottom = 12.dp))
        // r5: every look as a big tile, two to a row (내 테마 first, then the built-ins, then ＋ 직접 만들기)
        val tiles = buildList<@Composable (Modifier) -> Unit> {
            config.myThemes.forEach { m ->
                add { mod ->
                    val cfg = remember(config, m) { config.applyMyTheme(m) }
                    val on = pick == Look.Mine(m)
                    Box(mod) { ThemeThumb(cfg, board, state, m.name, on, acc, { if (on) { menu = null; onEdit(m.name) } else tap(Look.Mine(m)) }, onMore = { menu = if (menu == m) null else m }, pencil = on, wide = true) }
                }
            }
            Theme.entries.forEach { th ->
                add { mod ->
                    val cfg = remember(config, th) { config.withTheme(th).withThemeEdit(th, null) }
                    Box(mod) { ThemeThumb(cfg, board, state, stringResource(th.label), pick == Look.Builtin(th), acc, { tap(Look.Builtin(th)) }, wide = true) }
                }
            }
            add { mod ->
                val custom = pick == StripPick.Custom
                Box(mod) { ThemeThumb(if (custom) config else null, board, state, stringResource(R.string.clock_create_own), custom, acc, onCustom, badge = if (custom) stringResource(R.string.clock_unsaved) else null, wide = true) }
            }
        }
        tiles.chunked(2).forEachIndexed { r, row ->
            Row(Modifier.fillMaxWidth().padding(top = if (r == 0) 0.dp else 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { it(Modifier.weight(1f)) }
                if (row.size == 1) androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
            }
        }
        menu?.let { m ->
            InlineAsk(m.name) {
                ActionButton(stringResource(R.string.clock_rename), { menu = null; renaming = m }, primary = false)
                ActionButton(stringResource(R.string.clock_delete), { menu = null; deleting = m }, primary = false, danger = true)
                ActionButton(stringResource(R.string.clock_close), { menu = null }, primary = false)
            }
        }
    }
    guard?.let { to -> UnsavedGuard(config, update, to, { guard = null }) }
    deleting?.let { m -> DeleteDialog(stringResource(R.string.clock_delete_theme, m.name), { deleting = null }) { update { c -> c.deleteMyTheme(m) } } }
    renaming?.let { m ->
        NameDialog(stringResource(R.string.clock_rename), m.name, { renaming = null }, taken = config.myThemes - m, unique = true) { name ->
            renaming = null
            update { c -> c.renameMyTheme(m, name) }
        }
    }
}

/**
 * One thumbnail of the strip: the widgets page drawn with [cfg] (null = a "＋" box), [name] under it, [badge] over the
 * bottom of the picture. [onMore] = a 내 테마: a ⋯ button beside the name opens its menu. [pencil]: a dark veil and a
 * pencil over the picture.
 */
@Composable
internal fun ThemeThumb(
    cfg: AppConfig?, board: Board, state: kr.dot.sb.ui.state.StandbyState, name: String, on: Boolean, acc: androidx.compose.ui.graphics.Color,
    onTap: () -> Unit, onMore: (() -> Unit)? = null, badge: String? = null, pencil: Boolean = false,
    /** First run: the tile takes its cell's width. */
    wide: Boolean = false,
) {
    val menuDesc = stringResource(R.string.clock_menu_open, name)
    SelectCell(on, if (wide) Modifier.fillMaxWidth() else Modifier.width(132.dp), onTap, label = stringResource(R.string.clock_select, name)) {
        Box(Modifier.fillMaxWidth()) {
            // r5: the tile has this phone's own proportions
            val (long, short) = screenDp()
            if (cfg != null) kr.dot.sb.ui.theme.ProvideTheme(cfg) {
                // silent to TalkBack: the tile reads as its name (below), not the thumbnail's clock and cards
                PreviewFrame(long, short, Modifier.fillMaxWidth().clearAndSetSemantics {}, radius = 11.dp) {
                    BoardView(board, state, cfg, StandbyActions.NONE, Modifier.fillMaxSize())
                }
            } else Box(
                Modifier.fillMaxWidth().aspectRatio(long.toFloat() / short).clip(RoundedCornerShape(11.dp))
                    .background(SK.surface2),
                Alignment.Center,
            ) { T("＋", 28.sp, 500, SK.muted) }
            if (badge != null) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp)) { Pill(badge, acc, filled = true) }
            if (pencil) Box(Modifier.matchParentSize().clip(RoundedCornerShape(11.dp)).background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.55f)), Alignment.Center) {
                Box(Modifier.size(38.dp).clip(CircleShape).background(acc), Alignment.Center) { Icon(Ic.EDIT, SK.onAccent, 20.dp) }
            }
            // the thumbnail's own cards must not take the tap
            Box(Modifier.matchParentSize().clearAndSetSemantics {}.clickable(onClick = onTap))   // silent: the tile itself is the button
        }
        if (onMore == null) StripLabel(name, on, acc)
        else Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { StripLabel(name, on, acc) }
            Box(Modifier.size(36.dp).clip(CircleShape).clickable(onClickLabel = menuDesc, onClick = onMore).semantics { contentDescription = menuDesc }, Alignment.Center) { Icon(Ic.MORE, SK.muted, 20.dp) }
        }
    }
}
/** An inline question under the strip: a line of text and its buttons. */
@Composable
private fun InlineAsk(text: String, buttons: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(6.dp)).background(SK.surface).padding(12.dp)) {
        T(text, 15.sp, 600, SK.text, Modifier.padding(bottom = 8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { buttons() }
    }
}
