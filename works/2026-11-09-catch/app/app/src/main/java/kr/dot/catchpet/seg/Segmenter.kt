package kr.dot.catchpet.seg

import android.content.Context
import android.graphics.Bitmap
import android.graphics.RectF
import android.util.Log
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.framework.image.ByteBufferExtractor
import com.google.mediapipe.framework.image.MPImage
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.components.containers.Detection
import com.google.mediapipe.tasks.components.containers.NormalizedKeypoint
import com.google.mediapipe.tasks.vision.facedetector.FaceDetector
import com.google.mediapipe.tasks.vision.imageclassifier.ImageClassifier
import com.google.mediapipe.tasks.vision.interactivesegmenter.InteractiveSegmenter
import com.google.mediapipe.tasks.vision.imagesegmenter.ImageSegmenter
import com.google.mediapipe.tasks.vision.objectdetector.ObjectDetector
import kr.dot.catchpet.game.Box
import kr.dot.catchpet.game.Mask
import kr.dot.catchpet.game.Tracker
import java.nio.ByteOrder
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Finds real people / dogs / cats (research/seg-compare.md): DeepLab v3 confidence masks at 0.3 on the 90x160 grid;
 * when a kind's mask is empty, an ellipse inside the EfficientDet box stands in; a Tracker holds each kind's last
 * mask for 4 missed frames. A person counts only with a face inside it (BlazeFace short range, operator 11-13: legs
 * alone were caught as a person; faces farther than ~2 m are missed). Everything model-side runs on ONE thread
 * (plan R16): the 300 ms loop and [onThread] jobs. The loop runs the box detector only every other pass (battery).
 * Small pets no detector class covers (hamster, rabbit, turtle, fish, guinea pig, lizard; research/small-animals.md):
 * every 4th pass with no other animal, the detector's boxes of any class are cropped and classified (EfficientNet-Lite0
 * int8, group score >= 0.15), and magic touch at the best box's centre, clipped to the box, gives the mask.
 */
class Segmenter(private val ctx: Context) {
    private val exec = Executors.newSingleThreadScheduledExecutor { Thread(it, "segmenter") }
    private var seg: ImageSegmenter? = null
    private var det: ObjectDetector? = null
    private var face: FaceDetector? = null
    private var cls: ImageClassifier? = null
    private var touch: InteractiveSegmenter? = null
    private var pass = 0
    // cat and dog share one tracker: DeepLab flips one animal between the two channels (seg-compare.md),
    // two trackers would hold a stale twin of the same animal
    private val people = Tracker(4)
    private val animals = Tracker(4)
    private val speciesVote = SpeciesVote()

    /** The tracked masks of the latest loop frame (grid ScreenMap.GRID_W x GRID_H, covering the upright frame). */
    @Volatile var masks: List<Mask> = emptyList(); internal set

    /** The masks steady enough to name on screen ("○○ 찾았다!"): operator 11-29 saw it pop up over an empty view. */
    @Volatile var sure: List<Mask> = emptyList(); internal set

    /** While the app is in the background the loop skips (review M3): no model runs on a stale frame. */
    @Volatile var paused = false

    /** A card or a consent covers the screen: nothing to find until it closes (heat review 11-28). */
    @Volatile var idle = false

    /** Segments [frames]() every 300 ms on the model thread. */
    fun start(frames: () -> Bitmap?) {
        SmallPetModel.fetch(ctx)   // first open: fetch the small-pet model in the background
        lateinit var tick: Runnable
        tick = Runnable {
            if (closed) return@Runnable
            try {
                val f = if (paused || idle) null else frames()
                if (f != null) {
                    val n = pass++
                    val trackedAnimal = masks.firstOrNull { it.kind != Mask.Kind.PERSON }
                    val raw = run(f, full = n % 2 == 0, pets = n % 4 == 0,
                        animalCrop = trackedAnimal?.takeIf { n % 2 == 1 })
                    if (raw.isNotEmpty()) seenAt = System.currentTimeMillis()
                    val p = people.update(raw.firstOrNull { it.kind == Mask.Kind.PERSON })
                    // every animal kind (aae8da56 "catch every real animal" left this at DOG|CAT: horse-channel dogs and small pets never showed)
                    val found = raw.firstOrNull { it.kind != Mask.Kind.PERSON }
                    val species = speciesVote.update(found?.dexKind)
                    val tracked = animals.update(found)
                    val a = tracked?.let { animalMask(it.w, it.h, it.bits, species ?: it.dexKind) }
                    if (a == null) speciesVote.clear()
                    masks = listOfNotNull(p, a)
                    sure = listOfNotNull(p?.takeIf { people.steady && it.area >= LABEL_AREA }, a?.takeIf { animals.steady && it.area >= LABEL_AREA })
                }
            } catch (e: Exception) {
                Log.w(TAG, "segment failed", e)
            }
            // heat review 11-15: an empty view is checked half as often
            val quiet = System.currentTimeMillis() - seenAt > 2000
            if (!closed && !exec.isShutdown) runCatching { exec.schedule(tick, if (quiet) 600L else 300L, TimeUnit.MILLISECONDS) }
        }
        exec.schedule(tick, 0, TimeUnit.MILLISECONDS)
    }

    /** Runs [block] on the model thread, after any loop pass in progress. */
    fun <T> onThread(block: () -> T): Future<T> = exec.submit(Callable(block))

    /**
     * Raw masks of one upright frame (no tracking): at most one PERSON and one animal (DOG|CAT|ANIMAL). Model thread only.
     * The frame is scaled to long side 320 first (DeepLab works at 257 px anyway; the grid is 90x160).
     * full = false skips the box detector fallback (the loop's odd passes; the Tracker bridges them);
     * pets = true also looks for small pets when no other animal was found.
     */
    fun run(frame: Bitmap, full: Boolean = true, pets: Boolean = full, faces: Boolean = true, animalCrop: Mask? = null): List<Mask> {
        val s = 320f / max(frame.width, frame.height)
        val small = if (s < 1f) Bitmap.createScaledBitmap(frame, (frame.width * s).roundToInt(), (frame.height * s).roundToInt(), true) else frame
        val img = BitmapImageBuilder(small).build()
        val gw = ScreenMap.GRID_W; val gh = ScreenMap.GRID_H
        val person = BooleanArray(gw * gh); val animal = BooleanArray(gw * gh)
        val sums = FloatArray(ANIMALS.size)
        val animalConf = Array(ANIMALS.size) { FloatArray(gw * gh) }
        val res = segmenter().segment(img)
        val conf = res.confidenceMasks().orElse(null)
        if (conf != null) {
            val w = conf[PERSON].width; val h = conf[PERSON].height
            val per = floats(conf[PERSON])
            val ch = ANIMALS.map { floats(conf[it.first]) }
            for (gy in 0 until gh) for (gx in 0 until gw) {
                val i = ((gy + 0.5f) * h / gh).toInt() * w + ((gx + 0.5f) * w / gw).toInt()
                val k = gy * gw + gx
                if (per[i] > THRESHOLD) person[k] = true
                for (c in ch.indices) animalConf[c][k] = ch[c][i]
            }
            conf.forEach { it.close() }
        }
        animalCrop?.box?.let { b ->
            val bounds = LiveCrop.animal(b, animalCrop.w, animalCrop.h, frame.width, frame.height)
            val crop = Bitmap.createBitmap(frame, bounds.left, bounds.top, bounds.width, bounds.height)
            val k = 320f / max(crop.width, crop.height)
            val scaled = if (k < 1f) Bitmap.createScaledBitmap(crop, (crop.width * k).roundToInt(), (crop.height * k).roundToInt(), true) else crop
            val ci = BitmapImageBuilder(scaled).build()
            try {
                segmenter().segment(ci).confidenceMasks().orElse(null)?.let { cm ->
                    try {
                        val cw = cm[0].width; val ch = cm[0].height
                        val channels = ANIMALS.map { floats(cm[it.first]) }
                        for (gy in 0 until gh) for (gx in 0 until gw) {
                            val i = bounds.index(gx, gy, gw, gh, frame.width, frame.height, cw, ch) ?: continue
                            for (c in channels.indices) animalConf[c][gy * gw + gx] = channels[c][i]
                        }
                    } finally { cm.forEach { it.close() } }
                }
            } finally { ci.close(); if (scaled !== crop) scaled.recycle(); if (crop !== frame) crop.recycle() }
        }
        for (i in animal.indices) {
            var sum = 0f
            for (c in animalConf.indices) sum += animalConf[c][i]
            if (sum > THRESHOLD) {
                animal[i] = true
                for (c in animalConf.indices) sums[c] += animalConf[c][i]
            }
        }
        val out = mutableListOf<Mask>()
        val p = Mask(gw, gh, person, Mask.Kind.PERSON)
        val a = animalMask(gw, gh, animal, ANIMALS[sums.indices.maxBy { sums[it] }].second)
        if (p.area > 0) out += p
        if (a.area > 0) out += a
        var detsCache: List<Detection>? = null
        fun dets() = detsCache ?: detector().detect(img).detections().also { detsCache = it }
        if (full && (p.area == 0 || a.area == 0)) {
            // the detector fills in only the kinds DeepLab missed this frame
            fun best(vararg names: String) = dets().filter { d ->
                d.categories().firstOrNull()?.let { it.categoryName() in names && it.score() >= DET_SCORE } == true
            }.maxByOrNull { it.categories()[0].score() }
            fun box(d: com.google.mediapipe.tasks.components.containers.Detection): Box {
                val r = d.boundingBox()
                return Box(
                    (r.left / small.width * gw).toInt(), (r.top / small.height * gh).toInt(),
                    (r.right / small.width * gw).toInt(), (r.bottom / small.height * gh).toInt(),
                )
            }
            if (p.area == 0) best("person")?.let { out += Mask.ellipseIn(gw, gh, box(it), Mask.Kind.PERSON) }
            if (a.area == 0) best(*DET_ANIMALS)?.let {
                val e = Mask.ellipseIn(gw, gh, box(it), Mask.Kind.ANIMAL)
                out += animalMask(gw, gh, e.bits, it.categories()[0].categoryName())
            }
        }
        if (pets && out.none { it.kind != Mask.Kind.PERSON }) smallPet(small, img, dets())?.let { out += it }
        if (faces) out.firstOrNull { it.kind == Mask.Kind.PERSON }?.let { pm ->
            if (!faceIn(frame, pm)) out.remove(pm)
        }
        img.close()
        if (small !== frame) small.recycle()
        return out.filter { it.area > 0 }
    }

    /** A small pet in one of the detector's boxes (any class), or null. */
    private fun smallPet(bmp: Bitmap, img: MPImage, dets: List<Detection>): Mask? {
        val classifier = classifier() ?: return null
        val gw = ScreenMap.GRID_W; val gh = ScreenMap.GRID_H
        val cands = dets.filter { d ->
            val c = d.categories()[0]
            !(c.score() >= DET_SCORE && c.categoryName() in listOf("person", "cat", "dog"))
        }.sortedByDescending { it.categories()[0].score() }.take(2)
        var best: Triple<RectF, String, Float>? = null
        for (d in cands) {
            val r = d.boundingBox()
            val l = max(0f, r.left - r.width() * 0.1f).toInt(); val t = max(0f, r.top - r.height() * 0.1f).toInt()
            val rr = min(bmp.width.toFloat(), r.right + r.width() * 0.1f).toInt(); val bb = min(bmp.height.toFloat(), r.bottom + r.height() * 0.1f).toInt()
            if (rr - l < 12 || bb - t < 12) continue
            val crop = Bitmap.createBitmap(bmp, l, t, rr - l, bb - t)
            val ci = BitmapImageBuilder(crop).build()
            val res = classifier.classify(ci)
            ci.close(); crop.recycle()
            val scores = HashMap<String, Float>()
            for (c in res.classificationResult().classifications().firstOrNull()?.categories().orEmpty()) {
                SMALL_LABELS[c.categoryName()]?.let { scores[it] = (scores[it] ?: 0f) + c.score() }
            }
            val top = scores.maxByOrNull { it.value } ?: continue
            if (top.value >= SMALL_SCORE && (best == null || top.value > best.third)) best = Triple(r, top.key, top.value)
        }
        val (r, species, _) = best ?: return null
        val box = Box(
            max(0, ((r.left - r.width() * 0.1f) / bmp.width * gw).toInt()), max(0, ((r.top - r.height() * 0.1f) / bmp.height * gh).toInt()),
            min(gw - 1, ((r.right + r.width() * 0.1f) / bmp.width * gw).toInt()), min(gh - 1, ((r.bottom + r.height() * 0.1f) / bmp.height * gh).toInt()),
        )
        val roi = InteractiveSegmenter.RegionOfInterest.create(NormalizedKeypoint.create(r.centerX() / bmp.width, r.centerY() / bmp.height))
        val bits = BooleanArray(gw * gh)
        touch().segment(img, roi).categoryMask().orElse(null)?.let { m ->
            val w = m.width; val h = m.height
            val buf = ByteBufferExtractor.extract(m)
            // magic touch: category 0 = the touched thing; keep it inside the (padded) box so it cannot leak into weeds
            for (gy in box.y0..box.y1) for (gx in box.x0..box.x1) {
                val i = ((gy + 0.5f) * h / gh).toInt() * w + ((gx + 0.5f) * w / gw).toInt()
                if (buf.get(i).toInt() == 0) bits[gy * gw + gx] = true
            }
            m.close()
        }
        val area = bits.count { it }
        // an empty or box-filling touch is no shape at all: the ellipse in the box stands in
        val shaped = if (area < 6 || area > box.w * box.h * 0.95f) Mask.ellipseIn(gw, gh, box, Mask.Kind.ANIMAL).bits else bits
        return Mask(gw, gh, shaped, Mask.Kind.ANIMAL, species = species)
    }

    /** Stops the loop and frees the models (on their own thread). */
    @Volatile private var closed = false

    fun close() {
        closed = true   // review 11-15: a delayed tick still ran after shutdown and rebuilt (leaked) every model
        exec.execute {
            seg?.close(); det?.close(); face?.close(); cls?.close(); touch?.close(); selfieSmall?.close(); selfieSmall = null
            seg = null; det = null; face = null; cls = null; touch = null
        }
        exec.shutdown()
    }

    private fun segmenter(): ImageSegmenter = seg ?: ImageSegmenter.createFromOptions(
        ctx,
        ImageSegmenter.ImageSegmenterOptions.builder()
            .setBaseOptions(BaseOptions.builder().setModelAssetPath("models/deeplab_v3.tflite").build())
            .setRunningMode(RunningMode.IMAGE)
            .setOutputConfidenceMasks(true)
            .setOutputCategoryMask(false)
            .build(),
    ).also { seg = it }

    private fun detector(): ObjectDetector = det ?: ObjectDetector.createFromOptions(
        ctx,
        ObjectDetector.ObjectDetectorOptions.builder()
            .setBaseOptions(BaseOptions.builder().setModelAssetPath("models/efficientdet_lite0.tflite").build())
            .setRunningMode(RunningMode.IMAGE)
            .setScoreThreshold(0.1f)   // weak boxes of any class are small-pet candidates; kinds need DET_SCORE
            .setMaxResults(5)
            .build(),
    ).also { det = it }

    /** null until the downloaded model is here (operator 11-29: not in the APK, -5.4 MB). */
    private fun classifier(): ImageClassifier? {
        cls?.let { return it }
        val f = SmallPetModel.file(ctx)
        if (!f.isFile) { SmallPetModel.fetch(ctx); return null }
        return runCatching {
            ImageClassifier.createFromOptions(
                ctx,
                ImageClassifier.ImageClassifierOptions.builder()
                    .setBaseOptions(BaseOptions.builder().setModelAssetPath(f.absolutePath).build())
                    .setRunningMode(RunningMode.IMAGE)
                    .setMaxResults(10)
                    .build(),
            )
        }.onFailure { Log.w(TAG, "small-pet model", it); SmallPetModel.failed(ctx) }.getOrNull()?.also { cls = it }
    }

    private fun touch(): InteractiveSegmenter = touch ?: InteractiveSegmenter.createFromOptions(
        ctx,
        InteractiveSegmenter.InteractiveSegmenterOptions.builder()
            .setBaseOptions(BaseOptions.builder().setModelAssetPath("models/magic_touch.tflite").build())
            .setOutputCategoryMask(true)
            .setOutputConfidenceMasks(false)
            .build(),
    ).also { touch = it }

    private fun faceDetector(): FaceDetector = face ?: FaceDetector.createFromOptions(
        ctx,
        FaceDetector.FaceDetectorOptions.builder()
            .setBaseOptions(BaseOptions.builder().setModelAssetPath("models/blaze_face_short_range.tflite").build())
            .setRunningMode(RunningMode.IMAGE)
            .setMinDetectionConfidence(0.5f)
            .build(),
    ).also { face = it }

    /**
     * Is there a face inside this person? Checked on the full-resolution frame cut to the person's box + 20 %
     * (review 11-15: on the 320 px frame a face on a TV or 2 m away scores under the 0.5 cut, 0/30; on the crop 30/30).
     */
    private fun faceIn(frame: Bitmap, pm: Mask): Boolean {
        val b = pm.box ?: return false
        // the same person a moment ago had a face: no need to look again for 1 s (heat review 11-15)
        val now = System.currentTimeMillis()
        val last = faceBox
        if (last != null && now - faceAt < 1000 && overlaps(last, b)) return true
        return faceCheck(frame, pm, b).also { if (it) { faceBox = b; faceAt = now } else faceBox = null }
    }
    private var faceBox: Box? = null
    private var faceAt = 0L
    @Volatile private var seenAt = 0L
    private fun overlaps(a: Box, b: Box): Boolean {
        val iw = min(a.x1, b.x1) - max(a.x0, b.x0); val ih = min(a.y1, b.y1) - max(a.y0, b.y0)
        if (iw <= 0 || ih <= 0) return false
        return iw * ih * 2 > min(a.w * (a.y1 - a.y0 + 1), b.w * (b.y1 - b.y0 + 1))
    }

    private fun faceCheck(frame: Bitmap, pm: Mask, b: Box): Boolean {
        if (faceCount(frame, pm, b) > 0) return true
        val head = LiveCrop.head(b, pm.w, pm.h, frame.width, frame.height)
        if (head.width < 16 || head.height < 16) return false
        val crop = Bitmap.createBitmap(frame, head.left, head.top, head.width, head.height)
        val img = BitmapImageBuilder(crop).build()
        return try { faceDetector().detect(img).detections().isNotEmpty() }
        finally { img.close(); if (crop !== frame) crop.recycle() }
    }

    /** Faces in this person piece on the sharp crop (segmenter thread only); 0 when too small. */
    fun faces(frame: Bitmap, pm: Mask): Int = pm.box?.let { faceCount(frame, pm, it) } ?: 0

    private fun faceCount(frame: Bitmap, pm: Mask, b: Box): Int {
        val sx = frame.width.toFloat() / pm.w; val sy = frame.height.toFloat() / pm.h
        val mx = b.w * sx * 0.2f; val my = b.h * sy * 0.2f
        val l = max(0, (b.x0 * sx - mx).toInt()); val t = max(0, (b.y0 * sy - my).toInt())
        val r = min(frame.width, ((b.x1 + 1) * sx + mx).roundToInt()); val bt = min(frame.height, ((b.y1 + 1) * sy + my).roundToInt())
        if (r - l < 8 || bt - t < 8) return 0
        var crop = Bitmap.createBitmap(frame, l, t, r - l, bt - t)
        val k = 640f / max(crop.width, crop.height)
        if (k < 1f) crop = Bitmap.createScaledBitmap(crop, (crop.width * k).roundToInt(), (crop.height * k).roundToInt(), true)
        val img = BitmapImageBuilder(crop).build()
        val ks = crop.width.toFloat() / (r - l)
        return try {
            faceDetector().detect(img).detections().count { d ->
                val bb = d.boundingBox()
                val gx = ((l + bb.centerX() / ks) / sx).toInt(); val gy = ((t + bb.centerY() / ks) / sy).toInt()
                (-1..1).any { dy -> (-1..1).any { dx -> pm.at(gx + dx, gy + dy) } }   // review 11-15: faces off the piece don't count
            }
        } finally { img.close() }
    }

    /** Magic touch keeps the claw's piece; groups and failed touches use the bundled small selfie model. */
    fun personAlpha(frame: Bitmap, src: android.graphics.Rect, tip: android.graphics.PointF? = null): Pair<Bitmap, android.graphics.Rect>? {
        if (tip != null) {
            runCatching { personTouch(frame, src, tip) }.onFailure { Log.w(TAG, "person touch", it) }
                .getOrNull()?.let { return it }
        }
        val s = selfieSmall ?: runCatching {
            ImageSegmenter.createFromOptions(ctx, ImageSegmenter.ImageSegmenterOptions.builder()
                .setBaseOptions(BaseOptions.builder().setModelAssetPath("models/selfie_segmenter.tflite").build())
                .setRunningMode(RunningMode.IMAGE).setOutputConfidenceMasks(true).setOutputCategoryMask(false).build())
        }.onFailure { Log.w(TAG, "person model", it) }.getOrNull()?.also { selfieSmall = it } ?: return null
        val crop = Bitmap.createBitmap(frame, src.left, src.top, src.width(), src.height())
        val img = BitmapImageBuilder(crop).build()
        try {
            val conf = s.segment(img).confidenceMasks().orElse(null) ?: return null
            val bg = conf[0]; val w = bg.width; val h = bg.height
            val person = floats(bg)
            conf.forEach { it.close() }
            // one person grabbed: only the piece the claw touched (operator 11-29: stray blobs and a second person came
            // along). A group (no tip) keeps every piece.
            val keep = tip?.let { t ->
                val sx = ((t.x - src.left) / src.width() * w).toInt().coerceIn(0, w - 1)
                val sy = ((t.y - src.top) / src.height() * h).toInt().coerceIn(0, h - 1)
                AnimalCut.piece(BooleanArray(w * h) { person[it] > 0.5f }, w, h, sx, sy)
            }?.let { k -> Mask(w, h, k, Mask.Kind.PERSON).grown(2).bits }
            val px = IntArray(w * h) { i ->
                val p = if (keep != null && !keep[i]) 0f else ((person[i] - 0.3f) / 0.4f).coerceIn(0f, 1f)
                ((p * p * (3 - 2 * p)) * 255).roundToInt() shl 24
            }
            val small = Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
            return Bitmap.createScaledBitmap(small, src.width(), src.height(), true).also { if (it !== small) small.recycle() } to src
        } finally { img.close(); if (crop !== frame) crop.recycle() }
    }
    private var selfieSmall: ImageSegmenter? = null

    /** The cut and the frame rect it covers: [box] widened to the touched piece's real extent (the live box clips). */
    private fun personTouch(frame: Bitmap, box: android.graphics.Rect, tip: android.graphics.PointF): Pair<Bitmap, android.graphics.Rect>? {
        val fw = frame.width.toFloat(); val fh = frame.height.toFloat()
        val s = 720f / max(frame.width, frame.height)
        val small = if (s < 1f) Bitmap.createScaledBitmap(frame, (fw * s).roundToInt(), (fh * s).roundToInt(), true) else frame
        val img = BitmapImageBuilder(small).build()
        val roi = InteractiveSegmenter.RegionOfInterest.create(NormalizedKeypoint.create(
            (tip.x / fw).coerceIn(0f, 1f), (tip.y / fh).coerceIn(0f, 1f)))
        val m = try { touch().segment(img, roi).categoryMask().orElse(null) }
            finally { img.close(); if (small !== frame) small.recycle() } ?: return null
        val tw = m.width; val th = m.height
        val touched = try {
            val buf = ByteBufferExtractor.extract(m)
            FloatArray(tw * th) { if (buf.get(it).toInt() == 0) 1f else 0f }
        } finally { m.close() }
        val src = android.graphics.Rect(box)
        AnimalCut.touchedExtent(touched, tw, th, (tip.x * tw / fw).toInt(), (tip.y * th / fh).toInt(), frame.width, frame.height)?.let {
            src.union(it[0], it[1], it[2], it[3])
        }
        val x0 = (src.left * tw / fw).toInt(); val y0 = (src.top * th / fh).toInt()
        val ow = max(1, (src.right * tw / fw).toInt() - x0); val oh = max(1, (src.bottom * th / fh).toInt() - y0)
        val seed = floatArrayOf((tip.x - src.left) / src.width(), (tip.y - src.top) / src.height())
        val a = AnimalCut.combine(touched, tw, th, x0, y0, ow, oh, floatArrayOf(0f), 1, 1, seed) ?: return null
        val bmp = Bitmap.createBitmap(IntArray(ow * oh) { (a[it] * 255).roundToInt() shl 24 }, ow, oh, Bitmap.Config.ARGB_8888)
        return Bitmap.createScaledBitmap(bmp, src.width(), src.height(), true).also { if (it !== bmp) bmp.recycle() } to src
    }

    /**
     * The grabbed animal's alpha for the frame cut to [src] (its box + 15 %), [inner] the raw box, [claw] the claw
     * tip (all frame px): DeepLab once on the crop, magic touch once on the whole frame (long side <= 720), combined
     * by [AnimalCut]. null = use the grid cut. Model thread only; reuses the loop's two models.
     */
    fun animalAlpha(frame: Bitmap, src: android.graphics.Rect, inner: android.graphics.Rect, claw: android.graphics.PointF?): Bitmap? {
        val t0 = System.currentTimeMillis()
        val fw = frame.width.toFloat(); val fh = frame.height.toFloat()
        val crop = Bitmap.createBitmap(frame, src.left, src.top, src.width(), src.height())
        val ci = BitmapImageBuilder(crop).build()
        val masks = try { segmenter().segment(ci).confidenceMasks().orElse(null) } finally { ci.close(); crop.recycle() } ?: return null
        val cw = masks[0].width; val ch = masks[0].height
        val conf = FloatArray(cw * ch)
        for ((c, _) in ANIMALS) { val f = floats(masks[c]); for (i in conf.indices) conf[i] += f[i] }
        for (i in conf.indices) conf[i] = min(1f, conf[i])
        masks.forEach { it.close() }
        fun nx(x: Int) = (x - src.left).toFloat() / src.width()
        fun ny(y: Int) = (y - src.top).toFloat() / src.height()
        val seed = AnimalCut.seed(conf, cw, ch, floatArrayOf(nx(inner.left), ny(inner.top), nx(inner.right), ny(inner.bottom)),
            claw?.let { floatArrayOf((it.x - src.left) / src.width(), (it.y - src.top) / src.height()) })
        val s = 720f / max(frame.width, frame.height)
        val small = if (s < 1f) Bitmap.createScaledBitmap(frame, (fw * s).roundToInt(), (fh * s).roundToInt(), true) else frame
        val img = BitmapImageBuilder(small).build()
        val roi = InteractiveSegmenter.RegionOfInterest.create(NormalizedKeypoint.create(
            (src.left + seed[0] * src.width()) / fw, (src.top + seed[1] * src.height()) / fh))
        val m = try { touch().segment(img, roi).categoryMask().orElse(null) } finally { img.close(); if (small !== frame) small.recycle() } ?: return null
        val tw = m.width; val th = m.height
        val buf = ByteBufferExtractor.extract(m)
        val touched = FloatArray(tw * th) { if (buf.get(it).toInt() == 0) 1f else 0f }   // category 0 = the touched thing
        m.close()
        val kx = tw / fw; val ky = th / fh
        val x0 = (src.left * kx).toInt(); val y0 = (src.top * ky).toInt()
        val ow = max(1, (src.right * kx).toInt() - x0); val oh = max(1, (src.bottom * ky).toInt() - y0)
        val a = AnimalCut.combine(touched, tw, th, x0, y0, ow, oh, conf, cw, ch, seed)
        Log.i(TAG, "animalAlpha ${System.currentTimeMillis() - t0} ms ${if (a == null) "fallback" else "ok"}")
        a ?: return null
        val px = IntArray(ow * oh) { (a[it] * 255).roundToInt() shl 24 }
        val bmp = Bitmap.createBitmap(px, ow, oh, Bitmap.Config.ARGB_8888)
        return Bitmap.createScaledBitmap(bmp, src.width(), src.height(), true).also { if (it !== bmp) bmp.recycle() }
    }

    private fun floats(m: MPImage): FloatArray {
        val fb = ByteBufferExtractor.extract(m).order(ByteOrder.nativeOrder()).asFloatBuffer()
        return FloatArray(fb.remaining()).also { fb.get(it) }
    }

    companion object {
        private const val TAG = "Segmenter"
        const val PERSON = 15
        const val THRESHOLD = 0.3f
        /** Grid cells (of 90x160) a mask needs before it gets a label: ~0.7% of the view. */
        const val LABEL_AREA = 100
        const val DET_SCORE = 0.3f     // a detector box names a kind only from this score
        const val SMALL_SCORE = 0.15f  // int8 classifier group score (negatives stayed <= 0.07, research/small-animals.md)
        /** ImageNet labels -> the small pet species word (research/small-animals.md). */
        val SMALL_LABELS: Map<String, String> = buildMap {
            put("hamster", "hamster"); put("guinea pig", "guinea pig")
            for (l in listOf("wood rabbit", "hare", "Angora")) put(l, "rabbit")
            for (l in listOf("box turtle", "mud turtle", "terrapin", "loggerhead", "leatherback turtle")) put(l, "turtle")
            for (l in listOf("goldfish", "tench", "anemone fish", "rock beauty", "puffer", "lionfish", "eel", "coho", "sturgeon", "gar", "barracouta")) put(l, "fish")
            for (l in listOf("common iguana", "American chameleon", "whiptail", "agama", "frilled lizard", "alligator lizard",
                "Gila monster", "green lizard", "African chameleon", "Komodo dragon", "banded gecko")) put(l, "lizard")
        }
        /** DeepLab v3 (PASCAL VOC) animal channels and their species words. */
        val ANIMALS = listOf(8 to "cat", 12 to "dog", 3 to "bird", 10 to "cow", 13 to "horse", 17 to "sheep")
        /** EfficientDet-Lite0 (COCO) animal labels; "bear" is the animal, "teddy bear" is not on the list. */
        val DET_ANIMALS = arrayOf("cat", "dog", "bird", "horse", "sheep", "cow", "elephant", "bear", "zebra", "giraffe")

        fun animalMask(gw: Int, gh: Int, bits: BooleanArray, species: String): Mask = when (species) {
            "cat" -> Mask(gw, gh, bits, Mask.Kind.CAT)
            "dog" -> Mask(gw, gh, bits, Mask.Kind.DOG)
            else -> Mask(gw, gh, bits, Mask.Kind.ANIMAL, species = species)
        }
    }
}
