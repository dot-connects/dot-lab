package kr.dot.sb.ui.theme

import android.os.Build
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.buildAnnotatedString

private const val JOINER = '\u2060'
private fun Char.hangul() = this in '가'..'힣'

/**
 * Korean that breaks between words. Android 15 does it for `WordBreak.Phrase`; 14 still breaks inside a word, so there a
 * word joiner goes between its letters. For drawing only: read it out, and find it, with [readAs]. [on] = a test's say.
 */
internal fun AnnotatedString.wordsWhole(on: Boolean = Build.VERSION.SDK_INT < 35): AnnotatedString {
    if (!on || (1 until length).none { this[it - 1].hangul() && this[it].hangul() }) return this
    val src = this
    return buildAnnotatedString {
        var from = 0
        for (i in 1 until src.length) if (src[i - 1].hangul() && src[i].hangul()) { append(src.subSequence(from, i)); append(JOINER); from = i }
        append(src.subSequence(from, src.length))
    }
}

/** What a text drawn from [wordsWhole] is to TalkBack and to a search: the plain [raw]. */
internal fun Modifier.readAs(raw: AnnotatedString, drawn: AnnotatedString): Modifier =
    if (drawn === raw) this else clearAndSetSemantics { text = raw }
