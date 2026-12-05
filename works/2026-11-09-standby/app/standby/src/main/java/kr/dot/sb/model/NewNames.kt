package kr.dot.sb.model

import android.content.Context
import android.content.res.Configuration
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

    fun load(ctx: Context) {
        newPage = ctx.getString(R.string.names_new_page)
        copySuffix = ctx.getString(R.string.names_copy_suffix)
        myTheme = ctx.getString(R.string.names_my_theme)
    }

    private val PRESETS = mapOf(
        "modular" to R.string.names_preset_modular, "desk" to R.string.names_preset_desk, "music" to R.string.names_preset_music,
        "bed" to R.string.names_preset_bed, "book" to R.string.names_preset_book,
    )

    /**
     * The built-in pages keep their name in the app language: a preset page still named as shipped (in Korean or
     * English) takes the current language's name. A page the user renamed keeps its name. Korean = unchanged.
     */
    fun relocalize(ctx: Context, c: AppConfig): AppConfig {
        fun res(tag: String) = ctx.createConfigurationContext(Configuration(ctx.resources.configuration).apply { setLocale(Locale.forLanguageTag(tag)) }).resources
        val ko = res("ko"); val en = res("en")
        val boards = c.boards.map { b ->
            val id = PRESETS[b.id] ?: return@map b
            val now = ctx.getString(id)
            if (b.name != now && (b.name == ko.getString(id) || b.name == en.getString(id))) b.copy(name = now) else b
        }
        val lang = kr.dot.sb.settings.AppLanguage.lang(ctx)
        val city = kr.dot.sb.settings.Cities.inLanguage(c.city, lang)
        val world = c.worldCities.map { kr.dot.sb.settings.Cities.inLanguage(it, lang) }
        return if (boards == c.boards && city == c.city && world == c.worldCities) c else c.copy(boards = boards, city = city, worldCities = world)
    }
}
