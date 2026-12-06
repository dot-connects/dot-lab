package kr.dot.sb.clock

import kr.dot.sb.ui.theme.ThemeBackground
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import kr.dot.sb.Device
import kr.dot.sb.Fixtures
import kr.dot.sb.model.AnalogNumbers
import kr.dot.sb.model.AnalogStyle
import kr.dot.sb.model.City
import kr.dot.sb.model.ClockLayout
import kr.dot.sb.model.ClockStyle
import kr.dot.sb.model.Effect
import kr.dot.sb.model.FaceId
import kr.dot.sb.model.FontId
import kr.dot.sb.ui.clock.ClockFace
import kr.dot.sb.ui.clock.StyledTime
import kr.dot.sb.ui.state.StandbyState
import kr.dot.sb.ui.theme.Ink
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import kr.dot.sb.THEMES
import kr.dot.sb.shotPath
import kr.dot.sb.model.Theme
import kr.dot.sb.ui.theme.ProvideTheme
import kr.dot.sb.ui.theme.Themes
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDateTime

/**
 * Clock render matrix → standby/build/shots/clock/. One test per device; each test swaps the content and captures,
 * because a compose rule takes one setContent per test.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class ClockShots(private val theme: Theme) {
    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun themes(): List<Array<Any>> = THEMES.map { arrayOf<Any>(it) }
    }

    @get:Rule val rule = createComposeRule()

    private val faces = listOf(FaceId.DIGITAL, FaceId.ANALOG, FaceId.WORLD, FaceId.SOLAR, FaceId.DESK, FaceId.PHOTOS_TIME)

    private fun shots(device: Device, items: List<Pair<String, @Composable () -> Unit>>) {
        RuntimeEnvironment.setQualifiers(device.qualifiers)
        var current by mutableStateOf(items.first().second)
        rule.setContent { ProvideTheme(theme) { Box(Modifier.fillMaxSize()) { ThemeBackground(Themes.of(theme), 0f); current() } } }
        for ((name, content) in items) {
            current = content
            rule.waitForIdle()
            rule.onRoot().captureRoboImage(shotPath(theme, "clock", name, device))
        }
    }

    private fun face(
        f: FaceId, state: StandbyState = Fixtures.full(), style: ClockStyle = Themes.of(theme).clockDefaults(f), analog: AnalogStyle = AnalogStyle.ROUND,
    ): @Composable () -> Unit = {
        if (f == FaceId.PHOTOS_TIME) {
            // The face places the time itself on the whole photo screen (review C1). Placeholder photo = flat blue,
            // night-mapped like a photo (review C7: the screens layer must pass fallbacks through the same filter).
            Box(Modifier.fillMaxSize().background(Ink.of(state.night, Color.White).mapped(Color(0xFF3F6D8C)))) {
                ClockFace(f, style, state, Modifier.fillMaxSize())
            }
        } else Box(Modifier.fillMaxSize()) {
            ThemeBackground(Themes.of(theme), state.night)
            ClockFace(f, style, state, Modifier.fillMaxSize(), analog = analog)
        }
    }

    private fun matrix(device: Device) = shots(device, faces.map { f -> "${f.name.lowercase()}-day" to face(f) })

    @Test fun foldCoverLand() = shots(Device.FOLD_COVER_L, faces.map { "${it.name.lowercase()}-day" to face(it) } + faces.map { "${it.name.lowercase()}-night" to face(it, Fixtures.full(night = 1f)) })
    @Test fun foldCoverPort() = matrix(Device.FOLD_COVER_P)
    @Test fun foldInner() = matrix(Device.FOLD_INNER)
    @Test fun barLand() = matrix(Device.BAR_L)
    @Test fun barPort() = matrix(Device.BAR_P)
    @Test fun flip() = matrix(Device.FLIP)

    /** Task 19e: the five full-screen analog styles (night on IPHONE); ROUND/RECT also portrait and on the Flip cover. */
    private fun analog(styles: List<AnalogStyle>, night: Boolean) = styles.map { "analog-${it.name.lowercase()}-day" to face(FaceId.ANALOG, analog = it) } +
        (if (night && theme == Theme.IPHONE) styles.map { "analog-${it.name.lowercase()}-night" to face(FaceId.ANALOG, Fixtures.full(night = 1f), analog = it) } else emptyList())

    @Test fun analogLand() = shots(Device.FOLD_COVER_L, analog(AnalogStyle.entries, night = true))
    @Test fun analogPort() = shots(Device.FOLD_COVER_P, analog(listOf(AnalogStyle.ROUND, AnalogStyle.RECT), night = false))
    @Test fun analogFlip() = shots(Device.FLIP, analog(listOf(AnalogStyle.ROUND, AnalogStyle.RECT), night = false))

    @Test fun styleMatrix() {
        val dig = ClockStyle.default(FaceId.DIGITAL)
        // r14: the old 둥근 굵은 글씨 look = DIGITAL in its font with 가운데 숫자 색 + 살짝 겹치기
        val flt = dig.copy(font = FontId.ROUNDED_HEAVY, weight = 950, color = 0xFF4D9BEF, accentMiddle = true, overlap = true)
        val ana = ClockStyle.default(FaceId.ANALOG)
        val sol = ClockStyle.default(FaceId.SOLAR)
        val items = FontId.entries.filter { !it.hangul }.map { "font-${it.name.lowercase()}" to face(FaceId.DIGITAL, style = dig.copy(font = it, weight = it.defaultWeight)) } +
            Effect.entries.map { "fx-${it.name.lowercase()}" to face(FaceId.DIGITAL, style = flt.copy(effect = it)) } +
            listOf(
                "fx-glow-night" to face(FaceId.DIGITAL, Fixtures.full(night = 1f), flt.copy(effect = Effect.GLOW)),
                "digital-stencil-glow" to face(FaceId.DIGITAL, style = dig.copy(font = FontId.STENCIL, weight = 800, effect = Effect.GLOW)),
                "analog-roman" to face(FaceId.ANALOG, style = ana.copy(analogNumbers = AnalogNumbers.ROMAN)),
                "analog-four" to face(FaceId.ANALOG, style = ana.copy(analogNumbers = AnalogNumbers.FOUR, secondColor = 0xFFE9893A)),
                "analog-twelve" to face(FaceId.ANALOG, style = ana.copy(analogNumbers = AnalogNumbers.TWELVE)),
                "analog-rails" to face(FaceId.ANALOG, style = ana.copy(font = FontId.RAILS, weight = 800, widthPct = 100)),
                "digital-center" to face(FaceId.DIGITAL, style = dig.copy(layout = ClockLayout.CENTER)),
                "digital-twolines" to face(FaceId.DIGITAL, style = dig.copy(layout = ClockLayout.TWO_LINES)),
                "digital-10-58" to face(FaceId.DIGITAL, Fixtures.full().copy(now = LocalDateTime.of(2026, 11, 9, 10, 58))),
                "digital-20-08-24h" to face(FaceId.DIGITAL, Fixtures.full().copy(now = LocalDateTime.of(2026, 11, 9, 20, 8), use24h = true)),
                "digital-overlap-10-58" to face(FaceId.DIGITAL, Fixtures.full().copy(now = LocalDateTime.of(2026, 11, 9, 10, 58)), flt),
                "digital-overlap-20-08-24h" to face(FaceId.DIGITAL, Fixtures.full().copy(now = LocalDateTime.of(2026, 11, 9, 20, 8), use24h = true), flt),
                "digital-fill" to face(FaceId.DIGITAL, style = dig.copy(fill = true)),
                "digital-fill-twolines" to face(FaceId.DIGITAL, style = dig.copy(fill = true, layout = ClockLayout.TWO_LINES)),
                "digital-accent" to face(FaceId.DIGITAL, style = dig.copy(accentMiddle = true)),
                "digital-accent-10-58" to face(FaceId.DIGITAL, Fixtures.full().copy(now = LocalDateTime.of(2026, 11, 9, 10, 58)), dig.copy(accentMiddle = true)),
                "world-24h" to face(FaceId.WORLD, Fixtures.full().copy(use24h = true)),
                "desk-empty" to face(FaceId.DESK, StandbyState(now = Fixtures.now)),
                "styled-time" to styled(dig),
                "digital-overlap-1-05" to face(FaceId.DIGITAL, Fixtures.full().copy(now = LocalDateTime.of(2026, 11, 9, 13, 5)), flt),
                "world-london" to face(FaceId.WORLD, Fixtures.full().copy(worldCity = City("런던", 51.5072, -0.1276), worldZoneId = "Europe/London")),
            ) + ClockStyle.SOLAR_SETS.mapIndexed { i, c ->
                "solar-set$i" to face(FaceId.SOLAR, style = sol.copy(bgColor = c[0], bgColor2 = c[1], color = c[2], color2 = c[3]))
            }
        shots(Device.FOLD_COVER_L, items.map { (n, c) -> "style-$n" to c })
    }

    /** 문자 시계 (12-06): the same face in Korean and English words, 12 h and 24 h, landscape and a small cover. */
    @Test fun wordClock() = wordClockOn(Device.FOLD_COVER_L)
    @Test fun wordClockSmall() = wordClockOn(Device.FLIP_SMALL)

    private fun wordClockOn(device: Device) {
        org.junit.Assume.assumeTrue(theme == Theme.IPHONE)
        val base = Themes.of(theme).clockDefaults(FaceId.HANGUL)
        val items = listOf(kr.dot.sb.model.WordLang.KO, kr.dot.sb.model.WordLang.EN).flatMap { l ->
            listOf(false, true).map { h24 ->
                "word-${l.name.lowercase()}-${if (h24) "24" else "12"}" to face(FaceId.HANGUL, Fixtures.full().copy(use24h = h24), base.copy(wordLang = l))
            }
        }
        shots(device, items)
    }

    /**
     * Review X1 target: Digital hero cap ≥ 60 % H for one-digit hours on the Fold cover (landscape). Measured on the
     * render: rows holding accent-blue pixels left of the side column.
     */
    @Test fun digitalHeroSize() {
        // the 60 % digit target is theme A's (iPhone frame); digits = the theme accent since Task 22 (was r8 blue)
        org.junit.Assume.assumeTrue(theme == Theme.IPHONE)
        RuntimeEnvironment.setQualifiers(Device.FOLD_COVER_L.qualifiers)
        rule.setContent { ProvideTheme(theme) { Box(Modifier.fillMaxSize().background(Color.Black)) { face(FaceId.DIGITAL)() } } }
        rule.waitForIdle()
        val path = shotPath(theme, "clock", "hero-size-check")
        rule.onRoot().captureRoboImage(path)
        val bmp = android.graphics.BitmapFactory.decodeFile(path)
        val acc = Themes.of(theme).clockDefaults(FaceId.DIGITAL).color.toInt()
        fun near(c: Int) = listOf(16, 8, 0).all { sh -> kotlin.math.abs((c shr sh and 0xFF) - (acc shr sh and 0xFF)) < 64 } // antialiased edge rows count
        var top = -1; var bottom = -1
        for (y in 0 until bmp.height) for (x in 0 until (bmp.width * 0.62f).toInt()) {
            val c = bmp.getPixel(x, y)
            if (near(c)) { if (top < 0) top = y; bottom = y; break }
        }
        val pct = (bottom - top + 1).toFloat() / bmp.height
        println("digital hero cap = ${"%.1f".format(pct * 100)} % H")
        // r10 B4: the right info column keeps a full margin + 10 dp for the burn-in shift (cleanup.html: digits ~5 % smaller)
        org.junit.Assert.assertTrue("hero cap $pct < 0.57", pct >= 0.57f)
    }

    private fun styled(st: ClockStyle): @Composable () -> Unit = {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            StyledTime("18:24", st, Ink.of(0f, Color(st.color)), Modifier.size(300.dp, 120.dp), effects = false)
        }
    }

    private fun slot(f: FaceId, w: Int, h: Int, style: ClockStyle = Themes.of(theme).clockDefaults(f)): @Composable () -> Unit = {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            ClockFace(f, style, Fixtures.full(), Modifier.size(w.dp, h.dp), inSlot = true)
        }
    }

    /**
     * r10 faces (plan-r10 shot budget): every theme on the Fold cover by day; IPHONE on all six devices day + night,
     * a two-digit hour and the slot classes L / M / Sw / St / XSt.
     */
    private val r10 = listOf(
        FaceId.THIN, FaceId.SPLIT, FaceId.COLOR_BLOCK, FaceId.STICKER, FaceId.BALLS,
        FaceId.FLIP, FaceId.LED, FaceId.LCD, FaceId.DOT_MATRIX, FaceId.WALL, FaceId.CALENDAR, FaceId.HANGUL, FaceId.DAY_BAR, FaceId.RIM,
    )

    private fun r10Items(night: Boolean) = r10.map { "${it.name.lowercase()}-day" to face(it) } +
        (if (night) r10.map { "${it.name.lowercase()}-night" to face(it, Fixtures.full(night = 1f)) } else emptyList())

    private fun r10On(device: Device) {
        org.junit.Assume.assumeTrue(theme == Theme.IPHONE)
        shots(device, r10Items(night = true))
    }

    @Test fun r10FoldCoverLand() {
        val ten58 = Fixtures.full().copy(now = LocalDateTime.of(2026, 11, 9, 10, 58))
        val extra = if (theme != Theme.IPHONE) emptyList() else
            r10Items(night = true).filter { it.first.endsWith("night") } + r10.map { "${it.name.lowercase()}-10-58" to face(it, ten58) }
        shots(Device.FOLD_COVER_L, r10Items(night = false) + extra)
    }
    @Test fun r10FoldCoverPort() = r10On(Device.FOLD_COVER_P)
    @Test fun r10FoldInner() = r10On(Device.FOLD_INNER)
    @Test fun r10BarLand() = r10On(Device.BAR_L)
    @Test fun r10BarPort() = r10On(Device.BAR_P)
    @Test fun r10Flip() = r10On(Device.FLIP)

    /** plan-r15 E9: every face on the two extra frames (Fold inner upright, a small square Flip cover), IPHONE. */
    @Test fun e9FoldInnerPort() {
        org.junit.Assume.assumeTrue(theme == Theme.IPHONE)
        shots(Device.FOLD_INNER_P, (faces + r10).map { "${it.name.lowercase()}-day" to face(it) })
    }
    @Test fun e9FlipSmall() {
        org.junit.Assume.assumeTrue(theme == Theme.IPHONE)
        shots(Device.FLIP_SMALL, (faces + r10).map { "${it.name.lowercase()}-day" to face(it) })
    }

    /** plan-r15 E9: the slot classes for 세계, 책상 and 사진 위 시간 (photo screen = a flat blue page behind the slot). */
    @Test fun e9Slots() {
        org.junit.Assume.assumeTrue(theme == Theme.IPHONE)
        val sizes = listOf("L" to (703 to 427), "M" to (337 to 419), "Sw" to (337 to 199), "St" to (220 to 419), "XSt" to (104 to 300))
        shots(Device.FOLD_COVER_L, listOf(FaceId.WORLD, FaceId.DESK, FaceId.PHOTOS_TIME).flatMap { f ->
            sizes.map { (n, wh) -> "slot-${f.name.lowercase()}-$n" to slot(f, wh.first, wh.second) }
        })
    }

    @Test fun r10Slots() {
        org.junit.Assume.assumeTrue(theme == Theme.IPHONE)
        val sizes = listOf("L" to (703 to 427), "M" to (337 to 419), "Sw" to (337 to 199), "St" to (220 to 419), "XSt" to (104 to 300))
        shots(Device.FOLD_COVER_L, r10.flatMap { f -> sizes.map { (n, wh) -> "slot-${f.name.lowercase()}-$n" to slot(f, wh.first, wh.second) } })
    }

    /** The same faces inside board slots (S square, XS, tall) to check inSlot fitting. */
    @Test fun inSlot() {
        val sizes = listOf("m" to (337 to 419), "xs" to (152 to 152), "wide" to (337 to 199))
        val items = listOf(FaceId.DIGITAL, FaceId.ANALOG, FaceId.SOLAR).flatMap { f ->
            sizes.map { (n, wh) -> "slot-${f.name.lowercase()}-$n" to slot(f, wh.first, wh.second) }
        } + sizes.map { (n, wh) -> "slot-digital-fill-$n" to slot(FaceId.DIGITAL, wh.first, wh.second, Themes.of(theme).clockDefaults(FaceId.DIGITAL).copy(fill = true)) }
        shots(Device.FOLD_COVER_L, items)
    }
}
