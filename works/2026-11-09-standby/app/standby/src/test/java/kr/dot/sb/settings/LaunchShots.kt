package kr.dot.sb.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import kr.dot.sb.Device
import kr.dot.sb.Fixtures
import kr.dot.sb.R
import kr.dot.sb.loc
import kr.dot.sb.model.AppConfig
import kr.dot.sb.model.CardType
import kr.dot.sb.model.NewNames
import kr.dot.sb.model.Presets
import kr.dot.sb.ui.cards.CardView
import kr.dot.sb.ui.screens.RootImpl
import kr.dot.sb.ui.screens.RootStart
import kr.dot.sb.ui.state.BigNotification
import kr.dot.sb.ui.state.Permissions
import kr.dot.sb.ui.state.StandbyActions
import kr.dot.sb.ui.state.StandbyState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The r56 launch-review screens (Korean, `-Pshot.locale=en`, and settings at font scale 1.3) → build/shots(-en)/r56/. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class LaunchShots {
    @get:Rule val rule = createComposeRule()
    private val ctx get() = RuntimeEnvironment.getApplication()
    private val dir = "${kr.dot.sb.SHOTS_DIR}/r56"
    private val phone = "ko-rKR-w411dp-h914dp-port-xhdpi"
    private val small = "ko-rKR-w360dp-h740dp-port-xhdpi"
    private val long = "ko-rKR-w411dp-h1750dp-port-xhdpi"

    private fun s(id: Int) = ctx.getString(id)
    private fun fresh(): AppConfig = NewNames.relocalize(ctx, Presets.fresh())
    private fun env(vararg on: Perm, phone: Phone = Phone.BAR) = SettingsEnv(phone = phone, foldable = phone == Phone.FOLD, granted = Perm.entries.associateWith { it in on }, versionName = "0.8.3")
    private val saverOff = Perm.SCREEN_SAVER
    private val scroll = SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)

    private class Shot(val name: String, val route: String, val env: SettingsEnv, val config: AppConfig? = null, val act: ComposeContentTestRule.() -> Unit = {})

    private fun settings(q: String, tag: String, font: Float, shots: List<Shot>) {
        RuntimeEnvironment.setQualifiers(loc(q))
        RuntimeEnvironment.setFontScale(font)
        NewNames.load(ctx)
        var cur by mutableStateOf(shots.first())
        var cfg by mutableStateOf(cur.config ?: fresh())
        val h = Regex("h(\\d+)dp").find(q)!!.groupValues[1].toInt()
        rule.setContent {
            SettingsTheme(SK.accent) {
                CompositionLocalProvider(LocalScreenDp provides if (h > 1000) 914 to 411 else null, LocalTipDemoProgress provides 0.45f) {
                    androidx.compose.runtime.key(cur) {
                        Box(Modifier.fillMaxSize().background(SK.bg)) { RouteHost(cur.route, cfg, { f -> cfg = f(cfg) }, object : Nav { override fun push(route: String) {}; override fun back() {} }, cur.env) }
                    }
                }
            }
        }
        for (x in shots) {
            cfg = x.config?.let { NewNames.relocalize(ctx, it) } ?: fresh(); cur = x
            rule.waitForIdle()
            x.act(rule)
            rule.waitForIdle()
            rule.onRoot().captureRoboImage("$dir/$tag${x.name}.png")
        }
    }

    private fun toStep(n: Int): ComposeContentTestRule.() -> Unit = {
        repeat(n) { i ->
            val left = i == 2 && onAllNodes(androidx.compose.ui.test.hasText(s(R.string.clock_fr_not_now))).fetchSemanticsNodes().isNotEmpty()
            onNodeWithText(s(if (left) R.string.clock_fr_not_now else R.string.clock_fr_next)).performClick(); waitForIdle()
        }
    }
    private fun down(px: Float): ComposeContentTestRule.() -> Unit = { onAllNodes(scroll)[0].performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, px) } }

    private fun main(): List<Shot> = listOf(
        Shot("home", Routes.HOME, env()),
        Shot("home-ready", Routes.HOME, env(saverOff, Perm.POST, Perm.FULL_SCREEN)),
        Shot("home-scrolled", Routes.HOME, env(), act = down(900f)),
        Shot("perm", Routes.FIRST_RUN, env(saverOff), act = toStep(2)),
        Shot("perm-one", Routes.FIRST_RUN, env(saverOff, Perm.POST), act = toStep(2)),
        Shot("done-ready", Routes.FIRST_RUN, env(saverOff, Perm.POST, Perm.FULL_SCREEN, Perm.NOTIFICATIONS), act = toStep(3)),
        Shot("done-no-listener", Routes.FIRST_RUN, env(saverOff, Perm.POST, Perm.FULL_SCREEN), act = toStep(3)),
        Shot("done-skipped", Routes.FIRST_RUN, env(saverOff), act = toStep(3)),
        Shot("done-one-left", Routes.FIRST_RUN, env(saverOff, Perm.POST), act = toStep(3)),
        Shot("clocks", Routes.CLOCKS, env(), act = {
            // the third tile: the name also stands in the 꾸미기 row only once it is the current clock
            onNodeWithText(s(R.string.model_face_flip)).performScrollTo().performClick()
        }),
        Shot("start-page", Routes.PAGES, env(), fresh().copy(startPage = 2, startFixed = true), act = { onNodeWithText(s(R.string.board_start_page)).performClick() }),
    )

    private fun longs(): List<Shot> = listOf(
        Shot("long-home", Routes.HOME, env()),
        Shot("long-clocks", Routes.CLOCKS, env()),
        Shot("long-pages", Routes.PAGES, env()),
        Shot("long-onoff", Routes.ONOFF, env()),
        Shot("long-onoff-listener", Routes.ONOFF, env(saverOff, Perm.POST, Perm.FULL_SCREEN)),
        Shot("long-night", Routes.NIGHT, env()),
        Shot("long-fold", Routes.FOLD, env(phone = Phone.FOLD)),
        Shot("long-perms", Routes.PERMS, env()),
        Shot("long-music-page", Routes.board("music"), env()),
        Shot("long-tips", Routes.TIPS, env(), act = { onNodeWithText(s(R.string.clock_tip_page_swipe_title)).performClick() }),
    )

    @Test fun phone() = settings(phone, "", 1f, main())
    @Test fun phoneBigFont() = settings(phone, "font13-", 1.3f, main())
    @Test fun smallBigFont() = settings(small, "small13-", 1.3f, main())
    @Test fun long() = settings(long, "", 1f, longs())
    @Test fun longBigFont() = settings("ko-rKR-w411dp-h2300dp-port-xhdpi", "font13-", 1.3f, longs())

    /** 30 minutes open: the time under the title (the public build's own prefs; the personal build shows nothing). */
    @Test fun adTime() {
        ctx.getSharedPreferences("ad_gate", 0).edit().putLong("unlockedUntil", System.currentTimeMillis() + 29 * 60_000L - 5_000).commit()
        settings(phone, "", 1f, listOf(Shot("ad-time-customize", Routes.clock(kr.dot.sb.model.FaceId.DIGITAL), env()), Shot("ad-time-clocks", Routes.CLOCKS, env()), Shot("ad-time-theme", Routes.THEME_CUSTOM, env())))
    }

    private fun ad(name: String, q: String, font: Float, loading: Boolean) {
        RuntimeEnvironment.setQualifiers(loc(q)); RuntimeEnvironment.setFontScale(font); NewNames.load(ctx)
        rule.mainClock.autoAdvance = false // the spinner never idles
        rule.setContent {
            SettingsTheme(SK.accent) {
                Box(Modifier.fillMaxSize().background(SK.bg)) {
                    RouteHost(Routes.CLOCKS, fresh(), {}, object : Nav { override fun push(route: String) {}; override fun back() {} }, env())
                    AdSheet(fresh(), loading, {}, {})
                }
            }
        }
        rule.mainClock.advanceTimeBy(800)
        captureScreenRoboImage("$dir/$name.png")
    }

    @Test fun adSheet() = ad("ad-sheet", phone, 1f, false)
    @Test fun adSheetLoading() = ad("ad-sheet-loading", phone, 1f, true)
    @Test fun adSheetBigFont() = ad("font13-ad-sheet", small, 1.3f, false)
    @Test fun adSheetFlip() = ad("ad-sheet-flip", "ko-rKR-w400dp-h362dp-land-xhdpi", 1f, false)

    // ---- the stand itself

    /** Not NONE: a real session shows its tips. */
    private val live = object : StandbyActions by StandbyActions.NONE {}

    /** What a new install has: weather (no permission), no calendar, no listener, no folder. */
    private fun bare(): StandbyState = Fixtures.full().copy(agenda = null, upcoming = emptyList(), media = null, memory = null, photos = null, notifications = emptyList(), permissions = Permissions(calendar = false, notifications = false), nextAlarm = null, timers = emptyMap())

    private class Stand(val name: String, val config: AppConfig, val state: StandbyState, val ms: Long)

    private fun stand(d: Device, list: (AppConfig) -> List<Stand>) {
        RuntimeEnvironment.setQualifiers(d.qualifiers); NewNames.load(ctx)
        val shots = list(fresh())
        rule.mainClock.autoAdvance = false
        var cur by mutableStateOf(shots.first())
        rule.setContent {
            androidx.compose.runtime.key(cur) {
                Box(Modifier.fillMaxSize().background(Color.Black)) { RootImpl(cur.state, cur.config, live, Modifier.fillMaxSize(), { _, _ -> }, RootStart()) }
            }
        }
        for (x in shots) {
            cur = x
            rule.mainClock.advanceTimeByFrame(); rule.waitForIdle()
            rule.mainClock.advanceTimeBy(x.ms); rule.waitForIdle()
            rule.onRoot().captureRoboImage("$dir/stand-${x.name}-${d.label}.png")
        }
    }

    private fun stands(c: AppConfig): List<Stand> {
        val quiet = c.copy(tipsSeen = Tip.entries.map { it.name }.toSet())
        val at = Fixtures.now.atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        val notif = if (kr.dot.sb.EN) BigNotification("n1", "Chat", "Mom", "Had dinner? Can you come over tomorrow?", null, postedAtEpochMs = at) else BigNotification("n1", "메시지", "엄마", "저녁 먹었어? 내일 김장하러 올 수 있니", null, postedAtEpochMs = at)
        val all = AppConfig().let { NewNames.relocalize(ctx, it) }.copy(tipsSeen = quiet.tipsSeen)
        return listOf(
            Stand("hint", c, bare().copy(nextAlarm = Fixtures.full().nextAlarm), 4_200),
            Stand("hint-nudge", c, bare().copy(nextAlarm = Fixtures.full().nextAlarm), 2_700),
            Stand("hint-notif", c.copy(tipsSeen = setOf(Tip.PAGE_SWIPE.name)), bare().copy(notification = notif), 3_000),
            Stand("hint-pull", c.copy(tipsSeen = setOf(Tip.PAGE_SWIPE.name)), bare(), 3_000),
            Stand("clock", quiet, bare(), 600),
            Stand("widgets", quiet.copy(startPage = 0), bare(), 600),
            Stand("desk", quiet.copy(startPage = 4), bare(), 600),
            Stand("bed", quiet.copy(startPage = 6), bare(), 600),
            Stand("photos", all.copy(startPage = 1), Fixtures.full(), 600),
            Stand("modular", all.copy(startPage = 3), Fixtures.full(), 600),
            Stand("modular-empty", all.copy(startPage = 3), bare(), 600),
            Stand("music-empty", all.copy(startPage = 5), bare(), 600),
            Stand("book-empty", all.copy(startPage = 7), bare().copy(photoHint = s(R.string.card_pick_folder)), 600),
        )
    }

    @Test fun barLand() = stand(Device.BAR_L, ::stands)
    @Test fun barPort() = stand(Device.BAR_P, ::stands)
    @Test fun coverLand() = stand(Device.FOLD_COVER_L, ::stands)
    @Test fun inner() = stand(Device.FOLD_INNER, ::stands)
    @Test fun flip() = stand(Device.FLIP, ::stands)
    @Test fun narrow() = stand(Device.COVER_NARROW, ::stands)
    @Test fun flipSmall() = stand(Device.FLIP_SMALL, ::stands)

    // ---- cards in every slot size (design-system §3.3): the weather line, the D-day without a date, empty cards

    private val sizes = listOf(
        695 to 419, 419 to 655, 740 to 320, 360 to 322, 408 to 616, 337 to 419, 419 to 317, 362 to 320, 320 to 362, 328 to 294, 436 to 320,
        172 to 322, 271 to 199, 199 to 255, 288 to 152, 152 to 288, 136 to 153, 337 to 199, 199 to 317, 362 to 152, 152 to 362, 172 to 153, 218 to 419, 419 to 205, 262 to 616, 110 to 320, 270 to 197, 295 to 160,
    )

    private fun sheet(name: String, type: CardType, state: StandbyState, theme: kr.dot.sb.model.Theme = kr.dot.sb.model.Theme.IPHONE) {
        val gap = 12; val width = 2600
        var x = gap; var y = gap; var row = 0
        val at = sizes.sortedByDescending { it.second }.map { (w, h) ->
            if (x + w + gap > width) { x = gap; y += row + gap; row = 0 }
            val p = Triple(x, y, w to h); x += w + gap; row = maxOf(row, h); p
        }
        RuntimeEnvironment.setQualifiers(loc("ko-rKR-w${width}dp-h${y + row + gap}dp-land-mdpi"))
        val content: @Composable () -> Unit = {
            Box(Modifier.fillMaxSize().background(Color(0xFF101114))) {
                at.forEach { (px, py, wh) -> Box(Modifier.offset(px.dp, py.dp).size(wh.first.dp, wh.second.dp)) { CardView(type, state, AppConfig(theme = theme), StandbyActions.NONE) } }
            }
        }
        rule.setContent(content)
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("$dir/sheet-$name.png")
    }

    @Test fun sheetWeather() = sheet("weather", CardType.WEATHER, Fixtures.full())
    /** Two-digit minus temperatures and a wide font: the longest line. */
    @Test fun sheetWeatherCold() = sheet("weather-cold", CardType.WEATHER, Fixtures.full().let { it.copy(weather = it.weather!!.copy(tempC = -14, highC = -10, lowC = -21, city = if (kr.dot.sb.EN) "San Francisco" else "샌프란시스코")) }, kr.dot.sb.model.Theme.RADIO)
    @Test fun sheetDday() = sheet("dday-default", CardType.DDAY, bare())
    @Test fun sheetAgenda() = sheet("agenda-denied", CardType.AGENDA, bare())
    @Test fun sheetMusic() = sheet("music-empty", CardType.MUSIC, bare())
}
