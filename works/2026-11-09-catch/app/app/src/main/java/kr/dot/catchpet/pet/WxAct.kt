package kr.dot.catchpet.pet

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * The weather act in its own untouchable window around the pet (phase C, mockup wx.js): a critter plays its baked
 * frames at 12 fps, act -> loop twice -> act backwards. A photo pet with the props set (12-11) plays the same way: its
 * front picture moved by the body poses baked with the props, and each layer of a props frame fitted to what it is
 * worn on (eyes, head top, neck ...), some behind the picture and some in front ([PhotoFit]); before that set is here
 * it gets a light 2D prop that pops on and off. The frames are this view's only copy: [recycle]
 * frees them when the act ends (never [photo], which is the pet's own picture).
 *
 * Frames: [bodyPx] is the height the pet's front picture has on screen; the first act frame's opaque box is scaled to
 * it and its bottom centre sits on the pet's feet, so the act starts where the idle pet stands.
 */
@SuppressLint("ViewConstructor")
class WxActView(
    ctx: Context, val state: Weather.State,
    private val act: List<Bitmap>, private val loop: List<Bitmap>,
    private val pet: Rect, bodyPx: Float,
    /** Photo pet: its faces in a box of pet.width() px (see PetLook.faces); empty = one guessed face. */
    private val faces: List<Face> = emptyList(),
    /** Photo pet with the props frames: its front picture, mirrored or not, and the props' rig. */
    private val photo: Bitmap? = null, private val flip: Boolean = false, private val rig: WxProps.Rig? = null,
) : View(ctx) {
    private val seq: List<Bitmap> = if (act.isEmpty()) emptyList() else act + loop + loop + act.reversed()
    val framed = seq.isNotEmpty()
    private val wear = if (framed && photo != null) rig?.states?.get(state.key) else null
    val lengthMs: Long = if (framed) seq.size * 1000L / WxPack.FPS else PROP_MS
    private val born = SystemClock.uptimeMillis()
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val dst = RectF()

    // frames: scale and where the frame's corner goes relative to the pet's feet
    private val box = act.firstOrNull()?.let { b ->
        val px = IntArray(b.width * b.height); b.getPixels(px, 0, b.width, 0, 0, b.width, b.height)
        Frames.opaqueBox(px, b.width, b.height)
    }
    private val k = box?.let { bodyPx / (it[3] - it[1] + 1) } ?: 1f
    private val guess = pet.width().toFloat().let { s -> Face.ofBox(0.3f * s, 0.7f * s, 0.2f * s, 0.6f * s, 0.1f * s, 0.35f, 0.62f, 0.80f) }
    private val photoFit = wear?.let { PhotoFit(photo!!, bodyPx, rig!!, it, it.act + it.loop + it.loop + it.act.reversed()) }
    val wPx: Int = photoFit?.win?.width()?.let { ceil(it).toInt() } ?: if (framed) ceil(act[0].width * k).toInt() else (pet.width() * 1.6f).roundToInt()
    val hPx: Int = photoFit?.win?.height()?.let { ceil(it).toInt() } ?: if (framed) ceil(act[0].height * k).toInt() else (pet.height() * 1.5f).roundToInt()

    fun params(): WindowManager.LayoutParams = WindowManager.LayoutParams(
        wPx, hPx, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        // touchable on purpose: Android 12+ caps a NOT_TOUCHABLE overlay at 0.8 alpha (untrusted touches), which made
        // the pet look faded while it acted (operator 12-11). The service ends the act on the first touch instead.
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        fitInsetsTypes = 0
        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        val pf = photoFit
        if (pf != null) { x = pf.win.left.roundToInt(); y = pf.win.top.roundToInt() }
        else if (framed && box != null) {
            x = (pet.centerX() - (box[0] + box[2] + 1) / 2f * k).roundToInt()
            y = (pet.bottom - (box[3] + 1) * k).roundToInt()
        } else { x = pet.left - (pet.width() * 0.3f).roundToInt(); y = pet.top - (pet.height() * 0.5f).roundToInt() }
    }

    fun elapsed() = SystemClock.uptimeMillis() - born
    fun done() = elapsed() >= lengthMs

    /** The frame index now; the service redraws only when it changes. */
    fun frameAt(ms: Long) = (ms * WxPack.FPS / 1000).toInt()

    override fun onDraw(c: Canvas) = drawAt(c, elapsed())

    fun drawAt(c: Canvas, ms: Long) {
        val pf = photoFit
        if (pf != null) {
            val i = frameAt(ms).coerceIn(0, seq.size - 1)
            c.save(); c.translate(-pf.win.left.roundToInt().toFloat(), -pf.win.top.roundToInt().toFloat())
            pf.draw(c, i, seq[i], paint)
            c.restore()
        } else if (framed) {
            val b = seq[frameAt(ms).coerceIn(0, seq.size - 1)]
            dst.set(0f, 0f, b.width * k, b.height * k)
            c.drawBitmap(b, null, dst, paint)
        } else Props.draw(c, state.key, faces.ifEmpty { listOf(guess) }, pet.width() * 0.3f, pet.height() * 0.5f, pet.width().toFloat(), ms, lengthMs)
    }

    fun recycle() { (act + loop).forEach(Bitmap::recycle) }

    companion object {
        const val PROP_MS = 4000L
        /** The hat's cuff: this share of the way from the head top down to the eye line. */
        const val CUFF = 0.62f
        /** The baked fan (weather-props.js, bare): its disc's width, its disc's middle, and how much of the handle goes behind the picture, as shares of its length. */
        const val FAN_DISC = 0.538f; const val FAN_MID = 0.753f; const val FAN_TUCK = 0.14f
        /** How far the fan may lean (rad, + = away from the face), tried in this order. */
        val LEANS = floatArrayOf(0f, 0.1f, -0.1f, 0.2f, -0.2f, 0.3f, -0.3f, 0.4f, 0.5f, 0.6f, 0.7f, 0.8f, 0.9f)
        /** The umbrella's stick stays this many eye-distances off the middle of the face it passes. */
        const val CLEAR = 2.1f
    }

    /**
     * A photo pet's act. The props were baked on monggeul, posed about its feet (P), one 256 px tile per layer; the photo
     * pet is posed the same way about its own feet (Q). Each layer has its own fit (M): its anchor on monggeul goes to
     * the matching place on this picture, read from the face and the picture's outline, at that place's size: sunglasses
     * by the eye distance, the hat by the width of the head top, the scarf by the neck (the dip of the outline under the
     * chin), the umbrella by the head or the whole group. A tile is drawn through Q . M . P^-1, the "back" layers before
     * the picture (the scarf's far half, the umbrella's stick), so the props are worn, not pasted on.
     * Poses: [sq, sx, roll deg, x px, y px up] in the 256 px frame. All fitting is done in the picture's own px, as shown
     * (mirrored when [flip]).
     */
    private inner class PhotoFit(private val front: Bitmap, bodyPx: Float, private val rig: WxProps.Rig, private val wear: WxProps.State, private val poses: List<FloatArray>) {
        private val gx = pet.exactCenterX(); private val gy = pet.bottom.toFloat()
        private val bh = bodyPx; private val bw = bodyPx * front.width / front.height
        private val kb = bodyPx / rig.bodyH   // frame px -> screen px for the hops and slides
        private val k = bh / front.height     // picture px -> screen px
        private val pw = front.width; private val ph = front.height
        private val px = IntArray(pw * ph).also { front.getPixels(it, 0, pw, 0, 0, pw, ph) }
        private val fs = faces.ifEmpty { listOf(guess) }
            .map { f -> f.map(-(pet.width() / 2f - bw / 2) / k, -(pet.width() - bh) / k, 1 / k).let { if (flip) it.mirror(pw.toFloat()) else it } }.sortedBy { it.cx }
        private val feet = (ph - 1 downTo 0).firstOrNull { span(it, 0, pw) != null } ?: (ph - 1)
        private val tall = feet - fs.minOf { it.headTop }
        private val umb = umbrella()
        private val fits = wear.layers.map(::fit)
        private val m = Matrix()
        private val pts = FloatArray(8)
        private val src = Rect(); private val tile = RectF(0f, 0f, 256f, 256f)
        val win = RectF().also { w ->
            fun grow(x0: Float, y0: Float, x1: Float, y1: Float) {
                pts[0] = x0; pts[1] = y0; pts[2] = x1; pts[3] = y0; pts[4] = x0; pts[5] = y1; pts[6] = x1; pts[7] = y1
                m.mapPoints(pts)
                for (j in 0 until 4) w.union(pts[2 * j], pts[2 * j + 1])
            }
            w.set(gx, gy, gx, gy)
            for (p in poses) {
                body(p); grow(-bw / 2, -bh, bw / 2, 0f)
                for ((j, lay) in wear.layers.withIndex()) for (t in fits[j]) { props(p, lay, t); grow(0f, 0f, 256f, 256f) }
            }
            w.inset(-2f, -2f)
        }

        private fun on(x: Int, y: Int) = (px[y * pw + (if (flip) pw - 1 - x else x)] ushr 24) > 40
        private fun onAt(x: Float, y: Float) = x >= 0 && x < pw && y >= 0 && y < ph && on(x.toInt(), y.toInt())

        /** The outline on row y between columns lo and hi: [left, right) or null. */
        private fun span(y: Int, lo: Int, hi: Int): IntArray? {
            if (y !in 0 until ph) return null
            var l = lo; while (l < hi && !on(l, y)) l++
            if (l >= hi) return null
            var r = hi - 1; while (!on(r, y)) r--
            return intArrayOf(l, r + 1)
        }

        /** Over rows y0..y1: [leftmost, rightmost, the widest row's width] or null. */
        private fun box(y0: Float, y1: Float, lo: Int, hi: Int): IntArray? {
            var l = pw; var r = 0; var wide = 0
            for (y in y0.toInt()..y1.toInt()) span(y, lo, hi)?.let { l = min(l, it[0]); r = max(r, it[1]); wide = max(wide, it[1] - it[0]) }
            return if (r > l) intArrayOf(l, r, wide) else null
        }

        /**
         * The one umbrella, held: [apex x, apex y, grip x, grip y, scale]. One pet holds it at its side, where the outline
         * sticks out most under the face (a paw, an arm), the stick up past the face clear of the eye; a group holds it
         * between its two middle heads. The canopy covers the heads from there, up to 1.55x their width.
         */
        private fun umbrella(): FloatArray? {
            val cap = wear.layers.firstOrNull { it.fit == "top" } ?: return null
            val stick = wear.layers.firstOrNull { it.fit == "stick" } ?: return null
            var l = pw; var r = 0
            for (g in fs) box(g.headTop, g.bottom, 0, pw)?.let { l = min(l, it[0]); r = max(r, it[1]) }
            if (r <= l) { l = fs.minOf { it.l }.toInt(); r = fs.maxOf { it.r }.toInt() }
            val top = fs.minOf { it.headTop }; val wd = (r - l).toFloat(); val n = fs.size
            var gx: Float; var gy: Float; var kx = 0f; val f = fs[0]
            if (n == 1) {
                kx = f.cx + CLEAR * f.eyeDx; var out = 0; gy = f.bottom
                for (y in f.bottom.toInt()..(f.bottom + 0.22f * (feet - f.bottom)).toInt()) span(y, 0, pw)?.let { if (it[1] > out) { out = it[1]; gy = y.toFloat() } }
                gx = if (out == 0) f.r else max(out - 0.05f * wd, min(kx, out - 2f))
            } else {
                val a = fs[n / 2 - 1]; val b = fs[n / 2]; val lo = a.cx + CLEAR * a.eyeDx; val hi = max(lo, b.cx - CLEAR * b.eyeDx)
                val y0 = (a.bottom + b.bottom) / 2; gx = ((a.cx + b.cx) / 2).coerceIn(lo, hi); gy = y0 + 0.22f * (feet - y0)
                // a gap between the two there: the nearest body beside it, else further down
                val near = (0..(hi - lo).toInt()).firstNotNullOfOrNull { d -> listOf(gx + d, gx - d).firstOrNull { it in lo..hi && onAt(it, gy) } }
                if (near != null) gx = near else while (gy < feet && !onAt(gx, gy)) gy++
            }
            var s = 1.3f * wd / cap.aw; var ax = gx; var ay = top
            repeat(3) {
                ay = top - 0.8f * cap.ah * s
                // one pet: the stick leans in over the head as far as the eye lets it
                val lean = if (n > 1) 0f else min(min((gx - kx) / (gy - f.eyeY), 0.3f), (gx - (l + r) / 2f) / (gy - ay)).coerceAtLeast(0f)
                ax = gx - lean * (gy - ay)
                s = max(min(2 * max(ax - l, r - ax) + 0.12f * wd, 1.55f * wd) / cap.aw, hypot(gx - ax, gy - ay) / (0.97f * stick.ah))
            }
            return floatArrayOf(ax, ay, gx, gy, s)
        }

        /**
         * Where one layer goes, per face: [x, y, scale x, scale y, turn deg, first tile row, row from which it is drawn
         * behind the picture only] in picture px. One umbrella for a group, a fan at each end of it.
         */
        private fun fit(lay: WxProps.Layer): List<FloatArray> = fs.indices.mapNotNull { i ->
            val f = fs[i]
            // a face's own columns: up to half way to its neighbours
            val lo = if (i == 0) 0 else ((fs[i - 1].cx + f.cx) / 2).toInt().coerceIn(0, pw)
            val hi = if (i == fs.lastIndex) pw else ((f.cx + fs[i + 1].cx) / 2).toInt().coerceIn(0, pw)
            val head = box(f.headTop, f.bottom, lo, hi) ?: intArrayOf(f.l.toInt(), f.r.toInt(), f.w.toInt())
            val hw = (head[1] - head[0]).toFloat()
            fun at(x: Float, y: Float, sx: Float, sy: Float = sx, deg: Float = 0f, top: Float = 0f, tuck: Float = 256f) = floatArrayOf(x, y, sx, sy, deg, top, tuck)
            when (lay.fit) {
                "eyes" -> at(f.cx, f.eyeY, 2 * f.eyeDx / lay.aw)
                "face" -> at(f.cx, f.eyeY, f.w / lay.aw)
                "mouth" -> at(f.cx, f.mouthY, f.w / lay.aw)
                "mask" -> {   // under the eyes to the chin, as the 2D mask
                    val top = max(f.noseY - 0.13f * f.h, f.eyeY + 0.45f * f.eyeDx); val bot = f.bottom + 0.02f * f.h
                    val sx = 0.8f * f.w / lay.aw
                    at(f.cx, (top + bot) / 2, sx, ((bot - top) / lay.ah).coerceIn(0.8f * sx, 1.25f * sx))
                }
                "crown" -> {  // the cuff over the brow, as wide as the head is there, the dome up over the head top (ears go in)
                    val cuff = f.headTop + CUFF * (f.eyeY - f.headTop)
                    val tw = max(1.05f * (box(f.headTop, cuff, lo, hi)?.get(2)?.toFloat() ?: f.w), 0.9f * hw)
                    val c = span(cuff.toInt(), lo, hi)
                    val sx = tw / lay.aw
                    at(if (c != null) (c[0] + c[1]) / 2f else f.cx, cuff, sx, ((cuff - f.headTop + 0.03f * tw) / lay.ah).coerceIn(0.8f * sx, 1.5f * sx))
                }
                "neck" -> {
                    // the neck: going down from the mouth, the narrowest row before the outline widens again (shoulders,
                    // a body); a ball has none and wears it as a collar under the mouth. Narrower than the head, so the
                    // far half hides behind it; thick enough to read on a figurine's thin neck
                    var nw = 0; var ny = 0; var ns: IntArray? = null; var found = false
                    for (y in f.mouthY.toInt()..(f.mouthY + 0.7f * f.h).toInt()) {
                        val s = span(y, lo, hi) ?: break
                        val w = s[1] - s[0]
                        if (ns == null || w < nw) { nw = w; ny = y; ns = s } else if (w > nw * 1.06f + 2) { found = true; break }
                    }
                    if (!found) { ny = f.mouthY.toInt(); ns = span(ny, lo, hi); nw = 0 }
                    val sx = (1.12f * nw).coerceIn(0.62f * hw, 0.85f * hw) / lay.aw
                    val th = lay.ah * sx
                    at(ns?.let { (it[0] + it[1]) / 2f } ?: f.cx, max(ny + 0.25f * th, f.mouthY + 0.16f * f.h + 0.65f * th), sx)
                }
                "top", "stick" -> if (i > 0 || umb == null) null else {   // the canopy on its apex, the stick on its grip, as much of it as reaches the apex
                    val d = hypot(umb[2] - umb[0], umb[3] - umb[1]); val deg = -Math.toDegrees(atan2(umb[2] - umb[0], umb[3] - umb[1]).toDouble()).toFloat()
                    if (lay.fit == "top") at(umb[0], umb[1], umb[4], deg = deg) else at(umb[2], umb[3], umb[4], deg = deg, top = lay.ay - d / umb[4])
                }
                "hold" -> {
                    // the fan, held by the pet at each end of the row on its outer side (mirrored on the left): the disc
                    // beside the cheek, off the eye; the handle down from it into the outline, leaning as little as gets
                    // its end inside (best: the tucked part crosses the outline, so the end hides behind the body)
                    val sd = if (i == fs.lastIndex) 1f else if (i == 0) -1f else return@mapNotNull null
                    val dia = (0.32f * hw).coerceIn(0.15f * tall, 0.3f * tall); val s = dia / (FAN_DISC * lay.ah)
                    val d = FAN_MID * lay.ah * s; val c = FAN_TUCK * lay.ah * s
                    val cy = (f.noseY + f.mouthY) / 2; val e = span(cy.toInt(), lo, hi)
                    val edge = if (sd > 0) e?.get(1)?.toFloat() ?: f.r else e?.get(0)?.toFloat() ?: f.l
                    val tx = sd * max(sd * edge - min(0.2f * dia, 0.07f * hw), sd * f.cx + 1.4f * f.eyeDx + dia / 2)
                    fun held(a: Float, strict: Boolean): Boolean {
                        val x = tx - sd * d * sin(a); val y = cy + d * cos(a)
                        return onAt(x, y) && !(strict && onAt(x + sd * c * sin(a), y - c * cos(a)))
                    }
                    val a = LEANS.firstOrNull { held(it, true) } ?: LEANS.firstOrNull { held(it, false) } ?: LEANS.last()
                    at(tx - sd * d * sin(a), cy + d * cos(a), sd * s, s, sd * Math.toDegrees(a.toDouble()).toFloat(), tuck = lay.ay - FAN_TUCK * lay.ah)
                }
                else -> null
            }
        }

        /** m = Q: the picture's pose about its feet. */
        private fun body(p: FloatArray) {
            m.reset(); m.postScale(if (flip) -p[1] else p[1], p[0]); m.postRotate(-p[2]); m.postTranslate(gx + kb * p[3], gy - kb * p[4])
        }

        /** m = Q . M . P^-1 for one layer at one place [t]. */
        private fun props(p: FloatArray, lay: WxProps.Layer, t: FloatArray) {
            m.reset()
            m.postTranslate(-rig.feetX - p[3], -rig.feetY + p[4]); m.postRotate(p[2]); m.postScale(1 / p[1], 1 / p[0]); m.postTranslate(rig.feetX, rig.feetY)
            m.postTranslate(-lay.ax, -lay.ay); m.postScale(t[2] * k, t[3] * k); m.postRotate(t[4]); m.postTranslate(gx - bw / 2 + t[0] * k, gy - bh + t[1] * k)
            m.postTranslate(-gx, -gy); m.postScale(p[1], p[0]); m.postRotate(-p[2]); m.postTranslate(gx + kb * p[3], gy - kb * p[4])
        }

        fun draw(c: Canvas, i: Int, frame: Bitmap, paint: Paint) {
            val p = poses[i]
            fun layers(back: Boolean) {
                for ((j, lay) in wear.layers.withIndex()) for (t in fits[j]) {
                    // a held thing's grip end (tile rows from t[6]) shows behind the picture only: it goes in behind the body
                    if (if (back) !lay.back && t[6] >= 256f else lay.back) continue
                    props(p, lay, t); src.set(256 * j, 0, 256 * j + 256, 256)
                    c.save(); c.concat(m); c.clipRect(0f, t[5], 256f, if (back) 256f else t[6]); c.drawBitmap(frame, src, tile, paint); c.restore()
                }
            }
            layers(true)
            body(p); c.save(); c.concat(m); dst.set(-bw / 2, -bh, bw / 2, 0f); c.drawBitmap(front, null, dst, paint); c.restore()
            layers(false)
        }
    }
}

/**
 * Light 2D props over a photo pet in a box of s px at (ox, oy), each fitted to the faces on it ([faces], in box px):
 * umbrella over all heads, scarf under each chin, mask over each nose and mouth, sunglasses over each pair of eyes,
 * snow cap on each head, sweat beside each head.
 */
object Props {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val path = Path()
    private val r = RectF()

    fun draw(c: Canvas, key: String, faces: List<Face>, ox: Float, oy: Float, s: Float, ms: Long, len: Long) {
        // pops on over 250 ms, off over the last 250 ms, a small bob in between
        val pop = min(1f, min(ms, len - ms).coerceAtLeast(0L) / 250f)
        val bob = sin(ms / 260f) * s * 0.015f
        c.save()
        c.translate(ox, oy + bob)
        val gl = faces.minOf { it.l }; val gr = faces.maxOf { it.r }
        c.scale(pop, pop, (gl + gr) / 2, (faces.minOf { it.top } + faces.maxOf { it.bottom }) / 2)
        if (key == "rain") umbrella(c, faces, gl, gr) else for (f in faces) when (key) {
            "cold" -> scarf(c, f)
            "dust" -> mask(c, f)
            "sun" -> glasses(c, f)
            "snow" -> cap(c, f)
            "hot" -> sweat(c, f)
        }
        c.restore()
    }

    /** One umbrella over the whole group; its shaft runs down beside the heads, never across a face. */
    private fun umbrella(c: Canvas, faces: List<Face>, gl: Float, gr: Float) {
        val fw = faces.maxOf { it.w }
        val cw = max((gr - gl) * 1.15f, fw * 1.5f)
        val cx = (gl + gr) / 2
        val rim = faces.minOf { it.headTop } - 0.06f * cw
        val dome = cw * 0.4f
        line.strokeWidth = cw * 0.035f
        fill.color = 0xFFE8574A.toInt()
        r.set(cx - cw / 2, rim - dome, cx + cw / 2, rim + dome)
        path.reset(); path.arcTo(r, 180f, 180f); path.close()
        c.drawPath(path, fill)
        for (i in 0..3) c.drawCircle(cx - cw / 2 + cw * (i + 0.5f) / 4, rim, cw * 0.125f, fill)   // scalloped rim
        c.drawCircle(cx, rim - dome, cw * 0.035f, fill)
        val sx = cx + cw * 0.4f
        val foot = faces.maxOf { it.mouthY } + 0.25f * faces.maxOf { it.h }
        line.color = 0xFF6E5640.toInt()
        c.drawLine(sx, rim, sx, foot, line)
        r.set(sx, foot - cw * 0.04f, sx + cw * 0.08f, foot + cw * 0.04f); c.drawArc(r, 0f, 180f, false, line)
    }

    /** Scarf round the neck under the chin, one end hanging. */
    private fun scarf(c: Canvas, f: Face) {
        val y = f.bottom - 0.1f * f.h; val t = 0.26f * f.h; val cx = f.cx
        fill.color = 0xFFD9483B.toInt()
        r.set(cx - 0.5f * f.w, y, cx + 0.5f * f.w, y + t); c.drawRoundRect(r, t / 2, t / 2, fill)
        r.set(cx + 0.15f * f.w, y + 0.5f * t, cx + 0.35f * f.w, y + 0.5f * t + 0.45f * f.h); c.drawRoundRect(r, t / 4, t / 4, fill)
        line.color = 0xFFFFFDF6.toInt(); line.strokeWidth = f.w * 0.03f
        for (i in 0..2) c.drawLine(cx - 0.33f * f.w + i * 0.25f * f.w, y + 0.1f * t, cx - 0.36f * f.w + i * 0.25f * f.w, y + 0.9f * t, line)
    }

    /** White mask over nose and mouth, strings round to the sides of the head. */
    private fun mask(c: Canvas, f: Face) {
        val top = max(f.noseY - 0.13f * f.h, f.eyeY + 0.45f * f.eyeDx); val bot = f.bottom + 0.02f * f.h
        val hw = 0.4f * f.w
        line.color = 0xFFB8B0A2.toInt(); line.strokeWidth = f.w * 0.04f
        val sy = (top + bot) / 2
        c.drawLine(f.cx - hw, sy, f.l - 0.06f * f.w, f.eyeY + 0.25f * f.h, line)
        c.drawLine(f.cx + hw, sy, f.r + 0.06f * f.w, f.eyeY + 0.25f * f.h, line)
        fill.color = 0xFFF7F5F0.toInt()
        r.set(f.cx - hw, top, f.cx + hw, bot); c.drawRoundRect(r, f.w * 0.12f, f.w * 0.12f, fill)
        line.color = 0xFFD8D2C6.toInt(); line.strokeWidth = f.w * 0.025f
        for (i in 1..2) { val y = top + (bot - top) * i / 3; c.drawLine(f.cx - 0.7f * hw, y, f.cx + 0.7f * hw, y, line) }
    }

    /** Sunglasses over both eyes. */
    private fun glasses(c: Canvas, f: Face) {
        val lw = 0.36f * f.w; val lh = 0.25f * f.w; val y = f.eyeY
        fill.color = 0xFF2A2622.toInt()
        for (sgn in listOf(-1f, 1f)) {
            val ex = f.cx + sgn * f.eyeDx
            r.set(ex - lw / 2, y - lh / 2, ex + lw / 2, y + lh / 2); c.drawRoundRect(r, lh * 0.4f, lh * 0.4f, fill)
        }
        line.color = 0xFF2A2622.toInt(); line.strokeWidth = f.w * 0.05f
        c.drawLine(f.cx - f.eyeDx + lw / 2, y - lh * 0.15f, f.cx + f.eyeDx - lw / 2, y - lh * 0.15f, line)
        fill.color = 0x66FFFFFF
        for (sgn in listOf(-1f, 1f)) c.drawCircle(f.cx + sgn * f.eyeDx - lw * 0.22f, y - lh * 0.22f, f.w * 0.04f, fill)
    }

    /** Knitted cap with a pompom, its cuff on the hairline. */
    private fun cap(c: Canvas, f: Face) {
        val cw = 1.15f * f.w
        val band = f.headTop + 0.6f * (f.eyeY - f.headTop)
        val dome = band - f.headTop + 0.1f * cw   // up over the top of the head
        fill.color = 0xFF5A8FD6.toInt()
        r.set(f.cx - cw / 2, band - dome, f.cx + cw / 2, band + dome)
        path.reset(); path.arcTo(r, 180f, 180f); path.close(); c.drawPath(path, fill)
        fill.color = 0xFFFFFDF6.toInt()
        r.set(f.cx - cw * 0.54f, band - cw * 0.1f, f.cx + cw * 0.54f, band + cw * 0.1f); c.drawRoundRect(r, cw * 0.08f, cw * 0.08f, fill)
        c.drawCircle(f.cx, band - dome - cw * 0.02f, cw * 0.1f, fill)
    }

    /** Two sweat drops beside the head. */
    private fun sweat(c: Canvas, f: Face) {
        fill.color = 0xFF7EC3F0.toInt()
        for ((x, y, z) in listOf(Triple(f.r + 0.14f * f.w, f.top + 0.05f * f.h, 1f), Triple(f.l - 0.1f * f.w, f.top + 0.35f * f.h, 0.7f))) {
            val d = f.w * 0.1f * z
            path.reset(); path.moveTo(x, y - d * 1.9f)
            path.quadTo(x + d * 1.1f, y - d * 0.2f, x, y + d); path.quadTo(x - d * 1.1f, y - d * 0.2f, x, y - d * 1.9f)
            c.drawPath(path, fill)
        }
    }
}
