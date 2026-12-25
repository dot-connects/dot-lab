package kr.dot.sb.settings

import kr.dot.sb.ui.board.currentFace
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import kr.dot.sb.R
import kr.dot.sb.data.UsageFeature
import kr.dot.sb.ui.theme.clockStyle
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kr.dot.sb.model.AppConfig
import kr.dot.sb.model.AppSource
import kr.dot.sb.model.Board
import kr.dot.sb.model.CardType
import kr.dot.sb.model.ClockStyle
import kr.dot.sb.model.FaceId
import kr.dot.sb.model.Layout
import kr.dot.sb.model.SlotOptions
import kr.dot.sb.ui.theme.drawnTheme
import androidx.compose.material3.Switch
import androidx.compose.ui.draw.alpha
import kr.dot.sb.model.PHOTO_INTERVAL_SEC
import kr.dot.sb.ui.board.BoardView
import kr.dot.sb.ui.state.StandbyActions
import java.util.Collections
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.CustomAccessibilityAction
import kotlin.math.roundToInt

private fun <T> List<T>.moved(i: Int, d: Int): List<T> {
    val j = i + d
    if (i !in indices || j !in indices) return this
    return toMutableList().also { Collections.swap(it, i, j) }
}

// ---- 페이지와 카드 --------------------------------------------------------------------------------------------------

/** The three fixed pages by name, then my boards' own (stored) names. Index: 0 default page, 1 photos, 2 clock. */
@Composable
internal fun pageName(p: PageRef): String = p.board?.name ?: stringResource(when (p.index) { 0 -> R.string.board_page_widgets; 1 -> R.string.board_page_photos; else -> R.string.board_page_clock })

/**
 * plan-r15 F5 slot names by place instead of number ("왼쪽 칸", "오른쪽 위 칸"), read off the layout's landscape
 * rectangles: a slot narrower than the screen is 왼쪽 / 가운데 / 오른쪽, one shorter than it 위 / 아래.
 */
@Composable
internal fun slotNames(layout: Layout): List<String> {
    val left = stringResource(R.string.board_slot_left)
    val right = stringResource(R.string.board_slot_right)
    val center = stringResource(R.string.board_slot_center)
    val top = stringResource(R.string.board_slot_top)
    val bottom = stringResource(R.string.board_slot_bottom)
    val plain = stringResource(R.string.board_slot_plain)
    val w = 800f
    val h = 480f
    return LayoutGeo.slots(layout, w, h).map { r ->
        val cx = r.x + r.w / 2
        val cy = r.y + r.h / 2
        val across = if (r.w > w * 0.7f) null else if (cx < w * 0.4f) left else if (cx > w * 0.6f) right else center
        val up = if (r.h > h * 0.7f) null else if (cy < h / 2) top else bottom
        val name = when {
            across != null && up != null -> stringResource(R.string.board_slot_two, across, up)
            across != null || up != null -> stringResource(R.string.board_slot_one, across ?: up!!)
            else -> plain
        }
        name.replaceFirstChar { it.uppercase() }
    }
}

/**
 * 페이지와 카드 (plan-r15 F5): 처음 보이는 페이지, then every page as thumbnail + name + chevron; [편집] turns the rows
 * into on/off switches (시계 always on) and drag handles for my pages (the fixed three stay first). [페이지 추가] =
 * 빈 페이지 or a recommended page that is not in the list.
 */
@Composable
fun PagesScreen(config: AppConfig, update: Update, nav: Nav, back: () -> Unit) {
    val adGate = kr.dot.sb.data.rememberAdGate()
    val state = remember(config.styles, config.boards, config.widgetLeft, config.widgetRight, config.city, config.use24h) { Sample.state(config) }
    var adding by remember { mutableStateOf(false) }
    var starting by remember { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf(false) }
    val visible = Pages.visible(config)
    val start = visible.getOrNull(Pages.start(config))
    val face = currentFace(config)
    Box(Modifier.fillMaxSize()) {
        Page(stringResource(R.string.board_pages), back) {
            Section(null) { item { NavRow(stringResource(R.string.board_start_page), { starting = true }, value = if (config.startFixed) start?.let { pageName(it) } else stringResource(R.string.board_start_last)) } }
            Row(Modifier.fillMaxWidth().padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                T(stringResource(R.string.board_pages), 18.sp, 800, SK.text, Modifier.weight(1f).padding(start = 6.dp))
                Box(Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).clickable { editing = !editing }.padding(horizontal = 14.dp), Alignment.Center) {
                    T(stringResource(if (editing) R.string.board_done else R.string.board_edit), 15.sp, 700, SK.accentText)
                }
            }
            val rowPx = with(androidx.compose.ui.platform.LocalDensity.current) { 88.dp.toPx() }
            val thumbOf: @Composable (PageRef) -> Unit = { p ->
                when (p.index) {
                    0 -> BoardView(widgetsBoard(config), state, config, StandbyActions.NONE, Modifier.fillMaxSize())
                    1 -> Box(Modifier.fillMaxSize().background(SK.surface2), Alignment.Center) { T(stringResource(R.string.board_page_photos), 40.sp, 700, SK.muted) }
                    Pages.CLOCK -> kr.dot.sb.ui.clock.ClockFace(face, config.clockStyle(face), state, Modifier.fillMaxSize(), analog = config.analogStyle)
                    else -> BoardView(p.board!!, state, config, StandbyActions.NONE, Modifier.fillMaxSize())
                }
            }
            val subOf: @Composable (PageRef) -> String = { p ->
                if (!Pages.isOn(config, p)) offText(config, p)
                else when (p.index) {
                    0 -> (config.widgetLeft.size + config.widgetRight.size).let { pluralStringResource(R.plurals.board_cards_count, it, it) }
                    1 -> if (config.photoFolders.isEmpty()) stringResource(R.string.board_pick_folder) else pluralStringResource(R.plurals.board_folders_count, config.photoFolders.size, config.photoFolders.size)
                    Pages.CLOCK -> pluralStringResource(R.plurals.board_clocks_in_use, config.myClocks.size, config.myClocks.size)
                    else -> p.board!!.slots.sumOf { it.size }.let { pluralStringResource(R.plurals.board_cards_count, it, it) }
                }
            }
            // r5: at rest every page is a big tile (two to a row); 편집 turns them into the reorderable rows
            if (!editing) {
                val (long, short) = screenDp()
                Pages.all(config).chunked(2).forEachIndexed { r, row ->
                    Row(Modifier.fillMaxWidth().padding(top = if (r == 0) 0.dp else 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { p ->
                            PageTile(long, short, { thumbOf(p) }, pageName(p), subOf(p), p == start, Pages.isOn(config, p), Modifier.weight(1f)) { nav.push(pageRoute(p)) }
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            } else Group {
                Pages.all(config).forEach { p ->
                    item {
                        val b = p.board
                        val i = p.index - BoardOps.FIRST_BOARD_PAGE
                        PageRow(
                            thumb = {
                                when (p.index) {
                                    0 -> BoardView(widgetsBoard(config), state, config, StandbyActions.NONE, Modifier.fillMaxSize())
                                    1 -> Box(Modifier.fillMaxSize().background(SK.surface2), Alignment.Center) { T(stringResource(R.string.board_page_photos), 40.sp, 700, SK.muted) }
                                    Pages.CLOCK -> kr.dot.sb.ui.clock.ClockFace(face, config.clockStyle(face), state, Modifier.fillMaxSize(), analog = config.analogStyle)
                                    else -> BoardView(b!!, state, config, StandbyActions.NONE, Modifier.fillMaxSize())
                                }
                            },
                            title = pageName(p),
                            subtitle = subOf(p),
                            start = p == start,
                            on = Pages.isOn(config, p),
                            editing = editing,
                            onToggle = if (p.index == Pages.CLOCK) null else { v -> update { Pages.setOn(it, p, v) } },
                            onClick = { nav.push(pageRoute(p)) },
                            onMove = if (b == null) null else { steps -> update { c -> moveBoard(c, i, steps) } },
                            canUp = b != null && i > 0, canDown = b != null && i < config.boards.lastIndex,
                            rowPx = rowPx,
                        )
                    }
                }
            }
            T(stringResource(R.string.board_pages_off_note), 13.sp, 400, SK.muted, Modifier.padding(horizontal = 8.dp, vertical = 10.dp), lineHeight = 18.sp)
            TipLine(Tip.BOARD_HOLD.line)
            Gap(8.dp)
            ActionButton(stringResource(R.string.board_add_page), { adding = true }, Modifier.fillMaxWidth())
        }
        if (starting) StartPageSheet(config, update) { starting = false }
        if (adding) Sheet(stringResource(R.string.board_add_page), { adding = false }) {
            Group {
                item {
                    NavRow(stringResource(R.string.board_blank_page), { adGate {
                        val id = BoardOps.add(config).boards.last().id
                        update { BoardOps.add(it) }
                        adding = false
                        nav.push(Routes.board(id))
                    } }, subtitle = stringResource(R.string.board_blank_page_sub))
                }
                BoardOps.missingPresets(config).forEach { b ->
                    item { NavRow(b.name, { adGate { update { BoardOps.addPreset(it, b) }; adding = false } }, subtitle = stringResource(R.string.board_recommended, stringResource(b.layout.label))) }
                }
            }
        }
    }
}

/** An off page's line: "끔", and what would switch it on while it waits for a grant or a folder. */
@Composable
private fun offText(c: AppConfig, p: PageRef): String {
    val off = stringResource(R.string.board_off)
    if (p.id !in c.pagesWaiting) return off
    val how = when (p.id) {
        "music" -> R.string.board_wait_music
        "modular" -> R.string.board_wait_modular
        else -> R.string.board_wait_folder
    }
    return "$off · ${stringResource(how)}"
}

/** r5: one page at rest: its picture at this phone's proportions, name (+ 처음), what it holds; off = faded, "끔". */
@Composable
private fun PageTile(long: Int, short: Int, thumb: @Composable () -> Unit, title: String, subtitle: String, start: Boolean, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.clip(RoundedCornerShape(16.dp)).clickable(onClickLabel = stringResource(R.string.board_open_page, title), onClick = onClick)) {
        Box {
            Box(Modifier.alpha(if (on) 1f else 0.4f)) { PreviewFrame(long, short, Modifier.fillMaxWidth(), radius = 12.dp) { thumb() } }
            if (start && on) Box(Modifier.padding(8.dp).clip(RoundedCornerShape(50)).background(SK.accent).padding(horizontal = 9.dp, vertical = 3.dp)) {
                T(stringResource(R.string.board_start_pill), 11.5.sp, 800, SK.onAccent, maxLines = 1)
            }
        }
        T(title, 14.5.sp, 700, if (on) SK.text else SK.muted, Modifier.padding(start = 4.dp, top = 8.dp), maxLines = 1)
        T(subtitle, 12.5.sp, 500, SK.muted, Modifier.padding(start = 4.dp, top = 1.dp), maxLines = if (on) 1 else 3, lineHeight = 17.sp, phrase = true)
    }
}

/** Board [i] moved [steps] places (negative = up), one swap at a time so the start page follows ([BoardOps.move]). */
internal fun moveBoard(c: AppConfig, i: Int, steps: Int): AppConfig {
    var cfg = c
    var at = i
    val d = if (steps < 0) -1 else 1
    repeat(kotlin.math.abs(steps)) { val n = BoardOps.move(cfg, at, d); if (n === cfg) return cfg; cfg = n; at += d }
    return cfg
}

/**
 * One page in 페이지와 카드: thumbnail, name (+ 처음), chevron. In [editing]: a switch (none for 시계) and, for my pages,
 * a drag handle (long travel = several places; a11y actions move one place). Off = dimmed.
 */
@Composable
internal fun PageRow(
    thumb: @Composable () -> Unit,
    title: String,
    subtitle: String,
    start: Boolean,
    onClick: () -> Unit,
    on: Boolean = true,
    editing: Boolean = false,
    onToggle: ((Boolean) -> Unit)? = null,
    onMove: ((Int) -> Unit)? = null,
    canUp: Boolean = false,
    canDown: Boolean = false,
    rowPx: Float = 0f,
) {
    val dim = if (on) 1f else 0.4f
    var dy by remember { mutableStateOf(0f) }
    val move by androidx.compose.runtime.rememberUpdatedState(onMove)
    val reorderLabel = stringResource(R.string.board_reorder, title)
    val upLabel = stringResource(R.string.board_move_up)
    val downLabel = stringResource(R.string.board_move_down)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 72.dp).zIndex(if (dy != 0f) 1f else 0f).graphicsLayer { translationY = dy }
            .then(if (dy != 0f) Modifier.background(SK.surface2) else Modifier)
            .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.weight(1f).heightIn(min = 56.dp).clickable(enabled = !editing, onClick = onClick).alpha(dim), verticalAlignment = Alignment.CenterVertically) {
            PreviewFrame(751, 475, Modifier.width(76.dp), radius = 6.dp) { thumb() }
            Column(Modifier.weight(1f).padding(start = 12.dp, end = 4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    T(title, 16.sp, 600, maxLines = 1, modifier = Modifier.weight(1f, fill = false))
                    if (start && on) Pill(stringResource(R.string.board_start_pill), SK.text, Modifier.padding(start = 6.dp))
                }
                T(subtitle, 13.sp, 400, SK.muted, Modifier.padding(top = 2.dp), maxLines = if (on) 1 else 3, lineHeight = 17.sp)
            }
        }
        if (!editing) Icon(Ic.CHEVRON, SK.muted.copy(alpha = 0.7f), 20.dp, Modifier.padding(end = 8.dp))
        else {
            if (onToggle != null) Switch(on, onToggle, Modifier.padding(horizontal = 4.dp), colors = accentSwitch())
            if (onMove != null) Box(
                Modifier.size(48.dp)
                    .pointerInput(rowPx) {
                        detectDragGestures(
                            onDragEnd = { val s = (dy / rowPx).roundToInt(); dy = 0f; if (s != 0) move?.invoke(s) },
                            onDragCancel = { dy = 0f },
                        ) { c, d -> c.consume(); dy += d.y }
                    }
                    .semantics {
                        contentDescription = reorderLabel
                        customActions = listOfNotNull(
                            if (canUp) CustomAccessibilityAction(upLabel) { move?.invoke(-1); true } else null,
                            if (canDown) CustomAccessibilityAction(downLabel) { move?.invoke(1); true } else null,
                        )
                    },
                Alignment.Center,
            ) { Icon(Ic.HANDLE, SK.muted) }
            else if (onToggle != null || canUp || canDown) Box(Modifier.size(48.dp))
        }
    }
}

/** 처음 보이는 페이지 (plan-r13 B8: a sheet): 마지막에 보던 페이지, or one of the pages that are on for good; a tap closes. */
@Composable
private fun StartPageSheet(config: AppConfig, update: Update, onDismiss: () -> Unit) {
    val visible = Pages.visible(config)
    val start = visible.getOrNull(Pages.start(config))
    @Composable
    fun choice(name: String, on: Boolean, pick: (AppConfig) -> AppConfig) = Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { update(pick); onDismiss() }.padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        T(name, 16.sp, 500, SK.text, Modifier.weight(1f))
        if (on) Icon(Ic.CHECK, LocalAccent.current)
    }
    Sheet(stringResource(R.string.board_start_page), onDismiss) {
        Group {
            item { choice(stringResource(R.string.board_start_last), !config.startFixed) { it.copy(startFixed = false) } }
            visible.forEach { p -> item { choice(pageName(p), config.startFixed && p == start) { it.copy(startPage = p.index, startFixed = true) } } }
        }
        T(stringResource(R.string.board_start_page_note), 13.sp, 400, SK.muted, Modifier.padding(horizontal = 16.dp, vertical = 8.dp), lineHeight = 18.sp)
    }
}

// ---- 기본 페이지 (the widgets page stacks) ----------------------------------------------------------------------------

private fun <T> List<T>.swap(i: Int, d: Int): List<T> = moved(i, d)

/** A slot's section title: its name, plus how many cards it stacks when more than one. */
@Composable
private fun stackTitle(name: String, count: Int): String =
    if (count > 1) pluralStringResource(R.plurals.board_stack_title, count, name, count) else name

@Composable
fun WidgetsScreen(config: AppConfig, update: Update, nav: Nav, back: () -> Unit) {
    val state = remember(config.city, config.use24h) { Sample.state(config) }
    var pick by remember { mutableStateOf<Pair<Boolean, Int?>?>(null) } // (left?, index or null = append)
    var undo by remember { mutableStateOf<Pair<String, AppConfig>?>(null) }
    // the removal itself is edit 1; any later edit would be wiped by restoring the earlier config, so it drops the bar
    var undoEdits by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    androidx.compose.runtime.LaunchedEffect(config) { if (undo != null && ++undoEdits > 1) undo = null }
    val dev = PreviewDevice.FOLD_COVER
    val rects = LayoutGeo.slots(Layout.TWO, dev.w.toFloat(), dev.h.toFloat())
    fun editSide(left: Boolean, cards: (List<CardType>) -> List<CardType>) = update { c ->
        if (left) c.copy(widgetLeft = cards(c.widgetLeft)) else c.copy(widgetRight = cards(c.widgetRight))
    }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    fun removeAt(left: Boolean, j: Int) {
        val card = (if (left) config.widgetLeft else config.widgetRight).getOrNull(j)
        if (card != null) { undo = ctx.getString(R.string.board_removed, ctx.getString(card.label)) to config; undoEdits = 0 }
        editSide(left) { l -> l.filterIndexed { k, _ -> k != j } }
    }
    val widgetsName = stringResource(R.string.board_page_widgets)
    val first = Slide(widgetsName) { l -> BoardView(widgetsBoard(config), l.state, config, StandbyActions.NONE, Modifier.fillMaxSize()) }
    Box(Modifier.fillMaxSize()) {
        Page(widgetsName, back, preview = pagePreview(config, 0, first, nav)) {
            listOf(true to config.widgetLeft, false to config.widgetRight).forEach { (left, cards) ->
                CardStackSection(
                    title = stackTitle(stringResource(if (left) R.string.board_widget_left else R.string.board_widget_right), cards.size),
                    cards = cards,
                    onReplace = { j -> pick = left to j },
                    onAdd = { pick = left to null },
                    onMove = { j, d -> editSide(left) { it.swap(j, d) } },
                    onRemove = { j -> removeAt(left, j) },
                    footer = if (left) null else stringResource(R.string.board_stack_footer),
                )
            }
        }
        undo?.let { (text, prev) -> Box(Modifier.align(Alignment.BottomCenter).padding(16.dp)) { UndoBar(text, prev, { update { prev } }) { undo = null } } }
        val p = pick
        if (p != null) {
            val (left, index) = p
            val r = rects[if (left) 0 else 1]
            val stack = if (left) config.widgetLeft else config.widgetRight
            CardPickerSheet(
                title = stringResource(R.string.board_pick_card_title, stringResource(if (left) R.string.board_widget_left else R.string.board_widget_right)),
                slotW = r.w.toInt(), slotH = r.h.toInt(), config = config, state = state, accent = null, face = FaceId.DIGITAL,
                current = index?.let { stack.getOrNull(it) }, taken = stack.toSet(), onDismiss = { pick = null },
                onRemove = if (stack.size > 1) { t -> removeAt(left, stack.indexOf(t)) } else null,
                onPick = { card ->
                    editSide(left) { l ->
                        if (index == null) l + card else l.mapIndexed { k, c -> if (k == index) card else c }
                    }
                    if (index != null) pick = null
                },
            )
        }
    }
}

// ---- 사진 (plan-r15 B1: picked folders, system folder picker) ------------------------------------------------------------

@Composable
fun PhotosScreen(config: AppConfig, update: Update, nav: Nav, env: SettingsEnv, back: () -> Unit) {
    // names first from the URI, then the index's names, counts and broken folders (slow: a full folder read)
    val folders by androidx.compose.runtime.produceState(config.photoFolders.map { kr.dot.sb.data.PhotoFolder(it, kr.dot.sb.data.PhotoIndex.fallbackName(it), null, false) }, config.photoFolders) {
        value = kotlinx.coroutines.withContext(env.io) { env.photoFolders(config.photoFolders) }
    }
    val first = pageSlides(config, include = 1).first { it.route == Routes.PHOTOS }
    // plan-r15 F2: only the photos page (no swipe to the other pages' settings)
    Page(stringResource(R.string.board_page_photos), back, preview = Preview(config, listOf(first))) {
        Section(stringResource(R.string.board_photos_folders), footer = stringResource(R.string.board_photos_footer)) {
            if (folders.isEmpty()) item { T(stringResource(R.string.board_pick_folder), 15.sp, 500, SK.muted, Modifier.padding(16.dp)) }
            folders.forEach { f ->
                item {
                    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            T(f.name, 16.sp, 500, SK.text, maxLines = 1)
                            val sub = if (f.broken) stringResource(R.string.board_folder_broken) else f.count?.let { pluralStringResource(R.plurals.board_photos_count, it, it) }
                            if (sub != null) T(sub, 13.sp, 400, if (f.broken) SK.danger else SK.muted)
                        }
                        ActionButton(stringResource(R.string.board_remove), { env.removeFolder(f.uri) }, primary = false)
                    }
                }
            }
            item { ActionButton(stringResource(if (folders.isEmpty()) R.string.board_choose else R.string.board_add_folder), env.pickFolder, Modifier.padding(16.dp)) }
        }
        TipLine(Tip.PHOTOS_SWIPE.line)
        Section(null) {
            item {
                ControlRow(stringResource(R.string.board_photo_interval)) {
                    Segmented(PHOTO_INTERVAL_SEC.map { if (it < 60) pluralStringResource(R.plurals.board_seconds, it, it) else (it / 60).let { m -> pluralStringResource(R.plurals.board_minutes, m, m) } }, PHOTO_INTERVAL_SEC.indexOf(config.photoIntervalSec), { i -> update { it.copy(photoIntervalSec = PHOTO_INTERVAL_SEC[i]) } })
                }
            }
        }
    }
}

// ---- page editor ------------------------------------------------------------------------------------------------------

private data class PickTarget(val slot: Int, val index: Int?) // index null = append to the stack

/**
 * One board (mockup SCREENS.edit): the preview is this page with tappable slots (tap = pick a card), then 칸 나누기, the
 * stacks per slot, and 자세히 (이름, 강조 색, 복제, 지우기 — 작업 책상 is never deleted).
 */
@Composable
fun BoardEditorScreen(id: String, config: AppConfig, update: Update, nav: Nav, env: SettingsEnv, back: () -> Unit) {
    val adGate = kr.dot.sb.data.rememberAdGate()
    val idx = config.boards.indexOfFirst { it.id == id }
    val board = config.boards[idx]
    var selected by rememberSaveable { mutableIntStateOf(0) }
    var pick by remember { mutableStateOf<PickTarget?>(null) }
    var deleting by remember { mutableStateOf(false) }
    var undo by remember { mutableStateOf<Pair<String, AppConfig>?>(null) }
    // the removal itself is edit 1; any later edit would be wiped by restoring the earlier config, so it drops the bar
    var undoEdits by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    androidx.compose.runtime.LaunchedEffect(config) { if (undo != null && ++undoEdits > 1) undo = null }
    val names = slotNames(board.layout)
    val slotWord = stringResource(R.string.board_slot_plain)
    // layouts too small for this phone's main screen are disabled (the preview's own toggles only change the picture)
    val dev = PreviewDevice.of(env.phone, inner = false)
    val dw = dev.w.toFloat()
    val dh = dev.h.toFloat()
    val state = remember(config.styles, config.city, config.use24h) { Sample.state(config) }
    val acc = LocalAccent.current
    fun edit(f: (Board) -> Board) = update { BoardOps.replace(it, id, f) }
    fun editSlot(slot: Int, f: (List<CardType>) -> List<CardType>) = edit { b ->
        BoardOps.editStack(b, slot, f(b.slots.getOrElse(slot) { emptyList() }))
    }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    fun removeAt(slot: Int, j: Int) {
        board.slots.getOrNull(slot)?.getOrNull(j)?.let { undo = ctx.getString(R.string.board_removed, ctx.getString(it.label)) to config; undoEdits = 0 }
        editSlot(slot) { l -> l.filterIndexed { k, _ -> k != j } }
    }
    val first = Slide(board.name) { l ->
        BoardView(board, l.state, config, StandbyActions.NONE, Modifier.fillMaxSize())
        val w = l.width().toFloat()
        val h = l.height().toFloat()
        LayoutGeo.slots(board.layout, w, h, l.device.cover && l.portrait).forEachIndexed { i, r ->
            val on = i == selected
            Box(
                Modifier.offset(r.x.dp, r.y.dp).size(r.w.dp, r.h.dp)
                    .border(if (on) 4.dp else 2.dp, if (on) acc else Color.White.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
                    .clickable(onClickLabel = stringResource(R.string.board_pick_card_for, names.getOrElse(i) { slotWord })) { selected = i; pick = PickTarget(i, 0) },
            ) {
                // plan-r15 D5: the badge straddles the slot's top edge (centred), clear of the card's own header
                Box(Modifier.align(Alignment.TopCenter).offset(y = (-17).dp).clip(RoundedCornerShape(50)).background(if (on) acc else SK.scrim).padding(horizontal = 16.dp, vertical = 4.dp)) {
                    T(names.getOrElse(i) { slotWord }, 22.sp, 700, if (on) SK.onAccent else SK.onScrim, maxLines = 1)
                }
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        Page(board.name, back, preview = pagePreview(config, BoardOps.FIRST_BOARD_PAGE + idx, first, nav, caption = stringResource(R.string.board_tap_slot_caption), full = false)) {
            Section(stringResource(R.string.board_split)) {
                item {
                    ControlRow(null) {
                        val bad = Layout.entries.filter { LayoutGeo.disabled(it, dw, dh) }
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Layout.entries.chunked(3).forEach { row ->
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    row.forEach { l ->
                                        LayoutThumb(l, l == board.layout, l in bad, Modifier.weight(1f)) {
                                            edit { b -> BoardOps.withLayout(b, l) }
                                            selected = 0
                                        }
                                    }
                                }
                            }
                        }
                        if (bad.isNotEmpty()) {
                            val badNames = bad.map { stringResource(it.label) }.joinToString(" · ")
                            T(stringResource(R.string.board_layout_warn, badNames), 13.sp, 400, SK.muted, Modifier.padding(top = 10.dp), lineHeight = 18.sp)
                        }
                    }
                }
            }

            board.slots.forEachIndexed { s, stack ->
                CardStackSection(
                    title = stackTitle(names.getOrElse(s) { slotWord }, stack.size),
                    cards = stack,
                    onReplace = { j -> selected = s; pick = PickTarget(s, j) },
                    onAdd = { selected = s; pick = PickTarget(s, null) },
                    onMove = { j, d -> editSlot(s) { it.moved(j, d) } },
                    onRemove = { j -> removeAt(s, j) },
                )
            }
            // what this page's cards still need, asked here (a waiting page comes on with it)
            val cards = board.slots.flatten()
            if (CardType.MUSIC in cards) PermHint(Perm.NOTIFICATIONS, stringResource(R.string.board_music_need))
            if (CardType.AGENDA in cards) PermLine(Perm.CALENDAR)
            if (CardType.MEMORIES in cards && config.photoFolders.isEmpty()) Section(null) { item { NavRow(stringResource(R.string.board_pick_folder), { nav.push(Routes.PHOTOS) }) } }
            if (board.slots.any { it.size > 1 }) TipLine(Tip.STACK_SWIPE.line)

            More {
                Section(null) {
                    item {
                        var name by remember(id) { mutableStateOf(board.name) }
                        ControlRow(stringResource(R.string.board_name)) { Field(name, { name = it; edit { b -> b.copy(name = it) } }, stringResource(R.string.board_page_name_hint)) }
                    }
                    item {
                        ControlRow(stringResource(R.string.board_accent_color), note = stringResource(R.string.board_accent_note)) {
                            Segmented(listOf(stringResource(R.string.board_accent_follow), stringResource(R.string.board_accent_pick)), if (board.accent == null) 0 else 1, { i ->
                                edit { b -> b.copy(accent = if (i == 0) null else (b.accent ?: ClockStyle.SWATCHES[0])) }
                            })
                            if (board.accent != null) ColorPalette(board.accent, { c -> edit { b -> b.copy(accent = c) } }, modifier = Modifier.padding(top = 8.dp))
                        }
                    }

                }
                Gap(16.dp)
                ActionButton(stringResource(R.string.board_duplicate), { adGate { update { BoardOps.duplicate(it, idx) }; back() } }, Modifier.fillMaxWidth(), primary = false)
                if (BoardOps.deletable(board)) {
                    Gap(10.dp)
                    ActionButton(stringResource(R.string.board_delete_page), { deleting = true }, Modifier.fillMaxWidth(), danger = true)
                }
            }
        }
        if (deleting) DeleteDialog(stringResource(R.string.board_delete_page_q, board.name), { deleting = false }) { back(); update { BoardOps.delete(it, idx) } }
        undo?.let { (text, prev) -> Box(Modifier.align(Alignment.BottomCenter).padding(16.dp)) { UndoBar(text, prev, { update { prev } }) { undo = null } } }

        val p = pick
        if (p != null) {
            val r = LayoutGeo.slots(board.layout, dw, dh).getOrNull(p.slot)
            val stack = board.slots.getOrNull(p.slot).orEmpty()
            CardPickerSheet(
                title = stringResource(R.string.board_pick_card_title, names.getOrElse(p.slot) { slotWord }),
                slotW = (r?.w ?: 300f).toInt(), slotH = (r?.h ?: 300f).toInt(),
                config = config, state = state, accent = board.accent, face = board.clockFace,
                current = p.index?.let { stack.getOrNull(it) },
                taken = stack.toSet(),
                apps = true,
                onDismiss = { pick = null },
                onRemove = if (stack.size > 1) { t -> removeAt(p.slot, stack.indexOf(t)) } else null,
                onPick = { card ->
                    editSlot(p.slot) { l -> if (p.index == null) l + card else l.mapIndexed { k, c -> if (k == p.index) card else c } }
                    if (p.index != null) pick = null
                },
            )
        }
    }
}

@Composable
private fun LayoutThumb(layout: Layout, on: Boolean, disabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val acc = LocalAccent.current
    val fill = if (disabled) SK.line else if (on) SK.sel else SK.muted
    SelectCell(on, modifier, if (disabled) null else onClick, label = stringResource(R.string.board_pick_layout, stringResource(layout.label))) {
      Column(Modifier.fillMaxWidth().padding(5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.fillMaxWidth().aspectRatio(1.6f)) {
            val rects = LayoutGeo.slots(layout, 200f, 125f)
            rects.forEach { r ->
                drawRoundRect(fill.copy(alpha = if (disabled) 0.5f else 0.9f), Offset(r.x / 200f * size.width, r.y / 125f * size.height), Size(r.w / 200f * size.width, r.h / 125f * size.height), CornerRadius(4.dp.toPx()))
            }
        }
        T(stringResource(layout.label), 12.sp, if (on) 700 else 500, if (disabled) SK.line else if (on) SK.text else SK.muted, Modifier.padding(top = 8.dp).heightIn(min = 32.dp), maxLines = 2, align = TextAlign.Center)
      }
    }
}

// ---- stacks and the card picker (shared with the widgets screen) ------------------------------------------------------

/** One slot's stack: rows of cards (tap = swap), reorder, remove, and an add row. */
@Composable
fun CardStackSection(
    title: String,
    cards: List<CardType>,
    /** Row names (a clock card with its face); defaults to the card names. */
    onReplace: (Int) -> Unit,
    onAdd: () -> Unit,
    onMove: (Int, Int) -> Unit,
    onRemove: (Int) -> Unit,
    footer: String? = null,

) {
    Section(title, footer) {
        cards.forEachIndexed { j, card ->
            item {
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { onReplace(j) }.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    T(stringResource(card.label), 16.sp, 500, SK.text, Modifier.weight(1f), maxLines = 1)
                    if (cards.size > 1) {
                        Box(Modifier.size(48.dp).clickable(enabled = j > 0) { onMove(j, -1) }, Alignment.Center) { Icon(Ic.UP, if (j > 0) SK.muted else SK.line) }
                        Box(Modifier.size(48.dp).clickable(enabled = j < cards.lastIndex) { onMove(j, 1) }, Alignment.Center) { Icon(Ic.DOWN, if (j < cards.lastIndex) SK.muted else SK.line) }
                        Box(Modifier.size(48.dp).clickable(onClickLabel = stringResource(R.string.board_remove_card, stringResource(card.label))) { onRemove(j) }, Alignment.Center) { Icon(Ic.CLOSE, SK.muted) }
                    } else {
                        T(stringResource(R.string.board_change), 13.sp, 500, SK.muted, Modifier.padding(end = 12.dp))
                    }
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(onClick = onAdd).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Ic.PLUS, SK.text, 20.dp)
                T(stringResource(R.string.board_add_card), 16.sp, 600, SK.accentText, Modifier.padding(start = 10.dp))
            }
        }
    }
}

/**
 * "카드 고르기": every card rendered by the real BoardView at the slot's own size. One 시계 tile (operator 11-15 "시계가
 * 너무 많아"): a placed clock card shows the page's clock and swipes through 내 시계 on StandBy. Add mode ([current] null):
 * an added card shows a check, and a second tap takes it out again ([onRemove]; null = the slot's last card, kept).
 */
@Composable
fun CardPickerSheet(
    title: String,
    slotW: Int,
    slotH: Int,
    config: AppConfig,
    state: kr.dot.sb.ui.state.StandbyState,
    accent: Long?,
    face: FaceId,
    current: CardType?,
    taken: Set<CardType>,
    onDismiss: () -> Unit,
    /** 앱 바로가기 is offered on boards only, never on the widgets page (matching the existing picker). */
    apps: Boolean = false,
    onRemove: ((CardType) -> Unit)? = null,
    onPick: (CardType) -> Unit,
) {
    val acc = LocalAccent.current
    Sheet(title, onDismiss) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            // the media card plays video too (r8) and one notification card replaced stack + list (r9): the old types stay only where a board already has them
            CardType.entries.filter { ((it != CardType.USAGE || UsageFeature.enabled) && (it != CardType.APPS || apps)) || it == current }
                .chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { card ->
                        val added = card in taken && card != current
                        val tap: (() -> Unit)? = when {
                            !added -> ({ onPick(card) })
                            current == null && onRemove != null -> ({ onRemove(card) })
                            else -> null
                        }
                        Column(Modifier.weight(1f).clickable(enabled = tap != null) { tap?.invoke() }, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            val shape = RoundedCornerShape(12.dp)
                            // border(0.dp) still draws a hairline: only the current tile gets one
                            Box(Modifier.fillMaxWidth().clip(shape).then(if (card == current || added) Modifier.border(2.dp, acc, shape) else Modifier)) {
                                PreviewFrame(slotW.coerceAtLeast(60), slotH.coerceAtLeast(60), Modifier.fillMaxWidth(), maxHeight = 150.dp, radius = 10.dp) {
                                    BoardView(Board("pick", "", Layout.ONE, listOf(listOf(card)), accent, face), state, config, StandbyActions.NONE, Modifier.fillMaxSize())
                                }
                                // the live card's own taps (media buttons, pager) swallowed the pick (11-14 "카드 추가가 안돼"): one catcher on top
                                Box(Modifier.matchParentSize().clickable(enabled = tap != null) { tap?.invoke() })
                                if (added) Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.55f)), Alignment.Center) {
                                    Box(Modifier.size(46.dp).clip(CircleShape).background(acc), Alignment.Center) { Icon(Ic.CHECK, SK.onAccent, 24.dp) }
                                }
                            }
                            T(stringResource(card.label), 14.sp, if (card == current) 700 else 500, SK.text, Modifier.padding(start = 2.dp), maxLines = 1)
                        }
                    }
                    if (row.size == 1) Box(Modifier.weight(1f))
                }
            }
        }
        // add mode stays open for several cards (11-14); replacing a card picks and closes
        if (current == null) ActionButton(stringResource(R.string.board_done), onDismiss, Modifier.fillMaxWidth().padding(top = 20.dp))
    }
}

// ---- 앱 고르기 (plan-r14 C1) ------------------------------------------------------------------------------------------

/** Global app-card settings, shared by every page. */
@Composable
fun AppPickerScreen(config: AppConfig, update: Update, env: SettingsEnv, back: () -> Unit) {
    val opts = config.appsCard
    val all by androidx.compose.runtime.produceState<List<kr.dot.sb.ui.cards.AppEntry>?>(null, opts.appSource) {
        if (opts.appSource == AppSource.PICKED) value = kotlinx.coroutines.withContext(env.io) { env.launcherApps() }
    }
    fun edit(f: (SlotOptions) -> SlotOptions) =
        update { c -> c.copy(appsCard = f(c.appsCard)) }
    val top: @Composable () -> Unit = { AppsLook(opts, config, ::edit) }
    if (opts.appSource == AppSource.PICKED) {
        AppPicker(all, opts.apps, back, top = top) { picked -> edit { it.copy(apps = picked) } }
    } else Page(stringResource(CardType.APPS.label), back) { top() }
}

/** Source, count and icon colour above a live preview of this app card. */
@Composable
private fun AppsLook(opts: SlotOptions, config: AppConfig, edit: ((SlotOptions) -> SlotOptions) -> Unit) {
    val state = remember(config) { Sample.state(config) }
    val styles = kr.dot.sb.model.IconStyle.entries
    val sources = listOf(AppSource.RECENT, AppSource.FREQUENT, AppSource.PICKED)
    Column(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        T(stringResource(R.string.board_apps_how), 16.sp, 500, SK.text, Modifier.padding(start = 4.dp, bottom = 8.dp))
        Segmented(listOf(stringResource(R.string.board_apps_recent), stringResource(R.string.board_apps_frequent), stringResource(R.string.board_apps_manual)), sources.indexOf(opts.appSource), { i -> edit { it.copy(appSource = sources[i]) } })
        if (opts.appSource != AppSource.PICKED) {
            Spacer(Modifier.height(16.dp))
            val counts = listOf(4, 6, 8)
            T(stringResource(R.string.board_apps_count), 16.sp, 500, SK.text, Modifier.padding(start = 4.dp, bottom = 8.dp))
            Segmented(counts.map { stringResource(R.string.board_apps_n, it) }, counts.indexOf(opts.appCount), { i -> edit { it.copy(appCount = counts[i]) } })
            val note = stringResource(if (opts.appSource == AppSource.RECENT) R.string.board_apps_note_recent else R.string.board_apps_note_frequent)
            T(note, 13.sp, 400, SK.muted, Modifier.padding(top = 8.dp, start = 4.dp), lineHeight = 18.sp)
            PermLine(Perm.USAGE)
        }
        Spacer(Modifier.height(16.dp))
        T(stringResource(R.string.board_apps_icon_color), 16.sp, 500, SK.text, Modifier.padding(start = 4.dp, bottom = 8.dp))
        Segmented(listOf(stringResource(R.string.board_apps_icon_original), stringResource(R.string.board_apps_icon_theme)), styles.indexOf(opts.iconStyle), { i -> edit { it.copy(iconStyle = styles[i]) } })
        if (opts.iconStyle == kr.dot.sb.model.IconStyle.THEMED) {
            T(stringResource(R.string.board_apps_icon_note), 13.sp, 400, SK.muted, Modifier.padding(top = 8.dp, start = 4.dp), lineHeight = 18.sp)
        }
        Spacer(Modifier.height(12.dp))
        PreviewFrame(376, 238, Modifier.fillMaxWidth(), radius = 12.dp) {
            BoardView(Board("apps", "", Layout.ONE, listOf(listOf(CardType.APPS))), state, config, StandbyActions.NONE, Modifier.fillMaxSize())
        }
    }
}

/** Launcher apps four a row with a search field; picked ones wear the card picker's veil + check, in tap order. */
@Composable
fun AppPicker(all: List<kr.dot.sb.ui.cards.AppEntry>?, picked: List<String>, back: () -> Unit, top: @Composable () -> Unit = {}, onPicked: (List<String>) -> Unit) {
    var q by rememberSaveable { mutableStateOf("") }
    var full by remember { mutableStateOf(false) }
    val acc = LocalAccent.current
    // 11-16 (r14 picks 5-A): the picked apps in tap order, pinned above the search; a tap there unpicks
    Page(stringResource(CardType.APPS.label), back, sticky = { PickedStrip(all, picked, full, acc) { p -> full = false; onPicked(picked - p) } }, after = {
        Field(q, { q = it }, stringResource(R.string.board_apps_search_hint))
        Spacer(Modifier.height(14.dp))
        val list = all?.filter { q.isBlank() || it.label.contains(q.trim(), ignoreCase = true) }
        when {
            list == null -> T(stringResource(R.string.board_apps_loading), 15.sp, 500, SK.muted, Modifier.padding(16.dp))

            list.isEmpty() -> T(stringResource(R.string.board_apps_none), 15.sp, 500, SK.muted, Modifier.padding(16.dp))
            else -> Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                list.chunked(4).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { a ->
                            val on = a.pkg in picked
                            Column(
                                Modifier.weight(1f).clickable {
                                    full = !on && picked.size >= kr.dot.sb.model.MAX_APPS
                                    if (on) onPicked(picked - a.pkg) else if (!full) onPicked(picked + a.pkg)
                                },
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Box(Modifier.size(56.dp).clip(RoundedCornerShape(14.dp)), Alignment.Center) {
                                    AppIcon(a, 56.dp)
                                    if (on) Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.55f)), Alignment.Center) {
                                        Box(Modifier.size(32.dp).clip(CircleShape).background(acc), Alignment.Center) { Icon(Ic.CHECK, SK.onAccent, 18.dp) }
                                    }
                                }
                                T(a.label, 12.sp, if (on) 700 else 500, SK.text, maxLines = 1, align = TextAlign.Center)
                            }
                        }
                        repeat(4 - row.size) { Box(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }) { top() }
}

@Composable
private fun AppIcon(a: kr.dot.sb.ui.cards.AppEntry?, size: Dp, fallback: String = a?.label.orEmpty()) {
    val bmp = a?.icon
    if (bmp != null) androidx.compose.foundation.Image(bmp, null, Modifier.size(size))
    else Box(Modifier.size(size).clip(RoundedCornerShape(size / 4)).background(SK.surface2), Alignment.Center) { T(fallback.take(1), (size.value * 0.4f).sp, 700, SK.muted) }
}

/** Caption + one row of the picked icons (order badge, x badge) and dashed slots up to MAX_APPS; scrolls sideways when narrow. */
@Composable
private fun PickedStrip(all: List<kr.dot.sb.ui.cards.AppEntry>?, picked: List<String>, full: Boolean, acc: Color, onUnpick: (String) -> Unit) {
    val max = kr.dot.sb.model.MAX_APPS
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(SK.surface).padding(12.dp)) {
        T(if (full) stringResource(R.string.board_apps_full, max) else stringResource(R.string.board_apps_picked, picked.size, max), 13.sp, 500, if (full) SK.accentText else SK.muted, Modifier.padding(bottom = 4.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 8.dp, start = 6.dp, end = 6.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            picked.forEachIndexed { i, p ->
                val a = all?.firstOrNull { it.pkg == p }
                Box(Modifier.size(48.dp).clickable { onUnpick(p) }) {
                    Box(Modifier.size(48.dp).clip(RoundedCornerShape(12.dp))) { AppIcon(a, 48.dp, a?.label ?: p.substringAfterLast('.')) }
                    Box(Modifier.align(Alignment.TopStart).offset((-6).dp, (-6).dp).clip(RoundedCornerShape(8.dp)).background(acc).padding(horizontal = 5.dp)) { T("${i + 1}", 11.sp, 800, SK.onAccent) }
                    Box(Modifier.align(Alignment.TopEnd).offset(6.dp, (-6).dp).size(18.dp).clip(CircleShape).background(SK.line), Alignment.Center) { Icon(Ic.CLOSE, SK.text, 12.dp) }
                }
            }
            repeat(max - picked.size) { DashedSlot() }
        }
    }
}

@Composable
private fun DashedSlot() {
    val c = SK.line
    androidx.compose.foundation.Canvas(Modifier.size(48.dp)) {
        val w = 1.5.dp.toPx()
        drawRoundRect(
            c, topLeft = androidx.compose.ui.geometry.Offset(w / 2, w / 2), size = androidx.compose.ui.geometry.Size(size.width - w, size.height - w),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(12.dp.toPx()),
            style = androidx.compose.ui.graphics.drawscope.Stroke(w, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))),
        )
    }
}
