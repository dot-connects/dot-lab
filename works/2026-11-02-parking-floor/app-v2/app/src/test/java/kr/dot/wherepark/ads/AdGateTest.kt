package kr.dot.wherepark.ads

import android.app.Activity
import android.content.Context
import kr.dot.wherepark.data.FakeNet
import kr.dot.wherepark.data.Kit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** r61 W3: what happens around one rewarded ad. The loader and the ad are fakes. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AdGateTest {
    private lateinit var ctx: Context
    private lateinit var act: Activity
    private val said = mutableListOf<String>()
    private var done = 0
    private var cancelled = 0
    private var visible = true
    private var loads = 0
    private lateinit var answer: (Ad?) -> Unit

    private class FakeAd : Ad {
        var shown = 0
        lateinit var earned: () -> Unit
        lateinit var closed: () -> Unit
        lateinit var failed: () -> Unit
        override fun show(act: Activity, earned: () -> Unit, closed: () -> Unit, failed: () -> Unit) {
            shown++; this.earned = earned; this.closed = closed; this.failed = failed
        }
    }

    @Before fun setUp() {
        ctx = Kit.reset(FakeNet(), mutableListOf())
        act = Robolectric.buildActivity(Activity::class.java).get()
    }

    private fun gate() = AdGate({ _, a -> loads++; answer = a }, { visible }).also { it.say = { s -> said += s } }
    private fun car() = AdAsk.car2 { done++ }
    private fun invite() = AdAsk.invite("g1", cancel = { cancelled++ }) { done++ }
    private fun AdGate.open(a: AdAsk) { request(ctx, a); if (ask != null) start(act) }

    @Test fun watchedToTheEndOpens() {
        val g = gate(); g.open(car())
        assertTrue(g.busy); assertEquals(0, done)
        val ad = FakeAd(); answer(ad)
        ad.earned(); ad.closed()
        assertEquals(1, done); assertNull(g.ask); assertFalse(g.busy)
    }

    @Test fun closedEarlyDoesNotOpen() {
        val g = gate(); g.open(invite())
        FakeAd().let { answer(it); it.closed() }
        assertEquals(0, done); assertNull(g.ask); assertEquals(1, cancelled); assertEquals(1, said.size)
    }

    @Test fun noAdOpensCarInviteAndGroup() {
        listOf(car(), invite(), AdAsk.group { done++ }).forEach { a -> gate().open(a); answer(null) }
        assertEquals(3, done); assertEquals(0, cancelled)
        assertEquals(List(3) { AdGate.PASSED }, said)
    }

    @Test fun anAdThatCannotBeShownOpensToo() {
        val g = gate(); g.open(car())
        FakeAd().let { answer(it); it.failed() }
        assertEquals(1, done); assertNull(g.ask)
    }

    @Test fun noAdKeepsACarShapeLockedAndOffersAgain() {
        val g = gate(); g.open(AdAsk.shape(kr.dot.wherepark.core.Look(0, 0), "럭셔리") { done++ })
        answer(null)
        assertEquals(0, done); assertNotNull(g.ask); assertTrue(g.none); assertFalse(g.busy)
        g.start(act)
        assertEquals(2, loads); assertTrue(g.busy); assertFalse(g.none)
    }

    @Test fun cancelWhileLoadingClosesAndALateAdNeverShows() {
        val g = gate(); g.open(invite())
        g.cancel()
        assertNull(g.ask); assertFalse(g.busy); assertEquals(1, cancelled)
        val late = FakeAd(); answer(late)
        assertEquals(0, late.shown); assertEquals(0, done)
        g.open(car()); val old = answer; g.cancel(); old(null)     // a late failure must not open it either
        assertEquals(0, done)
    }

    @Test fun anAdIsNotShownOverAnotherScreen() {
        val g = gate(); g.open(car())
        visible = false
        val ad = FakeAd(); answer(ad)
        assertEquals(0, ad.shown); assertFalse(g.busy); assertNotNull(g.ask); assertEquals(0, done)
    }

    @Test fun waitingTooLongCountsAsNoAd() {
        val g = gate(); g.open(car())
        g.giveUp()
        assertEquals(1, done)
        val late = FakeAd(); answer(late)
        assertEquals(0, late.shown); assertEquals(1, done)
    }

    // r61 review: the 20 s are for loading. A 30 s ad must not be given up on while it plays.
    @Test fun theWaitStopsOnceTheAdIsOnScreen() {
        val shape = AdAsk.shape(kr.dot.wherepark.core.Look(0, 0), "럭셔리") { done++ }
        listOf(car(), shape).forEach { a ->
            done = 0; said.clear()
            val g = gate(); g.open(a)
            val ad = FakeAd(); answer(ad)
            g.giveUp()
            assertEquals(0, done); assertTrue(g.busy); assertFalse(g.none)
            ad.earned(); ad.closed()
            assertEquals(1, done); assertNull(g.ask); assertTrue(said.isEmpty())
        }
    }

    @Test fun theNextLoadIsTimedAgain() {
        val g = gate(); g.open(AdAsk.shape(kr.dot.wherepark.core.Look(0, 0), "럭셔리") { done++ })
        FakeAd().let { answer(it); it.failed() }
        assertTrue(g.none)
        g.start(act); g.giveUp()
        assertTrue(g.none); assertFalse(g.busy); assertEquals(0, done)
    }

    @Test fun tryAgainUsesAnAdAlreadyWatched() {
        val a = AdAsk.shape(kr.dot.wherepark.core.Look(0, 0), "럭셔리") { done++ }
        val g = gate(); g.open(a); answer(null)
        AdTicket.add(ctx, a.key)
        g.start(act)
        assertEquals(1, loads); assertEquals(1, done); assertNull(g.ask)
    }

    @Test fun aWatchedAdStaysPaidUntilTheJobIsDone() {
        val g = gate(); g.open(invite())
        FakeAd().let { answer(it); it.earned(); it.closed() }       // ad seen, then making the invite fails offline
        assertEquals(1, done)
        val again = gate(); again.request(ctx, invite())
        assertNull(again.ask); assertEquals(2, done); assertEquals(1, loads)
        gate().let { it.request(ctx, car()); assertNotNull(it.ask) }  // paid for this job only
        gate().let { it.request(ctx, AdAsk.invite("g2", {}) {}); assertNotNull(it.ask) }
        AdTicket.use(ctx, AdAsk.inviteKey("g1"))                      // the invite was made
        gate().let { it.request(ctx, invite()); assertNotNull(it.ask) }
    }

    @Test fun rewardSurvivesTheAppDyingBeforeTheAdCloses() {
        val g = gate(); g.open(car())
        FakeAd().let { answer(it); it.earned() }
        assertEquals(0, done)
        gate().request(ctx, car())
        assertEquals(1, done)
    }
}
