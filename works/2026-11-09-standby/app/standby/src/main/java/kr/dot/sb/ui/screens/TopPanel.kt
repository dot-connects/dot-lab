package kr.dot.sb.ui.screens

import kr.dot.sb.R
import androidx.compose.ui.res.stringResource
import android.media.AudioManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import kr.dot.sb.model.AppConfig
import kr.dot.sb.model.Theme
import kr.dot.sb.settings.PreviewDevice
import kr.dot.sb.settings.PreviewFrame
import kr.dot.sb.settings.widgetsBoard
import kr.dot.sb.ui.board.BoardView
import kr.dot.sb.ui.cards.Txt
import kr.dot.sb.ui.cards.tap
import kr.dot.sb.ui.state.StandbyActions
import kr.dot.sb.ui.state.StandbyState
import kr.dot.sb.ui.theme.Grid
import kr.dot.sb.ui.theme.LocalInk
import kr.dot.sb.ui.theme.LocalTheme
import kr.dot.sb.ui.theme.ProvideTheme
import kr.dot.sb.ui.theme.SCRIM
import kr.dot.sb.ui.theme.themedSurface
import kr.dot.sb.ui.theme.withTheme
import kr.dot.sb.ui.theme.withThemeEdit
import kr.dot.sb.ui.theme.applyMyTheme
import kr.dot.sb.ui.theme.Look
import kr.dot.sb.ui.theme.StripPick
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** The pull-and-slide maps sideways travel over 60 % of the width (at most 480 dp) to the whole brightness range. */
internal fun barWidth(w: Dp): Dp = min(w * 0.6f, 480.dp)

/** Finger x (dp from the left of the screen) to 0..1 along [barWidth], centred. */
internal fun barFraction(xDp: Float, screenWDp: Float): Float {
    val bw = minOf(screenWDp * 0.6f, 480f)
    return ((xDp - (screenWDp - bw) / 2f) / bw).coerceIn(0f, 1f)
}

/**
 * Pull-down panel (spec-r9 §1, mockup "내리기 패널"): brightness, media volume and theme previews (shapes only, three in
 * view, the rest by scrolling) on the theme plate over a dim wash. Ink is the board's, so night is the candle night; the
 * previews alone are drawn in day colours (at night they all looked the same, r10 B5) at 85 % alpha. [onPress] reports any finger on the panel so the owner keeps it open.
 */
@Composable
internal fun TopPanel(
    level: Float, onLevel: (Float) -> Unit, onPress: (Boolean) -> Unit, onLook: (Look) -> Unit,
    state: StandbyState, config: AppConfig, w: Dp, h: Dp, modifier: Modifier = Modifier,
    /** plan-r15 E8: more rows under the theme strip (the mood light's controls on the outer-screen clock). */
    extra: (@Composable () -> Unit)? = null,
    /** Operator 2026-11-18: a tap outside the panel closes it at once instead of waiting out the 4 s. */
    onClose: () -> Unit = {},
) {
    val ink = LocalInk.current
    val t = LocalTheme.current
    val m = Grid.margin(min(w, h))
    // r13 C4/C5: clear of a camera hole; taller than the screen (Flip cover, 568×320) it scrolls instead of clipping
    val sp = screenPadding(w, h, m * 0.6f)
    val top = sp.calculateTopPadding()
    val pw = min(w - screenPadding(w, h).calculateLeftPadding(LayoutDirection.Ltr) * 2, 520.dp)
    val pad = 14.dp
    val shape = RoundedCornerShape(28.dp)
    val ctx = LocalContext.current
    val audio = remember { ctx.getSystemService(AudioManager::class.java) }
    val maxVol = remember { audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    var vol by remember { mutableFloatStateOf(audio.getStreamVolume(AudioManager.STREAM_MUSIC) / maxVol.toFloat()) }
    Box(Modifier.fillMaxSize().background(SCRIM).pointerInput(Unit) { detectTapGestures { onClose() } })
    Column(
        modifier.padding(top = top).width(pw).heightIn(max = h - top - m * 0.6f)
            .background(ink.bg.copy(alpha = 0.94f), shape).themedSurface(t, ink, shape).clip(shape).verticalScroll(rememberScrollState()).padding(pad)
            .pointerInput(Unit) {
                // any finger anywhere on the panel holds it open; the 4 s start when the last one lifts
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    onPress(true)
                    while (awaitPointerEvent(PointerEventPass.Initial).changes.any { it.pressed }) Unit
                    onPress(false)
                }
            },
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        PanelSlider(stringResource(R.string.card_panel_brightness), level, onLevel) { c -> sun(c) }
        // r14 B7: above Brightness.HOT_MAX the bar moves but the screen does not; say why
        if (state.brightCapped) Txt(stringResource(R.string.card_panel_hot), 13.dp, ink.ink.copy(alpha = 0.75f), Modifier.padding(start = 14.dp), weight = 500, family = t.words(500))
        PanelSlider(stringResource(R.string.card_panel_volume), vol, { v ->
            vol = v
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, (v * maxVol).roundToInt(), 0)
        }) { c -> speaker(c) }
        val chipW = (pw - pad * 2 - 16.dp) / 3
        // r14 B6: 내 테마 first, then the built-ins; marked as the settings strip marks it
        val looks = remember(config.myThemes) { config.myThemes.map { Look.Mine(it) } + Theme.entries.map { Look.Builtin(it) } }
        val pick = StripPick.of(config)
        val list = rememberLazyListState((looks.indexOf(pick).takeIf { it >= 0 } ?: looks.indexOf(Look.Builtin(config.theme))).minus(1).coerceAtLeast(0))
        val day = remember(state) { state.copy(night = 0f) }
        LazyRow(Modifier.fillMaxWidth().padding(top = 2.dp), list, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(looks) { look ->
                val chip = RoundedCornerShape(16.dp)
                val on = look == pick
                val cfg = remember(config, look) {
                    when (look) { is Look.Mine -> config.applyMyTheme(look.my); is Look.Builtin -> config.withTheme(look.theme).withThemeEdit(look.theme, null) }
                }
                Box(
                    Modifier.width(chipW).clip(chip)
                        .then(if (on) Modifier.border(2.dp, ink.ink, chip) else Modifier.background(ink.ink.copy(alpha = 0.06f)))
                        .padding(6.dp),
                ) {
                    ProvideTheme(cfg) {
                        PreviewFrame(PreviewDevice.FOLD_COVER.w, PreviewDevice.FOLD_COVER.h, Modifier.fillMaxWidth().alpha(1f - 0.15f * state.night), radius = 10.dp, night = 0f) {
                            BoardView(widgetsBoard(cfg), day, cfg, StandbyActions.NONE, Modifier.fillMaxSize())
                        }
                    }
                    val tag = when (look) { is Look.Mine -> "theme-mine-${look.my.name}"; is Look.Builtin -> "theme-${look.theme.name}" }
                    Box(Modifier.matchParentSize().testTag(tag).tap { onLook(look) })
                }
            }
        }
        extra?.invoke()
    }
}

/**
 * plan-r15 E8, the mood light's rows in the outer-screen panel: 무드등 밝기, colour dots, effect pills and 빠르기 (with an
 * effect). The same choices as settings › 폴드, drawn in the panel's ink.
 */
@Composable
internal fun MoodPanel(m: kr.dot.sb.model.Mood, onMood: (kr.dot.sb.model.Mood) -> Unit) {
    val ink = LocalInk.current
    val t = LocalTheme.current
    Txt(stringResource(R.string.card_mood), 15.dp, ink.ink, Modifier.padding(start = 6.dp, top = 6.dp), weight = 700, family = t.words(700))
    PanelSlider(stringResource(R.string.card_mood_brightness), m.bright, { v -> onMood(m.copy(bright = v)) }) { c -> sun(c) }
    androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        kr.dot.sb.model.MOOD_COLORS.forEach { (nameRes, c) ->
            val name = stringResource(nameRes)
            val on = c == m.color
            Box(
                Modifier.size(36.dp).clip(CircleShape).then(if (on) Modifier.border(2.dp, ink.ink, CircleShape) else Modifier)
                    .padding(4.dp).clip(CircleShape).background(Color(c)).semantics { contentDescription = name }.tap { onMood(m.copy(color = c)) },
            )
        }
    }
    androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        kr.dot.sb.model.MoodEffect.entries.forEach { e ->
            val on = e == m.effect
            Box(
                Modifier.weight(1f).height(40.dp).clip(CircleShape).background(if (on) ink.ink else ink.ink.copy(alpha = 0.16f)).tap { onMood(m.copy(effect = e)) },
                Alignment.Center,
            ) { Txt(stringResource(e.label), 13.dp, if (on) ink.on(ink.ink) else ink.ink, weight = 600, family = t.words(600)) }
        }
    }
    if (m.effect != kr.dot.sb.model.MoodEffect.STILL) PanelSlider(stringResource(R.string.card_mood_speed), m.speed, { v -> onMood(m.copy(speed = v)) }) { c -> wave(c) }
}

/** A small sine for 빠르기. */
private fun DrawScope.wave(color: Color) {
    val p = Path()
    val w = size.width
    val h = size.height
    for (i in 0..24) {
        val x = w * i / 24f
        val y = h / 2 - sin(i / 24f * 2 * Math.PI * 1.5).toFloat() * h * 0.3f
        if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
    }
    drawPath(p, color, style = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round))
}

/** A 48 dp pill slider: track ink 16 %, fill ink, glyph at the left end (page colour on the fill). Touch or drag sets it. */
@Composable
private fun PanelSlider(label: String, value: Float, onValue: (Float) -> Unit, glyph: DrawScope.(Color) -> Unit) {
    val ink = LocalInk.current
    Box(
        Modifier.fillMaxWidth().height(48.dp).clip(CircleShape).background(ink.ink.copy(alpha = 0.16f))
            // r11 a11y: TalkBack reads and moves it like a system slider
            .semantics {
                contentDescription = label
                stateDescription = "${(value.coerceIn(0f, 1f) * 100).roundToInt()}%"
                progressBarRangeInfo = ProgressBarRangeInfo(value.coerceIn(0f, 1f), 0f..1f)
                setProgress { v -> onValue(v.coerceIn(0f, 1f)); true }
            }
            .pointerInput(Unit) {
                val widthPx = size.width.toFloat()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    onValue((down.position.x / widthPx).coerceIn(0f, 1f))
                    down.consume()
                    while (true) {
                        val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (!c.pressed) break
                        onValue((c.position.x / widthPx).coerceIn(0f, 1f))
                        c.consume()
                    }
                }
            },
    ) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(value.coerceIn(0f, 1f)).background(ink.ink))
        val c = if (value > 0.12f) ink.on(ink.ink) else ink.ink
        Canvas(Modifier.align(Alignment.CenterStart).padding(start = 14.dp).size(20.dp)) { glyph(c) }
    }
}

private fun DrawScope.sun(color: Color) {
    val c = Offset(size.width / 2, size.height / 2)
    val r = size.minDimension
    drawCircle(color, r * 0.2f, c)
    for (i in 0 until 8) {
        val a = Math.PI / 4 * i
        val dx = cos(a).toFloat(); val dy = sin(a).toFloat()
        drawLine(color, Offset(c.x + dx * r * 0.33f, c.y + dy * r * 0.33f), Offset(c.x + dx * r * 0.48f, c.y + dy * r * 0.48f), 1.6.dp.toPx(), StrokeCap.Round)
    }
}

/** Speaker + two waves (mockup glyph, 24-unit grid). */
private fun DrawScope.speaker(color: Color) {
    val u = size.minDimension / 24f
    drawPath(
        Path().apply {
            moveTo(3.5f * u, 9f * u); lineTo(7.5f * u, 9f * u); lineTo(12.5f * u, 4.5f * u)
            lineTo(12.5f * u, 19.5f * u); lineTo(7.5f * u, 15f * u); lineTo(3.5f * u, 15f * u); close()
        },
        color,
    )
    for (r in listOf(5f, 8.5f)) {
        drawArc(color, -45f, 90f, false, Offset((12f - r) * u, (12f - r) * u), Size(2 * r * u, 2 * r * u), style = Stroke(2f * u, cap = StrokeCap.Round))
    }
}
