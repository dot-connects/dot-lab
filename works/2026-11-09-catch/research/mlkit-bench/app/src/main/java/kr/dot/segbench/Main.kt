package kr.dot.segbench

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import android.util.Log
import com.google.android.gms.common.moduleinstall.ModuleInstall
import com.google.android.gms.common.moduleinstall.ModuleInstallRequest
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import java.io.File
import java.nio.FloatBuffer
import kotlin.concurrent.thread

/**
 * Bench: every PNG/JPG in files/in is segmented by ML Kit Subject Segmentation. files/out/NAME.fg.png is the
 * foreground confidence (grey = conf * 255), NAME.sI.png each subject's confidence pasted at its place,
 * files/out/times.csv the times. Logs "BENCH DONE" at the end.
 */
class Main : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        thread { try { run() } catch (e: Exception) { Log.e(TAG, "BENCH FAIL", e) } }
    }

    private fun run() {
        val seg = SubjectSegmentation.getClient(
            SubjectSegmenterOptions.Builder()
                .enableForegroundConfidenceMask()
                .enableMultipleSubjects(SubjectSegmenterOptions.SubjectResultOptions.Builder().enableConfidenceMask().build())
                .build()
        )
        val mi = ModuleInstall.getClient(this)
        val avail = Tasks.await(mi.areModulesAvailable(seg))
        Log.i(TAG, "module available=${avail.areModulesAvailable()}")
        if (!avail.areModulesAvailable()) {
            val r = Tasks.await(mi.installModules(ModuleInstallRequest.newBuilder().addApi(seg).build()))
            Log.i(TAG, "install already=${r.areModulesAlreadyInstalled()}")
        }
        val inDir = File(filesDir, "in")
        val out = File(filesDir, "out").apply { mkdirs() }
        val times = StringBuilder("name,ms,subjects\n")
        val files = inDir.listFiles().orEmpty().filter { it.name.endsWith(".png") || it.name.endsWith(".jpg") }.sortedBy { it.name }
        for (f in files) {
            val bmp = BitmapFactory.decodeFile(f.absolutePath) ?: continue
            var res: com.google.mlkit.vision.segmentation.subject.SubjectSegmentationResult? = null
            var ms = 0L
            for (attempt in 0 until 20) {   // the module may still be arriving: retry for ~100 s
                try {
                    val t0 = System.nanoTime()
                    res = Tasks.await(seg.process(InputImage.fromBitmap(bmp, 0)))
                    ms = (System.nanoTime() - t0) / 1_000_000
                    break
                } catch (e: Exception) { Log.w(TAG, "wait ${f.name}: ${e.message}"); Thread.sleep(5000) }
            }
            val r = res ?: continue
            times.append("${f.name},$ms,${r.subjects.size}\n")
            val base = f.nameWithoutExtension
            r.foregroundConfidenceMask?.let { save(it, bmp.width, bmp.height, 0, 0, bmp.width, bmp.height, File(out, "$base.fg.png")) }
            r.subjects.forEachIndexed { i, s ->
                s.confidenceMask?.let { save(it, s.width, s.height, s.startX, s.startY, bmp.width, bmp.height, File(out, "$base.s$i.png")) }
            }
            Log.i(TAG, "${f.name} $ms ms subjects=${r.subjects.size}")
        }
        File(out, "times.csv").writeText(times.toString())
        Log.i(TAG, "BENCH DONE")
    }

    private fun save(buf: FloatBuffer, w: Int, h: Int, x0: Int, y0: Int, fw: Int, fh: Int, to: File) {
        buf.rewind()
        val px = IntArray(fw * fh) { 0xFF000000.toInt() }
        for (y in 0 until h) for (x in 0 until w) {
            val v = (buf.get() * 255).toInt().coerceIn(0, 255)
            val gx = x0 + x; val gy = y0 + y
            if (gx in 0 until fw && gy in 0 until fh) px[gy * fw + gx] = (0xFF shl 24) or (v shl 16) or (v shl 8) or v
        }
        to.outputStream().use { Bitmap.createBitmap(px, fw, fh, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private companion object { const val TAG = "SegBench" }
}
