package kr.dot.catchpet.pet

import kotlin.math.max
import kotlin.math.min

/**
 * One face on a photo pet's picture (all in px of one box): [l]..[r] cheek to cheek, [top]..[bottom] brow to chin,
 * [headTop] the highest pixel of the head (hair, ears), the eye line, nose tip and mouth, and half the eye distance.
 */
class Face(
    val l: Float, val r: Float, val top: Float, val bottom: Float, val headTop: Float,
    val eyeY: Float, val noseY: Float, val mouthY: Float, val eyeDx: Float,
) {
    val cx get() = (l + r) / 2
    val w get() = r - l
    val h get() = bottom - top

    /** Is this about the size of the silhouette's guess [g]? A face finder's hit on an eye or a tuft is not. */
    fun fits(g: Face) = w in 0.5f * g.w..1.8f * g.w

    /** Left and right swapped in a picture w wide. */
    fun mirror(w: Float) = Face(w - r, w - l, top, bottom, headTop, eyeY, noseY, mouthY, eyeDx)

    fun map(ox: Float, oy: Float, k: Float) = Face(ox + l * k, ox + r * k, oy + top * k, oy + bottom * k,
        oy + headTop * k, oy + eyeY * k, oy + noseY * k, oy + mouthY * k, eyeDx * k)

    companion object {
        /** A face from its box alone; [fe] / [fn] / [fm]: eye, nose, mouth as a share of the box height. */
        fun ofBox(l: Float, r: Float, top: Float, bottom: Float, headTop: Float, fe: Float, fn: Float, fm: Float): Face {
            val h = bottom - top
            return Face(l, r, top, bottom, headTop, top + fe * h, top + fn * h, top + fm * h, (r - l) * 0.26f)
        }

        /**
         * A face from BlazeFace's eye / nose / mouth points (its box is a loose square). Everything scales with the eye
         * distance e: a figurine's face is about 2.3 e wide, from 0.5 e above the eyes to 0.85 e below them.
         */
        fun ofPoints(lx: Float, ly: Float, rx: Float, ry: Float, noseY: Float, mouthY: Float, headTop: Float): Face {
            val e = kotlin.math.hypot(rx - lx, ry - ly); val cx = (lx + rx) / 2; val ey = (ly + ry) / 2
            return Face(cx - 1.15f * e, cx + 1.15f * e, ey - 0.5f * e, ey + 0.85f * e, min(headTop, ey - 0.6f * e), ey, noseY, mouthY, e / 2)
        }
    }
}

/** A head found on the picture: [guess] from the silhouette, [rect] (x0, y0, x1, y1 inclusive) to search a face in. */
class Head(val guess: Face, val rect: IntArray)

/**
 * Where the heads are on a photo pet's front picture, from the silhouette alone ([heads]); the picture is a stylised
 * 3D figurine (one or more people, a cat, a dog, up to three in a group), so a face finder only refines these.
 * A tall piece (height over 1.5 x width) is a standing person: the head is its top 40 %. A round one is an animal: the head is nearly all of it.
 */
object FaceFit {
    /** [n] heads from an ARGB picture, left to right. */
    fun heads(px: IntArray, w: Int, h: Int, n: Int): List<Head> =
        spans(px, w, h, n).mapNotNull { head(px, w, h, it.first, it.last) }

    private fun opaque(p: Int) = (p ushr 24) > 40

    /** Column ranges, one per head: the gaps in the top 30 % of the picture, else the dips of its skyline. */
    internal fun spans(px: IntArray, w: Int, h: Int, n: Int): List<IntRange> {
        if (n <= 1) return listOf(0 until w)
        var top = h
        for (i in px.indices) if (opaque(px[i])) { top = i / w; break }
        val band = top + ((h - top) * 0.3f).toInt() + 1
        val gap = max(1, w / 60)
        val runs = ArrayList<IntRange>()
        var start = -1; var last = -1
        for (x in 0 until w) {
            var on = false
            for (y in top until min(h, band)) if (opaque(px[y * w + x])) { on = true; break }
            if (!on) continue
            if (start >= 0 && x - last > gap) { runs += start..last; start = x }
            if (start < 0) start = x
            last = x
        }
        if (start >= 0) runs += start..last
        val big = runs.sortedByDescending { it.last - it.first }.take(n).sortedBy { it.first }
        val cuts = if (big.size == n) (1 until n).map { (big[it - 1].last + big[it].first) / 2 } else dips(px, w, h, n)
        val edges = listOf(0) + cuts + listOf(w)
        return (0 until n).map { edges[it] until edges[it + 1] }
    }

    /**
     * Heads that touch, or a short one beside a tall one, leave no gap in the top band: cut at the n - 1 deepest dips
     * of the skyline (the top pixel per column), a dip's depth counted from the lower of the tops on its two sides.
     */
    private fun dips(px: IntArray, w: Int, h: Int, n: Int): List<Int> {
        val sky = IntArray(w) { x -> var y = 0; while (y < h && !opaque(px[y * w + x])) y++; y }
        val left = IntArray(w); val right = IntArray(w)
        for (x in 0 until w) left[x] = if (x == 0) sky[0] else min(left[x - 1], sky[x])
        for (x in w - 1 downTo 0) right[x] = if (x == w - 1) sky[x] else min(right[x + 1], sky[x])
        val cuts = ArrayList<Int>()
        repeat(n - 1) {
            var best = -1; var deep = 0
            for (x in 1 until w - 1) {
                val d = sky[x] - max(left[x], right[x])
                if (d > deep && cuts.none { kotlin.math.abs(it - x) < w / (2 * n) }) { deep = d; best = x }
            }
            if (best < 0) return (1 until n).map { it * w / n }   // no dip: equal parts
            var e = best; while (e + 1 < w && sky[e + 1] == sky[best]) e++   // the middle of a flat dip
            cuts += (best + e) / 2
        }
        return cuts.sorted()
    }

    private fun head(px: IntArray, w: Int, h: Int, x0: Int, x1: Int): Head? {
        var top = h; var bot = -1; var l = w; var r = -1
        for (y in 0 until h) for (x in x0..x1) if (opaque(px[y * w + x])) {
            if (y < top) top = y; if (y > bot) bot = y; if (x < l) l = x; if (x > r) r = x
        }
        if (bot < 0) return null
        val ch = (bot - top + 1).toFloat(); val cw = (r - l + 1).toFloat()
        if (ch < cw * 1.5f) {   // round: an animal or a plush person
            val g = Face.ofBox(l + 0.12f * cw, r - 0.12f * cw, top + 0.14f * ch, top + 0.72f * ch, top.toFloat(), 0.60f, 0.74f, 0.83f)
            return Head(g, intArrayOf(l, top, r, bot))
        }
        // a person: the head is the top 40 % of the piece; its width is the widest row there
        val hh = 0.4f * ch
        var hl = r; var hr = l
        for (y in top until min(h, top + hh.toInt() + 1)) for (x in l..r) if (opaque(px[y * w + x])) { if (x < hl) hl = x; if (x > hr) hr = x }
        val hw = (hr - hl + 1).toFloat()
        val g = Face.ofBox(hl + 0.12f * hw, hr - 0.12f * hw, top + 0.30f * hh, top + 0.98f * hh, top.toFloat(), 0.35f, 0.62f, 0.80f)
        return Head(g, intArrayOf(hl, top, hr, top + hh.toInt()))
    }
}
