package kr.dot.catchpet.seg

import kr.dot.catchpet.game.Box
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveCropTest {
    @Test fun trackedBoxUsesFramePixelsAndInclusiveGridEdges() {
        val b = Box(30, 60, 59, 99)
        val crop = LiveCrop.animal(b, 90, 160, 720, 1280)
        assertEquals(360f, (crop.left + crop.right) / 2f, 1f)
        assertEquals(640f, (crop.top + crop.bottom) / 2f, 1f)
        assertEquals(maxOf(b.w * 8f, b.h * 8f, 1280f / 3) * 1.3f, crop.width.toFloat(), 1f)
        assertEquals(crop.width, crop.height)
    }

    @Test fun tallBoxAndLandscapeFrameUseTheLargerDimension() {
        val b = Box(35, 30, 54, 129)
        val crop = LiveCrop.animal(b, 90, 160, 720, 1280)
        assertEquals(0, crop.left)
        assertEquals(720, crop.right)
        assertEquals(b.h * 8f * 1.3f, crop.height.toFloat(), 1f)
        val landscape = LiveCrop.animal(Box(40, 70, 49, 89), 90, 160, 1280, 720)
        assertEquals(1280f / 3 * 1.3f, landscape.width.toFloat(), 1f)
        assertEquals(landscape.width.toFloat(), landscape.height.toFloat(), 1f)
    }

    @Test fun cornerCropsStayInsideTheFrame() {
        for (b in listOf(Box(0, 0, 3, 3), Box(86, 156, 89, 159), Box(0, 0, 89, 159))) {
            val crop = LiveCrop.animal(b, 90, 160, 720, 1280)
            assertTrue(crop.left >= 0 && crop.top >= 0 && crop.right <= 720 && crop.bottom <= 1280)
            assertTrue(crop.width > 0 && crop.height > 0)
        }
    }

    @Test fun gridProjectionUsesCellCentresAndExclusiveCropEdges() {
        val crop = LiveCrop(10, 20, 30, 60)
        assertEquals(0, crop.index(1, 2, 10, 10, 100, 100, 2, 4))
        assertEquals(7, crop.index(2, 5, 10, 10, 100, 100, 2, 4))
        assertNull(crop.index(0, 2, 10, 10, 100, 100, 2, 4))
        assertNull(crop.index(2, 6, 10, 10, 100, 100, 2, 4))
        assertNull(LiveCrop(5, 5, 15, 15).index(1, 0, 10, 10, 100, 100, 2, 2))
    }

    @Test fun headCropUsesTopOfPersonAndCapsWideBodiesByHeight() {
        val b = Box(30, 20, 59, 119)
        val head = LiveCrop.head(b, 90, 160, 720, 1280)
        assertEquals(b.w * 8f * 1.2f, head.width.toFloat(), 1f)
        assertEquals(b.y0 * 8f - head.height * 0.15f, head.top.toFloat(), 1f)
        val wide = LiveCrop.head(Box(10, 20, 79, 59), 90, 160, 720, 1280)
        assertEquals(40 * 8f * 0.6f, wide.height.toFloat(), 1f)
        val corner = LiveCrop.head(Box(0, 0, 89, 159), 90, 160, 720, 1280)
        assertEquals(0, corner.left)
        assertEquals(0, corner.top)
        assertTrue(corner.right <= 720 && corner.bottom <= 1280)
    }
}
