package kr.dot.catchpet.pet

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.facedetector.FaceDetector
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Refines a silhouette guess ([FaceFit]) with BlazeFace (the model the catch loop already bundles): the head's
 * rectangle is cut out, laid on a flat ground and searched for one face. Null from [refine] = keep the guess.
 * Runs once per pet (off the main thread); [close] frees the model.
 */
class FaceFinder(ctx: Context, private val minScore: Float) : AutoCloseable {
    private val det: FaceDetector? = runCatching {
        FaceDetector.createFromOptions(ctx, FaceDetector.FaceDetectorOptions.builder()
            .setBaseOptions(BaseOptions.builder().setModelAssetPath("models/blaze_face_short_range.tflite").build())
            .setRunningMode(RunningMode.IMAGE).setMinDetectionConfidence(0.4f).build())
    }.getOrNull()

    fun refine(src: Bitmap, h: Head): Face? {
        val d = det ?: return null
        val pad = 0.2f
        val rw = h.rect[2] - h.rect[0] + 1; val rh = h.rect[3] - h.rect[1] + 1
        val x0 = max(0, (h.rect[0] - pad * rw).roundToInt()); val y0 = max(0, (h.rect[1] - pad * rh).roundToInt())
        val x1 = min(src.width, (h.rect[2] + 1 + pad * rw).roundToInt()); val y1 = min(src.height, (h.rect[3] + 1 + pad * rh).roundToInt())
        if (x1 - x0 < 16 || y1 - y0 < 16) return null
        val crop = Bitmap.createBitmap(x1 - x0, y1 - y0, Bitmap.Config.ARGB_8888)
        Canvas(crop).apply { drawColor(0xFFDCD6CC.toInt()); drawBitmap(src, -x0.toFloat(), -y0.toFloat(), null) }
        val img = BitmapImageBuilder(crop).build()
        try {
            val g = h.guess
            val gx = (g.cx - x0); val gy = (g.top + g.bottom) / 2 - y0
            // the detection nearest the guessed face centre
            val best = d.detect(img).detections().minByOrNull {
                val b = it.boundingBox(); abs(b.centerX() - gx) + abs(b.centerY() - gy)
            } ?: return null
            if ((best.categories().firstOrNull()?.score() ?: 0f) < minScore) return null
            val b = best.boundingBox()
            if (b.width() < g.w * 0.4f || b.width() > g.w * 2.2f) return null   // not this head
            val kp = best.keypoints().orElse(null)
            if (kp == null || kp.size < 4) return Face.ofBox(x0 + b.left, x0 + b.right, y0 + b.top, y0 + b.bottom, g.headTop, 0.35f, 0.62f, 0.80f)
            fun px(i: Int) = x0 + kp[i].x() * crop.width
            fun py(i: Int) = y0 + kp[i].y() * crop.height
            val (a, c) = if (px(0) < px(1)) 0 to 1 else 1 to 0   // image left eye first
            return Face.ofPoints(px(a), py(a), px(c), py(c), py(2), py(3), g.headTop).takeIf { it.fits(g) }
        } finally { img.close(); crop.recycle() }
    }

    override fun close() { det?.close() }
}
