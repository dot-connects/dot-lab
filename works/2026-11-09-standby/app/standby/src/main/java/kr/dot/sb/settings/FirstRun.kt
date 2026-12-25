package kr.dot.sb.settings

import kr.dot.sb.ui.board.LastCard
import kr.dot.sb.ui.board.currentFace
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.res.pluralStringResource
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
 * plan-r15 F3 first run (mockup r15 "처음 켤 때 4단계", r56 perm · done1 · done2): 시계 → 분위기 → 자동으로 켜기 (what it
 * cannot do without, then what helps) → 준비됐어요, or 지금은 직접 켜요 while a needed grant is missing. Every other grant is asked where its feature is. The step is
 * saved (rotation, fold); [SettingsEnv.onFirstRunDone] ends it for good.
 */
@Composable
fun FirstRunScreen(config: AppConfig, update: Update, env: SettingsEnv) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    // re-read on every resume (SettingsActivity), so both last steps follow what was really allowed
    val left = Perm.startLeft(env.granted)
    val listener = env.granted[Perm.NOTIFICATIONS] == true
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var city by remember { mutableStateOf(false) }
    val titles = listOf(
        stringResource(R.string.clock_fr_title_clock), stringResource(R.string.clock_fr_title_look),
        stringResource(R.string.clock_fr_title_charge), stringResource(if (left == 0) R.string.clock_fr_title_done else R.string.clock_fr_title_manual),
    )
    val leads = listOf(
        stringResource(R.string.clock_fr_lead_clock), stringResource(R.string.clock_fr_lead_look),
        "",
        when {
            left == 1 -> stringResource(R.string.clock_fr_lead_manual_one)
            left > 1 -> stringResource(R.string.clock_fr_lead_manual_two)
            // without the listener only a plug-in with the screen already off is heard, and later
            listener -> stringResource(R.string.clock_fr_lead_done)
            else -> stringResource(R.string.clock_fr_lead_done_slow)
        },
    )
    val state = remember(config) { Sample.state(config) }
    val face = currentFace(config)
    val slide = Slide(stringResource(spec(face).label)) { l -> ClockFace(face, config.clockStyle(face), l.state, Modifier.fillMaxSize(), analog = config.analogStyle) }
    val pick = StripPick.of(config)
    val stepDesc = stringResource(R.string.clock_fr_step, step + 1)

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
                FootButtons(step, left > 0, env) { step += 1 }
            }
        }
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 18.dp, end = 18.dp, top = 4.dp)) {
            // r5: the phone on its stand comes first (steps 1, 2, 4), then the title in the display face
            if (step != 2) StageFrame(config, slide, Modifier.fillMaxWidth())
            TitleText(titles[step], 28.sp, Modifier.padding(start = 4.dp, top = if (step == 2) 18.dp else 22.dp))
            if (leads[step].isNotEmpty()) T(leads[step], 14.sp, 400, SK.muted, Modifier.padding(start = 4.dp, top = 8.dp), lineHeight = 21.sp, phrase = true)
            when (step) {
                0 -> {
                    // 12-05: the language can be picked before anything else (also in 정보 and Android's app settings)
                    LanguagePicker(Modifier.fillMaxWidth().padding(top = 14.dp))
                    MAIN_FACES.chunked(3).forEachIndexed { r, row ->
                        Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEachIndexed { c, f ->
                                GalleryCard(f, f == face, config, state, Modifier.weight(1f), index = r * 3 + c + 1) {
                                    LastCard.write(ctx, LastCard.CLOCK_FACE, f.name)
                                    update { it.copy(myClocks = MyClocks.use(it.myClocks, f)) }
                                }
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
                    PermGroup(stringResource(R.string.clock_fr_need), Perm.START_NEEDS, 1, env)
                    PermGroup(stringResource(R.string.clock_fr_nice), Perm.CHARGE_START - Perm.START_NEEDS.toSet(), Perm.START_NEEDS.size + 1, env)
                }
                else -> Column(Modifier.fillMaxWidth().padding(top = 16.dp).clip(RoundedCornerShape(24.dp)).background(SK.surface).padding(vertical = 4.dp)) {
                    if (left > 0) DoneRow({ Icon(Ic.BOLT, SK.danger, 22.dp) }, stringResource(R.string.clock_fr_auto), pluralStringResource(R.plurals.clock_fr_left, left, left), SK.danger, stringResource(R.string.clock_fr_finish)) { askNext(env) }
                    else {
                        DoneRow({ GestureGlyph(Gesture.SIDE, SK.text, size = 24.dp) }, stringResource(R.string.clock_fr_side), Tips.pageWords(ctx, config))
                        if (config.myClocks.size > 1) DoneRow({ GestureGlyph(Gesture.UP_DOWN, SK.text, size = 24.dp) }, stringResource(R.string.clock_fr_updown), stringResource(R.string.clock_fr_updown_sub))
                        DoneRow({ kr.dot.sb.ui.cards.IconView(kr.dot.sb.ui.cards.Ic.SUN, SK.text, Modifier.size(24.dp), bg = SK.surface, stroke = true) }, stringResource(R.string.clock_fr_place, config.city.name), stringResource(R.string.clock_fr_place_sub), end = stringResource(R.string.clock_fr_change)) { city = true }
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
            if (compact) foot()
        }
        if (!compact) Box(Modifier.padding(horizontal = 0.dp)) { foot() }
    }
    if (city) CitySheet(stringResource(R.string.clock_weather_place), taken = emptySet(), onDismiss = { city = false }) { c -> update { it.copy(city = c) }; city = false }
    }
}

/** Step 3: a heading over its grants on one card, numbered on from [first]; a missing one can also be tapped by itself. */
@Composable
private fun PermGroup(title: String, perms: List<Perm>, first: Int, env: SettingsEnv) {
    T(title, 15.sp, 700, SK.text, Modifier.padding(start = 4.dp, top = 24.dp, bottom = 10.dp))
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(SK.surface).padding(vertical = 4.dp)) {
        perms.forEachIndexed { i, p ->
            val ok = env.granted[p] == true
            if (i > 0) Box(Modifier.fillMaxWidth().padding(start = 58.dp).height(1.dp).background(SK.line))
            Row(Modifier.fillMaxWidth().clickable(enabled = !ok) { env.onPerm(p) }.padding(horizontal = 14.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(30.dp).clip(CircleShape).then(if (ok) Modifier.background(SK.sel) else Modifier.border(1.5.dp, SK.line, CircleShape)),
                    Alignment.Center,
                ) { if (ok) Icon(Ic.CHECK, SK.onSel, 16.dp) else T("${first + i}", 13.sp, 800, SK.muted) }
                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                    T(p.ko, 15.sp, 700, if (ok) SK.muted else SK.text)
                    T(p.why, 12.5.sp, 400, SK.muted, Modifier.padding(top = 3.dp), lineHeight = 18.sp, phrase = true)
                }
                if (ok) T(stringResource(R.string.clock_fr_allowed), 12.5.sp, 600, SK.muted, Modifier.padding(start = 8.dp))
                else Icon(Ic.CHEVRON, SK.muted.copy(alpha = 0.7f), 18.dp, Modifier.padding(start = 6.dp))
            }
        }
    }
}

/** Step 4: a glyph, a line and what it does; [end] = a link at the right that [onClick] follows. */
@Composable
private fun DoneRow(glyph: @Composable () -> Unit, title: String, sub: String, subColor: Color = SK.muted, end: String? = null, onClick: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(30.dp), Alignment.Center) { glyph() }
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            T(title, 15.sp, 700, SK.text)
            T(sub, 12.5.sp, 500, subColor, Modifier.padding(top = 2.dp), lineHeight = 18.sp, phrase = true)
        }
        if (end != null) {
            T(end, 13.sp, 700, SK.text, Modifier.padding(start = 8.dp))
            Icon(Ic.CHEVRON, SK.muted, 16.dp, Modifier.padding(start = 2.dp))
        }
    }
}

/** Asks the first needed grant that is missing; it comes back to the step it was asked from. */
private fun askNext(env: SettingsEnv) { Perm.START_NEEDS.firstOrNull { env.granted[it] != true }?.let(env.onPerm) }

/** The step's buttons: [next] moves on; step 3 asks the grants first, step 4 ends the first run. */
@Composable
private fun FootButtons(step: Int, missing: Boolean, env: SettingsEnv, next: () -> Unit) {
    when (step) {
        2 -> {
            // one at a time: the system page, back here with its tick, then the next (the user sees what each one is for)
            if (missing) {
                val total = Perm.START_NEEDS.size
                val done = total - Perm.startLeft(env.granted)
                FootButton(if (done == 0) stringResource(R.string.clock_fr_turn_on) else stringResource(R.string.clock_fr_turn_on_next, done, total), true) { askNext(env) }
            }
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
