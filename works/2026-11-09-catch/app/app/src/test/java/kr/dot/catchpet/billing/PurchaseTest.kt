package kr.dot.catchpet.billing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PurchaseTest {
    @Test fun lockedUnlessADebugTokenIsSet() {
        assertTrue(Purchase.locked(null))
        assertTrue(Purchase.locked(""))
        assertTrue(Purchase.locked("  "))
        assertFalse(Purchase.locked("x"))
        assertEquals(700, Purchase.PRICE_WON)
    }

    @Test fun thePreviewNoteOffersTheFreePetOnlyWhileItIsThere() {
        val five = "그려 보는 건 그냥이에요 · 앞으로 5마리까지"; val first = "\n첫 한 마리는 펫으로 만드는 것도 그냥이에요"
        assertEquals(five + first, Purchase.previewNote(10, 1, 1, dev = false))
        assertEquals("made already", five, Purchase.previewNote(9, 0, 1, dev = false))
        assertEquals("not heard yet", "그려 보는 건 그냥이에요", Purchase.previewNote(-1, -1, 1, dev = false))
        assertEquals("그려 보는 건 그냥이에요", Purchase.previewNote(10, 1, 1, dev = true))
    }

}
