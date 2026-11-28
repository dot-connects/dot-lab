package kr.dot.catchpet.billing

import kr.dot.catchpet.ai.AiClient
import java.util.Collections

/**
 * The Worker's answers that retrying cannot change (review H2): integrity 403, "not a purchase" 402, a bad or too big
 * request, the dex entry gone. Net trouble, busy, 5xx, a month cap and Play's "pending" 402 are worth another try.
 */
fun refusedForGood(t: Throwable): Boolean {
    val f = t as? AiClient.Fail ?: return false
    return f.code == "noentry" || f.status == 400 || f.status == 403 || f.status == 413 || (f.status == 402 && f.code != "pending")
}

/** One Play purchase of [PaidSheets.PRODUCT] as the app sees it. [entry]: the dex entry it was bought for (null = unknown). */
class Paid(val token: String, val entry: String?, val pending: Boolean)

/** What the app needs from Play Billing: the seam a fake replaces in tests. */
interface Store {
    /** Unconsumed purchases of the product (purchased or pending); null = Play could not be asked. */
    suspend fun owned(): List<Paid>?
    /** true = Play consumed it (or it was already gone). */
    suspend fun consume(token: String): Boolean
}

/** What this phone remembers about purchases, written at once (commit): a crash between two steps loses nothing. */
interface Ledger {
    /** token -> entry: sent to the Worker, sheets not saved yet. Restored even when Play no longer lists the token. */
    fun open(): Map<String, String>
    fun remember(token: String, entry: String)
    fun forget(token: String)
    fun drawn(token: String): Boolean      // its sheets are saved on this phone
    fun markDrawn(token: String)
    fun refused(token: String): Boolean    // the Worker will never draw it: left unconsumed, Play refunds it in 3 days
    fun markRefused(token: String)
}

/**
 * Turns paid purchases into pet sheets (spec-release 2). The Worker only acknowledges; this consumes, and only after the
 * sheets are saved. The token is written down before the first send, so a lost answer or a crash is fetched again from
 * the Worker's stored copy. One token is sent at most once at a time; a drawn token is only consumed, never drawn again.
 */
class PaidSheets(
    private val store: Store,
    private val ledger: Ledger,
    /** The Worker said no for good (integrity, not a purchase, bad request, entry gone): retrying cannot help. */
    private val permanent: (Throwable) -> Boolean,
    private val send: suspend (entry: String, token: String) -> Result<Unit>,
) {
    enum class Outcome { DONE, PENDING, FAILED, REFUSED, BUSY, NO_ENTRY }

    private val sending = Collections.synchronizedSet(HashSet<String>())

    /** Play answered the last [restore] (its list of purchases is complete). */
    @Volatile var online = false; private set

    suspend fun handle(p: Paid): Outcome {
        if (p.pending) return Outcome.PENDING
        if (ledger.drawn(p.token)) { ledger.forget(p.token); store.consume(p.token); return Outcome.DONE }
        if (ledger.refused(p.token)) return Outcome.REFUSED
        val entry = p.entry ?: return Outcome.NO_ENTRY   // kept unconsumed: Play refunds it after 3 days
        if (!sending.add(p.token)) return Outcome.BUSY
        try {
            ledger.remember(p.token, entry)
            val err = send(entry, p.token).exceptionOrNull()
            if (err != null) {
                if (!permanent(err)) return Outcome.FAILED
                ledger.markRefused(p.token); ledger.forget(p.token)
                return Outcome.REFUSED
            }
            ledger.markDrawn(p.token)
            ledger.forget(p.token)
            store.consume(p.token)   // a failed consume is retried by the next restore (drawn -> consume only)
            return Outcome.DONE
        } finally { sending.remove(p.token) }
    }

    /**
     * On start and every resume: every purchase Play still lists, plus every token sent but not saved (an old Worker
     * may have consumed it; the Worker's stored copy still answers for it), is finished.
     */
    suspend fun restore(): List<Pair<Paid, Outcome>> {
        val owned = store.owned()
        online = owned != null
        val listed = owned.orEmpty()
        val known = listed.map { it.token }.toSet()
        val open = ledger.open().filterKeys { it !in known }.map { (t, e) -> Paid(t, e, pending = false) }
        return (listed + open).map { it to handle(it) }
    }

    companion object { const val PRODUCT = "sheet_both" }
}
