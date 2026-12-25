package kr.dot.sb.settings

import kr.dot.sb.ui.board.currentFace
import androidx.compose.ui.res.stringResource
import kr.dot.sb.R
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kr.dot.sb.model.AnalogNumbers
import kr.dot.sb.model.AnalogStyle
import kr.dot.sb.model.AnalogTicks
import kr.dot.sb.model.AppConfig
import kr.dot.sb.model.Background
import kr.dot.sb.model.ClockLayout
import kr.dot.sb.model.ClockStyle
import kr.dot.sb.model.Effect
import kr.dot.sb.model.FaceId
import kr.dot.sb.model.FontId
import kr.dot.sb.ui.clock.ClockFace
import kr.dot.sb.ui.clock.ClockRegistry
import kr.dot.sb.ui.clock.ColorShuffle
import kr.dot.sb.ui.clock.FaceDefaults
import kr.dot.sb.ui.clock.StyleRow
import kr.dot.sb.ui.clock.spec
import kr.dot.sb.ui.state.StandbyState
import kr.dot.sb.ui.theme.clockStyle
import kr.dot.sb.ui.theme.baseTheme
import androidx.compose.ui.semantics.contentDescription
import kotlin.math.roundToInt

// ---- Clock preview, the user's clocks, add and customize ---------------------------

private val TILE_W = 118.dp
private val TILE_GAP = 10.dp

/** The six faces offered during first-run setup. */
internal val MAIN_FACES = listOf(FaceId.DIGITAL, FaceId.FLIP, FaceId.ANALOG, FaceId.HANGUL, FaceId.DOT_MATRIX, FaceId.THIN)

@Composable
fun ClockScreen(config: AppConfig, update: Update, nav: Nav, back: () -> Unit) {
    // a tile tap is the change itself: the stand opens on this clock (it remembers its last clock in the same place)
    val sel = currentFace(config)
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var undo by remember { mutableStateOf<Pair<FaceId, FaceId>?>(null) } // from, to
    fun use(f: FaceId) = kr.dot.sb.ui.board.LastCard.write(ctx, kr.dot.sb.ui.board.LastCard.CLOCK_FACE, f.name)
    val own = rememberOwnPhotos(config.photoFolders)
    val state = remember(config, own) { Sample.state(config).withPhotos(own) }
    val first = Slide(stringResource(spec(sel).label)) { l -> ClockFace(sel, config.clockStyle(sel), l.state.withPhotos(own), Modifier.fillMaxSize(), analog = config.analogStyle) }
    var citySheet by remember { mutableStateOf(false) }
    var weatherSheet by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
    // plan-r15 F2: only this screen's clock (no swipe to the other pages' settings)
    Page(
        stringResource(R.string.clock_title), back, preview = Preview(config, listOf(first)),
        miniActions = { ClockActions(compact = true) },
    ) {
        ClockActions(compact = false)
        // r5: my clocks as big tiles, two to a row, in the order the clock screen swipes through them
        config.myClocks.chunked(2).forEachIndexed { r, pair ->
            Row(Modifier.fillMaxWidth().padding(top = if (r == 0) 6.dp else TILE_GAP), horizontalArrangement = Arrangement.spacedBy(TILE_GAP)) {
                pair.forEach { f -> GalleryCard(f, f == sel, config, state, Modifier.weight(1f), pill = true) { if (f != sel) { undo = sel to f; use(f) } } }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        Section(null) {
            item { NavRow(stringResource(R.string.clock_add), { nav.push(Routes.CLOCKS_ROTATE) }, lead = { Icon(Ic.PLUS, SK.text, 20.dp) }) }
            item { NavRow(stringResource(R.string.clock_customize), { nav.push(Routes.clock(sel)) }, subtitle = stringResource(spec(sel).label) + " · " + stringResource(R.string.clock_customize_value), lead = { Icon(Ic.EDIT, SK.text, 20.dp) }) }
        }
        // plan-r15 F1b: the global time and place settings (날씨 지역 feeds the info line, 하루 막대 and the weather card)
        Section(null) {
            item {
                ControlRow(stringResource(R.string.clock_time_format)) {
                    Segmented(
                        hoursOptions(), when (config.use24h) { null -> 0; false -> 1; true -> 2 },
                        { i -> update { it.copy(use24h = when (i) { 0 -> null; 1 -> false; else -> true }) } },
                    )
                }
            }
            item { NavRow(stringResource(R.string.clock_weather_place), { weatherSheet = true }, value = config.city.name, subtitle = stringResource(R.string.clock_weather_place_sub)) }
        }
        TipLine(Tip.CLOCK_SWIPE.line)
        More { WorldCitiesSection(config, update) { citySheet = true } }
    }
    undo?.let { (from, to) ->
        val name = stringResource(spec(to).label)
        Box(Modifier.align(Alignment.BottomCenter).padding(16.dp)) { UndoBar(stringResource(R.string.clock_switched, name, name.ro()), undo!!, { use(from) }) { undo = null } }
    }
    if (weatherSheet) CitySheet(stringResource(R.string.clock_weather_place), taken = emptySet(), onDismiss = { weatherSheet = false }) { c -> update { it.copy(city = c) }; weatherSheet = false }
    if (citySheet) {
        CitySheet(stringResource(R.string.clock_world_city), taken = config.worldCities.map { it.name }.toSet(), onDismiss = { citySheet = false }) { c ->
            update { s -> if (s.worldCities.any { it.name == c.name }) s else s.copy(worldCities = s.worldCities + c) }
            citySheet = false
        }
    }
    }
}

/**
 * Add clocks: the selected strip (drag to reorder) and every face, picked ones dimmed with the
 * card picker's centred check. A tap on a picked face removes it (never the last one), on another adds it at the end.
 */
@Composable
fun RotateClocksScreen(config: AppConfig, update: Update, back: () -> Unit) {
    val state = remember(config) { Sample.state(config) }
    val my = config.myClocks
    var hint by remember { mutableIntStateOf(0) }
    LaunchedEffect(hint) { if (hint > 0) { kotlinx.coroutines.delay(3_000); hint = 0 } }
    Page(stringResource(R.string.clock_add), back) {
        Column(Modifier.fillMaxWidth().padding(top = 24.dp)) {
            T(stringResource(R.string.clock_in_use), 13.sp, 600, SK.muted, Modifier.padding(start = 16.dp, bottom = 8.dp))
            MyStrip(my, config, state, update)
            T(stringResource(R.string.clock_in_use_hint), 13.sp, 400, SK.muted, Modifier.padding(horizontal = 16.dp, vertical = 8.dp), lineHeight = 18.sp)
        }
        Column(Modifier.fillMaxWidth().padding(top = 16.dp)) {
            T(stringResource(R.string.clock_all), 13.sp, 600, SK.muted, Modifier.padding(start = 16.dp, bottom = 8.dp))
            if (hint > 0) T(stringResource(R.string.clock_keep_one), 14.sp, 600, SK.accentText, Modifier.padding(start = 16.dp, bottom = 8.dp))
            ClockRegistry.all.chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    pair.forEach { f ->
                        PickTile(f, f in my, config, state, Modifier.weight(1f)) {
                            when {
                                f !in my -> update { it.copy(myClocks = MyClocks.add(it.myClocks, f)) }
                                my.size <= 1 -> hint++
                                else -> update { it.copy(myClocks = MyClocks.remove(it.myClocks, f)) }
                            }
                        }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

/** operator 2026-11-19: a fixed "내 시계" heading (each tile already names its clock), no 이 시계 쓰기. [compact] = inside the mini preview. */
@Composable
private fun ClockActions(compact: Boolean) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(top = if (compact) 0.dp else 8.dp), verticalAlignment = Alignment.CenterVertically) {
        T(stringResource(R.string.clock_my_clocks), 18.sp, 800, maxLines = 1, modifier = Modifier.padding(start = 6.dp))
    }
}

/** A clock drawn at the fold cover's size and scaled to the width; [inSlot] = the slot form (gallery). */
@Composable
private fun Thumb(face: FaceId, config: AppConfig, state: StandbyState, inSlot: Boolean, border: Color?) {
    val shape = RoundedCornerShape(8.dp)
    // the slot form is drawn at half the cover so it is a card-sized slot, not the compact fallback
    val (w, h) = if (inSlot) 376 to 238 else PreviewDevice.FOLD_COVER.w to PreviewDevice.FOLD_COVER.h
    Box(Modifier.fillMaxWidth().then(if (border != null) Modifier.border(1.5.dp, border, shape) else Modifier)) {
        PreviewFrame(w, h, Modifier.fillMaxWidth(), radius = 8.dp) {
            ClockFace(face, config.clockStyle(face), state, Modifier.fillMaxSize(), inSlot = inSlot, analog = config.analogStyle)
        }
    }
}

/** 쓰는 시계: long-press + drag sideways reorders ([MyClocks.move]); removing is a tap on the picked tile below. */
@Composable
private fun MyStrip(my: List<FaceId>, config: AppConfig, state: StandbyState, update: Update) {
    val earlier = stringResource(R.string.clock_move_earlier)
    val later = stringResource(R.string.clock_move_later)
    val step = with(LocalDensity.current) { (TILE_W + TILE_GAP).toPx() }
    var drag by remember { mutableStateOf<Pair<Int, Float>?>(null) } // index, dx px
    fun move(from: Int, to: Int) = update { it.copy(myClocks = MyClocks.move(it.myClocks, from, to)) }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(TILE_GAP)) {
        my.forEachIndexed { i, f ->
            val dx = drag?.takeIf { it.first == i }?.second
            Column(
                Modifier.width(TILE_W).zIndex(if (dx != null) 1f else 0f).graphicsLayer { translationX = dx ?: 0f; if (dx != null) { scaleX = 1.05f; scaleY = 1.05f } }
                    .clip(RoundedCornerShape(6.dp)).background(SK.surface).border(1.dp, SK.line, RoundedCornerShape(6.dp))
                    .pointerInput(f, i, my.size) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { drag = i to 0f },
                            onDrag = { c, d -> c.consume(); drag = drag?.let { it.first to it.second + d.x } },
                            onDragEnd = { drag?.let { (from, x) -> move(from, from + (x / step).roundToInt()) }; drag = null },
                            onDragCancel = { drag = null },
                        )
                    }
                    .semantics {
                        customActions = listOfNotNull(
                            if (i > 0) CustomAccessibilityAction(earlier) { move(i, i - 1); true } else null,
                            if (i < my.lastIndex) CustomAccessibilityAction(later) { move(i, i + 1); true } else null,
                        )
                    }
                    .padding(8.dp),
            ) {
                Thumb(f, config, state, inSlot = false, border = null)
                T(stringResource(R.string.clock_numbered, i + 1, stringResource(spec(f).label)), 13.sp, 500, SK.text, Modifier.padding(top = 8.dp), maxLines = 1)
            }
        }
    }
}

@Composable
internal fun GalleryCard(face: FaceId, on: Boolean, config: AppConfig, state: StandbyState, modifier: Modifier, index: Int? = null, pill: Boolean = false, onClick: () -> Unit) {
    SelectCell(on, modifier, onClick, label = stringResource(R.string.clock_select, stringResource(spec(face).label)), dot = !pill) {
        Thumb(face, config, state, inSlot = true, border = null)
        Row(Modifier.fillMaxWidth().padding(start = 2.dp, end = 2.dp, top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            T(stringResource(spec(face).label), 12.5.sp, 500, SK.text, Modifier.weight(1f, fill = false), maxLines = 1)
            // beside the name: over the picture it hid the first digit
            if (on && pill) Box(Modifier.padding(start = 6.dp).clip(RoundedCornerShape(50)).background(SK.accent).padding(horizontal = 8.dp, vertical = 2.dp)) {
                T(stringResource(R.string.clock_now_pill), 11.5.sp, 800, SK.onAccent, maxLines = 1)
            }
            if (index != null) T("%02d".format(index), 10.5.sp, 500, SK.muted, mono = true)
        }
    }
}

/** A face in the add screen: picked = dimmed whole tile + 46 dp centred check (CardPickerSheet look). */
@Composable
private fun PickTile(face: FaceId, picked: Boolean, config: AppConfig, state: StandbyState, modifier: Modifier, onClick: () -> Unit) {
    val acc = LocalAccent.current
    Column(
        modifier.clip(RoundedCornerShape(6.dp)).background(SK.surface).border(1.dp, SK.line, RoundedCornerShape(6.dp))
            .clickable(onClickLabel = stringResource(if (picked) R.string.clock_tile_remove else R.string.clock_tile_add), onClick = onClick).padding(5.dp),
    ) {
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(3.dp)).then(if (picked) Modifier.border(2.dp, SK.sel, RoundedCornerShape(3.dp)) else Modifier)) {
            Thumb(face, config, state, inSlot = true, border = null)
            if (picked) Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.55f)), Alignment.Center) { // literal-ok: the card picker's veil
                Box(Modifier.size(46.dp).clip(CircleShape).background(SK.sel), Alignment.Center) { Icon(Ic.CHECK, SK.onSel, 24.dp) }
            }
        }
        T(stringResource(spec(face).label), 13.sp, if (picked) 700 else 500, SK.text, Modifier.padding(top = 8.dp), maxLines = 1)
    }
}

// ---- 꾸미기 (mockup SCREENS.style): [색 조합 바꾸기][이전 조합][기본으로] under the preview, then spec(face).rows / more -----

private val FONT_ORDER = FontId.entries.filter { !it.hangul }
private val HANGUL_FONTS = FontId.entries.filter { it.hangul }
@Composable
private fun ledNames() = listOf(R.string.clock_led_red, R.string.clock_led_green, R.string.clock_led_blue, R.string.clock_led_amber).map { stringResource(it) }.zip(FaceDefaults.LEDS)

@Composable
private fun hoursOptions() = listOf(stringResource(R.string.clock_hours_auto), stringResource(R.string.clock_hours_12), stringResource(R.string.clock_hours_24))
/** plan-r15 F11: fonts shown by their "12" sample only (their names are read out, not printed). */
private val UNNAMED_FONTS = emptySet<FontId>() // operator 2026-11-18: every font tile shows its name

@Composable
fun ClockStyleScreen(face: FaceId, config: AppConfig, update: Update, back: () -> Unit) {
    val sp = spec(face)
    val style = config.clockStyle(face)
    fun edit(f: (ClockStyle) -> ClockStyle) = update { it.copy(styles = it.styles + (face to f(it.clockStyle(face)))) }
    // [이전 조합]: the colours from before the last shuffle (one level)
    var prev by rememberSaveable { mutableStateOf<Map<ColorShuffle.Field, Long>?>(null) }
    // seed = the current colours + a press counter: each press differs, and shots stay reproducible
    var presses by rememberSaveable { mutableIntStateOf(0) }
    val shuffle = ColorShuffle.supports(face)
    val visible = { r: StyleRow ->
        // numerals and ticks shape only the analog dials that carry them (the wall clock always has them)
        face != FaceId.ANALOG || (r != StyleRow.ANALOG_NUMBERS && r != StyleRow.ANALOG_TICKS) || config.analogStyle == AnalogStyle.ROUND || config.analogStyle == AnalogStyle.RECT
    }
    val firstColour = sp.rows.firstOrNull { it.part != null || it.preset }
    val own = rememberOwnPhotos(if (face == FaceId.PHOTOS_TIME || face == FaceId.GLASS_PHOTO) config.photoFolders else emptyList())
    val first = Slide(stringResource(sp.label)) { l -> ClockFace(face, config.clockStyle(face), l.state.withPhotos(own), Modifier.fillMaxSize(), analog = config.analogStyle) }

    // plan-r15 F2: 낮|밤 only where the night look differs (light themes, the 야광 clocks)
    val dayNight = config.baseTheme().tokens.light || face in kr.dot.sb.ui.clock.Relief.FACES || face in kr.dot.sb.ui.clock.Home.FACES
    Page(stringResource(R.string.clock_customize_title, stringResource(sp.label)), back, preview = Preview(config, listOf(first), dayNight = dayNight)) {
        // 11-14: one row right under the preview, the same order in every editor: [색 조합 바꾸기] [이전 조합] [기본으로]
        Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (shuffle) {
                ActionButton(stringResource(R.string.clock_shuffle), {
                    val cur = config.clockStyle(face)
                    prev = ColorShuffle.current(face, cur)
                    // toString, not hashCode: enum hashCodes are identity-based and change every process
                    val seed = cur.toString().hashCode() + presses++
                    edit { ColorShuffle.apply(face, it, ColorShuffle.next(face, it, seed)) }
                }, Modifier.weight(1.45f), primary = false) // the longest label: full width at 411 dp
                ActionButton(stringResource(R.string.clock_previous), { prev?.let { p -> edit { ColorShuffle.apply(face, it, p) } }; prev = null }, Modifier.weight(1f), primary = false, enabled = prev != null)
            }
            ActionButton(stringResource(R.string.clock_reset), { prev = null; update { it.copy(styles = it.styles - face) } }, Modifier.weight(1f), primary = false, enabled = face in config.styles)
        }
        Section(null) {
            sp.rows.filter(visible).forEach { r -> item { StyleControl(r, face, style, config, update, ::edit, firstColour = r == firstColour) } }
        }
        val more = sp.more.filter(visible)
        if (more.isNotEmpty()) More { Section(null) { more.forEach { r -> item { StyleControl(r, face, style, config, update, ::edit, firstColour = false) } } } }
    }
}

/** One [StyleRow] as its Kit control (mockup `rowOf`). The first colour row shows its swatches, later ones fold into a dot. */
@Composable
private fun StyleControl(r: StyleRow, face: FaceId, style: ClockStyle, config: AppConfig, update: Update, edit: ((ClockStyle) -> ClockStyle) -> Unit, firstColour: Boolean) {
    val part = r.part
    if (r == StyleRow.FACE_COLOR && face in kr.dot.sb.ui.clock.Relief.FACES) {
        // the mockup's eight dials by name, plus 직접 고르기 (a custom dial derives its ink)
        ControlRow(stringResource(R.string.clock_dial_color)) { NamedSwatches(kr.dot.sb.ui.clock.Relief.DIALS.map { stringResource(it.label) to it.dial }, kr.dot.sb.ui.clock.Relief.dial(style), showNames = false, onChange = { v -> edit { it.copy(faceColor = v) } }) }
        return
    }
    if (part != null) {
        val c = r.color(style, face)!!
        if (firstColour) ControlRow(stringResource(part)) { ColorPalette(c, { v -> edit { r.withColor(it, v) } }) }
        else ColorRow(stringResource(part), c) { v -> edit { r.withColor(it, v) } }
        return
    }
    when (r) {
        StyleRow.LED -> ControlRow(stringResource(R.string.clock_led_color)) { NamedSwatches(ledNames(), style.ledColor ?: FaceDefaults.LEDS[0], onChange = { v -> edit { it.copy(ledColor = v) } }) }
        StyleRow.PAIR -> ControlRow(stringResource(R.string.clock_pair)) { PresetSwatches(FaceDefaults.PAIRS, style.pairPreset ?: 0, { i -> edit { it.copy(pairPreset = i) } }) }
        StyleRow.TRIO -> ControlRow(stringResource(R.string.clock_trio)) { PresetSwatches(FaceDefaults.TRIOS, style.trioPreset ?: 0, { i -> edit { it.copy(trioPreset = i) } }) }
        StyleRow.SOLAR -> ControlRow(stringResource(R.string.clock_trio)) {
            val sets = ClockStyle.SOLAR_SETS
            PresetSwatches(sets.map { it.take(2) }, sets.indexOfFirst { it[0] == style.bgColor && it[1] == style.bgColor2 }, { i ->
                val set = sets[i]
                edit { it.copy(bgColor = set[0], bgColor2 = set[1], color = set[2], color2 = set[3], effect = Effect.TWO_COLOR, background = Background.GRADIENT) }
            }, blend = true)
        }
        // plan-r15 F6: words at both ends, no % or weight number
        StyleRow.SIZE -> WordSlider(stringResource(R.string.clock_size), stringResource(R.string.clock_size_small), stringResource(R.string.clock_size_large), style.sizePct.toFloat(), { v -> edit { it.copy(sizePct = v.toInt()) } }, range = 60f..130f)
        StyleRow.WEIGHT -> WordSlider(stringResource(R.string.clock_weight), stringResource(R.string.clock_weight_thin), stringResource(R.string.clock_weight_bold), style.weight.toFloat(), { v -> edit { it.copy(weight = (v / 50).roundToInt() * 50) } }, range = 100f..950f)
        StyleRow.INFO -> Column {
            SwitchRow(stringResource(R.string.clock_show_info), style.showInfo, { v -> edit { it.copy(showInfo = v) } }, subtitle = stringResource(R.string.clock_show_info_sub))
            // plan-r15 F3: 하루 막대 and the info line read the calendar
            if (style.showInfo && face == FaceId.DAY_BAR) PermLine(Perm.CALENDAR)
        }
        StyleRow.FONT, StyleRow.DIAL_FONT -> ControlRow(
            stringResource(when { r == StyleRow.DIAL_FONT -> R.string.clock_font_dial; face == FaceId.FLIP -> R.string.clock_font_flap; else -> R.string.clock_font }),
        ) {
            FontGrid(FONT_ORDER, style.font, "12") { f, w ->
                // 11-16: on 디지털, 둥근 굵은 글씨 is one tap to the old look (middle digit in accent + overlap); both stay switchable
                val look = face == FaceId.DIGITAL && f == FontId.ROUNDED_HEAVY
                // operator 2026-11-18: a new font keeps colour and size only; its own look (middle colour, overlap) resets
                edit { it.copy(font = f, weight = w, accentMiddle = look, overlap = look) }
            }
        }
        StyleRow.WORD_LANG -> ControlRow(stringResource(R.string.clock_word_lang)) {
            Segmented(kr.dot.sb.model.WordLang.entries.map { stringResource(it.label) }, style.wordLang.ordinal, { i -> edit { it.copy(wordLang = kr.dot.sb.model.WordLang.entries[i]) } })
        }
        StyleRow.KFONT -> ControlRow(stringResource(R.string.clock_font), note = stringResource(R.string.clock_font_hangul_note)) { FontGrid(HANGUL_FONTS, style.font, if ((style.wordLang.tag ?: AppLanguage.lang(androidx.compose.ui.platform.LocalContext.current)) == "ko") "아홉" else "nine") { f, w -> edit { it.copy(font = f, weight = w) } } }
        StyleRow.FX -> ControlRow(stringResource(R.string.clock_effect), note = stringResource(R.string.clock_effect_note)) {
            Segmented(Effect.entries.map { stringResource(it.label) }, style.effect.ordinal, { i -> edit { it.copy(effect = Effect.entries[i]) } })
            if (style.effect == Effect.TWO_COLOR) {
                T(stringResource(R.string.clock_second_color), 16.sp, 500, SK.text, Modifier.padding(top = 12.dp, bottom = 4.dp))
                ColorPalette(style.color2, { v -> edit { it.copy(color2 = v) } })
            }
        }
        StyleRow.BG -> ControlRow(stringResource(R.string.clock_bg)) {
            Segmented(Background.entries.map { stringResource(it.label) }, style.background.ordinal, { i -> edit { it.copy(background = Background.entries[i]) } })
            if (style.background != Background.BLACK) {
                T(stringResource(if (style.background == Background.GRADIENT) R.string.clock_bg_start else R.string.clock_bg_color), 16.sp, 500, SK.text, Modifier.padding(top = 12.dp, bottom = 4.dp))
                ColorPalette(style.bgColor, { v -> edit { it.copy(bgColor = v) } })
            }
            if (style.background == Background.GRADIENT) {
                T(stringResource(R.string.clock_bg_end), 16.sp, 500, SK.text, Modifier.padding(top = 12.dp, bottom = 4.dp))
                ColorPalette(style.bgColor2, { v -> edit { it.copy(bgColor2 = v) } })
            }
        }
        // r14: the iPhone side strip is gone; a stored IPHONE draws (and shows) as 가운데
        StyleRow.LAYOUT -> ControlRow(stringResource(R.string.clock_layout)) {
            val ls = listOf(ClockLayout.CENTER, ClockLayout.TWO_LINES)
            Segmented(ls.map { stringResource(it.label) }, if (style.layout == ClockLayout.TWO_LINES) 1 else 0, { i -> edit { it.copy(layout = ls[i]) } })
        }
        StyleRow.ACCENT_MIDDLE -> SwitchRow(stringResource(R.string.clock_accent_middle), style.accentMiddle, { v -> edit { it.copy(accentMiddle = v) } }, subtitle = stringResource(R.string.clock_accent_middle_sub))
        StyleRow.FILL -> SwitchRow(stringResource(R.string.clock_fill), style.fill, { v -> edit { it.copy(fill = v) } }, subtitle = stringResource(R.string.clock_fill_sub))
        StyleRow.OVERLAP -> SwitchRow(stringResource(R.string.clock_overlap), style.overlap, { v -> edit { it.copy(overlap = v) } }, subtitle = stringResource(R.string.clock_overlap_sub))
        StyleRow.CLEAR_BG -> SwitchRow(stringResource(R.string.clock_clear_bg), style.clearBg, { v -> edit { it.copy(clearBg = v) } }, subtitle = stringResource(R.string.clock_clear_bg_sub))
        StyleRow.SHAPE -> ControlRow(stringResource(R.string.clock_shape)) { AnalogStylePicker(config, style, update) }
        StyleRow.ANALOG_NUMBERS -> {
            // DUO stays a decode-only alias of TWELVE (D7)
            val nums = AnalogNumbers.entries - AnalogNumbers.DUO
            val cur = if (style.analogNumbers == AnalogNumbers.DUO) AnalogNumbers.TWELVE else style.analogNumbers
            ControlRow(stringResource(R.string.clock_numbers)) { Segmented(nums.map { stringResource(it.label) }, nums.indexOf(cur), { i -> edit { it.copy(analogNumbers = nums[i]) } }) }
        }
        StyleRow.ANALOG_TICKS -> ControlRow(stringResource(R.string.clock_ticks)) { Segmented(AnalogTicks.entries.map { stringResource(it.label) }, style.analogTicks.ordinal, { i -> edit { it.copy(analogTicks = AnalogTicks.entries[i]) } }) }
        // r11 Part C (Relief faces)
        StyleRow.LUME_VIEW -> ControlRow(stringResource(R.string.clock_view), note = stringResource(R.string.clock_view_note)) {
            Segmented(kr.dot.sb.model.LumeView.entries.map { stringResource(it.label) }, style.lumeView.ordinal, { i -> edit { it.copy(lumeView = kr.dot.sb.model.LumeView.entries[i]) } })
        }
        StyleRow.MOVEMENT -> ControlRow(stringResource(R.string.clock_second_hand)) { Segmented(listOf(stringResource(R.string.clock_hand_tick), stringResource(R.string.clock_hand_sweep)), if (style.sweep) 1 else 0, { i -> edit { it.copy(sweep = i == 1) } }) }
        StyleRow.INDEX_ONLY -> ControlRow(stringResource(R.string.clock_numbers)) {
            Segmented(listOf(stringResource(R.string.clock_numbers), stringResource(R.string.clock_numbers_ticks_only)), if (style.analogNumbers == AnalogNumbers.NONE) 1 else 0, { i -> edit { it.copy(analogNumbers = if (i == 1) AnalogNumbers.NONE else AnalogNumbers.TWELVE) } })
        }
        StyleRow.SQUARE_NUMERALS -> ControlRow(stringResource(R.string.clock_numbers)) {
            Segmented(kr.dot.sb.model.SquareNumerals.entries.map { stringResource(it.label) }, style.squareNumerals.ordinal, { i -> edit { it.copy(squareNumerals = kr.dot.sb.model.SquareNumerals.entries[i]) } })
        }
        // plan-r13 B4: named apart from the global 시간 표시, in its order
        StyleRow.HOURS -> ControlRow(stringResource(R.string.clock_hours_this)) {
            Segmented(hoursOptions(), when (style.h24) { null -> 0; false -> 1; true -> 2 }, { i -> edit { it.copy(h24 = when (i) { 0 -> null; 1 -> false; else -> true }) } })
        }
        StyleRow.GHOST -> SwitchRow(stringResource(R.string.clock_ghost), style.ghost, { v -> edit { it.copy(ghost = v) } }, subtitle = stringResource(R.string.clock_ghost_sub))
        StyleRow.DATE_WINDOW -> SwitchRow(stringResource(R.string.clock_date_window), style.showInfo, { v -> edit { it.copy(showInfo = v) } }, subtitle = stringResource(R.string.clock_date_window_sub))
        StyleRow.DATE_DAY -> SwitchRow(stringResource(R.string.clock_date_day), style.showInfo, { v -> edit { it.copy(showInfo = v) } }, subtitle = stringResource(R.string.clock_date_day_sub))
        else -> Unit // colour rows are handled above
    }
}

/** Font tiles, three per line, each drawn in its own font ([sample] = "12" for digits, "아홉" for Hangul). */
@Composable
private fun FontGrid(fonts: List<FontId>, selected: FontId, sample: String, onPick: (FontId, Int) -> Unit) {
    val themeW = kr.dot.sb.ui.theme.LocalTheme.current.tokens.digitWeight
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        fonts.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { f -> FontTile(f, f == selected, sample, Modifier.weight(1f)) { onPick(f, if (f == FontId.THEME) themeW else f.defaultWeight) } }
                repeat(3 - row.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun FontTile(font: FontId, on: Boolean, sample: String, modifier: Modifier, onClick: () -> Unit) {
    val acc = LocalAccent.current
    val shape = RoundedCornerShape(6.dp)
    val th = kr.dot.sb.ui.theme.LocalTheme.current
    val w = if (font == FontId.THEME) th.tokens.digitWeight else font.defaultWeight
    val unnamed = font in UNNAMED_FONTS
    val fontName = stringResource(font.label)
    SelectCell(on, modifier, onClick, label = stringResource(R.string.clock_select, fontName)) {
        Column(
            Modifier.fillMaxWidth().then(if (unnamed) Modifier.semantics { contentDescription = fontName } else Modifier).padding(vertical = 5.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.height(56.dp), Alignment.Center) {
                Text(
                    sample, color = SK.text, fontSize = if (font.hangul) 30.sp else 38.sp, fontFamily = th.digits(font, w),
                    fontWeight = FontWeight(w.coerceIn(100, 900)), maxLines = 1,
                )
            }
            if (!unnamed) T(stringResource(font.label), 12.sp, if (on) 700 else 500, if (on) SK.text else SK.muted, Modifier.padding(top = 2.dp), maxLines = 1, align = TextAlign.Center)
        }
    }
}

/** The five full-screen analog styles as live thumbnails (no theme names); a tap sets `AppConfig.analogStyle`. */
@Composable
private fun AnalogStylePicker(config: AppConfig, style: ClockStyle, update: Update) {
    val acc = LocalAccent.current
    val state = remember(config) { Sample.state(config) }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        AnalogStyle.entries.forEach { k ->
            val on = k == config.analogStyle
            SelectCell(on, Modifier.width(136.dp), { update { it.copy(analogStyle = k) } }, label = stringResource(R.string.clock_select, stringResource(k.label))) {
                PreviewFrame(PreviewDevice.FOLD_COVER.w, PreviewDevice.FOLD_COVER.h, Modifier.fillMaxWidth(), radius = 8.dp) {
                    ClockFace(FaceId.ANALOG, style, state, Modifier.fillMaxSize(), analog = k)
                }
                T(stringResource(k.label), 13.sp, if (on) 700 else 500, SK.text, Modifier.padding(top = 6.dp, start = 2.dp), maxLines = 1)
            }
        }
    }
}

/**
 * plan-r15 E4: one photo from the picked folders for the 사진 위 시간 previews, loaded off the main thread; null = no
 * folders or nothing readable (the previews keep the sample photo).
 */
@Composable
private fun rememberOwnPhotos(folders: List<String>): List<kr.dot.sb.ui.state.Photo>? {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    return androidx.compose.runtime.produceState<List<kr.dot.sb.ui.state.Photo>?>(null, folders) {
        if (folders.isEmpty()) return@produceState
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { kr.dot.sb.data.PhotoIndex.get(ctx, folders).let { kr.dot.sb.data.PhotoIndex.photos(ctx, it, null, 1) } }.getOrNull()
        }?.takeIf { it.isNotEmpty() }
    }.value
}

private fun StandbyState.withPhotos(own: List<kr.dot.sb.ui.state.Photo>?) = if (own == null) this else copy(photos = own)
