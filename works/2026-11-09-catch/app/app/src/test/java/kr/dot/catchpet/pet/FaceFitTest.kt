package kr.dot.catchpet.pet

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import kr.dot.catchpet.ai.Sheet
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Weather props fitted to faces. The silhouette half is asserted; the look is a picture per pet in
 * build/outputs/wxfit/ (six states side by side) to open by eye. Person art (cut from phone screenshots, so not
 * in the repo) is read from $WXFIT_PEOPLE when set: one .png per pet and faces.json (BlazeFace points from the
 * same head crops FaceFinder uses).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FaceFitTest {
    private fun px(b: Bitmap) = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }

    private fun sheet(n: String) = Sheet.cells(BitmapFactory.decodeFile(File("../../out/ai/sheet/$n.png").path)).getValue("front")

    @Test fun twoHeadsSplitAtTheGap() {
        // two 40x60 round blobs 20 px apart
        val w = 100; val h = 60; val p = IntArray(w * h)
        for (y in 0 until h) for (x in 0 until w) if (x in 0..39 || x in 60..99) p[y * w + x] = 0xFF000000.toInt()
        val s = FaceFit.spans(p, w, h, 2)
        assertEquals(2, s.size)
        assertTrue(s[0].last in 39..60 && s[1].first in 39..60)
        val heads = FaceFit.heads(p, w, h, 2)
        assertEquals(2, heads.size)
        assertTrue(heads[0].guess.cx < 40 && heads[1].guess.cx > 60)
    }

    @Test fun renderStates() {
        val arts = LinkedHashMap<String, Pair<Bitmap, Int>>()
        arts["cat"] = sheet("cat") to 1; arts["dog"] = sheet("dog") to 1
        System.getenv("WXFIT_PEOPLE")?.let { dir ->
            for ((n, k) in listOf("kid" to 1, "two" to 2, "poodle" to 1)) File(dir, "$n-t.png").takeIf { it.isFile }?.let { arts[n] = Frames.trim(BitmapFactory.decodeFile(it.path)) to k }
        }
        val faces = System.getenv("WXFIT_PEOPLE")?.let { File(it, "faces.json") }?.takeIf { it.isFile }?.let { JSONObject(it.readText()) }
        val keys = listOf("rain", "cold", "dust", "sun", "snow", "hot")
        val s = 300; val cell = 520
        File("build/outputs/wxfit").mkdirs()
        for ((name, art) in arts) {
            val (bmp, heads) = art
            val look = PetLook(Frames.CELLS.associateWith { bmp })
            val refine: (Bitmap, Head) -> Face? = { _, h ->
                val i = refineIdx++ % heads
                // the app refines only people; an animal keeps the silhouette guess
                if (name == "cat" || name == "dog" || name == "poodle") null else faces?.optJSONArray(name)?.optJSONObject(i)?.let { o ->
                    val a = o.getJSONArray("pts")
                    fun at(i: Int, j: Int) = a.getJSONArray(i).getDouble(j).toFloat()
                    Face.ofPoints(at(0, 0).coerceAtMost(at(1, 0)), if (at(0, 0) < at(1, 0)) at(0, 1) else at(1, 1), at(0, 0).coerceAtLeast(at(1, 0)),
                        if (at(0, 0) < at(1, 0)) at(1, 1) else at(0, 1), at(2, 1), at(3, 1), h.guess.headTop).takeIf { it.fits(h.guess) }
                }
            }
            refineIdx = 0
            val fs = look.faces(s.toFloat(), heads, refine)
            println("FACES $name art=${bmp.width}x${bmp.height} " + fs.joinToString { "[l=%.0f r=%.0f top=%.0f bot=%.0f hTop=%.0f eye=%.0f nose=%.0f mouth=%.0f]".format(it.l, it.r, it.top, it.bottom, it.headTop, it.eyeY, it.noseY, it.mouthY) })
            val shot = Bitmap.createBitmap(cell * 3, cell * 2, Bitmap.Config.ARGB_8888)
            val c = Canvas(shot); c.drawColor(0xFFC9AD92.toInt())
            val paint = Paint(Paint.FILTER_BITMAP_FLAG)
            val unit = maxOf(bmp.width, bmp.height).toFloat()
            for ((i, key) in keys.withIndex()) {
                val ox = (i % 3) * cell + (cell - s) / 2f; val oy = (i / 3) * cell + (cell - s) / 2f + 40
                val k = s / unit
                c.save(); c.translate(ox, oy)
                c.drawBitmap(bmp, null, android.graphics.RectF(s / 2f - bmp.width * k / 2, s - bmp.height * k, s / 2f + bmp.width * k / 2, s.toFloat()), paint)
                Props.draw(c, key, fs, 0f, 0f, s.toFloat(), 1500, 4000)
                c.restore()
            }
            File("build/outputs/wxfit/$name.png").outputStream().use { shot.compress(Bitmap.CompressFormat.PNG, 100, it) }
            renderPropsSet(name, look, fs, s)
        }
    }

    /**
     * The 3D props set (12-11) on the same pet: each state mid-loop (build/outputs/wxfit/<name>-3d.png), and for the
     * first state a strip over the whole act (<name>-3d-rain.png) to see the props stay on the moving picture.
     */
    private fun renderPropsSet(name: String, look: PetLook, fs: List<Face>, s: Int) {
        val ctx = org.robolectric.RuntimeEnvironment.getApplication()
        val zip = java.util.zip.ZipFile(File("../../wx3d/props.zip"))
        val rig = WxProps.parse(File("src/main/assets/wx-props.json").readText())
        fun frames(key: String, kind: String) = generateSequence(0) { it + 1 }
            .map { zip.getEntry("props-$key-$kind-%02d.webp".format(it)) }.takeWhile { it != null }
            .map { e -> zip.getInputStream(e).use(BitmapFactory::decodeStream)!! }.toList()
        fun act(key: String, r: android.graphics.Rect, flip: Boolean = false): WxActView {
            val (pa, pl) = rig.states.getValue(key)
            return WxActView(ctx, Weather.of(key)!!, frames(key, "act"), frames(key, "loop"), r, look.frontHeight(s.toFloat()), fs,
                photo = look.front(), flip = flip, rig = rig, poseAct = pa, poseLoop = pl)
        }
        val cell = 520
        val keys = listOf("rain", "cold", "dust", "sun", "snow", "hot")
        val shot = Bitmap.createBitmap(cell * 3, cell * 2, Bitmap.Config.ARGB_8888)
        val c = Canvas(shot); c.drawColor(0xFFC9AD92.toInt())
        for ((i, key) in keys.withIndex()) {
            val ox = (i % 3) * cell + (cell - s) / 2; val oy = (i / 3) * cell + (cell - s) / 2 + 60
            val v = act(key, android.graphics.Rect(ox, oy, ox + s, oy + s), flip = i == 5)
            val p = v.params()
            val ms = (rig.states.getValue(key).first.size + 3) * 1000L / WxPack.FPS
            c.save(); c.translate(p.x.toFloat(), p.y.toFloat()); v.drawAt(c, ms); c.restore()
            v.recycle()
        }
        File("build/outputs/wxfit/$name-3d.png").outputStream().use { shot.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val n = 8; val w = 340
        val strip = Bitmap.createBitmap(w * n, 460, Bitmap.Config.ARGB_8888)
        val g = Canvas(strip); g.drawColor(0xFFC9AD92.toInt())
        val v = act("rain", android.graphics.Rect(20, 140, 20 + s, 140 + s))
        for (j in 0 until n) {
            val p = v.params()
            g.save(); g.translate(j * w + p.x.toFloat(), p.y.toFloat()); v.drawAt(g, v.lengthMs * j / n); g.restore()
        }
        v.recycle()
        File("build/outputs/wxfit/$name-3d-rain.png").outputStream().use { strip.compress(Bitmap.CompressFormat.PNG, 100, it) }
        zip.close()
    }
    private var refineIdx = 0
}
