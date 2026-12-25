package kr.dot.sb.settings

import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import kotlinx.coroutines.delay
import kr.dot.sb.R
import kr.dot.sb.data.AdGate
import kr.dot.sb.model.AppConfig
import kr.dot.sb.model.FaceId
import kr.dot.sb.ui.board.currentFace
import kr.dot.sb.ui.clock.ClockFace
import kr.dot.sb.ui.clock.ColorShuffle
import kr.dot.sb.ui.theme.ProvideTheme
import kr.dot.sb.ui.theme.clockStyle

/**
 * "광고 하나 보고 30분 꾸미기" (r56 mockup ad1): what opens, what stays free, [광고 보기] and [나중에]. A window of its own, so it
 * lies over any screen; back, a tap outside and [나중에] cancel at any moment, also while the ad loads ([loading]).
 */
@Composable
fun AdSheet(config: AppConfig, loading: Boolean, onWatch: () -> Unit, onCancel: () -> Unit) {
    val none = remember { MutableInteractionSource() }
    Dialog(onCancel, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        // The content is laid out at the full screen height, but a dialog window keeps clear of the system bars: its bottom
        // ([나중에]) was cut off. This window goes under them; the sheet pads itself (safeDrawing).
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            window?.attributes = window?.attributes?.apply {
                fitInsetsTypes = 0
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            }
        }
        SettingsTheme(SK.accent) {
            Box(Modifier.fillMaxSize().clickable(none, null, onClick = onCancel).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top)), Alignment.BottomCenter) {
                Column(
                    Modifier.widthIn(max = 720.dp).fillMaxWidth().clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(SK.surface)
                        .clickable(none, null) {}.verticalScroll(rememberScrollState()).windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(start = 20.dp, end = 20.dp, top = 26.dp, bottom = 14.dp),
                ) {
                    ProvideTheme(config) { Looks(config) }
                    T(stringResource(R.string.ad_gate_title), 21.sp, 800, SK.text, Modifier.padding(top = 18.dp), lineHeight = 28.sp, phrase = true)
                    T(stringResource(R.string.ad_gate_body), 14.sp, 500, SK.muted, Modifier.padding(top = 8.dp), lineHeight = 21.sp, phrase = true)
                    T(stringResource(R.string.ad_gate_free), 14.sp, 500, SK.muted, Modifier.padding(top = 2.dp), lineHeight = 21.sp, phrase = true)
                    Row(
                        Modifier.fillMaxWidth().padding(top = 16.dp).heightIn(min = 56.dp).clip(RoundedCornerShape(50)).background(SK.sel)
                            .clickable(enabled = !loading, onClick = onWatch).padding(horizontal = 18.dp),
                        Arrangement.Center, Alignment.CenterVertically,
                    ) {
                        if (loading) CircularProgressIndicator(Modifier.padding(end = 10.dp).size(18.dp), color = SK.onSel, strokeWidth = 2.dp)
                        T(stringResource(if (loading) R.string.ad_gate_loading else R.string.ad_gate_watch), 16.sp, 800, SK.onSel)
                    }
                    Box(Modifier.fillMaxWidth().padding(top = 4.dp).heightIn(min = 48.dp).clip(RoundedCornerShape(50)).clickable(onClick = onCancel), Alignment.Center) {
                        T(stringResource(R.string.ad_gate_cancel), 15.sp, 700, SK.muted)
                    }
                }
            }
        }
    }
}

/** The user's own clock in three other colour sets: what the ad opens, shown rather than told. */
@Composable
private fun Looks(config: AppConfig) {
    val face = currentFace(config).takeIf { ColorShuffle.supports(it) } ?: FaceId.DIGITAL
    val state = remember(config) { Sample.state(config) }
    val (long, short) = screenDp()
    val looks = remember(config, face) { (1..3).map { ColorShuffle.apply(face, config.clockStyle(face), ColorShuffle.next(face, config.clockStyle(face), it)) } }
    Row(Modifier.fillMaxWidth().clearAndSetSemantics {}, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        looks.forEach { s ->
            PreviewFrame(long, short, Modifier.weight(1f), radius = 9.dp) { ClockFace(face, s, state, Modifier.fillMaxSize(), analog = config.analogStyle) }
        }
    }
}

/** True on the screens the ad opens (and the two they are reached from): [Page] then says how long they stay open. */
val LocalAdTime = compositionLocalOf { false }

internal fun showsAdTime(route: String): Boolean =
    route == Routes.CLOCKS || route == Routes.THEME || route == Routes.PAGES || route == Routes.THEME_CUSTOM || route.startsWith("theme_custom:") || route.startsWith("clock:")

/** "꾸미기 29분 남음" under the page title while the 30 minutes run; nothing otherwise. */
@Composable
internal fun AdTimeLine(modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    var left by remember { mutableIntStateOf(AdGate.minutesLeft(ctx)) }
    LaunchedEffect(Unit) { while (true) { delay(5_000); left = AdGate.minutesLeft(ctx) } }
    if (left > 0) T(pluralStringResource(R.plurals.ad_gate_left, left, left), 12.5.sp, 600, SK.muted, modifier)
}
