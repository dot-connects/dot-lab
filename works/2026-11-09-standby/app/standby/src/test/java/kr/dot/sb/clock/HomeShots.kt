package kr.dot.sb.clock

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import kr.dot.sb.Device
import kr.dot.sb.Fixtures
import kr.dot.sb.model.AppConfig
import kr.dot.sb.model.CardType
import kr.dot.sb.model.ClockStyle
import kr.dot.sb.model.FaceId
import kr.dot.sb.model.Theme
import kr.dot.sb.ui.cards.CardView
import kr.dot.sb.ui.clock.ClockFace
import kr.dot.sb.ui.clock.Home
import kr.dot.sb.ui.state.StandbyActions
import kr.dot.sb.ui.state.StandbyState
import kr.dot.sb.ui.theme.ProvideTheme
import kr.dot.sb.ui.theme.ThemeBackground
import kr.dot.sb.ui.theme.Themes
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The 11-30 faces (mockups/homeview-faces): full screen on every device shape by day, night on two, and each face as a
 * clock card in every slot size of design-system §3.3 packed into sheets (1 px = 1 dp), by day, at night and with
 * 배경 없애기. `-Pshot.group=big_analog` renders one face. Output: build/shots/iphone/home/.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class HomeShots {
    @get:Rule val rule = createComposeRule()
    private val theme = Theme.IPHONE
    private val only = System.getProperty("shot.group").orEmpty().split(',').map { it.trim().uppercase() }.filter { it.isNotEmpty() }
    private val faces = (Home.FACES + FaceId.GLASS_PHOTO).filter { only.isEmpty() || it.name in only }

    private fun base(f: FaceId): ClockStyle = Themes.of(theme).clockDefaults(f)
    private fun n(f: FaceId) = f.name.lowercase().replace('_', '-')

    private fun shots(qualifiers: String, tag: String, items: List<Pair<String, @Composable () -> Unit>>) {
        if (items.isEmpty()) return
        RuntimeEnvironment.setQualifiers(kr.dot.sb.loc(qualifiers))
        var current by mutableStateOf(items.first().second)
        rule.setContent { ProvideTheme(theme) { Box(Modifier.fillMaxSize()) { current() } } }
        for ((name, content) in items) {
            current = content
            rule.waitForIdle()
            rule.onRoot().captureRoboImage("${kr.dot.sb.SHOTS_DIR}/iphone/home/$name-$tag.png")
        }
    }

    private fun face(f: FaceId, style: ClockStyle = base(f), state: StandbyState = Fixtures.full(), th: Theme = theme): @Composable () -> Unit = {
        ProvideTheme(th) {
            Box(Modifier.fillMaxSize()) {
                ThemeBackground(Themes.of(th), state.night)
                ClockFace(f, style, state, Modifier.fillMaxSize())
            }
        }
    }

    private fun full(d: Device, night: Boolean = false) = shots(d.qualifiers, d.label, faces.flatMap { f ->
        listOf("${n(f)}-day" to face(f)) + if (night) listOf("${n(f)}-night" to face(f, state = Fixtures.full(night = 1f))) else emptyList()
    })

    @Test fun foldCoverLand() = full(Device.FOLD_COVER_L, night = true)
    @Test fun foldCoverPort() = full(Device.FOLD_COVER_P)
    @Test fun foldInner() = full(Device.FOLD_INNER)
    @Test fun foldInnerPort() = full(Device.FOLD_INNER_P)
    @Test fun barLand() = full(Device.BAR_L)
    @Test fun barPort() = full(Device.BAR_P, night = true)
    @Test fun flip() = full(Device.FLIP)
    @Test fun flipSmall() = full(Device.FLIP_SMALL)

    /**
     * A 20:9 frame like the mockup's `.phone`, for comparing with the rendered mockup side by side: the face's own dial,
     * 배경 없애기 on a dark board and on the paper theme (`.bg-dark` / `.bg-paper`), and night.
     */
    @Test fun mockupFrame() {
        val q = "ko-rKR-w1000dp-h450dp-land-mdpi"
        shots(q, "m", faces.flatMap { f ->
            listOf(
                "${n(f)}-own" to face(f), "${n(f)}-night" to face(f, state = Fixtures.full(night = 1f)),
                "${n(f)}-dark" to face(f, base(f).copy(clearBg = true)), "${n(f)}-paper" to face(f, base(f).copy(clearBg = true), th = Theme.DAYPAPER),
            ) + if (f == FaceId.GLASS_PHOTO) listOf("${n(f)}-rim" to face(f, base(f).copy(accentColor = 0xFFFFB347))) else emptyList()
        })
    }

    /** 배경 없애기, a custom dark dial and a pale one, and a shuffled combo, on the Fold cover. */
    @Test fun styles() = shots(Device.FOLD_COVER_L.qualifiers, Device.FOLD_COVER_L.label, faces.flatMap { f ->
        listOf(
            "${n(f)}-clear" to face(f, base(f).copy(clearBg = true), if (f == FaceId.GLASS_PHOTO) Fixtures.full().copy(photos = null, photoHint = "폴더를 골라 주세요") else Fixtures.full()),
            "${n(f)}-dark" to face(f, base(f).copy(faceColor = 0xFF1E2430)),
            "${n(f)}-pale" to face(f, base(f).copy(faceColor = 0xFFF1ECE2)),
            "${n(f)}-shuffle" to face(f, kr.dot.sb.ui.clock.ColorShuffle.apply(f, base(f), kr.dot.sb.ui.clock.ColorShuffle.next(f, base(f), 3))),
        )
    })

    // ---- clock cards in every slot size (design-system §3.3), shelf-packed into sheets

    private val big = listOf(695 to 419, 419 to 655, 844 to 616, 740 to 320, 320 to 740, 360 to 322, 408 to 616, 488 to 616)
    private val mid = listOf(337 to 419, 419 to 317, 362 to 320, 320 to 362, 404 to 419, 419 to 380, 328 to 294, 436 to 320, 320 to 436, 408 to 294)
    private val small = listOf(
        172 to 322, 271 to 199, 199 to 255, 288 to 152, 152 to 288, 208 to 322, 136 to 153, 337 to 199, 199 to 317, 362 to 152, 152 to 362,
        172 to 153, 218 to 419, 419 to 205, 262 to 616, 236 to 320, 320 to 236,
    )

    private fun sheet(f: FaceId, sizes: List<Pair<Int, Int>>, width: Int, state: StandbyState, style: ClockStyle?): Pair<Int, @Composable () -> Unit> {
        val gap = 12
        var x = gap; var y = gap; var row = 0
        val at = sizes.sortedByDescending { it.second }.map { (w, h) ->
            if (x + w + gap > width) { x = gap; y += row + gap; row = 0 }
            val p = Triple(x, y, w to h); x += w + gap; row = maxOf(row, h); p
        }
        val config = AppConfig(theme = theme, myClocks = listOf(f), clockCardFace = f, styles = if (style == null) emptyMap() else mapOf(f to style))
        return (y + row + gap) to {
            Box(Modifier.fillMaxSize().background(Color(0xFF101114))) {
                at.forEach { (px, py, wh) ->
                    Box(Modifier.offset(px.dp, py.dp).size(wh.first.dp, wh.second.dp)) { CardView(CardType.CLOCK, state, config, StandbyActions.NONE) }
                }
            }
        }
    }

    private fun sheets(tag: String, sizes: List<Pair<Int, Int>>, width: Int, night: Boolean = false, clear: Boolean = false) {
        val made = faces.map { f -> f to sheet(f, sizes, width, Fixtures.full(night = if (night) 1f else 0f), if (clear) base(f).copy(clearBg = true) else null) }
        if (made.isEmpty()) return
        shots("w${width}dp-h${made[0].second.first}dp-land-mdpi", tag, made.map { (f, it) -> "${n(f)}-slots" to it.second })
    }

    @Test fun slotsBigA() = sheets("big-a", big.take(4), 1500)
    @Test fun slotsBigB() = sheets("big-b", big.drop(4), 1500)
    @Test fun slotsMid() = sheets("mid", mid, 1500)
    @Test fun slotsSmall() = sheets("small", small, 1500)
    @Test fun slotsMidNight() = sheets("mid-night", mid, 1500, night = true)
    @Test fun slotsSmallNight() = sheets("small-night", small, 1500, night = true)
    @Test fun slotsMidClear() = sheets("mid-clear", mid, 1500, clear = true)

    // ---- 달력 card, 큰 날짜 style: every slot size by day and at night, and the arrows

    private fun calendarSheet(sizes: List<Pair<Int, Int>>, width: Int, state: StandbyState): Pair<Int, @Composable () -> Unit> {
        val gap = 12
        var x = gap; var y = gap; var row = 0
        val at = sizes.sortedByDescending { it.second }.map { (w, h) ->
            if (x + w + gap > width) { x = gap; y += row + gap; row = 0 }
            val p = Triple(x, y, w to h); x += w + gap; row = maxOf(row, h); p
        }
        val config = AppConfig(theme = theme, calendarStyle = kr.dot.sb.model.CalendarStyle.BIG_DATE)
        return (y + row + gap) to {
            Box(Modifier.fillMaxSize().background(Color(0xFF101114))) {
                at.forEach { (px, py, wh) ->
                    Box(Modifier.offset(px.dp, py.dp).size(wh.first.dp, wh.second.dp)) { CardView(CardType.CALENDAR, state, config, StandbyActions.NONE) }
                }
            }
        }
    }

    private fun calendarSheets(tag: String, sizes: List<Pair<Int, Int>>, state: StandbyState = Fixtures.full()) {
        if (only.isNotEmpty() && "CALENDAR" !in only) return
        val (h, content) = calendarSheet(sizes, 1500, state)
        shots("ko-rKR-w1500dp-h${h}dp-land-mdpi", tag, listOf("calendar-bigdate" to content))
    }

    @Test fun calendarBigA() = calendarSheets("big-a", big.take(4))
    @Test fun calendarBigB() = calendarSheets("big-b", big.drop(4))
    @Test fun calendarMid() = calendarSheets("mid", mid)
    @Test fun calendarSmall() = calendarSheets("small", small)
    @Test fun calendarMidNight() = calendarSheets("mid-night", mid, Fixtures.full(night = 1f))
    @Test fun calendarSmallNight() = calendarSheets("small-night", small, Fixtures.full(night = 1f))
    /** A six-week month whose today is a one-digit Sunday with an event. */
    @Test fun calendarSixWeeks() = calendarSheets("six-weeks", listOf(695 to 419, 337 to 419, 419 to 317, 320 to 236), Fixtures.full().let { s ->
        val d = java.time.LocalDateTime.of(2026, 8, 2, 9, 5)
        s.copy(now = d, upcoming = listOf(kr.dot.sb.ui.state.AgendaItem("종일", "휴가", 0xFF30D158, d.toLocalDate().plusDays(3)), kr.dot.sb.ui.state.AgendaItem("종일", "말일", 0xFF30D158, d.toLocalDate().withDayOfMonth(30))))
    })

    /** 큰 날짜 in a 20:9 frame, for the side-by-side with the mockup: its paper, a dark board, the paper theme, night, a chosen accent. */
    @Test fun calendarFrame() {
        if (only.isNotEmpty() && "CALENDAR" !in only) return
        fun card(th: Theme, paper: Boolean = false, night: Float = 0f, accent: Long? = null): @Composable () -> Unit = {
            val config = AppConfig(theme = th, calendarStyle = kr.dot.sb.model.CalendarStyle.BIG_DATE, calendarPaper = paper, calendarAccent = accent)
            ProvideTheme(th) {
                Box(Modifier.fillMaxSize()) {
                    ThemeBackground(Themes.of(th), night)
                    CardView(CardType.CALENDAR, Fixtures.full(night = night), config, StandbyActions.NONE)
                }
            }
        }
        shots("ko-rKR-w1000dp-h450dp-land-mdpi", "m", listOf(
            "calendar-own" to card(theme, paper = true), "calendar-dark" to card(theme), "calendar-paper" to card(Theme.DAYPAPER),
            "calendar-night" to card(theme, night = 1f), "calendar-accent" to card(theme, accent = 0xFF30D158),
        ))
    }

    /** On a board at xhdpi: the card beside a clock, and its arrows after a tap. */
    @Test fun calendarBoard() {
        if (only.isNotEmpty() && "CALENDAR" !in only) return
        val b = kr.dot.sb.model.Board("cal", "달력", kr.dot.sb.model.Layout.TWO, listOf(listOf(CardType.CLOCK), listOf(CardType.CALENDAR)))
        val config = AppConfig(theme = theme, calendarStyle = kr.dot.sb.model.CalendarStyle.BIG_DATE)
        RuntimeEnvironment.setQualifiers(Device.FOLD_COVER_L.qualifiers)
        rule.setContent { kr.dot.sb.ui.board.BoardView(b, Fixtures.full(), config, object : StandbyActions {}) }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("${kr.dot.sb.SHOTS_DIR}/iphone/home/calendar-bigdate-board-fold-cover-land.png")
        rule.mainClock.autoAdvance = false
        rule.onRoot().performTouchInput { click(androidx.compose.ui.geometry.Offset(width * 0.75f, height * 0.5f)) }
        rule.mainClock.advanceTimeBy(200)
        rule.onRoot().captureRoboImage("${kr.dot.sb.SHOTS_DIR}/iphone/home/calendar-bigdate-arrows-fold-cover-land.png")
    }
}
