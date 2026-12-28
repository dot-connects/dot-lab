package kr.dot.catchpet.billing

import kotlinx.coroutines.CompletableDeferred
import kr.dot.catchpet.ai.AiClient
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PaidSheetsTest {
    private class FakeStore(var list: MutableList<Paid>? = mutableListOf()) : Store {
        val consumed = mutableListOf<String>()
        override suspend fun owned(): List<Paid>? = list?.toList()
        override suspend fun consume(token: String): Boolean { consumed += token; list?.removeAll { it.token == token }; return true }
    }
    private class FakeLedger : Ledger {
        val open = mutableMapOf<String, String>(); val drawn = mutableSetOf<String>(); val refused = mutableSetOf<String>()
        override fun open() = open.toMap()
        override fun remember(token: String, entry: String) { open[token] = entry }
        override fun forget(token: String) { open.remove(token) }
        override fun drawn(token: String) = token in drawn
        override fun markDrawn(token: String) { drawn += token }
        override fun refused(token: String) = token in refused
        override fun markRefused(token: String) { refused += token }
    }
    private class Permanent : Exception("403 integrity")
    private val permanent: (Throwable) -> Boolean = { it is Permanent }

    @Test fun purchasedThenSheetThenConsume() = runBlocking {
        val store = FakeStore(); val led = FakeLedger(); val sent = mutableListOf<Pair<String, String>>()
        val ps = PaidSheets(store, led, permanent) { e, t ->
            sent += e to t
            assertEquals("written down before the send", mapOf("tok" to "e1"), led.open)
            assertTrue("consumed before the sheet", store.consumed.isEmpty())
            Result.success(Unit)
        }
        assertEquals(PaidSheets.Outcome.DONE, ps.handle(Paid("tok", "e1", pending = false)))
        assertEquals(listOf("e1" to "tok"), sent)
        assertEquals(listOf("tok"), store.consumed)
        assertTrue(led.drawn("tok")); assertTrue(led.open.isEmpty())
    }

    @Test fun pendingIsNeitherSentNorConsumed() = runBlocking {
        val store = FakeStore(); var sent = 0
        val ps = PaidSheets(store, FakeLedger(), permanent) { _, _ -> sent++; Result.success(Unit) }
        assertEquals(PaidSheets.Outcome.PENDING, ps.handle(Paid("tok", "e1", pending = true)))
        assertEquals(0, sent); assertTrue(store.consumed.isEmpty())
    }

    @Test fun sheetFailureKeepsThePurchaseForARetry() = runBlocking {
        val p = Paid("tok", "e1", pending = false)
        val store = FakeStore(mutableListOf(p)); var ok = false
        val ps = PaidSheets(store, FakeLedger(), permanent) { _, _ -> if (ok) Result.success(Unit) else Result.failure(Exception("net")) }
        assertEquals(PaidSheets.Outcome.FAILED, ps.handle(p))
        assertTrue(store.consumed.isEmpty())
        ok = true
        assertEquals(listOf(p to PaidSheets.Outcome.DONE), ps.restore())
        assertEquals(listOf("tok"), store.consumed)
    }

    // review C1: the answer was lost and an old Worker consumed it, so Play no longer lists it; the written-down token
    // still asks the Worker, which answers from its stored copy
    @Test fun aSentTokenPlayNoLongerListsIsFetchedAgain() = runBlocking {
        val store = FakeStore(); val led = FakeLedger(); val sent = mutableListOf<String>()
        led.remember("lost", "e9")
        val ps = PaidSheets(store, led, permanent) { e, t -> sent += "$e/$t"; Result.success(Unit) }
        assertEquals(PaidSheets.Outcome.DONE, ps.restore().single().second)
        assertEquals(listOf("e9/lost"), sent)
        assertTrue(led.open.isEmpty())
        // offline: the written-down token is still tried (and kept on failure)
        val off = FakeStore(null); val led2 = FakeLedger().apply { remember("t2", "e2") }
        val ps2 = PaidSheets(off, led2, permanent) { _, _ -> Result.failure(Exception("net")) }
        assertEquals(PaidSheets.Outcome.FAILED, ps2.restore().single().second)
        assertFalse(ps2.online)
        assertEquals(mapOf("t2" to "e2"), led2.open)
    }

    // review H2: a permanent no is not retried forever and not consumed (Play refunds it)
    @Test fun aPermanentRefusalStopsRetryingAndIsNotConsumed() = runBlocking {
        val p = Paid("tok", "e1", false)
        val store = FakeStore(mutableListOf(p)); val led = FakeLedger(); var sent = 0
        val ps = PaidSheets(store, led, permanent) { _, _ -> sent++; Result.failure(Permanent()) }
        assertEquals(PaidSheets.Outcome.REFUSED, ps.handle(p))
        assertEquals(listOf(p to PaidSheets.Outcome.REFUSED), ps.restore())
        assertEquals(1, sent)
        assertTrue(store.consumed.isEmpty()); assertTrue(led.open.isEmpty())
    }

    // refunded meanwhile (Play lists it no more): said as it is, not as a picture that cannot be drawn
    @Test fun aRefundedPurchaseIsCancelledNotRefused() = runBlocking {
        val store = FakeStore(); val led = FakeLedger().apply { remember("tok", "e1") }; var sent = 0
        val ps = PaidSheets(store, led, ::refusedForGood) { _, _ -> sent++; Result.failure(AiClient.Fail("purchase", 402)) }
        assertEquals(PaidSheets.Outcome.CANCELLED, ps.restore().single().second)
        assertTrue("not asked again", ps.restore().isEmpty())
        assertEquals(1, sent)
        assertTrue(store.consumed.isEmpty()); assertTrue(led.open.isEmpty())
        val refused = PaidSheets(store, FakeLedger(), ::refusedForGood) { _, _ -> Result.failure(AiClient.Fail("refused", 402)) }
        assertEquals("the picture", PaidSheets.Outcome.REFUSED, refused.handle(Paid("t2", "e1", false)))
    }

    // r61 A16: a reinstall lost the dex entry of a purchase the Worker already acknowledged. Play will not refund that one
    // by itself and, unconsumed, it would block every later purchase: consume it and tell the player
    @Test fun anAcknowledgedPurchaseWithoutItsEntryIsClearedAndReported() = runBlocking {
        val p = Paid("tok", "e1", false, acked = true)
        val store = FakeStore(mutableListOf(p)); val led = FakeLedger()
        val ps = PaidSheets(store, led, ::refusedForGood) { _, _ -> Result.failure(AiClient.Fail("noentry", 0)) }
        assertEquals(PaidSheets.Outcome.LOST, ps.restore().single().second)
        assertEquals(listOf("tok"), store.consumed)
        assertTrue(led.open.isEmpty())
        assertTrue("nothing left to block a purchase", ps.restore().isEmpty())
    }

    @Test fun anUnacknowledgedOneWithoutItsEntryIsLeftForPlaysRefund() = runBlocking {
        val p = Paid("tok", "e1", false)
        val store = FakeStore(mutableListOf(p))
        val ps = PaidSheets(store, FakeLedger(), ::refusedForGood) { _, _ -> Result.failure(AiClient.Fail("noentry", 0)) }
        assertEquals(PaidSheets.Outcome.REFUSED, ps.handle(p))
        assertTrue(store.consumed.isEmpty())
    }

    // an acknowledged purchase whose entry is here but which 0.8.3 had marked refused, or that carries no entry at all
    @Test fun noAcknowledgedPurchaseStaysStuck() = runBlocking {
        val led = FakeLedger().apply { markRefused("old") }
        val store = FakeStore(mutableListOf(Paid("old", "e1", false, acked = true), Paid("none", null, false, acked = true)))
        val ps = PaidSheets(store, led, permanent) { _, _ -> error("not sent") }
        assertEquals(listOf(PaidSheets.Outcome.LOST, PaidSheets.Outcome.LOST), ps.restore().map { it.second })
        assertEquals(listOf("old", "none"), store.consumed)
    }

    // a failed draw is not sent again on every resume; a tap still is
    @Test fun aFailedDrawIsRetriedByItselfTwiceThenOnlyByATap() = runBlocking {
        val p = Paid("tok", "e1", false)
        var sent = 0
        val ps = PaidSheets(FakeStore(mutableListOf(p)), FakeLedger(), ::refusedForGood) { _, _ -> sent++; Result.failure(AiClient.Fail("model", 502)) }
        repeat(5) { assertEquals(PaidSheets.Outcome.FAILED, ps.restore().single().second) }
        assertEquals(2, sent)
        ps.handle(p)
        assertEquals(3, sent)
    }

    // still being drawn, or today's take-overs used up: not a failure, however often it is asked
    @Test fun notYetIsNotAFailedDraw() = runBlocking {
        for ((code, status) in listOf("busy" to 409, "busy" to 503, "slow down" to 429, "later" to 429)) {
            val p = Paid("tok", "e1", false); var sent = 0
            val store = FakeStore(mutableListOf(p))
            val ps = PaidSheets(store, FakeLedger(), ::refusedForGood) { _, _ -> sent++; Result.failure(AiClient.Fail(code, status)) }
            val want = if (code == "later") PaidSheets.Outcome.LATER else PaidSheets.Outcome.FAILED
            repeat(5) { assertEquals(want, ps.restore().single().second) }
            assertEquals("$code $status", 5, sent)
            assertTrue(store.consumed.isEmpty())
        }
    }

    @Test fun offlineResumesDoNotUseUpTheRetries() = runBlocking {
        val p = Paid("tok", "e1", false)
        var sent = 0
        val ps = PaidSheets(FakeStore(mutableListOf(p)), FakeLedger(), ::refusedForGood) { _, _ -> if (++sent < 6) Result.failure(AiClient.Fail("net", 0)) else Result.success(Unit) }
        repeat(6) { ps.restore() }
        assertEquals(6, sent)
    }

    @Test fun whichWorkerAnswersAreFinal() {
        for (f in listOf(AiClient.Fail("refused", 402), AiClient.Fail("integrity", 403), AiClient.Fail("purchase", 402), AiClient.Fail("bad request", 400), AiClient.Fail("noentry", 0)))
            assertTrue(f.message, refusedForGood(f))
        for (f in listOf(AiClient.Fail("net", 0), AiClient.Fail("busy", 409), AiClient.Fail("busy", 503), AiClient.Fail("model", 502),
            AiClient.Fail("pending", 402), AiClient.Fail("month", 503), AiClient.Fail("noproof", 0), AiClient.Fail("limit", 429)))
            assertFalse(f.message, refusedForGood(f))
        assertFalse(refusedForGood(IllegalStateException("busy")))
    }

    @Test fun restoreOnStartFinishesUnconsumedAndSkipsPending() = runBlocking {
        val store = FakeStore(mutableListOf(Paid("a", "e1", false), Paid("b", "e2", true), Paid("c", null, false)))
        val sent = mutableListOf<String>()
        val ps = PaidSheets(store, FakeLedger(), permanent) { e, _ -> sent += e; Result.success(Unit) }
        assertEquals(listOf(PaidSheets.Outcome.DONE, PaidSheets.Outcome.PENDING, PaidSheets.Outcome.NO_ENTRY), ps.restore().map { it.second })
        assertTrue(ps.online)
        assertEquals(listOf("e1"), sent)
        assertEquals(listOf("a"), store.consumed)   // the unknown-entry one stays unconsumed (Play refunds it)
    }

    @Test fun noDoubleSheetForOnePurchase() = runBlocking {
        val store = FakeStore(); val led = FakeLedger(); var sent = 0
        val gate = CompletableDeferred<Unit>()
        val ps = PaidSheets(store, led, permanent) { _, _ -> sent++; gate.await(); Result.success(Unit) }
        val p = Paid("tok", "e1", false)
        val first = async { ps.handle(p) }
        yield()   // the first send is in flight
        assertEquals(PaidSheets.Outcome.BUSY, ps.handle(p))   // listener + restore racing on the same token
        gate.complete(Unit)
        assertEquals(PaidSheets.Outcome.DONE, first.await())
        // drawn but the consume did not stick (crash): the next start only consumes it
        assertEquals(PaidSheets.Outcome.DONE, ps.handle(p))
        assertEquals(1, sent)
        assertEquals(listOf("tok", "tok"), store.consumed)
    }
}
