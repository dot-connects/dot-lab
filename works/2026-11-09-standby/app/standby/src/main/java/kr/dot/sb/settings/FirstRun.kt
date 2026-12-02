package kr.dot.sb.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kr.dot.sb.model.AppConfig
import kr.dot.sb.model.FaceId
import kr.dot.sb.model.Theme
import kr.dot.sb.ui.clock.ClockFace
import kr.dot.sb.ui.clock.spec
import kr.dot.sb.ui.state.StandbyState
import kr.dot.sb.ui.theme.Look
import kr.dot.sb.ui.theme.StripPick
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
    val pick = StripPick.of(config)
    val theme = (pick as? Look.Builtin)?.theme?.ko ?: "내 테마"
    val missing = Perm.CHARGE_START.any { env.granted[it] != true }

    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize().background(SK.bg)) {
    // a short window (flip cover): the foot buttons scroll with the page instead of squeezing it
    val compact = maxHeight < 560.dp
    Column(Modifier.fillMaxSize()) {
        // header: the step as "n / 4" and a 4-cell ruler (done = navy, now = coral), one navy rule under it
        Row(
            Modifier.fillMaxWidth().height(48.dp).drawBehind { drawLine(SK.sel, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }.padding(start = if (step > 0) 4.dp else 20.dp, end = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (step > 0) IconBtn(Ic.BACK, { step -= 1 }, SK.text)
            T("${step + 1} / 4", 12.sp, 600, SK.text, Modifier.padding(start = if (step > 0) 2.dp else 0.dp), mono = true)
            Spacer(Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                repeat(4) { i ->
                    val fill = when { i < step -> SK.sel; i == step -> SK.accent; else -> Color.Transparent }
                    Box(Modifier.size(width = 18.dp, height = 8.dp).background(fill).border(1.dp, if (i == step) SK.accent else SK.sel))
                }
            }
        }
        val foot: @Composable () -> Unit = {
            Column(Modifier.fillMaxWidth().padding(start = if (compact) 0.dp else 20.dp, end = if (compact) 0.dp else 20.dp, top = 8.dp, bottom = 26.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FootButtons(step, missing, env) { step += 1 }
            }
        }
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 22.dp)) {
            T(titles[step], 23.sp, 700, SK.text, lineHeight = 29.sp)
            T(leads[step], 13.5.sp, 400, SK.muted, Modifier.padding(top = 6.dp), lineHeight = 20.sp)
            when (step) {
                0 -> {
                    Hero(config, slide, spec(face).ko, "9:41")
                    MAIN_FACES.chunked(3).forEachIndexed { r, row ->
                        Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEachIndexed { c, f ->
                                GalleryCard(f, f == face, config, state, Modifier.weight(1f), index = r * 3 + c + 1) { update { it.copy(myClocks = MyClocks.use(it.myClocks, f)) } }
                            }
                        }
                    }
                }
                1 -> {
                    Hero(config, slide, theme, spec(face).ko)
                    Theme.entries.chunked(4).forEach { row ->
                        Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { th -> ThemeTile(th, config, state, pick == Look.Builtin(th), Modifier.weight(1f)) { update { it.switchLook(Look.Builtin(th)) } } }
                            repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
                2 -> Column(Modifier.fillMaxWidth().padding(top = 20.dp).drawBehind { drawLine(SK.sel, Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx()) }) {
                    Perm.CHARGE_START.forEachIndexed { i, p ->
                        val ok = env.granted[p] == true
                        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.Top) {
                            T("%02d".format(i + 1), 11.sp, 500, SK.muted, Modifier.width(30.dp).padding(top = 3.dp), mono = true)
                            Column(Modifier.weight(1f)) {
                                T(p.ko, 14.5.sp, 600, SK.text)
                                T(p.why, 12.5.sp, 400, SK.muted, Modifier.padding(top = 2.dp), lineHeight = 18.sp)
                            }
                            Box(Modifier.width(28.dp).padding(top = 2.dp), Alignment.TopEnd) {
                                if (ok) Icon(Ic.CHECK, SK.ok, 18.dp) else Box(Modifier.padding(top = 5.dp, end = 4.dp).size(8.dp).clip(CircleShape).background(SK.accent))
                            }
                        }
                        Box(Modifier.fillMaxWidth().height(1.dp).background(SK.line))
                    }
                }
                else -> Column(Modifier.fillMaxWidth().padding(top = 20.dp).clip(RoundedCornerShape(6.dp)).background(SK.stage).padding(16.dp)) {
                    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(3.dp))) { StageFrame(config, slide, Modifier.fillMaxWidth()) }
                    Row(Modifier.fillMaxWidth().padding(top = 10.dp), Arrangement.SpaceBetween) {
                        T(spec(face).ko, 11.sp, 500, SK.onStage, mono = true)
                        T(theme, 11.sp, 500, SK.onStage, mono = true)
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
            if (compact) foot()
        }
        if (!compact) Box(Modifier.padding(horizontal = 0.dp)) { foot() }
    }
    }
}

/** The step's buttons: [next] moves on; step 3 asks the grants first, step 4 ends the first run. */
@Composable
private fun FootButtons(step: Int, missing: Boolean, env: SettingsEnv, next: () -> Unit) {
    when (step) {
        2 -> {
            if (missing) FootButton("켜러 가기", true) { env.onPermWalkOf(Perm.CHARGE_START) }
            FootButton(if (missing) "나중에" else "다음", !missing, arrow = !missing, onClick = next)
        }
        3 -> {
            FootButton("지금 보기", true) { env.onFirstRunDone(); env.onShowNow() }
            FootButton("설정 둘러보기", false, arrow = false, onClick = env.onFirstRunDone)
        }
        else -> FootButton("다음", true, onClick = next)
    }
}

/** The big black screen with a mono caption under it ([left] bold, [right] muted) over a thin rule. */
@Composable
private fun Hero(config: AppConfig, slide: Slide, left: String, right: String) {
    Column(Modifier.fillMaxWidth().padding(top = 20.dp)) {
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(SK.stage)) { StageFrame(config, slide, Modifier.fillMaxWidth()) }
        Row(Modifier.fillMaxWidth().padding(start = 2.dp, end = 2.dp, top = 8.dp, bottom = 8.dp), Arrangement.SpaceBetween) {
            T(left, 12.sp, 600, SK.text, mono = true)
            T(right, 12.sp, 500, SK.muted, mono = true)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(SK.line))
    }
}

/** A theme as a tile: the day's digits on that theme's own page, its name under it. */
@Composable
private fun ThemeTile(th: Theme, config: AppConfig, state: StandbyState, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val cfg = remember(config, th) { config.withTheme(th).withThemeEdit(th, null) }
    SelectCell(on, modifier, onClick, label = th.ko + " 고르기") {
        kr.dot.sb.ui.theme.ProvideTheme(cfg) {
            PreviewFrame(230, 200, Modifier.fillMaxWidth(), radius = 3.dp) {
                ClockFace(FaceId.DIGITAL, cfg.clockStyle(FaceId.DIGITAL), state, Modifier.fillMaxSize(), inSlot = true, analog = cfg.analogStyle)
            }
        }
        T(th.ko, 12.sp, if (on) 700 else 500, SK.text, Modifier.fillMaxWidth().padding(top = 6.dp), maxLines = 1, align = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

/** The foot button: 8 dp corners; primary = navy with the label left and an arrow right, otherwise a navy outline. */
@Composable
private fun FootButton(text: String, primary: Boolean, arrow: Boolean = true, onClick: () -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    Row(
        Modifier.fillMaxWidth().height(54.dp).clip(shape).background(if (primary) SK.sel else Color.Transparent)
            .then(if (primary) Modifier else Modifier.border(1.dp, SK.sel, shape)).clickable(onClick = onClick).padding(horizontal = 20.dp),
        horizontalArrangement = if (primary && arrow) Arrangement.SpaceBetween else Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        T(text, 15.5.sp, 600, if (primary) SK.onSel else SK.text)
        if (primary && arrow) Icon(Ic.CHEVRON, SK.onSel, 20.dp)
    }
}
