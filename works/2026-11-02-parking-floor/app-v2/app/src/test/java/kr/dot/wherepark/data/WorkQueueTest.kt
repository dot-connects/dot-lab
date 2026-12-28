package kr.dot.wherepark.data

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequest
import kr.dot.wherepark.family.Push
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** r61: how sending and pulling are queued. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WorkQueueTest {
    private lateinit var ctx: Context
    private val queued = mutableListOf<Triple<String, ExistingWorkPolicy, OneTimeWorkRequest>>()

    @Before fun setUp() {
        ctx = Kit.reset(FakeNet(), mutableListOf())
        Works.enqueue = { _, name, policy, r -> queued += Triple(name, policy, r) }
    }
    @After fun tearDown() { Works.enqueue = Works::real }

    /** Doubling from 30 s keeps a spot back for half an hour after a few failures on a weak signal. */
    @Test fun aFailedSendIsRetriedEvery30SecondsNotDoubling() {
        SyncQueue.kick(ctx)
        val spec = queued.single().third.workSpec
        assertEquals(BackoffPolicy.LINEAR, spec.backoffPolicy); assertEquals(30_000L, spec.backoffDelayDuration)
    }

    @Test fun openingTheAppReplacesAWaitingRetryOnlyWhenSomethingIsUnsent() {
        SyncQueue.flush(ctx)
        assertTrue(queued.isEmpty())
        SyncQueue.add(ctx, Op.PutPark(Kit.park("a", 1)))
        SyncQueue.flush(ctx)
        assertEquals("wp-sync" to ExistingWorkPolicy.REPLACE, queued.single().let { it.first to it.second })
        assertEquals(0L, queued.single().third.workSpec.initialDelay)
    }

    /** With KEEP a push that lands while the previous pull is reading the state is lost for up to 3 hours. */
    @Test fun aSecondPushIsNotSwallowedByThePullOfTheFirst() {
        Push.handle(ctx, mapOf("type" to "park"))
        assertEquals("wp-pushpull" to ExistingWorkPolicy.REPLACE, queued.single().let { it.first to it.second })
    }
}
