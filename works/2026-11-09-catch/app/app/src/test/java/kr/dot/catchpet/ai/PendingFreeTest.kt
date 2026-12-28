package kr.dot.catchpet.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** The one free pet: which answers end the request, and which leave it to be asked for again (r61 A3). */
@RunWith(RobolectricTestRunner::class)
class PendingFreeTest {
    private val ctx get() = RuntimeEnvironment.getApplication()

    @Test fun onlyTheWorkersOwnAnswerEndsIt() {
        for (f in listOf(AiClient.Fail("free", 429), AiClient.Fail("all", 429), AiClient.Fail("refused", 422), AiClient.Fail("model", 502),
            AiClient.Fail("month", 503), AiClient.Fail("integrity", 403), AiClient.Fail("bad request", 400), AiClient.Fail("noentry", 0)))
            assertFalse(f.message, PendingFree.keeps(f))
        for (f in listOf(AiClient.Fail("net", 0), AiClient.Fail("noproof", 0), AiClient.Fail("busy", 409), AiClient.Fail("http", 524), java.io.IOException("disk full")))
            assertTrue(f.message, PendingFree.keeps(f))
    }

    @Test fun rememberedAcrossARestartForADay() {
        val now = 1_000_000_000L
        PendingFree.add(ctx, "e1-abcde", now); PendingFree.add(ctx, "e2-abcde", now + 5); PendingFree.add(ctx, "e1-abcde", now + 9)
        assertEquals(setOf("e1-abcde", "e2-abcde"), PendingFree.list(ctx, now + 10).toSet())
        PendingFree.remove(ctx, "e1-abcde")
        assertEquals(listOf("e2-abcde"), PendingFree.list(ctx, now + 10))
        assertTrue("the Worker keeps the pictures a day", PendingFree.list(ctx, now + 25 * 3600_000L).isEmpty())
    }
}
