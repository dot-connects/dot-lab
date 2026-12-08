package kr.dot.sb.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import kr.dot.sb.model.AppConfig
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * T-0203 (12-05): an English phone sees no Hangul on the settings screens. The other tests run Korean
 * (robolectric.properties), where the text must stay as it was before i18n.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class I18nTest {
    @get:Rule val rule = createComposeRule()

    private val hangul = Regex("[\\uac00-\\ud7a3]")
    /** The language picker names Korean in Korean on purpose. */
    private val allowed = setOf("한국어")
    private val nav = object : Nav { override fun push(route: String) {}; override fun back() {} }
    private val env = SettingsEnv(phone = Phone.BAR, foldable = true, granted = Perm.entries.associateWith { false })

    private fun texts(n: SemanticsNode, out: MutableList<String>) {
        n.config.getOrNull(SemanticsProperties.Text)?.forEach { out += it.text }
        n.config.getOrNull(SemanticsProperties.ContentDescription)?.let { out += it }
        n.config.getOrNull(SemanticsProperties.EditableText)?.let { out += it.text }
        n.children.forEach { texts(it, out) }
    }

    /** Pages and themes the app named before i18n: stored in Korean, they must read English on an English phone. */
    private fun preI18nConfig(): AppConfig {
        val base = AppConfig()
        val modular = base.boards.first { it.id == "modular" }
        val extra = listOf(
            modular.copy(id = "b1", name = "새 페이지"), modular.copy(id = "b2", name = "새 페이지 2"),
            modular.copy(id = "b3", name = "한눈에 복사"), modular.copy(id = "b4", name = "새 페이지 2 복사"),
            modular.copy(id = "b5", name = "우리 집"),
        )
        val theme = kr.dot.sb.model.MyTheme("내 테마 1", kr.dot.sb.model.Theme.IPHONE, kr.dot.sb.model.ThemeEdit())
        return base.copy(boards = base.boards + extra, myThemes = listOf(theme), customFrom = "내 테마 1")
    }

    /** Renders each of [routes] in one composition (a test may call setContent once) and returns route -> Hangul texts. */
    private fun hangulOn(vararg routes: String, config: AppConfig = AppConfig()): Map<String, List<String>> {
        RuntimeEnvironment.setQualifiers("en-rUS-w411dp-h1700dp-port-xhdpi")
        // on a phone, a per-app language also moves the process default locale (ActivityThread sets it from the config)
        java.util.Locale.setDefault(java.util.Locale.US)
        // what Settings/StandbyActivity do on start: built-in page names follow the app language
        val app = RuntimeEnvironment.getApplication()
        kr.dot.sb.model.NewNames.load(app)
        val cfg = kr.dot.sb.model.NewNames.relocalize(app, config)
        var route by androidx.compose.runtime.mutableStateOf(routes.first())
        rule.setContent { SettingsTheme(SK.accent) { androidx.compose.runtime.key(route) { RouteHost(route, cfg, {}, nav, env) } } }
        val found = linkedMapOf<String, List<String>>()
        for (r in routes) {
            route = r
            rule.waitForIdle()
            val out = mutableListOf<String>()
            texts(rule.onRoot(useUnmergedTree = true).fetchSemanticsNode(), out)
            // escaped: the test JVM writes failure messages in the console code page, which garbles Hangul
            val bad = out.filter { hangul.containsMatchIn(it) && it !in allowed }.distinct()
                .map { t -> t.map { ch -> if (ch.code < 128) ch.toString() else "\\u%04x".format(ch.code) }.joinToString("") }
            if (bad.isNotEmpty()) found[r] = bad
        }
        return found
    }

    @org.junit.After fun koreanAgain() { java.util.Locale.setDefault(java.util.Locale.KOREA) }

    @Test fun builtInPageNamesFollowTheLanguageButNotARename() {
        RuntimeEnvironment.setQualifiers("en-rUS")
        val ctx = RuntimeEnvironment.getApplication()
        val c = AppConfig().let { it.copy(boards = it.boards.map { b -> if (b.id == "music") b.copy(name = "우리 집") else b }) }
        val en = kr.dot.sb.model.NewNames.relocalize(ctx, c)
        assertEquals("At a glance", en.boards.first { it.id == "modular" }.name)
        assertEquals("우리 집", en.boards.first { it.id == "music" }.name)
        RuntimeEnvironment.setQualifiers("ko-rKR")
        val ko = kr.dot.sb.model.NewNames.relocalize(RuntimeEnvironment.getApplication(), en)
        assertEquals("한눈에", ko.boards.first { it.id == "modular" }.name)
        assertEquals(AppConfig(), kr.dot.sb.model.NewNames.relocalize(RuntimeEnvironment.getApplication(), AppConfig()))  // Korean: untouched
    }

    @Test fun relocalizesGeneratedNamesBothWays() {
        RuntimeEnvironment.setQualifiers("en-rUS")
        val app = RuntimeEnvironment.getApplication()
        val en = kr.dot.sb.model.NewNames.relocalize(app, preI18nConfig())
        assertEquals(listOf("New page", "New page 2", "At a glance copy", "New page 2 copy", "우리 집"), en.boards.drop(5).map { it.name })
        assertEquals("My theme 1", en.myThemes.single().name)
        assertEquals("My theme 1", en.customFrom)
        RuntimeEnvironment.setQualifiers("ko-rKR")
        val ko = kr.dot.sb.model.NewNames.relocalize(RuntimeEnvironment.getApplication(), en)
        assertEquals(preI18nConfig().myThemes, ko.myThemes)
        assertEquals("내 테마 1", ko.customFrom)
        assertEquals(preI18nConfig().boards.map { it.name }, ko.boards.map { it.name })
        assertEquals(preI18nConfig(), kr.dot.sb.model.NewNames.relocalize(RuntimeEnvironment.getApplication(), preI18nConfig()))  // Korean: untouched
    }

    @Test fun mainScreens() = assertEquals(emptyMap<String, List<String>>(), hangulOn(
        Routes.HOME, Routes.FIRST_RUN, Routes.PAGES, Routes.CLOCKS, Routes.ALERTS, Routes.NIGHT, Routes.PERMS, Routes.THEME,
        Routes.CLOCKS_ALL, Routes.ABOUT, Routes.SOUND, Routes.ONOFF, Routes.FOLD, Routes.THEME_CUSTOM, Routes.WIDGETS, Routes.PHOTOS,
        Routes.CARD_LIST, Routes.NOTIF, Routes.ALARM, Routes.CARDS, Routes.TIPS, Routes.CLOCKS_ROTATE,
    ))

    // b5 = a name the user typed, so it may stay Korean
    @Test fun boardEditors() = assertEquals(emptyMap<String, List<String>>(),
        hangulOn(*preI18nConfig().boards.filter { it.id != "b5" }.map { Routes.board(it.id) }.toTypedArray(), config = preI18nConfig()))

    @Test fun clockStyles() = assertEquals(emptyMap<String, List<String>>(),
        hangulOn(*kr.dot.sb.model.FaceId.entries.map { Routes.clock(it) }.toTypedArray()))

    @Test fun cardScreens() = assertEquals(emptyMap<String, List<String>>(),
        hangulOn(*kr.dot.sb.model.CardType.entries.map { Routes.card(it) }.toTypedArray()))

    @Test fun myThemeScreens() = assertEquals(emptyMap<String, List<String>>(),
        hangulOn(Routes.THEME, Routes.themeEdit("My theme 1"), config = preI18nConfig()))
}
