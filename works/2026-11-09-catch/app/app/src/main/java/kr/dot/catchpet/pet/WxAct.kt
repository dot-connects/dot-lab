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
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * The weather act in its own untouchable window around the pet (phase C, mockup wx.js): a critter plays its baked
 * frames at 12 fps, act -> loop twice -> act backwards. A photo pet with the props set (12-11, mockup photo-wx A) plays
 * the same way: its front picture moved by the body poses baked with the props, each props frame fitted to each face;
 * before that set is here it gets a light 2D prop that pops on and off. The frames are this view's only copy: [recycle]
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
    /** Photo pet with the props frames: its front picture, mirrored or not, and the props' rig for this state. */
    private val photo: Bitmap? = null, private val flip: Boolean = false, private val rig: WxProps.Rig? = null,
    private val poseAct: List<FloatArray> = emptyList(), private val poseLoop: List<FloatArray> = emptyList(),
) : View(ctx) {
    private val seq: List<Bitmap> = if (act.isEmpty()) emptyList() else act + loop + loop + act.reversed()
    val framed = seq.isNotEmpty()
    private val fit = framed && photo != null && rig != null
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
    private val photoFit = if (fit) PhotoFit(photo!!, bodyPx, rig!!, poseAct + poseLoop + poseLoop + poseAct.reversed()) else null
    val wPx: Int = photoFit?.win?.width()?.let { ceil(it).toInt() } ?: if (framed) ceil(act[0].width * k).toInt() else (pet.width() * 1.6f).roundToInt()
    val hPx: Int = photoFit?.win?.height()?.let { ceil(it).toInt() } ?: if (framed) ceil(act[0].height * k).toInt() else (pet.height() * 1.5f).roundToInt()

    fun params(): WindowManager.LayoutParams = WindowManager.LayoutParams(
        wPx, hPx, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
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

    companion object { const val PROP_MS = 4000L }

    /**
     * Screen geometry of a photo pet's act. The props were baked on monggeul, posed about its feet (P); a face's fit (M)
     * scales monggeul's face to that face and puts eye line on eye line (the scarf: its top edge just under the mouth,
     * so it neither hides the mouth nor slides to the belly); the photo pet is posed the same way about its own
     * feet (Q). A props frame is drawn through Q . M . P^-1, so the props stay on the face whatever its size or height,
     * and move with the picture. Poses: [sq, sx, roll deg, x px, y px up] in the 256 px frame.
     */
    private inner class PhotoFit(private val front: Bitmap, bodyPx: Float, private val rig: WxProps.Rig, private val poses: List<FloatArray>) {
        private val gx = pet.exactCenterX(); private val gy = pet.bottom.toFloat()
        private val bh = bodyPx; private val bw = bodyPx * front.width / front.height
        private val kb = bodyPx / rig.bodyH   // frame px -> screen px for the hops and slides
        private val chin = state.key == "snow"
        private val anchorY = if (chin) rig.scarfTop else rig.eyeY
        private val fs = faces.ifEmpty { listOf(guess) }.let { all ->
            val one = all.map { f ->
                Triple(pet.left + (if (flip) pet.width() - f.cx else f.cx), pet.top + (if (chin) f.mouthY + 0.35f * (f.bottom - f.mouthY) else f.eyeY), f.w / rig.faceW)
            }
            // rain: one umbrella over the whole group (as the 2D props), centred on it and as wide as the group
            if (state.key != "rain" || all.size < 2) one
            else listOf(Triple(one.map { it.first }.average().toFloat(), one.minOf { it.second },
                max(all.maxOf { it.w }, all.maxOf { it.r } - all.minOf { it.l }) / rig.faceW))
        }
        private val m = Matrix()
        private val pts = FloatArray(8)
        val win = RectF().also { w ->
            w.setEmpty()
            fun grow(x0: Float, y0: Float, x1: Float, y1: Float) {
                pts[0] = x0; pts[1] = y0; pts[2] = x1; pts[3] = y0; pts[4] = x0; pts[5] = y1; pts[6] = x1; pts[7] = y1
                m.mapPoints(pts)
                for (j in 0 until 4) w.union(pts[2 * j], pts[2 * j + 1])
            }
            w.set(gx, gy, gx, gy)
            for (p in poses) {
                body(p); grow(-bw / 2, -bh, bw / 2, 0f)
                for (f in fs) { props(p, f); grow(0f, 0f, 256f, 256f) }
            }
            w.inset(-2f, -2f)
        }

        /** m = Q: the picture's pose about its feet. */
        private fun body(p: FloatArray) {
            m.reset(); m.postScale(if (flip) -p[1] else p[1], p[0]); m.postRotate(-p[2]); m.postTranslate(gx + kb * p[3], gy - kb * p[4])
        }

        /** m = Q . M . P^-1 for one face (x, y, scale). */
        private fun props(p: FloatArray, f: Triple<Float, Float, Float>) {
            m.reset()
            m.postTranslate(-rig.feetX - p[3], -rig.feetY + p[4]); m.postRotate(p[2]); m.postScale(1 / p[1], 1 / p[0]); m.postTranslate(rig.feetX, rig.feetY)
            m.postTranslate(-rig.faceX, -anchorY); m.postScale(f.third, f.third); m.postTranslate(f.first, f.second)
            m.postTranslate(-gx, -gy); m.postScale(p[1], p[0]); m.postRotate(-p[2]); m.postTranslate(gx + kb * p[3], gy - kb * p[4])
        }

        fun draw(c: Canvas, i: Int, frame: Bitmap, paint: Paint) {
            val p = poses[i]
            body(p); c.save(); c.concat(m); dst.set(-bw / 2, -bh, bw / 2, 0f); c.drawBitmap(front, null, dst, paint); c.restore()
            for (f in fs) { props(p, f); c.drawBitmap(frame, m, paint) }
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
