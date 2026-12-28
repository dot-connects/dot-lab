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
    /** Under [먼저 그려 보기] (r61 B6): one press draws two of the [previews] left; the first pet costs nothing either, while it is there. */
    fun previewNote(previews: Int, free: Int, total: Int, dev: Boolean): String =
        "그려 보는 건 그냥이에요" + (if (!dev && previews > 0) " · 앞으로 ${(previews + 1) / 2}마리까지" else "") +
            (if (!dev && free > 0 && total == 1) "\n첫 한 마리는 펫으로 만드는 것도 그냥이에요" else "")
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
