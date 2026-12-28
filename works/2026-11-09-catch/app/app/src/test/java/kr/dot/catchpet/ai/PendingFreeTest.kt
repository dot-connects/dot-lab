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

    @Test fun onlyAFinalAnswerEndsIt() {
        for (f in listOf(AiClient.Fail("free", 429), AiClient.Fail("all", 429), AiClient.Fail("refused", 422), AiClient.Fail("model", 502),
            AiClient.Fail("month", 503), AiClient.Fail("integrity", 403), AiClient.Fail("bad request", 400), AiClient.Fail("too big", 413), AiClient.Fail("noentry", 0)))
            assertFalse(f.message, PendingFree.keeps(f))
        for (f in listOf(AiClient.Fail("net", 0), AiClient.Fail("noproof", 0), AiClient.Fail("busy", 409), AiClient.Fail("busy", 503), AiClient.Fail("slow down", 429),
            AiClient.Fail("later", 429), AiClient.Fail("off", 503), AiClient.Fail("http", 524), AiClient.Fail("http", 403), java.io.IOException("disk full")))
            assertTrue(f.message, PendingFree.keeps(f))
    }

    // the Worker holds the free one for this request until it is answered, so the phone never forgets it by itself
    @Test fun rememberedAcrossARestartUntilRemoved() {
        PendingFree.add(ctx, "e1-abcde"); PendingFree.add(ctx, "e2-abcde"); PendingFree.add(ctx, "e1-abcde")
        assertEquals(setOf("e1-abcde", "e2-abcde"), PendingFree.list(ctx))
        PendingFree.remove(ctx, "e1-abcde")
        assertEquals(setOf("e2-abcde"), PendingFree.list(ctx))
    }

    // free and paid wait alike: still being drawn, the server busy, too many calls a minute
    @Test fun waitsWhileThePicturesAreStillComing() = kotlinx.coroutines.runBlocking {
        for (f in listOf(AiClient.Fail("busy", 409), AiClient.Fail("busy", 503), AiClient.Fail("slow down", 429))) {
            var sent = 0
            val r = untilAnswered(gapMs = 0) { if (++sent < 4) Result.failure(f) else Result.success("ok") }
            assertEquals("ok", r.getOrNull()); assertEquals(4, sent)
        }
        for (f in listOf(AiClient.Fail("later", 429), AiClient.Fail("net", 0), AiClient.Fail("model", 502), AiClient.Fail("all", 429))) {
            var sent = 0
            assertTrue(untilAnswered<String>(gapMs = 0) { sent++; Result.failure(f) }.isFailure); assertEquals(f.message, 1, sent)
        }
        var sent = 0
        untilAnswered<String>(gapMs = 0) { sent++; Result.failure(AiClient.Fail("busy", 409)) }
        assertEquals("it gives up after 10 minutes", 21, sent)
    }
}
