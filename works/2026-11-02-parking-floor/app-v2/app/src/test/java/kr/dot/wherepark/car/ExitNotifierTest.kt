package kr.dot.wherepark.car

import android.content.Context
import kr.dot.wherepark.core.ParkState
import kr.dot.wherepark.data.CarLinkStore
import kr.dot.wherepark.data.CarStore
import kr.dot.wherepark.data.FakeNet
import kr.dot.wherepark.data.Kit
import kr.dot.wherepark.data.Op
import kr.dot.wherepark.data.ParkStore
import kr.dot.wherepark.data.SyncQueue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExitNotifierTest {
    private lateinit var c: Context
    private var t = 1_000_000L
    private val posted = mutableListOf<ExitNotice>()
    private val cancelled = mutableListOf<String>()

    @Before fun setUp() {
        c = Kit.reset(FakeNet(), mutableListOf())
        CarStore.upsert(c, Kit.car("a"))
        CarLinkStore.set(c, "a", "AA:AA")
        posted.clear(); cancelled.clear(); t = 1_000_000L
        ExitNotifier.now = { t }
        ExitNotifier.post = { _, n -> posted += n }
        ExitNotifier.cancel = { _, id -> cancelled += id }
    }

    private fun min(m: Int) { t += m * 60_000L }

    @Test fun throttlesToOncePer30Minutes() {
        ExitNotifier.onDisappeared(c, "AA:AA")
        min(10); ExitNotifier.onDisappeared(c, "AA:AA")
        assertEquals(1, posted.size)
        assertEquals("차 a에서 내렸어요", posted[0].title)
        min(21); ExitNotifier.onDisappeared(c, "AA:AA")
        assertEquals(2, posted.size)
    }

    @Test fun disabledCarGetsNoNotice() {
        ExitNotifier.setEnabled(c, "a", false)
        ExitNotifier.onDisappeared(c, "AA:AA")
        assertTrue(posted.isEmpty())
    }

    @Test fun reappearWithinTwoMinutesCancelsAndKeepsStateAndThrottleFree() {
        ParkStore.save(c, Kit.park("a", 1))
        ExitNotifier.onDisappeared(c, "AA:AA")
        min(1); ExitNotifier.onAppeared(c, "AA:AA")
        assertEquals(listOf("a"), cancelled)
        assertEquals(ParkState.PARKED, ParkStore.latest(c, "a")!!.state)
        assertTrue(SyncQueue.ops(c).isEmpty())
        min(1); ExitNotifier.onDisappeared(c, "AA:AA")
        assertEquals(2, posted.size)
    }

    @Test fun threeNotParkedAddsTurnOffAction() {
        repeat(3) { ExitNotifier.notParked(c, "a") }
        ExitNotifier.onDisappeared(c, "AA:AA")
        assertEquals(listOf("말하기", "층 고르기", "이 차 알림 끄기"), posted[0].actions)
        ExitNotifier.turnOff(c, "a")
        assertFalse(ExitNotifier.enabled(c, "a"))
    }

    @Test fun freshParkedRecordSuppressesTheNotice() {
        ParkStore.save(c, Kit.park("a", t - 5 * 60_000L))
        ExitNotifier.onDisappeared(c, "AA:AA")
        assertTrue(posted.isEmpty())
        // a record older than 10 minutes still asks
        ParkStore.save(c, Kit.park("a", t, t - 11 * 60_000L))
        min(1); ExitNotifier.onDisappeared(c, "AA:AA")
        assertEquals(1, posted.size)
    }

    @Test fun drivingAgainResetsTheThirtyMinuteSpacing() {
        ParkStore.save(c, Kit.park("a", 1))
        ExitNotifier.onDisappeared(c, "AA:AA")
        min(5); ExitNotifier.onAppeared(c, "AA:AA")   // shows driving
        min(5); ExitNotifier.onDisappeared(c, "AA:AA")
        assertEquals(2, posted.size)
    }

    @Test fun newRecordResetsTheThirtyMinuteSpacing() {
        ExitNotifier.onDisappeared(c, "AA:AA")
        ParkStore.save(c, Kit.park("a", 2))
        min(1); ExitNotifier.onDisappeared(c, "AA:AA")
        assertEquals(2, posted.size)
    }

    @Test fun twoNotParkedStaysThreeActions() {
        repeat(2) { ExitNotifier.notParked(c, "a") }
        ExitNotifier.onDisappeared(c, "AA:AA")
        assertEquals(3, posted[0].actions.size)
    }

    @Test fun newParkResetsNotParkedCount() {
        repeat(3) { ExitNotifier.notParked(c, "a") }
        ParkStore.save(c, Kit.park("a", 5))
        ExitNotifier.onDisappeared(c, "AA:AA")
        assertEquals(3, posted[0].actions.size)
    }

    @Test fun appearAfterTwoMinutesSetsDrivingAndQueuesState() {
        ParkStore.save(c, Kit.park("a", 1))
        ExitNotifier.onDisappeared(c, "AA:AA")
        min(5); ExitNotifier.onAppeared(c, "AA:AA")
        val p = ParkStore.latest(c, "a")!!
        assertEquals(ParkState.DRIVING, p.state)
        assertEquals("나", p.drivingBy)
        assertEquals(listOf<Op>(Op.State("a", ParkState.DRIVING, 1, null, 1)), SyncQueue.ops(c))
    }

    private fun leftAt(): Long? = ParkStore.latest(c, "a")?.takeIf { it.state == ParkState.LEFT }?.leftAt

    @Test fun leftAtOnlyAfterThisPhoneSawTheCarGoAfterDriving() {
        ParkStore.save(c, Kit.park("a", 1))
        ExitNotifier.onDisappeared(c, "AA:AA")
        min(5); ExitNotifier.onAppeared(c, "AA:AA")
        assertEquals(null, leftAt())
        min(10); ExitNotifier.onDisappeared(c, "AA:AA")
        assertEquals(t, leftAt())
        min(5); ExitNotifier.onAppeared(c, "AA:AA")
        assertEquals(null, leftAt())
        min(10); ExitNotifier.onDisappeared(c, "AA:AA")
        assertEquals(t, leftAt())
        ParkStore.save(c, Kit.park("a", 2, atMs = t + 60_000))
        assertEquals(null, leftAt())
    }

    @Test fun leavingAfterMyDriveMarksLeftAndQueuesIt() {
        ParkStore.save(c, Kit.park("a", 1))
        ExitNotifier.onDisappeared(c, "AA:AA")
        min(5); ExitNotifier.onAppeared(c, "AA:AA")
        min(10); ExitNotifier.onDisappeared(c, "AA:AA")
        val p = ParkStore.latest(c, "a")!!
        assertEquals(ParkState.LEFT, p.state); assertEquals(t, p.leftAt)
        assertTrue(SyncQueue.ops(c).any { it is Op.State && it.state == ParkState.LEFT && it.parkId == 1L && it.atMs == t })
        min(1); ExitNotifier.onAppeared(c, "AA:AA")  // a flicker brings the drive back
        assertEquals(ParkState.DRIVING, ParkStore.latest(c, "a")!!.state)
    }

    @Test fun drivingFromAnotherPhoneStaysDriving() {
        ParkStore.save(c, Kit.park("a", 1, state = ParkState.DRIVING))
        ExitNotifier.onDisappeared(c, "AA:AA")
        assertEquals(null, leftAt())
    }

    @Test fun staleLocalDriveDoesNotLeakIntoAnotherPhonesDrive() {
        ParkStore.save(c, Kit.park("a", 1))
        ExitNotifier.onDisappeared(c, "AA:AA")
        min(5); ExitNotifier.onAppeared(c, "AA:AA")
        min(10); ExitNotifier.onDisappeared(c, "AA:AA")
        min(5); ParkStore.save(c, Kit.park("a", 2, atMs = t))
        min(5); ParkStore.save(c, Kit.park("a", 2, atMs = t, state = ParkState.DRIVING))
        assertEquals(null, leftAt())
    }

    @Test fun disappearRequestsWidgetRefresh() {
        var n = 0
        val old = kr.dot.wherepark.data.WidgetRefresh.hook
        kr.dot.wherepark.data.WidgetRefresh.hook = { n++ }
        try { ExitNotifier.onDisappeared(c, "AA:AA") } finally { kr.dot.wherepark.data.WidgetRefresh.hook = old }
        assertEquals(1, n)
    }

    /** Review round 2: a phone that connects while the park already says DRIVING (unrecorded earlier drive, or a push that
     *  beat the connect) is in the car now, so its own leaving shows "내림" (a passenger phone may too — accepted). */
    @Test fun connectWhileAlreadyDrivingStillCountsLeft() {
        ParkStore.save(c, Kit.park("a", 1, state = ParkState.DRIVING))  // another phone set DRIVING
        min(5); ExitNotifier.onAppeared(c, "AA:AA")
        min(10); ExitNotifier.onDisappeared(c, "AA:AA")
        assertEquals(t, leftAt())
    }

    @Test fun reconnectRefreshesTheWidget() {
        ParkStore.save(c, Kit.park("a", 1, state = ParkState.DRIVING))
        ExitNotifier.onDisappeared(c, "AA:AA")
        var n = 0
        val old = kr.dot.wherepark.data.WidgetRefresh.hook
        kr.dot.wherepark.data.WidgetRefresh.hook = { n++ }
        try { min(1); ExitNotifier.onAppeared(c, "AA:AA") } finally { kr.dot.wherepark.data.WidgetRefresh.hook = old }
        assertEquals(1, n)
    }

    @Test fun yesterdaysDrivingAtDoesNotMatchTodaysFamilyDrive() {
        ParkStore.save(c, Kit.park("a", 1, atMs = t))
        min(5); ExitNotifier.markDriving(c, "a")
        min(60 * 24); ParkStore.save(c, Kit.park("a", 2, atMs = t))
        min(10); ParkStore.save(c, Kit.park("a", 2, atMs = t - 10 * 60_000L, state = ParkState.DRIVING))
        min(5); ExitNotifier.onDisappeared(c, "AA:AA")
        assertEquals(null, leftAt())
    }

    @Test fun unknownAddressIgnored() {
        ExitNotifier.onDisappeared(c, "ZZ:ZZ")
        assertTrue(posted.isEmpty())
    }

    @Test fun testNoticeIgnoresToggleAndThrottle() {
        ExitNotifier.setEnabled(c, "a", false)
        ExitNotifier.testNotice(c, "a")
        assertEquals(1, posted.size)
    }

    @Test fun unlinkKeepsOtherCarsAssociations() {
        CarLinkStore.set(c, "b", "BB:BB")
        val gone = mutableListOf<Int>()
        val stopped = mutableListOf<String>()
        val cdm = object : Cdm {
            override fun associations() = listOf(1 to "AA:AA", 2 to "BB:BB")
            override fun disassociate(id: Int) { gone += id }
            override fun stopObserving(address: String) { stopped += address }
        }
        CarLink.unlink(c, "a", cdm)
        assertEquals(listOf(1), gone)
        assertEquals(listOf("AA:AA"), stopped)
        assertEquals(null, CarLinkStore.address(c, "a"))
        assertEquals("BB:BB", CarLinkStore.address(c, "b"))
    }

    private class FakeCdm(val assoc: List<Pair<Int, String?>>) : Cdm {
        val gone = mutableListOf<Int>()
        override fun associations() = assoc
        override fun disassociate(id: Int) { gone += id }
        override fun stopObserving(address: String) {}
    }

    @Test fun unlinkClearsExitStateAndSetting() {
        ExitNotifier.onDisappeared(c, "AA:AA")
        ExitNotifier.setEnabled(c, "a", false)
        CarLink.unlink(c, "a", FakeCdm(listOf(1 to "AA:AA")))
        assertTrue(ExitNotifier.enabled(c, "a"))
        assertFalse(kr.dot.wherepark.data.Prefs.obj(c, "wp_exit").has("a"))
    }

    @Test fun unlinkWithoutAssociationIsSafe() {
        CarLink.unlink(c, "a", FakeCdm(emptyList()))
        assertEquals(null, CarLinkStore.address(c, "a"))
    }

    @Test fun removingCarUnlinksIt() {
        CarStore.remove(c, "a")
        assertEquals(null, CarLinkStore.address(c, "a"))
    }

    @Test fun serverRemovalUnlinksIt() {
        CarStore.replaceFromServer(c, emptyList())
        assertEquals(null, CarLinkStore.address(c, "a"))
    }

    @Test fun reappearWithoutGoneRecordNeedsOldPark() {
        ParkStore.save(c, Kit.park("a", 1, atMs = t - 60_000))
        ExitNotifier.onAppeared(c, "AA:AA")
        assertEquals(ParkState.PARKED, ParkStore.latest(c, "a")!!.state)
        ParkStore.save(c, Kit.park("a", 2, atMs = t - 3 * 60_000))
        ExitNotifier.onAppeared(c, "AA:AA")
        assertEquals(ParkState.DRIVING, ParkStore.latest(c, "a")!!.state)
    }

    // r61: [가져갔어요] by mistake
    @Test fun takingADriveBackParksTheSameRecordEverywhere() {
        val p = Kit.park("a", 1); ParkStore.save(c, p)
        ExitNotifier.took(c, p)
        assertEquals(ParkState.DRIVING, ParkStore.latest(c, "a")!!.state)
        ExitNotifier.untook(c, "a")
        val now = ParkStore.latest(c, "a")!!
        assertEquals(p, now)
        val op = SyncQueue.ops(c).filterIsInstance<Op.State>().single()
        assertEquals(ParkState.PARKED, op.state); assertEquals(1L, op.parkId)
        ExitNotifier.onDisappeared(c, "AA:AA")                      // a later Bluetooth drop must not turn it into "내림"
        assertEquals(ParkState.PARKED, ParkStore.latest(c, "a")!!.state)
        ExitNotifier.untook(c, "a")                                 // not driving: nothing to take back
        assertEquals(1, SyncQueue.ops(c).size)
    }

    // r61 A1: sat in the car for a moment, never moved it: [B2 C 37 그대로 있어요]
    @Test fun aLeftCarThatNeverMovedStandsOnTheSameRecordAndTheQuestionIsAnswered() {
        val p = Kit.park("a", 1, atMs = t - 600_000); ParkStore.save(c, p)
        ExitNotifier.onAppeared(c, "AA:AA"); min(5); ExitNotifier.onDisappeared(c, "AA:AA")
        assertEquals(ParkState.LEFT, ParkStore.latest(c, "a")!!.state)
        cancelled.clear()
        ExitNotifier.untook(c, "a")
        assertEquals(p, ParkStore.latest(c, "a"))                   // same id, spot and time; no "내림" time left on it
        val op = SyncQueue.ops(c).filterIsInstance<Op.State>().single()
        assertEquals(ParkState.PARKED, op.state); assertEquals(1L, op.parkId); assertNull(op.atMs)
        assertEquals(listOf("a"), cancelled)
    }

    // 12-29 review: driving off right after that button was read as a Bluetooth flicker, and the family saw the old spot all the way
    @Test fun drivingOffRightAfterTheButtonIsADrive() {
        ParkStore.save(c, Kit.park("a", 1, atMs = t - 600_000))
        ExitNotifier.onAppeared(c, "AA:AA"); min(5); ExitNotifier.onDisappeared(c, "AA:AA")
        ExitNotifier.untook(c, "a"); min(1)
        ExitNotifier.onAppeared(c, "AA:AA")
        assertEquals(ParkState.DRIVING, ParkStore.latest(c, "a")!!.state)
    }
}
