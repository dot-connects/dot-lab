package kr.dot.sb.model

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import java.util.Locale
import kr.dot.sb.R

/**
 * Names the app gives things the user creates (saved as data, never renamed later): a new page, a copy, the next
 * "내 테마 N". They follow the app language at the moment of creation; Korean is the default until an activity loads
 * them, so code without a Context (config migration, tests) keeps the Korean names it always used.
 */
object NewNames {
    @Volatile var newPage = "새 페이지"
    @Volatile var copySuffix = " 복사"
    @Volatile var myTheme = "내 테마"
    /** Names of the three fixed pages on the preview slides (never shown as text, but they are what a slide is called). */
    @Volatile var widgetsPage = "기본 페이지"
    @Volatile var photosPage = "사진"
    @Volatile var clockPage = "시계"

    fun load(ctx: Context) {
        newPage = ctx.getString(R.string.names_new_page)
        copySuffix = ctx.getString(R.string.names_copy_suffix)
        myTheme = ctx.getString(R.string.names_my_theme)
        widgetsPage = ctx.getString(R.string.board_page_widgets)
        photosPage = ctx.getString(R.string.board_page_photos)
        clockPage = ctx.getString(R.string.board_page_clock)
    }

    private val PRESETS = mapOf(
        "modular" to R.string.names_preset_modular, "desk" to R.string.names_preset_desk, "music" to R.string.names_preset_music,
        "bed" to R.string.names_preset_bed, "book" to R.string.names_preset_book,
    )

    private val TAIL = Regex(" \\d+$")

    /**
     * A name the app generated follows the app language: a built-in page, "새 페이지" / "New page", a copy of one
     * ("한눈에 복사", "New page 2 copy"), a "내 테마 N". Only that shape is rewritten, so a name the user typed is kept.
     * [bases] = the string ids the name may start from; [exact] = ids that count only with no number/copy tail (a bare
     * "음악" may be the user's own page unless it is the Music preset itself).
     */
    private fun follow(name: String, bases: List<Int>, ctx: Context, ko: Resources, en: Resources, exact: Set<Int> = emptySet()): String {
        val copies = listOf(ko, en).map { it.getString(R.string.names_copy_suffix) }
        val tail = ArrayList<String>()
        var rest = name
        while (true) {
            val num = TAIL.find(rest)?.value
            val copy = copies.firstOrNull { rest.endsWith(it) }
            when {
                num != null -> { tail += num; rest = rest.dropLast(num.length) }
                copy != null -> { tail += ctx.getString(R.string.names_copy_suffix); rest = rest.dropLast(copy.length) }
                else -> break
            }
        }
        val id = bases.firstOrNull { rest == ko.getString(it) || rest == en.getString(it) } ?: return name
        if (id in exact && tail.isEmpty()) return name
        return ctx.getString(id) + tail.reversed().joinToString("")
    }

    /**
     * Pages and themes the app named follow the language (Korean <-> English, both ways); one the user renamed keeps its
     * name. Korean names on a Korean phone come out identical.
     */
    fun relocalize(ctx: Context, c: AppConfig): AppConfig {
        fun res(tag: String) = ctx.createConfigurationContext(Configuration(ctx.resources.configuration).apply { setLocale(Locale.forLanguageTag(tag)) }).resources
        val ko = res("ko"); val en = res("en")
        val boards = c.boards.map { b ->
            val own = PRESETS[b.id]
            // a preset page must keep its preset name (a rename away from it stays); other pages only follow the default shapes
            val n = if (own != null) follow(b.name, listOf(own), ctx, ko, en).takeIf { b.name == ko.getString(own) || b.name == en.getString(own) } ?: b.name
            else follow(b.name, listOf(R.string.names_new_page) + PRESETS.values, ctx, ko, en, exact = PRESETS.values.toSet())
            if (n != b.name) b.copy(name = n) else b
        }
        val taken = c.myThemes.map { it.name }.toMutableSet()
        val renamed = HashMap<String, String>()
        val themes = c.myThemes.map { m ->
            val n = follow(m.name, listOf(R.string.names_my_theme), ctx, ko, en)
            if (n != m.name && n !in taken) { taken += n; renamed[m.name] = n; m.copy(name = n) } else m
        }
        val lang = kr.dot.sb.settings.AppLanguage.lang(ctx)
        val city = kr.dot.sb.settings.Cities.inLanguage(c.city, lang)
        val world = c.worldCities.map { kr.dot.sb.settings.Cities.inLanguage(it, lang) }
        val from = c.customFrom?.let { renamed[it] ?: it }
        return if (boards == c.boards && themes == c.myThemes && from == c.customFrom && city == c.city && world == c.worldCities) c
        else c.copy(boards = boards, myThemes = themes, customFrom = from, city = city, worldCities = world)
    }
}
