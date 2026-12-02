package kr.dot.sb.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kr.dot.sb.model.AppConfig
import kr.dot.sb.model.FaceId
import kr.dot.sb.model.Theme
import kr.dot.sb.ui.clock.ClockFace
import kr.dot.sb.ui.clock.spec
import kr.dot.sb.ui.theme.Look
import kr.dot.sb.ui.theme.StripPick
import kr.dot.sb.ui.theme.Themes
import kr.dot.sb.ui.theme.clockStyle
import kr.dot.sb.ui.theme.switchLook
import kr.dot.sb.ui.theme.withTheme
import kr.dot.sb.ui.theme.withThemeEdit

/**
 * plan-r15 F3 first run (mockup r15 "처음 켤 때 4단계"): 시계 → 분위기 → 자동으로 켜기 (the [Perm.CHARGE_START] bundle,
 * one screen, asked in order) → 준비됐어요 / 지금 보기. Every other grant is asked where its feature is. The step is
 * saved (rotation, fold); [SettingsEnv.onFirstRunDone] ends it for good.
 */
@Composable
fun FirstRunScreen(config: AppConfig, update: Update, env: SettingsEnv) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    val titles = listOf("시계를 골라 주세요", "분위기를 골라 주세요", "충전하면 자동으로 켜지게", "준비됐어요")
    val leads = listOf(
        "누르면 바로 바뀌어요. 나중에 시계에서 언제든 바꿀 수 있어요.", "테마는 나중에 테마에서 바꾸거나 직접 만들 수 있어요.",
        "충전기에 꽂으면 스탠드 스크린이 켜지도록 아래를 차례로 허용해 주세요.", "충전기에 꽂고 옆으로 눕혀 보세요.",
    )
    val state = remember(config) { Sample.state(config) }
    val face = config.myClocks.firstOrNull() ?: FaceId.DIGITAL
    val slide = Slide(spec(face).ko) { l -> ClockFace(face, config.clockStyle(face), l.state, Modifier.fillMaxSize(), analog = config.analogStyle) }
    val theme = StripPick.of(config).let { (it as? Look.Builtin)?.theme?.ko }
    val stageTop = LocalStageTop.current
    if (stageTop != null) DisposableEffect(Unit) { stageTop.value = true; onDispose { stageTop.value = false } }
    val missing = Perm.CHARGE_START.any { env.granted[it] != true }

    Column(Modifier.fillMaxSize().background(SK.bg)) {
        // top half: the real screen on black, edge to edge
        Column(Modifier.fillMaxWidth().background(SK.stage).padding(bottom = SHEET_LIFT + 12.dp)) {
            Box(Modifier.fillMaxWidth().height(44.dp).padding(start = 8.dp), Alignment.CenterStart) {
                if (step > 0) IconBtn(Ic.BACK, { step -= 1 }, Color.White) // literal-ok: ink on the black stage
            }
            if (step == 2) ChargeScene(config, slide) else StageFrame(config, slide, Modifier.fillMaxWidth())
            if (step != 2) Row(Modifier.fillMaxWidth().padding(top = 16.dp), Arrangement.Center, Alignment.CenterVertically) {
                val white = Color.White // literal-ok: ink on the black stage
                when (step) {
                    0 -> T(spec(face).ko, 13.sp, 600, white)
                    1 -> T(theme ?: "내 테마", 13.sp, 600, white)
                    else -> { T(spec(face).ko, 13.sp, 600, white); T("  ·  ${theme ?: "내 테마"}", 13.sp, 500, SK.onStage) }
                }
            } else Row(Modifier.fillMaxWidth().padding(top = 4.dp), Arrangement.Center) { T("충전 중", 13.sp, 600, Color.White) } // literal-ok: ink on the black stage
        }
        // cream sheet over it: progress, title, the choice; buttons stay at the bottom
        Column(Modifier.weight(1f).fillMaxWidth().offset(y = -SHEET_LIFT).clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(SK.bg)) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, top = 22.dp)) {
                Row(Modifier.fillMaxWidth().padding(bottom = 20.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    repeat(4) { i -> Box(Modifier.weight(1f).height(3.dp).clip(RoundedCornerShape(2.dp)).background(if (i <= step) SK.sel else SK.line)) }
                }
                T(titles[step], 25.sp, 700, SK.text, lineHeight = 31.sp)
                T(leads[step], 14.sp, 400, SK.muted, Modifier.padding(top = 8.dp), lineHeight = 21.sp)
                when (step) {
                    0 -> Row(Modifier.fillMaxWidth().padding(top = 28.dp, bottom = 8.dp), Arrangement.SpaceBetween) {
                        MAIN_FACES.forEach { f -> FaceThumb(f, f == face, config, state) { update { it.copy(myClocks = MyClocks.use(it.myClocks, f)) } } }
                    }
                    1 -> {
                        val pick = StripPick.of(config)
                        Row(Modifier.fillMaxWidth().padding(top = 28.dp, bottom = 8.dp), Arrangement.SpaceBetween) {
                            Theme.entries.forEach { th ->
                                ThemeDot(th, pick == Look.Builtin(th)) { update { it.switchLook(Look.Builtin(th)) } }
                            }
                        }
                    }
                    2 -> Column(Modifier.fillMaxWidth().padding(top = 18.dp).drawBehind { drawLine(SK.line, Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx()) }) {
                        Perm.CHARGE_START.forEach { p ->
                            val ok = env.granted[p] == true
                            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.Top) {
                                Box(Modifier.size(20.dp), Alignment.Center) {
                                    if (ok) Icon(Ic.CHECK, SK.ok, 18.dp) else Box(Modifier.size(8.dp).clip(CircleShape).background(SK.accent))
                                }
                                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                    T(p.ko, 14.5.sp, 600, SK.text)
                                    T(p.why, 12.5.sp, 400, SK.muted, Modifier.padding(top = 1.dp), lineHeight = 18.sp)
                                }
                            }
                            Box(Modifier.fillMaxWidth().height(1.dp).background(SK.line))
                        }
                    }
                    else -> Unit
                }
            }
            Column(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 10.dp, bottom = 26.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val wide = Modifier.fillMaxWidth().height(54.dp)
                when (step) {
                    2 -> {
                        if (missing) ActionButton("켜러 가기", { env.onPermWalkOf(Perm.CHARGE_START) }, wide)
                        ActionButton(if (missing) "나중에" else "다음", { step += 1 }, wide, primary = !missing, plain = missing)
                    }
                    3 -> {
                        ActionButton("지금 보기", { env.onFirstRunDone(); env.onShowNow() }, wide)
                        ActionButton("설정 둘러보기", env.onFirstRunDone, wide, primary = false, plain = true)
                    }
                    else -> ActionButton("다음", { step += 1 }, wide)
                }
            }
        }
    }
}

/** A 46 dp square with the real face drawn small on black; the pick wears a coral ring with a cream gap. */
@Composable
private fun FaceThumb(face: FaceId, on: Boolean, config: AppConfig, state: kr.dot.sb.ui.state.StandbyState, onClick: () -> Unit) {
    val ring = SK.accent
    Box(
        Modifier.size(46.dp)
            .drawBehind { if (on) drawRoundRect(ring, Offset(-3.dp.toPx(), -3.dp.toPx()), Size(size.width + 6.dp.toPx(), size.height + 6.dp.toPx()), CornerRadius(17.dp.toPx()), style = Stroke(2.dp.toPx())) }
            .clip(RoundedCornerShape(14.dp)).clickable(onClickLabel = spec(face).ko + " 고르기", onClick = onClick),
    ) {
        CompositionLocalProvider(LocalOnStage provides true) {
            PreviewFrame(176, 176, Modifier.fillMaxSize(), radius = 14.dp) {
                ClockFace(face, config.clockStyle(face), state, Modifier.fillMaxSize(), inSlot = true, analog = config.analogStyle)
            }
        }
    }
}

/** A 36 dp round theme swatch (its page colour with its accent as a dot); the pick wears the coral ring. */
@Composable
private fun ThemeDot(th: Theme, on: Boolean, onClick: () -> Unit) {
    val t = remember(th) { Themes.of(th).tokens }
    val ring = SK.accent
    val stops = remember(t) { t.bg.stops.let { if (it.size == 1) listOf(it[0], it[0]) else it } }
    Box(Modifier.size(width = 44.dp, height = 48.dp).clickable(onClickLabel = th.ko + " 고르기", onClick = onClick).semantics { contentDescription = th.ko }, Alignment.Center) {
        Box(
            Modifier.size(36.dp)
                .drawBehind { if (on) drawCircle(ring, size.minDimension / 2 + 3.dp.toPx(), style = Stroke(2.dp.toPx())) }
                .clip(CircleShape).background(Brush.verticalGradient(stops))
                .drawBehind { drawCircle(SK.text.copy(alpha = 0.18f), size.minDimension / 2 - 0.5.dp.toPx(), style = Stroke(1.dp.toPx())) },
            Alignment.Center,
        ) { Box(Modifier.size(15.dp).clip(CircleShape).background(t.accent)) }
    }
}

/** Step 3: the screen standing on a charger — a slim black scene (device, cable, a warm glow under it). */
@Composable
private fun ChargeScene(config: AppConfig, slide: Slide) {
    val look = rememberStageLook(config)
    BoxWithConstraints(Modifier.fillMaxWidth().height(118.dp), Alignment.Center) {
        val devW = maxWidth * 0.52f
        val devH = devW / 2.1f
        Canvas(Modifier.matchParentSize()) {
            val cx = size.width / 2
            val cy = size.height / 2
            val right = cx + devW.toPx() / 2
            drawLine(Color(0xFF3A3A3E), Offset(right, cy), Offset(size.width, cy), 2.dp.toPx())
            drawRoundRect(Color(0xFF4A4A50), Offset(right - 6.dp.toPx(), cy - 5.dp.toPx()), Size(12.dp.toPx(), 10.dp.toPx()), CornerRadius(2.dp.toPx()))
            val gy = cy + devH.toPx() / 2 + 8.dp.toPx()
            drawOval(Brush.radialGradient(listOf(Color(0x40FFAB5E), Color.Transparent), Offset(cx, gy), devW.toPx() * 0.5f), Offset(cx - devW.toPx() * 0.5f, gy - 4.dp.toPx()), Size(devW.toPx(), 8.dp.toPx()))
        }
        Box(
            Modifier.size(devW, devH)
                .drawBehind {
                    drawRoundRect(Color(0xFF121214), Offset(-4.dp.toPx(), -4.dp.toPx()), Size(size.width + 8.dp.toPx(), size.height + 8.dp.toPx()), CornerRadius(20.dp.toPx()))
                    drawRoundRect(Color(0xFF2A2A2E), Offset(-2.dp.toPx(), -2.dp.toPx()), Size(size.width + 4.dp.toPx(), size.height + 4.dp.toPx()), CornerRadius(18.dp.toPx()))
                }
                .clip(RoundedCornerShape(16.dp)).background(SK.stage),
        ) {
            CompositionLocalProvider(LocalOnStage provides true) {
                PreviewFrame(376, 179, Modifier.fillMaxSize(), radius = 16.dp) { slide.draw(this, look) }
            }
        }
    }
}
