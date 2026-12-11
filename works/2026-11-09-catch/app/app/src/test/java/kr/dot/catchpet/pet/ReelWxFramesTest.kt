package kr.dot.catchpet.pet

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Rect
import kr.dot.catchpet.ai.Sheet
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Reel tool, not a check: the photo pet's weather act drawn by the app's own WxActView, frame by frame, as transparent
 * PNGs for the reel's home.html (reel v12). Runs only with REEL_WX_OUT=<dir> (and REEL_WX_SHEET=<12-cell sheet>).
 * Each PNG is 4s x 3.4s with the pet's s px box at (1.5s, 1.6s); meta.json gives s, the box corner and frame counts.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReelWxFramesTest {
    @Test fun export() {
        val out = System.getenv("REEL_WX_OUT")
        assumeTrue(out != null)
        val dir = File(out!!); dir.mkdirs()
        val look = PetLook(Sheet.cells(BitmapFactory.decodeFile(System.getenv("REEL_WX_SHEET")), twelve = true))
        val ctx = org.robolectric.RuntimeEnvironment.getApplication()
        val zip = java.util.zip.ZipFile(File("../../wx3d/wear.zip"))
        val rig = WxProps.parse(File("src/main/assets/wx-props.json").readText())
        fun frames(key: String, kind: String) = generateSequence(0) { it + 1 }
            .map { zip.getEntry("wear-$key-$kind-%02d.webp".format(it)) }.takeWhile { it != null }
            .map { e -> zip.getInputStream(e).use(BitmapFactory::decodeStream)!! }.toList()
        val s = 336; val ox = (1.5f * s).toInt(); val oy = (1.6f * s).toInt(); val cw = 4 * s; val ch = (3.4f * s).toInt()
        val r = Rect(ox, oy, ox + s, oy + s)
        val fs = look.faces(s.toFloat(), 1)   // in the pet box, as PetService.photoFaces gives them
        val meta = StringBuilder("{\"s\":$s,\"ox\":$ox,\"oy\":$oy,\"w\":$cw,\"h\":$ch,\"fps\":${WxPack.FPS}")
        for (key in System.getenv("REEL_WX_KEYS")?.split(",") ?: listOf("snow", "rain", "sun")) {
            val v = WxActView(ctx, Weather.of(key)!!, frames(key, "act"), frames(key, "loop"), r, look.frontHeight(s.toFloat()), fs, photo = look.front(), rig = rig)
            val p = v.params()
            check(p.x >= 0 && p.y >= 0 && p.x + p.width <= cw && p.y + p.height <= ch) { "$key window ${p.x},${p.y} ${p.width}x${p.height} outside $cw x $ch" }
            val n = (v.lengthMs * WxPack.FPS / 1000).toInt()
            for (i in 0 until n) {
                val bmp = Bitmap.createBitmap(cw, ch, Bitmap.Config.ARGB_8888)
                val c = Canvas(bmp); c.translate(p.x.toFloat(), p.y.toFloat()); v.drawAt(c, i * 1000L / WxPack.FPS)
                File(dir, "$key-%03d.png".format(i)).outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                bmp.recycle()
            }
            meta.append(",\"$key\":$n")
            v.recycle()
        }
        File(dir, "meta.json").writeText(meta.append("}").toString())
    }
}
