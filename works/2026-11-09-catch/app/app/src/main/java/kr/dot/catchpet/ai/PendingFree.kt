package kr.dot.catchpet.ai

import android.content.Context
import kotlinx.coroutines.delay

/**
 * The entries whose free pet sheet was asked for and not answered yet. The app may be closed during the 1-3 minutes; the
 * Worker holds the free one for this very request, so the same request sent again on the next start is drawn and counted
 * once (r61 A3). Only a final answer ends it, never time. Every write is a commit(): the process may die right after.
 */
object PendingFree {
    private const val KEY = "free_open"

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("catchpet", Context.MODE_PRIVATE)
    fun list(ctx: Context): Set<String> = prefs(ctx).getStringSet(KEY, emptySet())!!.toSet()
    @Synchronized fun add(ctx: Context, id: String) { prefs(ctx).edit().putStringSet(KEY, list(ctx) + id).commit() }
    @Synchronized fun remove(ctx: Context, id: String) { if (id in list(ctx)) prefs(ctx).edit().putStringSet(KEY, list(ctx) - id).commit() }

    private val FINAL = setOf("refused", "model", "month", "all", "free", "noentry")

    /** Not a final answer: the Worker may be drawing, have drawn, or still hold the free one for this request. */
    fun keeps(t: Throwable): Boolean {
        val f = t as? AiClient.Fail ?: return true   // drawn, but not saved on this phone
        return f.code == "http" || f.code !in FINAL && f.status !in setOf(400, 403, 413)
    }
}

/**
 * Sends the same sheet request, free or paid, until it has an answer: 409 = its first sending is still being drawn,
 * "busy" / "slow down" = ask again. Every sending carries the whole picture, so not too often; about 10 minutes in all.
 */
internal suspend fun <T> untilAnswered(gapMs: Long = 30_000, send: suspend () -> Result<T>): Result<T> {
    var r = send()
    repeat(20) {
        val f = r.exceptionOrNull() as? AiClient.Fail
        if (f == null || f.status != 409 && f.code != "busy" && f.code != "slow down") return r
        delay(gapMs)
        r = send()
    }
    return r
}
