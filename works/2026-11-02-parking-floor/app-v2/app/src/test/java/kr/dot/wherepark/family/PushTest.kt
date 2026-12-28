package kr.dot.wherepark.family

import android.Manifest
import android.content.Context
import kr.dot.wherepark.data.FakeNet
import kr.dot.wherepark.data.Kit
import kr.dot.wherepark.core.ParkState
import kr.dot.wherepark.data.Api
import kr.dot.wherepark.data.GroupStore
import kr.dot.wherepark.data.Kit.car
import kr.dot.wherepark.data.Op
import kr.dot.wherepark.data.Prefs
import kr.dot.wherepark.data.SyncQueue
import kr.dot.wherepark.data.Kit.park
import kr.dot.wherepark.data.ParkStore
import kr.dot.wherepark.data.Wire
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PushTest {
    private lateinit var ctx: Context
    private lateinit var net: FakeNet
    private val posted = mutableListOf<Notice>()
    private val withdrawn = mutableListOf<Int>()

    @Before fun setUp() {
        net = FakeNet(); ctx = Kit.reset(net, mutableListOf())
        posted.clear(); withdrawn.clear()
        Push.post = { _, n -> posted += n }
        Push.withdraw = { _, id -> withdrawn += id }
    }

    private fun serverState(parkId: Long, memberNames: List<String> = listOf("나"), byOther: Boolean = false, memo: String? = null): String = JSONObject()
        .put("me", JSONObject().put("id", "m1").put("name", "나"))
        .put("groups", JSONArray().put(JSONObject().put("id", "g1").put("name", "우리").put("owner", true)
            .put("members", JSONArray(memberNames.mapIndexed { i, n -> JSONObject().put("id", "m${i + 1}").put("name", n).put("me", i == 0).put("owner", i == 0).put("lastSeen", JSONObject.NULL) }))))
        .put("cars", JSONArray().put(Wire.carJson(car("a").copy(ownerId = "m2", ownerName = "아빠", groups = listOf("g1")), 0)))
        .put("parks", JSONObject().put("a", JSONObject(Kit.serverPark(park("a", parkId).let { it.copy(spot = it.spot.copy(memo = memo)) }, "아빠")).put("byOther", byOther))).toString()

    private fun serve(body: String) { net.handler = { m, p, _, _ -> if (m == "GET" && p == "/v3/state") 200 to body else 200 to "{}" } }

    @Test fun tokenPutIsRepeatedAfter24Hours() {
        assertTrue(Push.skipPut("t|a", "t|a", 1_000L, 1_000L + Push.RESEND_MS - 1))
        assertFalse(Push.skipPut("t|a", "t|a", 1_000L, 1_000L + Push.RESEND_MS))
        assertFalse(Push.skipPut("t|a", "t2|a", 1_000L, 2_000L))
    }

    @Test fun parkMessageMergesAndNotifiesWhenEnabled() {
        serve(serverState(100, memo = "엘리베이터 옆"))
        Push.pullAndNotify(ctx)
        assertEquals(100L, ParkStore.latest(ctx, "a")?.id)  // merged
        assertEquals(1, posted.size)
        assertEquals(Push.CH_PARK, posted[0].channel)
        assertEquals("B2 C 37 · 차 a", posted[0].title)          // the spot first: what a big font cuts off is the car
        assertEquals("아빠가 댔어요 · 엘리베이터 옆", posted[0].text)
        assertFalse(posted[0].silent)
    }

    @Test fun josaFollowsTheLastSyllable() {
        assertEquals("남편이 가져갔어요", Push.whoText(false, "남편", "가져갔어요"))     // final consonant: 이
        assertEquals("엄마가 가져갔어요", Push.whoText(false, "엄마", "가져갔어요"))     // vowel: 가
        assertEquals("다른 그룹에서 댔어요", Push.whoText(true, "", "댔어요"))
    }

    @Test fun parkMessageSilentWhenDisabled() {
        Push.setEnabled(ctx, "park:a", false)
        serve(serverState(100))
        Push.pullAndNotify(ctx)
        assertNotNull(ParkStore.latest(ctx, "a"))  // still merged
        assertTrue(posted.isEmpty())
    }

    @Test fun repeatOfSameParkIsNotNotifiedTwice() {
        serve(serverState(100))
        Push.pullAndNotify(ctx)
        Push.pullAndNotify(ctx)
        assertEquals(1, posted.size)
    }

    @Test fun membersMessageNotifiesNewMemberOnly() {
        serve(serverState(100, listOf("나", "민지")))
        Push.pullAndNotify(ctx)
        assertEquals(listOf("민지가 '우리' 그룹에 들어왔어요"), posted.filter { it.channel == Push.CH_JOIN }.map { it.text })
    }

    @Test fun firstPullWithNoKnownMembersDoesNotNotify() {
        net.handler = { m, p, _, _ -> if (m == "GET" && p == "/v3/state") 200 to serverState(100, listOf("나", "민지")) else 200 to "{}" }
        Prefs.sp(ctx).edit().clear().commit()  // nothing known locally yet, but still joined below
        GroupStore.save(ctx, "m1", "s1", null, emptyList())
        Push.pullAndNotify(ctx)
        assertTrue(posted.none { it.channel == Push.CH_JOIN })
    }


    @Test fun driveNotifiesByDefaultAndStaysSilentWhenOff() {
        val driving = JSONObject(serverState(100))
        driving.getJSONObject("parks").put("a", JSONObject(Kit.serverPark(park("a", 100, state = ParkState.DRIVING), "아빠")).put("drivingBy", "아빠"))
        Push.setEnabled(ctx, "drive:a", false)
        serve(driving.toString())
        Push.pullAndNotify(ctx)
        assertTrue(posted.isEmpty())
        Push.setEnabled(ctx, "drive:a", true)
        ParkStore.clearCar(ctx, "a")  // the first pull already stored it; a new drive must look new
        Push.pullAndNotify(ctx)
        assertEquals(listOf(Triple(Push.CH_DRIVE, "나갔어요 · 차 a", "아빠가 가져갔어요")), posted.map { Triple(it.channel, it.title, it.text) })
    }

    @Test fun everyAlarmDefaultsOn() {
        assertTrue(Push.enabled(ctx, "drive:a") && Push.enabled(ctx, "park:a") && Push.enabled(ctx, "exit:a") && Push.enabled(ctx, "join"))
    }

    @Test fun maskedParkAndDriveSayOtherGroup() {
        serve(serverState(100, byOther = true))
        Push.pullAndNotify(ctx)
        assertEquals(1, posted.size)
        assertEquals("B2 C 37 · 차 a", posted[0].title); assertEquals("다른 그룹에서 댔어요", posted[0].text)
        posted.clear()
        val driving = JSONObject(serverState(101))
        driving.getJSONObject("parks").put("a", JSONObject(Kit.serverPark(park("a", 101, state = ParkState.DRIVING), "아빠")).put("drivingOther", true))
        serve(driving.toString())
        Push.pullAndNotify(ctx)
        assertEquals(listOf("나갔어요 · 차 a" to "다른 그룹에서 가져갔어요"), posted.map { it.title to it.text })
    }

    @Test fun familyParkOfMyOwnCarNotifiesAndAnswersMyExitQuestion() {
        val cancelled = mutableListOf<String>()
        kr.dot.wherepark.car.ExitNotifier.cancel = { _, id -> cancelled += id }
        val st = JSONObject(serverState(100))
        st.getJSONArray("cars").put(0, Wire.carJson(car("a"), 0))  // my car; 아빠 (m2) parked it
        serve(st.toString())
        Push.pullAndNotify(ctx)
        assertEquals(1, posted.size)
        assertEquals("아빠가 댔어요", posted[0].text)
        assertEquals(listOf("a"), cancelled)
        kr.dot.wherepark.car.ExitNotifier.cancel = kr.dot.wherepark.car.ExitNotifier::cancelNotice
    }

    @Test fun whatThisPhoneSavedItselfNeverNotifies() {
        val st = JSONObject(serverState(100))
        st.getJSONArray("cars").put(0, Wire.carJson(car("a"), 0))
        st.getJSONObject("parks").getJSONObject("a").put("byId", "m1").put("by", "나")
        serve(st.toString())
        Push.pullAndNotify(ctx)
        assertTrue(posted.isEmpty())
    }

    // operator 12-05: the widget showed the family's new spot but no notice came — a pull without the notice won the race
    @Test fun anyMergingPullNotifiesOnce() {
        serve(serverState(100))
        kr.dot.wherepark.data.SyncEngine.pull(ctx)
        assertEquals(1, posted.size)
        assertEquals("아빠가 댔어요", posted[0].text)
        Push.pullAndNotify(ctx)  // the push pull that lands after it has nothing new
        assertEquals(1, posted.size)
    }

    @Test fun firstPullAfterJoiningDoesNotNotifyParks() {
        Prefs.sp(ctx).edit().clear().commit()
        GroupStore.save(ctx, "m1", "s1", null, emptyList())
        serve(serverState(100))
        kr.dot.wherepark.data.SyncEngine.pull(ctx)
        assertNotNull(ParkStore.latest(ctx, "a"))
        assertTrue(posted.isEmpty())
    }

    @Test fun discardedMergeDoesNotNotify() {
        net.handler = { m, p, _, _ ->
            if (m == "GET" && p == "/v3/state") { SyncQueue.add(ctx, Op.PutCar(car("z"))); 200 to serverState(100) } else 200 to "{}"
        }
        Push.pullAndNotify(ctx)
        assertTrue(posted.isEmpty())
    }

    @Test fun tokenConfirmedOnlyOn2xxWhileJoined() {
        assertTrue(Api.setFcmToken(ctx, "t"))
        net.handler = { _, _, _, _ -> 500 to null }
        assertFalse(Api.setFcmToken(ctx, "t"))
        Prefs.sp(ctx).edit().clear().commit()
        assertFalse(Api.setFcmToken(ctx, "t"))
    }

    @Test fun realPostSkipsSilentlyWithoutPermission() {
        Push.post = Push::postNotification
        shadowOf(RuntimeEnvironment.getApplication()).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        serve(serverState(100))
        Push.pullAndNotify(ctx)
        assertEquals(0, shadowOf(ctx.getSystemService(android.app.NotificationManager::class.java)).size())
    }

    // r61 W2: a notice already on the family's lock screen follows an undo or a fix. dad = m2, me = m1.

    /** The state with car a's park replaced; null = no park at all. */
    private fun with(p: kr.dot.wherepark.core.Park?, by: String = "아빠", byId: String = "m2"): String = JSONObject(serverState(100)).also { s ->
        s.getJSONObject("parks").put("a", p?.let { JSONObject(Kit.serverPark(it, by)).put("byId", byId) } ?: JSONObject.NULL)
    }.toString()
    private val parkNotice get() = "pa".hashCode()
    private val driveNotice get() = "da".hashCode()
    private fun pull(body: String) { serve(body); Push.pullAndNotify(ctx) }

    @Test fun undoToAnOlderSpotOfSomeoneElseWithdrawsTheNotice() {
        pull(with(park("a", 100))); pull(with(park("a", 200, floor = 3)))
        posted.clear(); withdrawn.clear()
        pull(with(park("a", 100)))                       // dad undid: yesterday's spot is back on the server
        assertTrue(posted.isEmpty()); assertEquals(listOf(parkNotice), withdrawn)
        assertEquals(100L, ParkStore.latest(ctx, "a")!!.id)
    }

    @Test fun undoToMyOwnOlderSpotWithdrawsTheNotice() {
        pull(with(park("a", 100), "나", "m1")); pull(with(park("a", 200)))
        assertEquals(1, posted.size); posted.clear(); withdrawn.clear()
        pull(with(park("a", 100), "나", "m1"))
        assertTrue(posted.isEmpty()); assertEquals(listOf(parkNotice), withdrawn)
    }

    @Test fun undoOfTheOnlySpotWithdrawsTheNotice() {
        pull(with(park("a", 100))); posted.clear(); withdrawn.clear()
        pull(with(null))
        assertTrue(posted.isEmpty()); assertEquals(listOf(parkNotice), withdrawn)
        withdrawn.clear(); pull(with(null))              // nothing known any more: nothing to withdraw
        assertTrue(withdrawn.isEmpty())
    }

    @Test fun aFixChangesTheSameNoticeWithoutASound() {
        pull(with(park("a", 100))); pull(with(park("a", 100, floor = 3)))
        assertEquals(2, posted.size)
        assertEquals(posted[0].id, posted[1].id)
        assertEquals("B3 C 37 · 차 a", posted[1].title); assertTrue(posted[1].silent)
        pull(with(park("a", 100, floor = 3)))
        assertEquals(2, posted.size)
    }

    @Test fun aFixStaysQuietWhenTheAlarmIsOffAndMyOwnSpotIsNotNews() {
        Push.setEnabled(ctx, "park:a", false)
        pull(with(park("a", 100))); pull(with(park("a", 100, floor = 3)))
        Push.setEnabled(ctx, "park:a", true)
        assertTrue(posted.isEmpty())
        pull(with(park("a", 200), "나", "m1"))
        assertTrue(posted.isEmpty())
    }

    @Test fun takingBackADriveWithdrawsTheDriveNoticeAndSaysNothing() {
        val drive = JSONObject(with(park("a", 100, state = ParkState.DRIVING))).also { it.getJSONObject("parks").getJSONObject("a").put("drivingBy", "아빠").put("drivingById", "m2") }.toString()
        pull(with(park("a", 100))); pull(drive)
        posted.clear(); withdrawn.clear()
        pull(with(park("a", 100)))
        assertTrue(posted.isEmpty()); assertEquals(listOf(driveNotice), withdrawn)
    }

    // r61 review: what this phone did itself is newer than what it reads back
    private fun driving(id: Long) = JSONObject(with(park("a", id, state = ParkState.DRIVING))).also {
        it.getJSONObject("parks").getJSONObject("a").put("drivingBy", "아빠").put("drivingById", "m2") }.toString()

    @Test fun anUnsentFixOfSomeoneElsesSpotIsNotAnsweredWithTheOldSpot() {
        pull(with(park("a", 100)))
        val fixed = ParkStore.latest(ctx, "a")!!.let { it.copy(spot = it.spot.copy(floor = kr.dot.wherepark.core.Floor.Under(3))) }
        ParkStore.save(ctx, fixed); SyncQueue.add(ctx, Op.PutPark(fixed))
        posted.clear()
        pull(with(park("a", 100)))
        assertTrue(posted.isEmpty())
        assertEquals(fixed.spot, ParkStore.latest(ctx, "a")!!.spot)
    }

    @Test fun anUnsentFirstSpotAnUndoAndADriveAreSkippedToo() {
        val mine = park("a", 300)
        ParkStore.save(ctx, mine); SyncQueue.add(ctx, Op.PutPark(mine)); withdrawn.clear()
        pull(with(null)); pull(with(park("a", 100)))         // nothing yet, then a spot older than mine
        assertTrue(posted.isEmpty()); assertTrue(withdrawn.isEmpty())
        SyncQueue.dropKey(ctx, "park:a")
        kr.dot.wherepark.car.ExitNotifier.took(ctx, mine)
        pull(with(park("a", 300), "나", "m1"))
        assertTrue(posted.isEmpty())
        assertEquals(ParkState.DRIVING, ParkStore.latest(ctx, "a")!!.state)
    }

    @Test fun aNewerFamilySpotIsNewsEvenWhileMineIsUnsent() {
        pull(with(park("a", 100)))
        val mine = park("a", 200)
        ParkStore.save(ctx, mine); SyncQueue.add(ctx, Op.PutPark(mine)); posted.clear()
        pull(with(park("a", 300, floor = 4)))
        assertEquals(listOf("B4 C 37 · 차 a"), posted.map { it.title })
    }

    @Test fun whatThisPhoneSavesOrUndoesTakesTheOldNoticesDown() {
        pull(with(park("a", 100))); withdrawn.clear()
        ParkStore.save(ctx, park("a", 200))
        assertEquals(setOf(parkNotice, driveNotice), withdrawn.toSet())
        withdrawn.clear(); ParkStore.undo(ctx, "a")
        assertEquals(setOf(parkNotice, driveNotice), withdrawn.toSet())
    }

    @Test fun aDriveTakesTheSpotNoticeDownAndANewSpotTheDriveNotice() {
        Push.setEnabled(ctx, "drive:a", false); Push.setEnabled(ctx, "park:a", false)   // also with the alarms off
        pull(with(park("a", 100))); withdrawn.clear()
        pull(driving(100))
        assertEquals(listOf(parkNotice), withdrawn); withdrawn.clear()
        pull(with(park("a", 200)))
        assertEquals(listOf(driveNotice, parkNotice), withdrawn)
        assertTrue(posted.isEmpty())
    }

    @Test fun someoneFixingMySpotTellsMeQuietly() {
        pull(with(park("a", 100), "나", "m1")); assertTrue(posted.isEmpty())
        pull(with(park("a", 100, floor = 3), "나", "m1"))
        assertEquals(listOf("B3 C 37 · 차 a"), posted.map { it.title }); assertTrue(posted.single().silent)
    }

    @Test fun aLeftCarThatStandsWhereItWasIsNoNews() {
        pull(with(park("a", 100))); pull(with(park("a", 100, state = ParkState.LEFT).copy(leftAt = 150)))
        posted.clear(); withdrawn.clear()
        pull(with(park("a", 100)))
        assertTrue(posted.isEmpty()); assertEquals(listOf(driveNotice), withdrawn)
    }

    @Test fun aNoticeFromBeforeTheSwitchWentOffDoesNotStay() {
        pull(with(park("a", 100))); Push.setEnabled(ctx, "park:a", false)
        posted.clear(); withdrawn.clear()
        pull(with(park("a", 100, floor = 3)))
        assertEquals(listOf(parkNotice), withdrawn)
        withdrawn.clear(); pull(with(park("a", 200)))
        assertTrue(parkNotice in withdrawn); assertTrue(posted.isEmpty())
    }

    // r61 review M2: I saved offline, dad moved the car later, my save reaches the server first and loses
    private val c = "c_0000000a"
    private fun lose(theirs: kr.dot.wherepark.core.Park, by: String = "아빠", byId: String = "m2") {
        val park = JSONObject(Kit.serverPark(theirs, by)).put("byId", byId)
        val state = JSONObject(serverState(100)).put("cars", JSONArray().put(Wire.carJson(car(c).copy(groups = listOf("g1")), 0))).put("parks", JSONObject().put(c, park)).toString()
        net.handler = { m, p, _, _ -> if (m == "GET" && p == "/v3/state") 200 to state else 409 to JSONObject().put("error", "stale").put("park", park).toString() }
    }
    private fun unsent(p: kr.dot.wherepark.core.Park) {
        kr.dot.wherepark.data.CarStore.upsert(ctx, car(c)); ParkStore.save(ctx, p); SyncQueue.add(ctx, Op.PutPark(p)); withdrawn.clear()
    }

    @Test fun losingToANewerFamilySpotTellsMeOnceAndAnswersTheExitQuestion() {
        val cancelled = mutableListOf<String>()
        kr.dot.wherepark.car.ExitNotifier.cancel = { _, id -> cancelled += id }
        try {
            unsent(park(c, 200)); lose(park(c, 300, floor = 4))
            assertTrue(kr.dot.wherepark.data.SyncEngine.run(ctx))        // 409, then its own pull
            Push.pullAndNotify(ctx)
        } finally { kr.dot.wherepark.car.ExitNotifier.cancel = kr.dot.wherepark.car.ExitNotifier::cancelNotice }
        assertEquals(300L, ParkStore.latest(ctx, c)!!.id)
        assertEquals(listOf("B4 C 37 · 차 $c" to "아빠가 댔어요"), posted.map { it.title to it.text }); assertFalse(posted.single().silent)
        assertEquals(listOf(c), cancelled)
    }

    @Test fun toldByAPullFirstTheLostSaveDoesNotRingAgain() {
        unsent(park(c, 200)); lose(park(c, 300, floor = 4))
        Push.pullAndNotify(ctx); Push.pullAndNotify(ctx)
        assertEquals(1, posted.size); assertEquals(200L, ParkStore.latest(ctx, c)!!.id)
        kr.dot.wherepark.data.SyncEngine.run(ctx)
        assertEquals(1, posted.size); assertEquals(300L, ParkStore.latest(ctx, c)!!.id)
        lose(park(c, 400, floor = 5)); Push.pullAndNotify(ctx)            // the next one rings
        assertEquals(2, posted.size)
    }

    @Test fun losingToMyOwnNewerRecordIsNoNews() {
        unsent(park(c, 200)); lose(park(c, 300), "나", "m1")
        kr.dot.wherepark.data.SyncEngine.run(ctx)
        assertEquals(300L, ParkStore.latest(ctx, c)!!.id); assertTrue(posted.isEmpty())
    }

    @Test fun memoOnlySpotIsTheTitle() {
        val p = park("a", 100).let { it.copy(spot = kr.dot.wherepark.core.Spot(null, null, null, null, "정문 앞 길가")) }
        pull(with(p))
        assertEquals("정문 앞 길가 · 차 a", posted[0].title); assertEquals("아빠가 댔어요", posted[0].text)
    }
}
