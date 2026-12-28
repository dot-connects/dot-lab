package kr.dot.catchpet.ai

import android.content.Context

/**
 * Free pet sheets asked for and not answered yet: entry id -> when. The app may be closed during the 1-3 minutes; the
 * Worker keeps the drawn pictures a day, so the same request sent again on the next start gets them (r61 A3) without
 * drawing or counting twice. Every write is a commit(): the process may die right after.
 */
object PendingFree {
    private const val KEY = "free_open"
    const val KEEP_MS = 24 * 3600_000L

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("catchpet", Context.MODE_PRIVATE)
    private fun read(ctx: Context) = prefs(ctx).getStringSet(KEY, emptySet())!!.associate { it.substringBefore('\t') to (it.substringAfter('\t').toLongOrNull() ?: 0L) }
    private fun write(ctx: Context, m: Map<String, Long>) { prefs(ctx).edit().putStringSet(KEY, m.map { "${it.key}\t${it.value}" }.toSet()).commit() }

    @Synchronized fun add(ctx: Context, id: String, now: Long = System.currentTimeMillis()) { val m = read(ctx); write(ctx, m + (id to (m[id] ?: now))) }
    @Synchronized fun remove(ctx: Context, id: String) { val m = read(ctx); if (id in m) write(ctx, m - id) }
    @Synchronized fun list(ctx: Context, now: Long = System.currentTimeMillis()): List<String> = read(ctx).filterValues { now - it < KEEP_MS }.keys.toList()

    /** No final answer from the Worker: it may be drawing, or have drawn, this one. */
    fun keeps(t: Throwable): Boolean {
        val f = t as? AiClient.Fail ?: return true   // drawn, but not saved on this phone
        return f.code != "noentry" && (f.status == 0 || f.status == 409 || f.code == "http")
    }
}
