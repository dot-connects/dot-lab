package kr.dot.wherepark.widget

import android.graphics.RectF
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FreeBoxTest {
    @Test fun carGoesWhereNothingIsDrawn() {
        val busy = listOf(RectF(10f, 10f, 150f, 60f), RectF(250f, 90f, 300f, 140f))   // text top left, mic bottom right
        val r = WidgetRenderer.freeBox(320f, 160f, 10f, busy)!!
        assertTrue(busy.none { RectF.intersects(RectF(it.left - 4, it.top - 4, it.right + 4, it.bottom + 4), r) })
        assertTrue(r.width() >= 56f); assertEquals(1.6f, r.width() / r.height(), .01f)
        assertTrue(r.left >= 10f && r.top >= 10f && r.right <= 310f && r.bottom <= 150f)
    }

    @Test fun noRoomNoCar() {
        assertNull(WidgetRenderer.freeBox(320f, 160f, 10f, listOf(RectF(0f, 0f, 320f, 160f))))
    }
}
