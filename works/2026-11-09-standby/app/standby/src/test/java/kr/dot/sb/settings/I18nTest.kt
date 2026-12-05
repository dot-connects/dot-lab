package kr.dot.sb.settings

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

    private fun hangulOn(route: String): List<String> {
        RuntimeEnvironment.setQualifiers("en-rUS-w411dp-h1700dp-port-xhdpi")
        // on a phone, a per-app language also moves the process default locale (ActivityThread sets it from the config)
        java.util.Locale.setDefault(java.util.Locale.US)
        // what Settings/StandbyActivity do on start: built-in page names follow the app language
        val cfg = kr.dot.sb.model.NewNames.relocalize(RuntimeEnvironment.getApplication(), AppConfig())
        rule.setContent { SettingsTheme(SK.accent) { RouteHost(route, cfg, {}, nav, env) } }
        rule.waitForIdle()
        val out = mutableListOf<String>()
        texts(rule.onRoot(useUnmergedTree = true).fetchSemanticsNode(), out)
        // escaped: the test JVM writes failure messages in the console code page, which garbles Hangul
        return out.filter { hangul.containsMatchIn(it) && it !in allowed }.distinct()
            .map { t -> t.map { ch -> if (ch.code < 128) ch.toString() else "\\u%04x".format(ch.code) }.joinToString("") }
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

    @Test fun home() = assertEquals(emptyList<String>(), hangulOn(Routes.HOME))
    @Test fun firstRun() = assertEquals(emptyList<String>(), hangulOn(Routes.FIRST_RUN))
    @Test fun pages() = assertEquals(emptyList<String>(), hangulOn(Routes.PAGES))
    @Test fun clocks() = assertEquals(emptyList<String>(), hangulOn(Routes.CLOCKS))
    @Test fun alerts() = assertEquals(emptyList<String>(), hangulOn(Routes.ALERTS))
    @Test fun night() = assertEquals(emptyList<String>(), hangulOn(Routes.NIGHT))
    @Test fun perms() = assertEquals(emptyList<String>(), hangulOn(Routes.PERMS))
    @Test fun theme() = assertEquals(emptyList<String>(), hangulOn(Routes.THEME))
}
