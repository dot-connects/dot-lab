package kr.dot.sb.settings

import androidx.compose.ui.res.stringResource
import kr.dot.sb.R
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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.fillMaxHeight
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
    val titles = listOf(
        stringResource(R.string.clock_fr_title_clock), stringResource(R.string.clock_fr_title_look),
        stringResource(R.string.clock_fr_title_charge), stringResource(R.string.clock_fr_title_done),
    )
    val leads = listOf(
        stringResource(R.string.clock_fr_lead_clock), stringResource(R.string.clock_fr_lead_look),
        stringResource(R.string.clock_fr_lead_charge), stringResource(R.string.clock_fr_lead_done),
    )
    val state = remember(config) { Sample.state(config) }
    val face = config.myClocks.firstOrNull() ?: FaceId.DIGITAL
    val slide = Slide(stringResource(spec(face).label)) { l -> ClockFace(face, config.clockStyle(face), l.state, Modifier.fillMaxSize(), analog = config.analogStyle) }
    val pick = StripPick.of(config)
    val theme = (pick as? Look.Builtin)?.theme?.let { stringResource(it.label) } ?: stringResource(R.string.clock_my_theme)
    val stepDesc = stringResource(R.string.clock_fr_step, step + 1)
    val missing = Perm.CHARGE_START.any { env.granted[it] != true }

    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize().background(SK.bg)) {
    // a short window (flip cover): the foot buttons scroll with the page instead of squeezing it
    val compact = maxHeight < 560.dp
    Column(Modifier.fillMaxSize()) {
        // r5 header: back, then four bars in the middle (done = navy, now = a longer coral bar); no rule
        Box(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 4.dp)) {
            if (step > 0) Box(Modifier.align(Alignment.CenterStart)) { IconBtn(Ic.BACK, { step -= 1 }, SK.text) }
            Row(
                Modifier.align(Alignment.Center).semantics(mergeDescendants = true) { contentDescription = stepDesc },
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                repeat(4) { i ->
                    val fill = when { i < step -> SK.sel; i == step -> SK.accent; else -> SK.line }
                    Box(Modifier.size(width = if (i == step) 36.dp else 22.dp, height = 4.dp).clip(RoundedCornerShape(2.dp)).background(fill))
                }
            }
        }
        val foot: @Composable () -> Unit = {
            Column(Modifier.fillMaxWidth().padding(start = if (compact) 0.dp else 20.dp, end = if (compact) 0.dp else 20.dp, top = 8.dp, bottom = 26.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FootButtons(step, missing, env) { step += 1 }
            }
        }
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 18.dp, end = 18.dp, top = 4.dp)) {
            // r5: the phone on its stand comes first (steps 1, 2, 4), then the title in the display face
            if (step != 2) StageFrame(config, slide, Modifier.fillMaxWidth())
            TitleText(titles[step], 28.sp, Modifier.padding(start = 4.dp, top = if (step == 2) 18.dp else 22.dp))
            T(leads[step], 14.sp, 400, SK.muted, Modifier.padding(start = 4.dp, top = 8.dp), lineHeight = 21.sp)
            when (step) {
                0 -> {
                    // 12-05: the language can be picked before anything else (also in 정보 and Android's app settings)
                    LanguagePicker(Modifier.fillMaxWidth().padding(top = 14.dp))
                    MAIN_FACES.chunked(3).forEachIndexed { r, row ->
                        Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEachIndexed { c, f ->
                                GalleryCard(f, f == face, config, state, Modifier.weight(1f), index = r * 3 + c + 1) { update { it.copy(myClocks = MyClocks.use(it.myClocks, f)) } }
                            }
                        }
                    }
                }
                1 -> {
                    Theme.entries.chunked(3).forEach { row ->
                        Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            row.forEach { th -> ThemeTile(th, config, state, pick == Look.Builtin(th), Modifier.weight(1f)) { update { it.switchLook(Look.Builtin(th)) } } }
                            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
                2 -> {
                    val done = Perm.CHARGE_START.count { env.granted[it] == true }
                    Row(Modifier.fillMaxWidth().padding(start = 4.dp, top = 20.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        T(stringResource(R.string.clock_fr_allowed_count, done, Perm.CHARGE_START.size), 13.5.sp, 700, SK.text)
                        Box(Modifier.padding(start = 12.dp).weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp)).background(SK.surface2)) {
                            Box(Modifier.fillMaxWidth(done.toFloat() / Perm.CHARGE_START.size).fillMaxHeight().background(SK.sel))
                        }
                    }
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(SK.surface).padding(vertical = 4.dp)) {
                        Perm.CHARGE_START.forEachIndexed { i, p ->
                            val ok = env.granted[p] == true
                            if (i > 0) Box(Modifier.fillMaxWidth().padding(start = 58.dp).height(1.dp).background(SK.line))
                            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    Modifier.size(30.dp).clip(CircleShape).then(if (ok) Modifier.background(SK.sel) else Modifier.border(1.5.dp, SK.line, CircleShape)),
                                    Alignment.Center,
                                ) { if (ok) Icon(Ic.CHECK, SK.onSel, 16.dp) else T("${i + 1}", 13.sp, 800, SK.muted) }
                                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                                    T(p.ko, 15.sp, 700, if (ok) SK.muted else SK.text)
                                    T(p.why, 12.5.sp, 400, SK.muted, Modifier.padding(top = 3.dp), lineHeight = 18.sp)
                                }
                                if (ok) T(stringResource(R.string.clock_fr_allowed), 12.5.sp, 600, SK.muted, Modifier.padding(start = 8.dp))
                            }
                        }
                    }
                }
                else -> Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(stringResource(spec(face).label), theme).forEach { T(it, 13.sp, 700, SK.text, Modifier.clip(RoundedCornerShape(50)).background(SK.surface).padding(horizontal = 13.dp, vertical = 7.dp)) }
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
            if (missing) FootButton(stringResource(R.string.clock_fr_turn_on), true) { env.onPermWalkOf(Perm.CHARGE_START) }
            FootButton(stringResource(if (missing) R.string.clock_fr_not_now else R.string.clock_fr_next), !missing, arrow = !missing, onClick = next)
        }
        3 -> {
            FootButton(stringResource(R.string.clock_show_now), true) { env.onFirstRunDone(); env.onShowNow() }
            FootButton(stringResource(R.string.clock_fr_explore), false, arrow = false, onClick = env.onFirstRunDone)
        }
        else -> FootButton(stringResource(R.string.clock_fr_next), true, onClick = next)
    }
}

/** A theme as a tile: the day's digits on that theme's own page, its name under it. */
@Composable
private fun ThemeTile(th: Theme, config: AppConfig, state: StandbyState, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val cfg = remember(config, th) { config.withTheme(th).withThemeEdit(th, null) }
    SelectCell(on, modifier, onClick, label = stringResource(R.string.clock_select, stringResource(th.label))) {
        kr.dot.sb.ui.theme.ProvideTheme(cfg) {
            val (long, short) = screenDp()
            PreviewFrame(long, short, Modifier.fillMaxWidth().clearAndSetSemantics {}, radius = 10.dp) {   // the tile reads as its name
                ClockFace(FaceId.DIGITAL, cfg.clockStyle(FaceId.DIGITAL), state, Modifier.fillMaxSize(), analog = cfg.analogStyle)
            }
        }
        T(stringResource(th.label), 13.sp, if (on) 800 else 600, if (on) SK.text else SK.muted, Modifier.fillMaxWidth().padding(top = 7.dp, start = 4.dp), maxLines = 1)
    }
}

/** r5 foot button: primary = a navy pill with a coral arrow after the label; otherwise a quiet text button. */
@Composable
private fun FootButton(text: String, primary: Boolean, arrow: Boolean = true, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Row(
        Modifier.fillMaxWidth().height(if (primary) 56.dp else 48.dp).clip(shape).background(if (primary) SK.sel else Color.Transparent).clickable(onClick = onClick),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        T(text, 16.sp, if (primary) 800 else 700, if (primary) SK.onSel else SK.muted)
        if (primary && arrow) Icon(Ic.CHEVRON, SK.accent, 18.dp, Modifier.padding(start = 6.dp))
    }
}
