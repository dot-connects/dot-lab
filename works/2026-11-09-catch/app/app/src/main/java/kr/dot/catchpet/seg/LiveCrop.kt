package kr.dot.catchpet.seg

import kr.dot.catchpet.game.Box
import kotlin.math.max
import kotlin.math.min

/** Frame-pixel bounds are exclusive; mask boxes are inclusive. */
data class LiveCrop(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width get() = right - left
    val height get() = bottom - top

    /** The model pixel at a grid cell's centre, or null outside this crop. */
    fun index(gx: Int, gy: Int, gw: Int, gh: Int, fw: Int, fh: Int, mw: Int, mh: Int): Int? {
        val x = (gx + 0.5f) * fw / gw
        val y = (gy + 0.5f) * fh / gh
        if (x < left || x >= right || y < top || y >= bottom) return null
        return ((y - top) * mh / height).toInt().coerceIn(0, mh - 1) * mw +
            ((x - left) * mw / width).toInt().coerceIn(0, mw - 1)
    }

    companion object {
        fun animal(b: Box, gw: Int, gh: Int, fw: Int, fh: Int): LiveCrop {
            val sx = fw.toFloat() / gw; val sy = fh.toFloat() / gh
            val cx = (b.x0 + b.x1 + 1) * sx / 2; val cy = (b.y0 + b.y1 + 1) * sy / 2
            val half = maxOf(b.w * sx, b.h * sy, max(fw, fh) / 3f) * 1.3f / 2
            return LiveCrop(max(0f, cx - half).toInt(), max(0f, cy - half).toInt(),
                min(fw.toFloat(), cx + half).toInt(), min(fh.toFloat(), cy + half).toInt())
        }

        fun head(b: Box, gw: Int, gh: Int, fw: Int, fh: Int): LiveCrop {
            val sx = fw.toFloat() / gw; val sy = fh.toFloat() / gh
            val side = min(b.w * sx * 1.2f, b.h * sy * 0.6f)
            val cx = (b.x0 + b.x1 + 1) * sx / 2
            val l = max(0f, cx - side / 2).toInt(); val t = max(0f, b.y0 * sy - side * 0.15f).toInt()
            return LiveCrop(l, t, min(fw.toFloat(), l + side).toInt(), min(fh.toFloat(), t + side).toInt())
        }
    }
}
