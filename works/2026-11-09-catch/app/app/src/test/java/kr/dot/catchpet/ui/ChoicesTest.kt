package kr.dot.catchpet.ui

import android.Manifest
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import kr.dot.catchpet.dex.Dex
import kr.dot.catchpet.pet.PetPrefs
import kr.dot.catchpet.pet.PetService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** What the operator chose on 12-28 (r61 B1, B4, B5), where a tap changes something kept. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class ChoicesTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val ctx get() = rule.activity.application
    private val prefs get() = ctx.getSharedPreferences("catchpet", Context.MODE_PRIVATE)

    @Before fun clean() { prefs.edit().clear().commit(); Dex.root(ctx).deleteRecursively() }

    @Test fun aTappedLookIsKeptAndThePetOnTheHomeScreenChangesAtOnce() {
        val id = Dex.add(ctx, "cat", ByteArray(8), null, "front", name = "초코").id
        for (s in listOf("fluff", "figure")) Dex.saveSheet(ctx, id, ByteArray(8), "webp", s)
        val app = shadowOf(ctx)
        pickLook(ctx, id, "figure")
        assertEquals("figure", Dex.get(ctx, id)!!.ai.petStyle)
        assertNull("not on the home screen: nothing starts", app.nextStartedService)
        setPet(ctx, id); PetPrefs.setOverlayOn(ctx, true)
        pickLook(ctx, id, "figure")
        assertNull("the same look again", app.nextStartedService)
        pickLook(ctx, id, "fluff")
        assertEquals(PetService::class.java.name, app.nextStartedService.component!!.className)
        assertEquals("fluff", Dex.get(ctx, id)!!.ai.petStyle)
    }

    @Test fun aFurCardSaysHowManyAreMet() {
        val sink = DexSink(ctx)
        val n = Dex.critterIds(ctx).size
        fun met(id: String) = sink.onCaught("critter", null, id, "front", 0)
        assertEquals("털뭉치 1/$n", met("bamtol").fur)
        assertEquals("털뭉치 2/$n", met("monggeul").fur)
        met("bamtol").let { assertFalse(it.grew); assertEquals("털뭉치 2/$n", it.fur) }
        assertNull("a real animal's card stays as it is", sink.onCaught("cat", null, null, "front", 0).fur)
    }

    private val sink = object : CatchSink {
        override fun onCaught(kind: String, png: android.graphics.Bitmap?, critterId: String?, label: String, cap: Int, line: String?) = Caught(true, "몽글")
    }
    private fun open() {
        rule.mainClock.autoAdvance = false   // the catch screen animates forever
        rule.setContent { CatchScreen(sink, NoCritters, 7) {} }
        repeat(3) { rule.mainClock.advanceTimeBy(300) }
    }
    private val asked get() = shadowOf(rule.activity).nextStartedActivity?.action

    @Test fun thePhotoNoticeComesOnceBeforeAndroidsCameraQuestion() {
        open()
        rule.onNodeWithText("사진 한 장을 보내요").assertIsDisplayed()
        assertNull("Android is not asked yet", asked)
        assertFalse(PhotoNotice.seen(ctx))
        rule.onNodeWithText("알겠어요").performClick()
        repeat(3) { rule.mainClock.advanceTimeBy(300) }
        assertTrue(PhotoNotice.seen(ctx))
        assertEquals("android.content.pm.action.REQUEST_PERMISSIONS", asked)
        assertEquals(0, rule.onAllNodesWithText("사진 한 장을 보내요").fetchSemanticsNodes().size)
    }

    @Test fun anInstallThatAlreadyAllowedTheCameraSeesItToo() {
        shadowOf(ctx).grantPermissions(Manifest.permission.CAMERA)
        open()
        rule.onNodeWithText("사진 한 장을 보내요").assertIsDisplayed()
    }

    @Test fun onceToldOnlyAndroidAsks() {
        PhotoNotice.done(ctx)
        open()
        assertEquals(0, rule.onAllNodesWithText("사진 한 장을 보내요").fetchSemanticsNodes().size)
        assertEquals("android.content.pm.action.REQUEST_PERMISSIONS", asked)
    }

    @Test fun withTheCameraOffNothingIsSaid() {
        prefs.edit().putBoolean("camera_off", true).commit()
        open()
        assertEquals(0, rule.onAllNodesWithText("사진 한 장을 보내요").fetchSemanticsNodes().size)
        assertNull(asked)
    }
}
