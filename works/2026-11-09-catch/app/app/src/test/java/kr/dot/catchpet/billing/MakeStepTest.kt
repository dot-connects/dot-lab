package kr.dot.catchpet.billing

import kr.dot.catchpet.billing.MakeStep.BOUGHT
import kr.dot.catchpet.billing.MakeStep.DRAWING
import kr.dot.catchpet.billing.MakeStep.FREE
import kr.dot.catchpet.billing.MakeStep.MAKING
import kr.dot.catchpet.billing.MakeStep.PAY
import kr.dot.catchpet.billing.MakeStep.PREVIEW
import org.junit.Assert.assertEquals
import org.junit.Test

/** When a player reaches the free or the paid button (r61 A2). */
class MakeStepTest {
    private fun step(making: Boolean = false, bought: Boolean = false, drawing: Boolean = false, held: Boolean = false, previews: Int = 0,
        previewLeft: Int = 10, previewShut: Boolean = false, freeLeft: Int = 1, freeShut: Boolean = false) =
        makeStep(making, bought, drawing, held, previews, previewLeft, previewShut, freeLeft, freeShut)

    @Test fun previewFirstThenTheFreeOneThenThePrice() {
        assertEquals(PREVIEW, step())
        assertEquals(PREVIEW, step(previewLeft = -1, freeLeft = -1))   // not heard from the Worker yet
        assertEquals(FREE, step(previews = 2))
        assertEquals(PAY, step(previews = 2, freeLeft = 0))
        assertEquals(FREE, step(previews = 2, freeLeft = -1))
    }

    // the 6th pet: no previews left used to end in a dead button
    @Test fun withoutPreviewsThePetCanStillBeMade() {
        assertEquals(PAY, step(previewLeft = 0, freeLeft = 0))
        assertEquals(FREE, step(previewLeft = 0))
        assertEquals(PAY, step(previewShut = true, freeLeft = 0))
        assertEquals(PAY, step(previewShut = true, freeShut = true))   // the month's free pictures are gone: buying is open
    }

    @Test fun oneLookDrawnIsEnough() {
        assertEquals(FREE, step(previews = 1))
        assertEquals(PAY, step(previews = 1, freeLeft = 0))
    }

    @Test fun aPaidPetWaitingToBeDrawnComesBeforeAnythingFree() {
        assertEquals(PAY, step(held = true))
        assertEquals(PAY, step(held = true, previews = 2))
    }

    @Test fun workInProgressAndDonePetsWin() {
        assertEquals(MAKING, step(making = true, bought = true, held = true))
        assertEquals(BOUGHT, step(bought = true, previewLeft = 0, freeLeft = 0))
        assertEquals(DRAWING, step(drawing = true))
    }
}
