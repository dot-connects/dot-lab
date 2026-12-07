package kr.dot.wherepark.ui

import androidx.test.core.app.ApplicationProvider
import kr.dot.wherepark.core.Car
import kr.dot.wherepark.core.Look
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Family members may draw someone else's car their own way, on their phone only; the owner's look is the default. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LookOverrideTest {
    private val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val owners = Look(3, 1)
    private val car = Car("c_00000001", "흰 차", owners.id, null, 0, ownerId = "d_owner")

    @Test fun ownersLookUntilThisPhonePicksAnother() {
        assertEquals(owners, CarArt.lookOf(ctx, car))
        AppPrefs.setLookOverride(ctx, car.id, Look(7, 2).id)
        assertEquals(Look(7, 2), CarArt.lookOf(ctx, car))
        // the owner changing their look later does not undo this phone's pick
        assertEquals(Look(7, 2), CarArt.lookOf(ctx, car.copy(color = Look(1, 0).id)))
        AppPrefs.setLookOverride(ctx, car.id, null)
        assertEquals(Look(1, 0), CarArt.lookOf(ctx, car.copy(color = Look(1, 0).id)))
    }
}
