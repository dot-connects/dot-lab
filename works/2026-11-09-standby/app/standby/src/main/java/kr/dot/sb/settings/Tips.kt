package kr.dot.sb.settings

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.stringResource
import kr.dot.sb.R
import kr.dot.sb.model.AppConfig
import kr.dot.sb.model.CardType

/** Static pictograms shared by the tips list and the one-time pill. */
enum class Gesture { SIDE, PULL_DOWN, UP_DOWN, HOLD, LEFT, UP, PRESS_KEY, TENT }

enum class TipGroup(@StringRes val label: Int) {
    SCREEN(R.string.clock_tip_group_screen), CARD(R.string.clock_tip_group_card), FOLD(R.string.clock_tip_group_fold)
}

/**
 * plan-r15 F10 (mockup tips-mock): the hidden gestures. [title] + [sub] in settings > Tips; [pill] = the one-time line on the
 * Stand Screen ([Tips.pick] decides when); [line] = the footer under the related setting, the gesture in **bold**.
 * Stored by name in `AppConfig.tipsSeen` (renaming one shows it again once).
 */
enum class Tip(
    val group: TipGroup, @StringRes val titleRes: Int, @StringRes val subRes: Int, val gesture: Gesture,
    @StringRes val pillRes: Int?, @StringRes val lineRes: Int,
) {
    /** First of all; [pillRes] takes the names of the other pages ([Tips.pageWords]). Seen = the user has swiped, not "was shown". */
    PAGE_SWIPE(TipGroup.SCREEN, R.string.clock_tip_page_swipe_title, R.string.clock_tip_page_swipe_sub, Gesture.SIDE, R.string.clock_tip_page_swipe_pill, R.string.clock_tip_page_swipe_line),
    PULL_DOWN(TipGroup.SCREEN, R.string.clock_tip_pull_down_title, R.string.clock_tip_pull_down_sub, Gesture.PULL_DOWN, R.string.clock_tip_pull_down_pill, R.string.clock_tip_pull_down_line),
    CLOCK_SWIPE(TipGroup.SCREEN, R.string.clock_tip_clock_swipe_title, R.string.clock_tip_clock_swipe_sub, Gesture.UP_DOWN, R.string.clock_tip_clock_swipe_pill, R.string.clock_tip_clock_swipe_line),
    CLOCK_HOLD(TipGroup.SCREEN, R.string.clock_tip_clock_hold_title, R.string.clock_tip_clock_hold_sub, Gesture.HOLD, R.string.clock_tip_clock_hold_pill, R.string.clock_tip_clock_hold_line),
    PHOTOS_SWIPE(TipGroup.SCREEN, R.string.clock_tip_photos_swipe_title, R.string.clock_tip_photos_swipe_sub, Gesture.UP_DOWN, R.string.clock_tip_photos_swipe_pill, R.string.clock_tip_photos_swipe_line),
    BOARD_HOLD(TipGroup.SCREEN, R.string.clock_tip_board_hold_title, R.string.clock_tip_board_hold_sub, Gesture.HOLD, R.string.clock_tip_board_hold_pill, R.string.clock_tip_board_hold_line),
    BANNER_UP(TipGroup.SCREEN, R.string.clock_tip_banner_up_title, R.string.clock_tip_banner_up_sub, Gesture.UP, null, R.string.clock_tip_banner_up_line),
    SIDE_KEY(TipGroup.SCREEN, R.string.clock_tip_side_key_title, R.string.clock_tip_side_key_sub, Gesture.PRESS_KEY, null, R.string.clock_tip_side_key_line),
    TIMER_HOLD(TipGroup.CARD, R.string.clock_tip_timer_hold_title, R.string.clock_tip_timer_hold_sub, Gesture.HOLD, R.string.clock_tip_timer_hold_pill, R.string.clock_tip_timer_hold_line),
    NOTIF_SWIPE(TipGroup.CARD, R.string.clock_tip_notif_swipe_title, R.string.clock_tip_notif_swipe_sub, Gesture.LEFT, R.string.clock_tip_notif_swipe_pill, R.string.clock_tip_notif_swipe_line),
    STACK_SWIPE(TipGroup.CARD, R.string.clock_tip_stack_swipe_title, R.string.clock_tip_stack_swipe_sub, Gesture.UP_DOWN, R.string.clock_tip_stack_swipe_pill, R.string.clock_tip_stack_swipe_line),
    CLOCK_CARD(TipGroup.CARD, R.string.clock_tip_clock_card_title, R.string.clock_tip_clock_card_sub, Gesture.LEFT, R.string.clock_tip_clock_card_pill, R.string.clock_tip_clock_card_line),
    TENT(TipGroup.FOLD, R.string.clock_tip_tent_title, R.string.clock_tip_tent_sub, Gesture.TENT, R.string.clock_tip_tent_pill, R.string.clock_tip_tent_line),
    ;

    // Composable getters keep the old `tip.title` / `.sub` / `.pill` / `.line` call sites compiling.
    val title: String @Composable get() = stringResource(titleRes)
    val sub: String @Composable get() = stringResource(subRes)
    val pill: String? @Composable get() = pillRes?.let { stringResource(it) }
    val line: String @Composable get() = stringResource(lineRes)

    /** The single-card board used by the inline demo. */
    val demoCard: CardType? get() = when (this) { TIMER_HOLD -> CardType.TIMER; NOTIF_SWIPE -> CardType.NOTIF; CLOCK_CARD -> CardType.CLOCK; else -> null }
}

/** What the Stand Screen shows right now, for [Tips.pick]. [page] = [Pages] index; [cards] = the cards on a board page. */
data class TipContext(val page: Int, val cards: List<List<CardType>> = emptyList(), val tent: Boolean = false)

object Tips {
    const val SIDE_MAX = 5
    private const val PREFS = "tips"
    private const val SIDE = "sideShown"
    fun sideShown(ctx: android.content.Context): Int = ctx.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE).getInt(SIDE, 0)
    fun countSide(ctx: android.content.Context) = ctx.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE).edit().putInt(SIDE, sideShown(ctx) + 1).apply()

    /** One word for each page that is on (but [here]), in pager order, three at most: its first card that is not a clock. */
    internal fun words(c: AppConfig, here: Int = Pages.CLOCK): List<Int> = Pages.visible(c).filter { it.index != here }.mapNotNull { p ->
        when (p.index) {
            Pages.CLOCK -> R.string.board_page_clock
            1 -> R.string.board_page_photos
            else -> (p.board?.slots ?: listOf(c.widgetLeft, c.widgetRight)).mapNotNull { it.firstOrNull() }.firstOrNull { it != CardType.CLOCK }
                ?.let { if (it == CardType.TIMER) R.string.clock_word_timer else it.label }
        }
    }.distinct().take(3)

    /** "달력, 타이머, 수면 소리": only pages that are on. */
    fun pageWords(ctx: android.content.Context, c: AppConfig, here: Int = Pages.CLOCK): String = words(c, here).joinToString(", ") { ctx.getString(it) }

    /**
     * plan-r15 F10 ①: the one tip to show now, or null. One per session (the caller asks once); a seen tip never
     * again. The first sessions say there are pages at the sides, until the user swipes to one ([sideShown] = how often
     * it was said, [SIDE_MAX] at most); then the pull-down nudge; later sessions the page's own gesture.
     */
    fun pick(c: AppConfig, at: TipContext, sideShown: Int = 0): Tip? {
        fun Tip.fresh() = name !in c.tipsSeen
        // the outer screen of a tent has one thing to learn
        if (at.tent) return Tip.TENT.takeIf { it.fresh() }
        if (Tip.PAGE_SWIPE.fresh() && sideShown < SIDE_MAX && words(c, at.page).isNotEmpty()) return Tip.PAGE_SWIPE
        if (Tip.PULL_DOWN.fresh()) return Tip.PULL_DOWN
        val cards = at.cards.flatten()
        val candidates = when {
            at.page == Pages.CLOCK -> listOfNotNull(Tip.CLOCK_SWIPE.takeIf { c.myClocks.size > 1 }, Tip.CLOCK_HOLD)
            at.page == 1 -> listOfNotNull(Tip.PHOTOS_SWIPE.takeIf { c.photoFolders.size > 1 })
            else -> listOfNotNull(
                Tip.TIMER_HOLD.takeIf { CardType.TIMER in cards },
                Tip.NOTIF_SWIPE.takeIf { CardType.NOTIF in cards },
                Tip.STACK_SWIPE.takeIf { at.cards.any { it.size > 1 } },
                Tip.CLOCK_CARD.takeIf { CardType.CLOCK in cards && c.myClocks.size > 1 },
                Tip.BOARD_HOLD,
            )
        }
        return candidates.firstOrNull { it.fresh() && it.pillRes != null }
    }
}

/** Clear gesture shapes; animation belongs to the expanded scene, never the list. */
@Composable
fun GestureGlyph(g: Gesture, color: Color, modifier: Modifier = Modifier, size: Dp = 40.dp) {
    Canvas(modifier.size(size)) {
        val s = this.size.minDimension / 26f
        fun point(x: Float, y: Float) = Offset(x * s, y * s)
        fun line(x: Float, y: Float, xx: Float, yy: Float) = drawLine(color, point(x, y), point(xx, yy), 2.2f * s, StrokeCap.Round)
        fun up(y: Float) { line(9f, y + 4, 13f, y); line(13f, y, 17f, y + 4) }
        fun down(y: Float) { line(9f, y - 4, 13f, y); line(13f, y, 17f, y - 4) }
        when (g) {
            Gesture.SIDE -> {
                line(3.5f, 13f, 22.5f, 13f)
                line(3.5f, 13f, 7.5f, 9f); line(3.5f, 13f, 7.5f, 17f); line(22.5f, 13f, 18.5f, 9f); line(22.5f, 13f, 18.5f, 17f)
                drawCircle(color, 2.6f * s, point(13f, 13f))
            }
            Gesture.PULL_DOWN -> { line(6f, 4f, 20f, 4f); line(13f, 8f, 13f, 20f); down(20f) }
            Gesture.UP_DOWN -> {
                line(13f, 3.5f, 13f, 22.5f); up(3.5f); down(22.5f)
                drawCircle(color, 2.6f * s, point(13f, 13f))
            }
            Gesture.HOLD -> {
                drawCircle(color, 3.2f * s, point(13f, 13f))
                drawCircle(color, 7f * s, point(13f, 13f), style = Stroke(2.2f * s))
                drawCircle(color, 10.6f * s, point(13f, 13f), style = Stroke(1.6f * s, pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.2f * s, 3.4f * s))))
            }
            Gesture.LEFT -> {
                line(4f, 13f, 21f, 13f); line(4f, 13f, 8f, 9f); line(4f, 13f, 8f, 17f)
                drawCircle(color, 2.6f * s, point(21f, 13f))
            }
            Gesture.UP -> { line(6f, 22f, 20f, 22f); line(13f, 18f, 13f, 5f); up(5f) }
            Gesture.PRESS_KEY -> {
                drawRoundRect(color.copy(alpha = 0.5f), point(6f, 3f), androidx.compose.ui.geometry.Size(12f * s, 20f * s), androidx.compose.ui.geometry.CornerRadius(3f * s), style = Stroke(1.8f * s))
                line(21f, 8f, 21f, 13f)
            }
            Gesture.TENT -> {
                line(3f, 21f, 13f, 5f); line(13f, 5f, 23f, 21f)
                line(3f, 21f, 7f, 21f); line(19f, 21f, 23f, 21f)
                line(13f, 9f, 20f, 21f)
            }
        }
    }
}

/** One expanded demo, directly below its row; seen state remains independent of expansion. */
@Composable
fun TipsScreen(config: AppConfig, update: Update, back: () -> Unit) {
    var demo by rememberSaveable { mutableStateOf<String?>(null) }
    val fold = LocalSettingsEnv.current.phone == Phone.FOLD
    val acc = LocalAccent.current
    val expandedDesc = stringResource(R.string.clock_tips_expanded)
    val collapsedDesc = stringResource(R.string.clock_tips_collapsed)
    Page(stringResource(R.string.clock_tips_title), back) {
        val first = listOf(Tip.PAGE_SWIPE, Tip.STACK_SWIPE, Tip.CLOCK_CARD, Tip.PULL_DOWN, Tip.PHOTOS_SWIPE, Tip.CLOCK_SWIPE, Tip.TIMER_HOLD)
        val order = (first + Tip.entries.filter { it !in first }).filter { it.group != TipGroup.FOLD || fold }
        run {
            Section(null) {
                order.forEach { t ->
                    item {
                        val new = t.name !in config.tipsSeen
                        val open = demo == t.name
                        Column {
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = 64.dp)
                                    .background(if (open) SK.surface2 else Color.Transparent)
                                    .semantics { stateDescription = if (open) expandedDesc else collapsedDesc }
                                    .clickable {
                                        demo = if (open) null else t.name
                                        if (new) update { it.copy(tipsSeen = it.tipsSeen + t.name) }
                                    }.padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(if (open) SK.sel else SK.surface2), Alignment.Center) {
                                    GestureGlyph(t.gesture, if (open) SK.onSel else SK.accentText, size = 32.dp)
                                }
                                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                                    T(t.title, 16.sp, 500, SK.text, maxLines = 1)
                                    T(t.sub, 13.sp, 400, SK.muted, Modifier.padding(top = 2.dp), lineHeight = 18.sp)
                                }
                                if (new) Pill(stringResource(R.string.clock_tips_new), SK.text, Modifier.padding(start = 8.dp))
                            }
                            AnimatedVisibility(open, enter = expandVertically(tween(250)), exit = shrinkVertically(tween(250))) {
                                TipDemo(t, config, active = open, modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
