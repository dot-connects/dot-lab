@file:OptIn(ExperimentalLayoutApi::class)

package kr.dot.sb.settings

import kr.dot.sb.ui.theme.readAs
import kr.dot.sb.ui.theme.wordsWhole

import androidx.compose.ui.res.stringResource
import kr.dot.sb.R

import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalConfiguration
import android.content.res.Configuration
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.min
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextDecoration
import kotlinx.coroutines.launch
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kr.dot.sb.ui.theme.Fonts

/** Settings palette (design-system §6). Settings is its own dark UI, not a StandBy surface. */
object SK {
    /** The phone is in dark mode: set by [SettingsTheme] (the activity restarts when the mode changes). */
    var dark = false
    // 12-02 r5 "받침대 위의 물건" (mockups/redesign-r5/obj.html): a warm light grey desk, white cards, navy, one coral.
    val bg get() = if (dark) Color(0xFF14161C) else Color(0xFFE9E6E0)
    val surface get() = if (dark) Color(0xFF1F222B) else Color(0xFFFBFAF7)
    val surface2 get() = if (dark) Color(0xFF2B2F3A) else Color(0xFFE2DED6)
    val line get() = if (dark) Color(0xFF353A47) else Color(0xFFE3DFD7)
    val text get() = if (dark) Color(0xFFECEAE4) else Color(0xFF1B2238)
    val muted get() = if (dark) Color(0xFFA9AEBD) else Color(0xFF545A6D)
    val danger get() = if (dark) Color(0xFFFF8A80) else Color(0xFFB02B24)
    val ok get() = if (dark) Color(0xFF5CC98A) else Color(0xFF2E8B57)
    val scrim = Color(0xB3000000)
    /** Text and glyphs on [scrim] (a badge over a preview). */
    val onScrim = Color.White
    /** Reason a row is disabled (mockup .why). */
    val why get() = if (dark) Color(0xFFE6B566) else Color(0xFF7A4F0E)
    /** The one accent: fills, switches, primary buttons. */
    val accent = Color(0xFFFF6F59)
    /** Accent as text on cream (4.5:1) and the soft tint of a selected tile; ink on an accent fill. */
    val accentText get() = if (dark) Color(0xFFECEAE4) else Color(0xFF1B2238)
    val accentSoft get() = if (dark) Color(0xFF2B2F3A) else Color(0xFFE2DED6)
    val onAccent = Color(0xFF1B2238)
    /** Selected segment / chip: navy with cream text. */
    val sel get() = if (dark) Color(0xFFECEAE4) else Color(0xFF1B2238)
    val onSel get() = if (dark) Color(0xFF1B2238) else Color(0xFFF4EEE3)
    /** The coral as text on [sel] (되돌리기 in the undo bar). */
    val onSelAccent get() = if (dark) Color(0xFFB02B24) else Color(0xFFFF9A88)
    /** The black hero screen and the muted text on it. */
    val stage = Color(0xFF000000)
    val onStage = Color(0xFFB8B8BE)
    /** The coral tint behind a row icon that needs the operator (r5 `--tint`). */
    val alertTint get() = if (dark) Color(0x33FF8A80) else Color(0xFFFFE4DC)
}

/** True inside a black hero (first run): the preview draws without its cream edge. */
val LocalOnStage = compositionLocalOf { false }

/**
 * r5: the one expressive face, for page titles only. The mockup's Bagel Fat One is bundled as a Latin-only clock
 * subset, so titles use the round heavy Jua (card_round, full Hangul, already bundled for the cards).
 */
val TitleFamily = androidx.compose.ui.text.font.FontFamily(androidx.compose.ui.text.font.Font(kr.dot.sb.R.font.card_round))

/** A page or step title in [TitleFamily]. */
@Composable
fun TitleText(text: String, size: TextUnit, modifier: Modifier = Modifier, color: Color = SK.text, maxLines: Int = Int.MAX_VALUE) {
    Text(text, modifier, color = color, fontSize = size, fontFamily = TitleFamily, lineHeight = size * 1.2f, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
}

/** Monospace for numbers, counters and values (variant C 계기판: "01", "3 / 4", "7개"). */
val MonoFamily = androidx.compose.ui.text.font.FontFamily.Monospace

val LocalAccent = compositionLocalOf { Color(0xFF76A6F3) }

fun Long.c(): Color = Color(this)

/** [this] + 을/를 by its last syllable's final consonant (장작불을, 파도를). */
fun String.obj(): String = this + if (lastOrNull()?.let { it in '가'..'힣' && (it - '가') % 28 != 0 } == true) "을" else "를"
/** [this] + 로/으로 by its last syllable (모듈로, 디지털로, 플립으로); a name ending in Latin letters takes 로. */
fun String.ro(): String = this + if (lastOrNull()?.let { it in '가'..'힣' && (it - '가') % 28 !in listOf(0, 8) } == true) "으로" else "로"
fun Color.toLongArgb(): Long = toArgb().toLong() and 0xFFFFFFFFL

@Composable
fun SettingsTheme(accent: Color, content: @Composable () -> Unit) {
    SK.dark = isSystemInDarkTheme()
    MaterialTheme(
        colorScheme = if (SK.dark) darkColorScheme(primary = accent, onPrimary = SK.onAccent, background = SK.bg, surface = SK.surface, onSurface = SK.text)
        else lightColorScheme(primary = accent, onPrimary = SK.onAccent, background = SK.bg, surface = SK.surface, onSurface = SK.text),
    ) {
        CompositionLocalProvider(LocalAccent provides accent) { content() }
    }
}

internal val PHRASE = androidx.compose.ui.text.style.LineBreak.Paragraph.copy(wordBreak = androidx.compose.ui.text.style.LineBreak.WordBreak.Phrase)

/** Every string in settings goes through here so Samsung's system font never leaks in (Fonts.ui = Pretendard). */
@Composable
fun T(
    text: String,
    size: TextUnit = 16.sp,
    weight: Int = 500,
    color: Color = SK.text,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    align: TextAlign? = null,
    lineHeight: TextUnit = TextUnit.Unspecified,
    mono: Boolean = false,
    /** Korean lines break between words, not inside one (short copy the user reads once: first run, the ad sheet). */
    phrase: Boolean = false,
) {
    val raw = androidx.compose.ui.text.AnnotatedString(text)
    val drawn = if (phrase) raw.wordsWhole() else raw
    Text(
        drawn, modifier.readAs(raw, drawn), style = if (phrase) androidx.compose.material3.LocalTextStyle.current.copy(lineBreak = PHRASE) else androidx.compose.material3.LocalTextStyle.current,
        color = color, fontSize = size, fontFamily = if (mono) MonoFamily else Fonts.ui(weight), fontWeight = FontWeight(weight.coerceIn(100, 900)),
        maxLines = maxLines, overflow = TextOverflow.Ellipsis, textAlign = align, lineHeight = lineHeight,
    )
}

// ---- icons (drawn, 2 dp round strokes) ---------------------------------------------------------------------------

/**
 * Settings glyphs. plan-r15 F0/F1: the home rows' line icons (THEME, PAGES, TIP, INFO; the rest come from the cards'
 * icon set), GEAR on card rows, MORE (⋯) instead of long-press menus, HANDLE for drag order in 편집.
 */
enum class Ic { BACK, CHEVRON, PLUS, CLOSE, UP, DOWN, CHECK, EDIT, GEAR, MORE, HANDLE, THEME, PAGES, TIP, INFO, BOLT }

@Composable
fun Icon(ic: Ic, tint: Color = SK.muted, size: Dp = 22.dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val s = this.size.minDimension
        val stroke = Stroke(width = s / 11f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun p(vararg xy: Float) = Path().apply { xy.toList().chunked(2).forEachIndexed { i, (x, y) -> if (i == 0) moveTo(x * s, y * s) else lineTo(x * s, y * s) } }
        fun ring(x: Float, y: Float, r: Float) = drawCircle(tint, r * s, Offset(x * s, y * s), style = stroke)
        fun dot(x: Float, y: Float, r: Float) = drawCircle(tint, r * s, Offset(x * s, y * s))
        when (ic) {
            Ic.GEAR -> {
                ring(0.5f, 0.5f, 0.16f)
                for (k in 0 until 8) {
                    val a = k * Math.PI / 4
                    val c = kotlin.math.cos(a).toFloat(); val n = kotlin.math.sin(a).toFloat()
                    drawLine(tint, Offset((0.5f + 0.27f * c) * s, (0.5f + 0.27f * n) * s), Offset((0.5f + 0.36f * c) * s, (0.5f + 0.36f * n) * s), s / 11f, StrokeCap.Round)
                }
                ring(0.5f, 0.5f, 0.27f)
                return@Canvas
            }
            Ic.MORE -> { dot(0.25f, 0.5f, 0.07f); dot(0.5f, 0.5f, 0.07f); dot(0.75f, 0.5f, 0.07f); return@Canvas }
            Ic.THEME -> {
                ring(0.5f, 0.5f, 0.32f)
                drawArc(tint, 90f, 180f, true, Offset(0.18f * s, 0.18f * s), Size(0.64f * s, 0.64f * s))
                return@Canvas
            }
            Ic.PAGES -> {
                for ((x, y) in listOf(0.16f to 0.2f, 0.54f to 0.2f, 0.16f to 0.54f, 0.54f to 0.54f)) {
                    drawRoundRect(tint, Offset(x * s, y * s), Size(0.3f * s, 0.26f * s), androidx.compose.ui.geometry.CornerRadius(0.05f * s), style = stroke)
                }
                return@Canvas
            }
            Ic.TIP -> {
                ring(0.5f, 0.4f, 0.22f)
                drawPath(p(0.4f, 0.74f, 0.6f, 0.74f), tint, style = stroke)
                drawPath(p(0.43f, 0.86f, 0.57f, 0.86f), tint, style = stroke)
                return@Canvas
            }
            Ic.INFO -> {
                ring(0.5f, 0.5f, 0.36f)
                drawPath(p(0.5f, 0.46f, 0.5f, 0.68f), tint, style = stroke)
                dot(0.5f, 0.33f, 0.05f)
                return@Canvas
            }
            else -> Unit
        }
        val path = when (ic) {
            Ic.BACK -> p(0.62f, 0.2f, 0.32f, 0.5f, 0.62f, 0.8f)
            Ic.CHEVRON -> p(0.38f, 0.2f, 0.68f, 0.5f, 0.38f, 0.8f)
            Ic.UP -> p(0.2f, 0.62f, 0.5f, 0.32f, 0.8f, 0.62f)
            Ic.DOWN -> p(0.2f, 0.38f, 0.5f, 0.68f, 0.8f, 0.38f)
            Ic.CHECK -> p(0.2f, 0.52f, 0.42f, 0.72f, 0.8f, 0.3f)
            Ic.PLUS -> Path().apply { moveTo(0.5f * s, 0.2f * s); lineTo(0.5f * s, 0.8f * s); moveTo(0.2f * s, 0.5f * s); lineTo(0.8f * s, 0.5f * s) }
            Ic.CLOSE -> Path().apply { moveTo(0.27f * s, 0.27f * s); lineTo(0.73f * s, 0.73f * s); moveTo(0.73f * s, 0.27f * s); lineTo(0.27f * s, 0.73f * s) }
            // pencil on the 24-unit grid: body M4 20 L4 16 L15 5 L19 9 L8 20 Z, ferrule M13 7 L17 11
            Ic.EDIT -> p(4f / 24, 20f / 24, 4f / 24, 16f / 24, 15f / 24, 5f / 24, 19f / 24, 9f / 24, 8f / 24, 20f / 24).apply { close(); moveTo(13f / 24 * s, 7f / 24 * s); lineTo(17f / 24 * s, 11f / 24 * s) }
            Ic.BOLT -> p(0.56f, 0.12f, 0.26f, 0.56f, 0.5f, 0.56f, 0.44f, 0.88f, 0.74f, 0.44f, 0.5f, 0.44f).apply { close() }
            Ic.HANDLE -> Path().apply { for (y in listOf(0.34f, 0.5f, 0.66f)) { moveTo(0.22f * s, y * s); lineTo(0.78f * s, y * s) } }
            else -> Path()
        }
        drawPath(path, tint, style = stroke)
    }
}

@Composable
fun IconBtn(ic: Ic, onClick: () -> Unit, tint: Color = SK.muted, enabled: Boolean = true, modifier: Modifier = Modifier) {
    val back = if (ic == Ic.BACK) stringResource(kr.dot.sb.R.string.a11y_back) else null
    Box(modifier.size(48.dp).clip(CircleShape).clickable(enabled = enabled, onClick = onClick)
        .then(if (back != null) Modifier.semantics { contentDescription = back } else Modifier), Alignment.Center) {
        Icon(ic, if (enabled) tint else SK.line)
    }
}

// ---- page, sections, rows -----------------------------------------------------------------------------------------

/** Inside the left (preview) pane of a two-pane page: the frame height that fits the pane (null elsewhere). */
val LocalPreviewPane = compositionLocalOf<Dp?> { null }

/** The preview bar state shared by the page-settings screens ([Preview.onSettle]); [RouteHost] provides it. */
val LocalPageBar = compositionLocalOf<PreviewState?> { null }

/** True on a two-pane page (Fold inner): [More] starts open there (consensus "자세히 open by default"). */
val LocalTwoPane = compositionLocalOf { false }

/**
 * A settings page. [preview] (r10) = the screen's live preview: on a phone it is the first item of the list, and once it
 * has scrolled away a 96 dp mini (+ [miniActions]) overlays the top without changing the list's height; a tap on the mini
 * scrolls back up; below 420 dp tall the mini is 56 dp. Landscape and width >= 600 dp (Fold inner): two panes, the
 * preview on the left 55 %, the rows on the right 45 % (Fold inner portrait = one column). [sticky] (r13 사용자 지정: the
 * tab row) sits after [content] and pins under the mini (or the top) once it scrolls there; [after] follows it.
 * Insets: the settings root pads for bars and cutouts; only the rows' scroll here (and [Sheet]) pad for the keyboard.
 */
@Composable
fun Page(
    title: String, onBack: (() -> Unit)?, modifier: Modifier = Modifier,
    preview: Preview? = null,
    miniActions: (@Composable () -> Unit)? = null,
    sticky: (@Composable () -> Unit)? = null,
    after: (@Composable ColumnScope.() -> Unit)? = null,
    /** r5: a control at the right end of the title bar (Home's 지금 보기). */
    action: (@Composable () -> Unit)? = null,
    /** false = nothing sticks to the top once the preview has scrolled away (Home). */
    mini: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    // plan-r15 F2: the preview follows this window (cover / inner, rotation)
    val phone = LocalSettingsEnv.current.phone
    val ownBar = rememberSaveable(saver = PreviewState.Saver) { PreviewState(night = preview?.night == true) }
    val st = LocalPageBar.current?.takeIf { preview?.onSettle != null } ?: ownBar
    val pager = rememberPagerState(preview?.initial ?: 0) { preview?.slides?.size ?: 0 }
    if (preview?.onSettle != null) {
        // a page's settings: settling on another page opens that page's settings (the new screen opens on it, no jump)
        val cur by rememberUpdatedState(preview)
        LaunchedEffect(pager) { snapshotFlow { pager.settledPage }.collect { if (it != cur.initial) cur.onSettle?.invoke(it) } }
    }
    var full by remember { mutableStateOf<Int?>(null) }
    val fullPreview: @Composable () -> Unit = { if (preview != null) FullPreview(preview, st, pager, phone) { full = it } }
    Box(modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.fillMaxSize().background(SK.bg), contentAlignment = Alignment.TopCenter) {
            // plan-r13 C3: the window's orientation (= width > height on a phone; a tall test viewport keeps its "land")
            val land = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
            val twoPane = maxWidth >= 600.dp && preview != null && land
            val short = maxHeight < 420.dp
            Column(Modifier.widthIn(max = if (twoPane) 1200.dp else 720.dp).fillMaxSize()) {
                // r5: no rule under the bar; the title is the page's one expressive line
                Row(Modifier.fillMaxWidth().height(64.dp).padding(start = if (onBack != null) 4.dp else 20.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (onBack != null) { IconBtn(Ic.BACK, onBack, SK.text); Spacer(Modifier.width(2.dp)) }
                    TitleText(title, if (onBack != null) 22.sp else 29.sp, Modifier.weight(1f), maxLines = 1)
                    LocalDraftBar.current?.invoke()
                    action?.invoke()
                }
                if (LocalAdTime.current) AdTimeLine(Modifier.padding(start = if (onBack != null) 54.dp else 20.dp, bottom = 6.dp))
                if (twoPane) {
                    Row(Modifier.weight(1f).fillMaxWidth()) {
                        BoxWithConstraints(Modifier.weight(0.55f).fillMaxHeight()) {
                            // the frame fits under the bar (52 dp), above the caption (up to two lines) and the 24 dp margin
                            CompositionLocalProvider(LocalPreviewPane provides (maxHeight - 120.dp).coerceAtLeast(120.dp)) {
                                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
                                    fullPreview()
                                }
                            }
                        }
                        CompositionLocalProvider(LocalTwoPane provides true) {
                            StickyScroll(rememberScrollState(), Modifier.weight(0.45f).fillMaxHeight(), 0, sticky, after, content)
                        }
                    }
                } else {
                    val scroll = rememberScrollState()
                    var pvH by remember { mutableIntStateOf(0) }
                    var miniH by remember { mutableIntStateOf(0) }
                    val gap = with(LocalDensity.current) { 64.dp.roundToPx() }
                    val past by remember { derivedStateOf { pvH > 0 && scroll.value > pvH - gap } }
                    val showMini = mini && preview != null && past
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        StickyScroll(scroll, Modifier.fillMaxSize(), if (showMini) miniH else 0, sticky, after) {
                            if (preview != null) Box(Modifier.fillMaxWidth().onSizeChanged { pvH = it.height }) { fullPreview() }
                            content()
                        }
                        if (showMini && preview != null) {
                            val scope = rememberCoroutineScope()
                            Box(Modifier.fillMaxWidth().onSizeChanged { miniH = it.height }) {
                                MiniPreview(preview, st, pager, phone, { scope.launch { scroll.animateScrollTo(0) } }, miniActions, if (short) 56.dp else 96.dp)
                            }
                        }
                    }
                }
            }
        }
        full?.let { i -> if (preview != null) FullScreenPreview(preview, st, phone, i) { full = null } }
    }
}

/**
 * The scrolling rows of a [Page]: [content], then [sticky] and [after]. Once [sticky] scrolls up to [pinTop] px it is
 * drawn again pinned there (the copy in the list stays, so nothing below moves).
 */
@Composable
private fun StickyScroll(
    scroll: androidx.compose.foundation.ScrollState, modifier: Modifier, pinTop: Int,
    sticky: (@Composable () -> Unit)?, after: (@Composable ColumnScope.() -> Unit)?, content: @Composable ColumnScope.() -> Unit,
) {
    var stickyY by remember { mutableIntStateOf(-1) }
    Box(modifier.imePadding()) {
        Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = 16.dp).padding(bottom = 40.dp)) {
            content()
            if (sticky != null) Box(Modifier.fillMaxWidth().onGloballyPositioned { stickyY = it.positionInParent().y.toInt() }.padding(vertical = 8.dp)) { sticky() }
            after?.invoke(this)
        }
        if (sticky != null && stickyY >= 0 && stickyY - scroll.value < pinTop) {
            Box(Modifier.offset { IntOffset(0, pinTop) }.fillMaxWidth().background(SK.bg).padding(horizontal = 16.dp, vertical = 8.dp)) { sticky() }
        }
    }
}

class GroupScope { internal val items = mutableListOf<@Composable () -> Unit>(); fun item(c: @Composable () -> Unit) { items += c } }

/** r5: rows grouped on one white card (24 dp corners), a hairline between rows that starts at the text. */
@Composable
fun Group(modifier: Modifier = Modifier, content: GroupScope.() -> Unit) {
    val scope = GroupScope().apply(content)
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(SK.surface).padding(vertical = 4.dp)) {
        scope.items.forEachIndexed { i, c ->
            if (i > 0) Box(Modifier.fillMaxWidth().padding(start = 16.dp).height(1.dp).background(SK.line))
            c()
        }
    }
}

/** Section header (label 13 sp, muted) + a group of rows + optional footnote. */
@Composable
fun Section(title: String?, footer: String? = null, content: GroupScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = if (title != null) 28.dp else 16.dp)) {
        if (title != null) T(title, 18.sp, 800, SK.text, Modifier.padding(start = 6.dp, bottom = 10.dp))
        Group(content = content)
        if (footer != null) T(footer, 13.sp, 400, SK.muted, Modifier.padding(horizontal = 8.dp, vertical = 8.dp), lineHeight = 18.sp)
    }
}

/**
 * [badge] = red pill ("설정 필요"), green with [badgeOk] ("모두 켜짐"). [enabled] = false: muted, not clickable, [why]
 * under the title in the reason colour.
 */
@Composable
fun NavRow(
    title: String, onClick: () -> Unit, subtitle: String? = null, value: String? = null, badge: String? = null,
    badgeOk: Boolean = false, enabled: Boolean = true, why: String? = null,
    /** plan-r15 F0: an accent line glyph before the title (no coloured tile). */
    lead: (@Composable () -> Unit)? = null,
) {
    Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).clickable(enabled = enabled, onClick = onClick).padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        if (lead != null) { Box(Modifier.size(24.dp), Alignment.Center) { lead() }; Spacer(Modifier.width(14.dp)) }
        // the value (one line, ellipsis) takes its own width first, at most 160 dp; the title wraps in what is left
        Column(Modifier.weight(1f)) {
            T(title, 16.sp, 500, if (enabled) SK.text else SK.muted, maxLines = if (value == null) Int.MAX_VALUE else 2)
            if (subtitle != null) T(subtitle, 13.sp, 400, SK.muted, Modifier.padding(top = 2.dp), maxLines = 2)
            if (!enabled && why != null) T(why, 13.sp, 400, SK.why, Modifier.padding(top = 2.dp), lineHeight = 18.sp)
        }
        val dim = if (enabled) 1f else 0.38f
        if (value != null) T(value, 13.sp, 400, SK.muted.copy(alpha = dim), Modifier.padding(start = 12.dp).widthIn(max = 160.dp), maxLines = 1, mono = value.none { it.isLetter() })
        if (badge != null) Pill(badge, if (badgeOk) SK.ok else SK.danger, Modifier.padding(start = 8.dp))
        Icon(Ic.CHEVRON, SK.muted.copy(alpha = 0.7f * dim), 20.dp, Modifier.padding(start = 4.dp))
    }
}

/**
 * Inline permission line under a row whose feature needs [perm] (r10: permissions live at the feature). Shows only
 * while [perm] is missing; a tap opens the system page (a runtime permission asks in-app first, SettingsEnv.onPerm).
 */
@Composable
fun PermLine(perm: Perm, modifier: Modifier = Modifier) {
    val env = LocalSettingsEnv.current
    if (env.granted[perm] == true) return
    PermLineRow(perm, modifier) { env.onPerm(perm) }
}

/** plan-r15 B4/F3: one line for a feature needing several grants ([Perm.CHARGE_START]); a tap asks the missing ones in turn. */
@Composable
fun PermLine(perms: List<Perm>, modifier: Modifier = Modifier) {
    val env = LocalSettingsEnv.current
    val first = perms.firstOrNull { env.granted[it] != true } ?: return
    PermLineRow(first, modifier) { env.onPermWalkOf(perms) }
}

/** A grant that only makes the feature better: [text] says what it adds, in the quiet colour. */
@Composable
fun PermHint(perm: Perm, text: String) {
    val env = LocalSettingsEnv.current
    if (env.granted[perm] == true) return
    PermLineRow(perm, Modifier, text, SK.muted) { env.onPerm(perm) }
}

@Composable
private fun PermLineRow(perm: Perm, modifier: Modifier, text: String = perm.need, color: Color = SK.danger, onClick: () -> Unit) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClickLabel = stringResource(R.string.more_perm_allow_label, perm.ko), onClick = onClick).padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        val raw = buildAnnotatedString {
                // plan-r15 F7: the line names what the grant is for
                append("$text · ")
                // plan-r16 T9: the screen saver line is a warning ("끄러 가기"), not a grant
                withStyle(SpanStyle(fontFamily = Fonts.ui(700), fontWeight = FontWeight.Bold, textDecoration = TextDecoration.Underline)) { append(if (perm == Perm.SCREEN_SAVER) perm.button else stringResource(R.string.more_perm_allow)) }
        }
        val drawn = raw.wordsWhole()
        Text(
            drawn, Modifier.readAs(raw, drawn), style = androidx.compose.material3.LocalTextStyle.current.copy(lineBreak = PHRASE),
            color = color, fontSize = 13.sp, fontFamily = Fonts.ui(500), fontWeight = FontWeight(500),
        )
    }
}

@Composable
fun Pill(text: String, color: Color, modifier: Modifier = Modifier, filled: Boolean = false) {
    Box(
        modifier.clip(RoundedCornerShape(4.dp)).background(if (filled) color else color.copy(alpha = 0.16f)).padding(horizontal = 10.dp, vertical = 4.dp),
        Alignment.Center,
    ) { T(text, 12.sp, 700, if (filled) SK.onAccent else color, maxLines = 1) }
}

/** [why] = the reason under the title while disabled (mockup `.why`). */
@Composable
fun SwitchRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit, subtitle: String? = null, enabled: Boolean = true, why: String? = null) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).clickable(enabled = enabled) { onChange(!checked) }.padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            T(title, 16.sp, 500, if (enabled) SK.text else SK.muted)
            if (!subtitle.isNullOrEmpty()) T(subtitle, 13.sp, 400, SK.muted, Modifier.padding(top = 2.dp), lineHeight = 18.sp)
            if (!enabled && why != null) T(why, 13.sp, 400, SK.why, Modifier.padding(top = 2.dp), lineHeight = 18.sp)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked, null, enabled = enabled, colors = accentSwitch())
    }
}

/** plan-r15 F0: every settings switch is a Material3 switch in the theme accent (never a default or iOS green). */
@Composable
fun accentSwitch(): androidx.compose.material3.SwitchColors {
    val acc = SK.sel // variant C: coral is only the selection dot
    return SwitchDefaults.colors(
        checkedThumbColor = SK.surface, checkedTrackColor = acc, checkedBorderColor = acc,
        uncheckedThumbColor = SK.muted, uncheckedTrackColor = SK.surface2, uncheckedBorderColor = SK.line,
        disabledCheckedTrackColor = acc.copy(alpha = 0.4f), disabledUncheckedTrackColor = SK.surface2,
    )
}

/** Title row with a body slot underneath (segmented control, chips, slider …). */
@Composable
fun ControlRow(title: String?, note: String? = null, value: String? = null, enabled: Boolean = true, why: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        if (title != null) Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            T(title, 16.sp, 500, if (enabled) SK.text else SK.muted, Modifier.weight(1f))
            if (value != null) T(value, 14.sp, 500, SK.muted)
        }
        content()
        if (!enabled && why != null) T(why, 13.sp, 400, SK.why, Modifier.padding(top = 8.dp), lineHeight = 18.sp)
        else if (note != null) T(note, 13.sp, 400, SK.muted, Modifier.padding(top = 8.dp), lineHeight = 18.sp)
    }
}

/** Radio row (mockup 밤 화면): a full-width choice with a one-line description. */
@Composable
fun RadioRow(title: String, subtitle: String?, selected: Boolean, onClick: () -> Unit, enabled: Boolean = true, why: String? = null) {
    val acc = LocalAccent.current
    Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).clickable(enabled = enabled, onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(22.dp).border(2.dp, if (selected && enabled) acc else SK.muted, CircleShape), Alignment.Center) {
            if (selected) Box(Modifier.size(11.dp).clip(CircleShape).background(if (enabled) acc else SK.muted))
        }
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            T(title, 16.sp, 500, if (enabled) SK.text else SK.muted)
            if (subtitle != null) T(subtitle, 13.sp, 400, SK.muted, Modifier.padding(top = 2.dp), lineHeight = 18.sp)
            if (!enabled && why != null) T(why, 13.sp, 400, SK.why, Modifier.padding(top = 2.dp), lineHeight = 18.sp)
        }
    }
}

/** "자세히" (mockup `more()`): folded rows; open from the start on a two-pane page. [label]: 더 꾸미기 in the theme editor (F9). */
@Composable
fun More(label: String = stringResource(R.string.more_details), content: @Composable ColumnScope.() -> Unit) {
    var open by rememberSaveable { mutableStateOf<Boolean?>(null) }
    val shown = open ?: LocalTwoPane.current
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.padding(top = 16.dp).heightIn(min = 48.dp).clip(RoundedCornerShape(50)).clickable { open = !shown }.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            T(label, 14.sp, 600, SK.muted)
            Icon(if (shown) Ic.UP else Ic.DOWN, SK.muted, 18.dp, Modifier.padding(start = 4.dp))
        }
        if (shown) content()
    }
}

/** Fixed colour sets as round swatches (mockup `.sol`): hard colour stops, or a diagonal blend ([blend], 솔라); [selected] = index or -1. */
@Composable
fun PresetSwatches(sets: List<List<Long>>, selected: Int, onSelect: (Int) -> Unit, blend: Boolean = false) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        sets.forEachIndexed { i, set ->
            Box(Modifier.size(48.dp).clip(CircleShape).clickable(onClickLabel = stringResource(R.string.more_color_set, i + 1)) { onSelect(i) }, Alignment.Center) {
                if (i == selected) Box(Modifier.size(46.dp).border(2.dp, SK.text, CircleShape))
                Canvas(Modifier.size(36.dp).clip(CircleShape)) {
                    if (blend) drawRect(Brush.linearGradient(set.map { it.c() }))
                    else set.forEachIndexed { j, c ->
                        val w = size.width / set.size
                        drawRect(c.c(), Offset(j * w, 0f), Size(w, size.height))
                    }
                }
            }
        }
    }
}

/** Named colour presets in one row + 직접 고르기 (mockup `.named`: 무드등 색). */
@Composable
fun NamedSwatches(names: List<Pair<String, Long>>, color: Long, onChangeFinished: (() -> Unit)? = null, showNames: Boolean = true, onChange: (Long) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val custom = names.none { it.second == color }
    Column(Modifier.fillMaxWidth()) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            names.forEach { (n, c) -> NamedDot(n, c.c(), c == color, showNames) { onChange(c); onChangeFinished?.invoke() } }
            NamedDot(stringResource(R.string.more_custom_color), null, custom || open) { open = !open }
        }
        if (open) HsvPicker(color, onChange, Modifier.padding(top = 8.dp), onChangeFinished)
    }
}

@Composable
private fun NamedDot(name: String, color: Color?, on: Boolean, showName: Boolean = true, onClick: () -> Unit) {
    Column(Modifier.width(64.dp).clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).then(if (showName) Modifier else Modifier.semantics { contentDescription = name }).padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(44.dp), Alignment.Center) {
            if (on) Box(Modifier.size(42.dp).border(2.dp, SK.text, CircleShape))
            if (color != null) Box(Modifier.size(30.dp).clip(CircleShape).background(color))
            else Canvas(Modifier.size(30.dp).clip(CircleShape)) {
                drawCircle(Brush.sweepGradient(listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)))
                drawCircle(Color.White, radius = size.minDimension * 0.18f)
            }
        }
        if (showName) T(name, 11.sp, if (on) 700 else 500, if (on) SK.text else SK.muted, Modifier.padding(top = 2.dp), maxLines = 2, align = TextAlign.Center)
    }
}

@Composable
private fun T(text: String, size: TextUnit, weight: Int, modifier: Modifier) = T(text, size, weight, SK.text, modifier)

@Composable
fun Segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    // r5: a sunk pill track, the pick a navy pill inside it
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(SK.surface2).padding(4.dp)) {
        options.forEachIndexed { i, o ->
            val on = i == selected
            Box(
                Modifier.weight(1f).heightIn(min = 44.dp).clip(RoundedCornerShape(50)).background(if (on) SK.sel else Color.Transparent)
                    .clickable(enabled = enabled) { onSelect(i) }.padding(horizontal = 4.dp),
                Alignment.Center,
            ) { T(o, 14.sp, if (on) 700 else 500, if (on) SK.onSel else SK.text, align = TextAlign.Center, maxLines = 1) }
        }
    }
}

@Composable
fun ChipFlow(options: List<String>, selected: Int, onSelect: (Int) -> Unit, enabled: List<Boolean>? = null) {
    val acc = LocalAccent.current
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEachIndexed { i, o ->
            val on = i == selected
            val ok = enabled?.getOrNull(i) ?: true
            Box(
                Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(6.dp)).background(if (on) SK.sel else SK.surface2)
                    .clickable(enabled = ok) { onSelect(i) }.padding(horizontal = 16.dp),
                Alignment.Center,
            ) { T(o, 14.sp, if (on) 700 else 500, if (on) SK.onSel else if (ok) SK.text else SK.muted.copy(alpha = 0.5f), maxLines = 1) }
        }
    }
}

@Composable
fun SliderControl(value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit, steps: Int = 0, onChangeFinished: (() -> Unit)? = null) {
    val acc = SK.sel
    Slider(
        value, onChange, valueRange = range, steps = steps, onValueChangeFinished = onChangeFinished,
        colors = SliderDefaults.colors(thumbColor = acc, activeTrackColor = acc, inactiveTrackColor = SK.surface2, activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent),
    )
}

@Composable
fun SliderRow(
    title: String, valueText: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit, steps: Int = 0, note: String? = null,
    /** r11: called once when the drag ends (the editor writes the config only then). */
    onChangeFinished: (() -> Unit)? = null,
    /** r11: a small action at the end of the title row (the editor's 기본). */
    trailing: (@Composable () -> Unit)? = null,
) {
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = if (note != null) 12.dp else 4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            T(title, 16.sp, 500, SK.text, Modifier.weight(1f))
            T(valueText, 13.sp, 500, SK.muted, mono = true)
            trailing?.invoke()
        }
        SliderControl(value, range, onChange, steps, onChangeFinished)
        if (note != null) T(note, 13.sp, 400, SK.muted, lineHeight = 18.sp)
    }
}

/**
 * The one button: [primary] = navy with cream text; otherwise an outlined navy button, or with [plain] just navy text.
 * 8 dp corners (variant C); [danger] = red tint.
 */
@Composable
fun ActionButton(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier, primary: Boolean = true, danger: Boolean = false, enabled: Boolean = true,
    padH: Dp = 18.dp, plain: Boolean = false,
) {
    val shape = RoundedCornerShape(50)
    val bg = when { !enabled -> SK.surface2; danger -> SK.danger.copy(alpha = 0.16f); plain -> Color.Transparent; primary -> SK.sel; else -> Color.Transparent }
    val fg = when { !enabled -> SK.muted; danger -> SK.danger; primary -> SK.onSel; else -> SK.text }
    val edge = if (enabled && !primary && !plain && !danger) Modifier.border(1.dp, SK.sel, shape) else Modifier
    Box(modifier.heightIn(min = 48.dp).clip(shape).background(bg).then(edge).clickable(enabled = enabled, onClick = onClick).padding(horizontal = padH), Alignment.Center) {
        T(text, 15.sp, if (plain) 600 else 700, fg, maxLines = 1, align = TextAlign.Center)
    }
}

/**
 * A tile of variant C: paper, a 1 dp line, 6 dp corners; the pick has a 1.5 dp navy edge and the one coral dot at its
 * corner. [content] is the tile's inside (a thumbnail and its name).
 */
@Composable
fun SelectCell(on: Boolean, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, label: String? = null, dot: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Box(modifier) {
        Column(
            Modifier.fillMaxWidth().clip(shape).background(SK.surface).then(if (on) Modifier.border(2.dp, SK.sel, shape) else Modifier)
                .then(if (onClick != null) Modifier.clickable(onClickLabel = label, onClick = onClick) else Modifier).padding(5.dp),
            content = content,
        )
        if (on && dot) Box(Modifier.align(Alignment.TopEnd).offset(4.dp, (-4).dp).size(13.dp).clip(CircleShape).background(SK.accent).border(2.dp, SK.bg, CircleShape))
    }
}

@Composable
fun Field(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier, singleLine: Boolean = true) {
    val acc = LocalAccent.current
    Box(modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).background(SK.surface2).padding(horizontal = 14.dp), Alignment.CenterStart) {
        if (value.isEmpty()) T(hint, 16.sp, 400, SK.muted)
        BasicTextField(
            value, onChange, singleLine = singleLine, cursorBrush = Brush.linearGradient(listOf(acc, acc)),
            textStyle = TextStyle(color = SK.text, fontSize = 16.sp, fontFamily = Fonts.ui(500), fontWeight = FontWeight(500)),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

// ---- colour ---------------------------------------------------------------------------------------------------------

@Composable
private fun Dot(color: Color, selected: Boolean, onClick: () -> Unit, content: (@Composable () -> Unit)? = null) {
    Box(Modifier.size(48.dp).clip(CircleShape).clickable(onClick = onClick), Alignment.Center) {
        if (selected) Box(Modifier.size(40.dp).border(2.dp, SK.text, CircleShape))
        Box(Modifier.size(30.dp).clip(CircleShape).background(color).border(1.dp, SK.text.copy(alpha = 0.14f), CircleShape), Alignment.Center) { content?.invoke() }
    }
}

/**
 * Swatches + a "custom" dot that opens an HSV picker. [color] and the callback are ARGB Longs. [onChangeFinished] (r11)
 * = a swatch tap or the end of a picker drag: the theme editor previews [onChange] and writes the config only then.
 */
@Composable
fun ColorPalette(
    color: Long, onChange: (Long) -> Unit, swatches: List<Long> = kr.dot.sb.model.ClockStyle.SWATCHES, modifier: Modifier = Modifier,
    onChangeFinished: (() -> Unit)? = null,
) {
    var open by remember { mutableStateOf(false) }
    val custom = color !in swatches
    Column(modifier) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(0.dp), verticalArrangement = Arrangement.spacedBy(0.dp)) {
            swatches.forEach { Dot(it.c(), it == color, { onChange(it); onChangeFinished?.invoke() }) }
            Box(Modifier.size(48.dp).clip(CircleShape).clickable { open = !open }, Alignment.Center) {
                if (custom || open) Box(Modifier.size(40.dp).border(2.dp, SK.text, CircleShape))
                Canvas(Modifier.size(30.dp).clip(CircleShape)) {
                    drawCircle(Brush.sweepGradient(listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)))
                    drawCircle(Color.White, radius = size.minDimension * 0.18f)
                }
            }
        }
        if (open) HsvPicker(color, onChange, Modifier.padding(top = 8.dp), onChangeFinished)
    }
}

@Composable
fun HsvPicker(color: Long, onChange: (Long) -> Unit, modifier: Modifier = Modifier, onChangeFinished: (() -> Unit)? = null) {
    val done by rememberUpdatedState(onChangeFinished)
    val init = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(color.toInt(), it) } }
    var h by remember { mutableFloatStateOf(init[0]) }
    var s by remember { mutableFloatStateOf(init[1]) }
    var v by remember { mutableFloatStateOf(init[2]) }
    val change by rememberUpdatedState(onChange)
    fun emit() = change(android.graphics.Color.HSVToColor(floatArrayOf(h, s, v)).toLong() and 0xFFFFFFFFL)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Canvas(
            Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(12.dp))
                .pointerInput(Unit) { detectTapGestures { o -> s = (o.x / size.width).coerceIn(0f, 1f); v = 1f - (o.y / size.height).coerceIn(0f, 1f); emit(); done?.invoke() } }
                .pointerInput(Unit) {
                    detectDragGestures(onDragEnd = { done?.invoke() }, onDragCancel = { done?.invoke() }) { c, _ -> s = (c.position.x / size.width).coerceIn(0f, 1f); v = 1f - (c.position.y / size.height).coerceIn(0f, 1f); emit() }
                },
        ) {
            drawRect(Brush.horizontalGradient(listOf(Color.White, Color.hsv(h, 1f, 1f))))
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
            val p = Offset(s * size.width, (1f - v) * size.height)
            drawCircle(Color.White, 11.dp.toPx(), p, style = Stroke(2.5.dp.toPx()))
            drawCircle(Color.Black.copy(alpha = 0.35f), 13.dp.toPx(), p, style = Stroke(1.dp.toPx()))
        }
        Canvas(
            Modifier.fillMaxWidth().height(30.dp).clip(RoundedCornerShape(15.dp))
                .pointerInput(Unit) { detectTapGestures { o -> h = (o.x / size.width).coerceIn(0f, 1f) * 360f; emit(); done?.invoke() } }
                .pointerInput(Unit) { detectDragGestures(onDragEnd = { done?.invoke() }, onDragCancel = { done?.invoke() }) { c, _ -> h = (c.position.x / size.width).coerceIn(0f, 1f) * 360f; emit() } },
        ) {
            drawRect(Brush.horizontalGradient((0..6).map { Color.hsv(it * 60f % 360f, 1f, 1f) }))
            val x = (h / 360f).coerceIn(0f, 1f) * size.width
            drawCircle(Color.White, 12.dp.toPx(), Offset(x.coerceIn(12.dp.toPx(), size.width - 12.dp.toPx()), size.height / 2), style = Stroke(3.dp.toPx()))
        }
        // plan-r15 F6: no hex code under the picker
    }
}

/** plan-r15 F6: a slider with words at both ends instead of a number ([note] = one line under it). */
@Composable
fun WordSlider(
    title: String, low: String, high: String, value: Float, onChange: (Float) -> Unit,
    range: ClosedFloatingPointRange<Float> = 0f..1f, note: String? = null, enabled: Boolean = true, why: String? = null,
    onChangeFinished: (() -> Unit)? = null, trailing: (@Composable () -> Unit)? = null,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            T(title, 16.sp, 500, if (enabled) SK.text else SK.muted, Modifier.weight(1f))
            trailing?.invoke()
        }
        SliderControl(value, range, { v -> if (enabled) onChange(v) }, onChangeFinished = onChangeFinished)
        Row(Modifier.fillMaxWidth()) {
            T(low, 13.sp, 500, SK.muted, Modifier.weight(1f))
            T(high, 13.sp, 500, SK.muted)
        }
        if (!enabled && why != null) T(why, 13.sp, 400, SK.why, Modifier.padding(top = 8.dp), lineHeight = 18.sp)
        else if (note != null) T(note, 13.sp, 400, SK.muted, Modifier.padding(top = 8.dp), lineHeight = 18.sp)
    }
}

/** plan-r15 F10 ③: a footer line under a setting with the gesture in bold ("**…**" marks it). */
@Composable
fun TipLine(text: String, modifier: Modifier = Modifier) {
    val parts = text.split("**")
    Text(
        buildAnnotatedString {
            parts.forEachIndexed { i, s -> if (i % 2 == 1) withStyle(SpanStyle(fontFamily = Fonts.ui(700), fontWeight = FontWeight.Bold, color = SK.text)) { append(s) } else append(s) }
        },
        modifier.padding(horizontal = 2.dp, vertical = 8.dp), color = SK.muted, fontSize = 13.sp, lineHeight = 18.sp, fontFamily = Fonts.ui(400), fontWeight = FontWeight(400),
    )
}

/**
 * plan-r15 F5: the one delete question ("'이름' 페이지를 지울까요?") used for pages, themes and D-days.
 */
@Composable
fun DeleteDialog(title: String, onDismiss: () -> Unit, onDelete: () -> Unit) {
    androidx.compose.material3.AlertDialog(
        shape = RoundedCornerShape(8.dp),
        onDismissRequest = onDismiss,
        containerColor = SK.surface,
        title = { T(title, 18.sp, 700) },
        confirmButton = { ActionButton(stringResource(R.string.more_delete), { onDismiss(); onDelete() }, danger = true) },
        dismissButton = { ActionButton(stringResource(R.string.more_cancel), onDismiss, primary = false) },
    )
}

/** plan-r15 F5: "○○ 뺐어요 · 되돌리기" after a light removal; [onUndo] puts it back. Leaves after 4 s. */
@Composable
fun UndoBar(text: String, key: Any, onUndo: () -> Unit, onGone: () -> Unit) {
    val gone by rememberUpdatedState(onGone)
    LaunchedEffect(key) { kotlinx.coroutines.delay(4_000); gone() }
    Row(
        Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(16.dp)).background(SK.sel).padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        T(text, 14.sp, 500, SK.onSel, Modifier.weight(1f).padding(vertical = 8.dp), maxLines = 2)
        Box(Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).clickable { onUndo(); gone() }.padding(horizontal = 14.dp), Alignment.Center) {
            T(stringResource(R.string.more_undo), 14.sp, 700, SK.onSelAccent)
        }
    }
}

/** A labelled colour: dot + name; tapping expands the palette. For analog hand colours and the like. */
@Composable
fun ColorRow(title: String, color: Long, onChangeFinished: (() -> Unit)? = null, onChange: (Long) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { open = !open }.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            T(title, 16.sp, 500, SK.text, Modifier.weight(1f))
            Box(Modifier.size(28.dp).clip(CircleShape).background(color.c()).border(1.dp, SK.text.copy(alpha = 0.18f), CircleShape))
        }
        if (open) ColorPalette(color, onChange, modifier = Modifier.padding(start = 8.dp, end = 8.dp, bottom = 8.dp), onChangeFinished = onChangeFinished)
    }
}

// ---- sheet ----------------------------------------------------------------------------------------------------------

/**
 * Bottom sheet drawn inside the screen (scrim + panel); simpler and more predictable than a window-based sheet.
 * plan-r13 C1: it rides on the keyboard; height = 86 % (at least 200 dp), or with the keyboard up everything above
 * it (at least 120 dp).
 */
@Composable
fun Sheet(title: String, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val none = remember { MutableInteractionSource() }
    BoxWithConstraints(Modifier.fillMaxSize().background(SK.scrim).clickable(interactionSource = none, indication = null, onClick = onDismiss)) {
        // the root drops its bottom bar padding while the keyboard is up (safeDrawing minus ime): the keyboard is measured from here
        val ime = with(LocalDensity.current) { WindowInsets.ime.getBottom(this).toDp() }
        // plan-r15 D5: with the keyboard up the whole sheet stays above it (its list scrolls), so results are never under it
        val cap = (if (ime > 0.dp) max(maxHeight - ime, 120.dp) else max(maxHeight * 0.86f, 200.dp)).coerceAtMost(maxHeight)
        Column(
            Modifier.align(Alignment.BottomCenter).padding(bottom = min(ime, maxHeight - cap)).widthIn(max = 720.dp).fillMaxWidth().heightIn(max = cap)
                .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(SK.surface)
                .clickable(interactionSource = none, indication = null) {},
        ) {
            Box(Modifier.align(Alignment.CenterHorizontally).padding(top = 10.dp).size(width = 36.dp, height = 4.dp).clip(RoundedCornerShape(2.dp)).background(SK.line))
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 4.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                T(title, 18.sp, 700, SK.text, Modifier.weight(1f))
                IconBtn(Ic.CLOSE, onDismiss, SK.muted)
            }
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 20.dp)) { content() }
        }
    }
}

@Composable
fun Gap(h: Dp) = Spacer(Modifier.height(h))
