package kr.dot.catchpet.seg

import android.content.Context
import android.util.Log
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

/**
 * A model kept out of the APK (operator 11-15 / 11-29: keep the app small), fetched from Google's model storage
 * the first time it is wanted and used from then on. A failed fetch waits a day before the next try.
 */
class Fetched(private val name: String, private val url: String, private val minSize: Long, private val sha256: String? = null) {
    private val busy = AtomicBoolean(false)

    fun file(ctx: Context) = File(ctx.filesDir, "models/$name")

    /** Starts the download in the background unless the model is here or already coming. */
    fun fetch(ctx: Context) {
        val f = file(ctx)
        val prefs = ctx.getSharedPreferences("catchpet", Context.MODE_PRIVATE)
        val failedKey = "fetch_failed_$name"
        if (f.isFile || System.currentTimeMillis() - prefs.getLong(failedKey, 0L) < 24 * 3600_000L) return
        if (!busy.compareAndSet(false, true)) return
        thread(name = "fetch-$name", isDaemon = true) {
            try {
                f.parentFile?.mkdirs()
                val tmp = File(f.parentFile, f.name + ".part")
                val c = URL(url).openConnection() as HttpURLConnection
                c.connectTimeout = 15_000; c.readTimeout = 30_000
                try { c.inputStream.use { i -> tmp.outputStream().use { o -> i.copyTo(o) } } } finally { c.disconnect() }
                if (tmp.length() >= minSize && (sha256 == null || sha256 == digest(tmp)) && tmp.renameTo(f)) Log.i(TAG, "$name ready")
                else { tmp.delete(); prefs.edit().putLong(failedKey, System.currentTimeMillis()).apply() }
            } catch (e: Exception) {
                Log.w(TAG, "$name download failed: ${e.message}")
                prefs.edit().putLong(failedKey, System.currentTimeMillis()).apply()
            } finally { busy.set(false) }
        }
    }

    /** The file arrived but would not load: drop it and wait a day like a failed fetch (review 11-29: no 5 MB loop). */
    fun failed(ctx: Context) {
        file(ctx).delete()
        ctx.getSharedPreferences("catchpet", Context.MODE_PRIVATE).edit().putLong("fetch_failed_$name", System.currentTimeMillis()).apply()
    }

    private fun digest(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { i -> val b = ByteArray(64 * 1024); while (true) { val n = i.read(b); if (n < 0) break; md.update(b, 0, n) } }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    private companion object { const val TAG = "Fetched" }
}

/** The high-res person model for cut-outs (selfie_multiclass_256x256, 16.4 MB); the 0.25 MB selfie model cuts until then. */
val HiRes = Fetched(
    "selfie_multiclass_256x256.tflite",
    "https://storage.googleapis.com/mediapipe-models/image_segmenter/selfie_multiclass_256x256/float32/1/selfie_multiclass_256x256.tflite",
    8_000_000L,
)

/** The small-pet classifier (EfficientNet-Lite0 int8, 5.4 MB): hamsters, rabbits, turtles ... are looked for once it is here. */
val SmallPetModel = Fetched(
    "efficientnet_lite0_int8.tflite",
    "https://storage.googleapis.com/mediapipe-models/image_classifier/efficientnet_lite0/int8/1/efficientnet_lite0.tflite",
    5_000_000L,
    "bc2ffe19c1118de0c0c2a9088992da5589722656e0fba81421385300a4a34b16",
)
