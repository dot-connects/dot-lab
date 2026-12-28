package kr.dot.catchpet.billing

import android.content.Context

/** Buying a pet sheet. Before release only the operator's debug token unlocks it (Play Billing comes later). */
object Purchase {
    /** Both looks (fur-ball + figurine) from one purchase, Play product "sheet_both" (spec-release 10). */
    const val PRICE_WON = 700

    /** The make button while a free one is left (r60 mockup 2). [left] -1 = not heard yet; [asked] = it goes on with this one. */
    fun freeLabel(left: Int, total: Int, dev: Boolean, asked: Boolean = false): String = when {
        dev -> "펫 만들기 · 개발판 무료"
        asked -> "이어서 만들기"
        left < 0 -> "펫 만들기"
        total == 1 -> "펫 만들기 · 첫 한 마리는 그냥"
        else -> "펫 만들기 · 그냥 ${left}마리"
    }
    private const val KEY = "debug_purchase"

    fun locked(debugToken: String?): Boolean = debugToken.isNullOrBlank()

    // release builds never read a saved debug token (plan-release Task 6): only dev builds unlock with it
    fun token(ctx: Context): String? = if (!kr.dot.catchpet.BuildConfig.DEBUG) null else
        ctx.getSharedPreferences("catchpet", Context.MODE_PRIVATE).getString(KEY, null)?.trim()?.takeIf { it.isNotEmpty() }
            ?: kr.dot.catchpet.BuildConfig.DEBUG_PURCHASE.takeIf { it.isNotEmpty() }   // dev builds: free sheets

    /** Blank clears the token. */
    fun saveToken(ctx: Context, s: String) {
        ctx.getSharedPreferences("catchpet", Context.MODE_PRIVATE).edit().putString(KEY, s.trim()).apply()
    }
}
