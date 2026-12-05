package kr.dot.sb.settings

import android.app.LocaleManager
import android.content.Context
import android.os.LocaleList

/**
 * The app's language (T-0203, 12-05): follow the phone, or Korean / English for this app only. It is Android's per-app
 * language (Settings › Apps › Stand Screen › Language shows the same choice); Android restarts the activity on change.
 */
object AppLanguage {
    enum class Choice(val tag: String?) { SYSTEM(null), KO("ko"), EN("en") }

    fun current(ctx: Context): Choice {
        val tag = ctx.getSystemService(LocaleManager::class.java)?.applicationLocales?.takeIf { !it.isEmpty }?.get(0)?.language
        return Choice.entries.firstOrNull { it.tag != null && it.tag == tag } ?: Choice.SYSTEM
    }

    fun set(ctx: Context, choice: Choice) {
        ctx.getSystemService(LocaleManager::class.java)?.applicationLocales =
            choice.tag?.let { LocaleList.forLanguageTags(it) } ?: LocaleList.getEmptyLocaleList()
    }

    /** The language the app's text is in right now ("ko" or "en"): what city search and date patterns follow. */
    fun lang(ctx: Context): String = if (ctx.resources.configuration.locales[0].language == "ko") "ko" else "en"
}

/** 폰 설정 따름 · 한국어 · English, on the first-run screen and in 정보. Picking one restarts the screen in that language. */
@androidx.compose.runtime.Composable
fun LanguagePicker(modifier: androidx.compose.ui.Modifier = androidx.compose.ui.Modifier) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val choices = AppLanguage.Choice.entries
    val labels = listOf(
        androidx.compose.ui.res.stringResource(kr.dot.sb.R.string.lang_system),
        androidx.compose.ui.res.stringResource(kr.dot.sb.R.string.lang_ko),
        androidx.compose.ui.res.stringResource(kr.dot.sb.R.string.lang_en),
    )
    Segmented(labels, choices.indexOf(AppLanguage.current(ctx)), { i -> AppLanguage.set(ctx, choices[i]) }, modifier)
}
