package kr.dot.wherepark.widget

import android.graphics.RectF
import kotlin.math.roundToInt
import kr.dot.wherepark.core.Car


/**
 * One car as the widget shows it. [f] floor, [s] zone/number/pillar, [memo] the park's memo; [stale] = "3일 전" chip.
 * [fw] = the floor in words ("지하 4층"), empty when the spot has no floor (then [f] is the zone/number); [place] = [f] is the memo
 * raised to the big spot because the spot has no floor and no zone ("집 앞").
 */
internal enum class St { OK, NONE, PEND, FAIL, GONE, LEFT }
internal data class Line(
    val car: Car, val f: String, val s: String, val memo: String, val st: St, val who: String, val time: String, val stale: String? = null,
    val fw: String = "", val place: Boolean = false,
)

/** Text box drawn, in widget dp, for tools/contrast.py. */
internal data class TextBox(val rect: RectF, val text: String, val base: Float = rect.bottom)

internal fun Int.alpha(a: Float): Int = (((this ushr 24) * a).roundToInt().coerceIn(0, 255) shl 24) or (this and 0xFFFFFF)
