package kr.dot.catchpet.ui

import android.app.AppOpsManager
import kr.dot.catchpet.dex.Dex
import kr.dot.catchpet.pet.PetPrefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

/** Back from the usage-access settings: what counts is whether it was really switched on (r61 review F-A1). */
@RunWith(RobolectricTestRunner::class)
class TakeHomeTest {
    private val ctx get() = RuntimeEnvironment.getApplication()

    @Before fun atTheQuestion() {
        PetPrefs.prefs(ctx).edit().clear().commit(); Dex.root(ctx).deleteRecursively()
        // Robolectric allows every app op until told otherwise
        shadowOf(ctx.getSystemService(AppOpsManager::class.java)).setMode(AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), ctx.packageName, AppOpsManager.MODE_IGNORED)
        TakeHome.open(ctx, Dex.add(ctx, "critter", null, "bamtol", "front").id)
        TakeHome.come(ctx)
        assertEquals(TakeHome.Step.HIDE, TakeHome.step)
        TakeHome.asked = true
    }

    @Test fun notSwitchedOnStaysAndSaysSo() {
        TakeHome.returned(ctx, granted = false)
        assertEquals(TakeHome.Step.HIDE, TakeHome.step)
        assertTrue(TakeHome.notYet)
        assertFalse("asked again next time", PetPrefs.prefs(ctx).getBoolean("hide_asked", false))
    }

    @Test fun switchedOnHidesAwayFromHome() {
        TakeHome.returned(ctx, granted = false); TakeHome.asked = true
        TakeHome.returned(ctx, granted = true)
        assertEquals(TakeHome.Step.DONE, TakeHome.step)
        assertTrue(PetPrefs.homeOnly(ctx) && PetPrefs.prefs(ctx).getBoolean("hide_asked", false))
    }

    @Test fun switchedOnByHandAfterNotYetIsAnAnswerToo() {
        TakeHome.returned(ctx, granted = false)
        TakeHome.returned(ctx, granted = true)   // opened the phone's settings without our button
        assertEquals(TakeHome.Step.DONE, TakeHome.step)
        assertFalse(TakeHome.notYet)
        assertTrue(PetPrefs.homeOnly(ctx))
    }

    @Test fun walkingCanStillBeChosenFromTheLastPage() {
        TakeHome.hideAnswered(ctx, homeOnly = false)
        assertEquals(TakeHome.Step.DONE, TakeHome.step)
        TakeHome.walk()
        assertEquals(TakeHome.Step.HIDE, TakeHome.step)
        assertFalse(TakeHome.notYet)
        TakeHome.asked = true; TakeHome.returned(ctx, granted = true)
        assertEquals(TakeHome.Step.DONE, TakeHome.step)
        assertTrue(PetPrefs.homeOnly(ctx))
    }

    @Test fun aResumeWithoutATripToTheSettingsAnswersNothing() {
        TakeHome.asked = false
        TakeHome.returned(ctx, granted = false)
        assertFalse(TakeHome.notYet)
        assertEquals(TakeHome.Step.HIDE, TakeHome.step)
    }
}
