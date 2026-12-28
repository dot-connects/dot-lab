package kr.dot.catchpet.dex

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File

@RunWith(RobolectricTestRunner::class)
class DexTest {
    private val ctx get() = RuntimeEnvironment.getApplication()
    private val png = byteArrayOf(1, 2, 3)

    @Before fun clean() { Dex.root(ctx).deleteRecursively() }

    @Test fun sameCritterMergesAndANewViewAddsAPose() {
        val a = Dex.add(ctx, "critter", null, "monggeul", "dir0")
        val b = Dex.add(ctx, "critter", null, "monggeul", "dir1")   // also front: no new pose
        val c = Dex.add(ctx, "critter", null, "monggeul", "dir4")
        assertEquals(a.id, b.id); assertEquals(a.id, c.id)
        assertEquals(listOf("front", "back"), c.poses)
        assertEquals("몽글", c.name)
        assertEquals(1, Dex.list(ctx).size)
        assertEquals(listOf("front", "front", "side", "back", "back", "back", "side", "front"), (0..7).map { Dex.poseOf("dir$it") })
    }

    @Test fun realCatchesAreNewEntriesNumberedPerKindWithOneRunningNo() {
        val d1 = Dex.add(ctx, "dog", png, null, "front")
        val k = Dex.add(ctx, "critter", null, "ppiyak", "dir2")
        val c1 = Dex.add(ctx, "cat", png, null, "front")
        val d2 = Dex.add(ctx, "dog", png, null, "front")
        assertEquals("삐약", k.name)
        val real = listOf(d1, c1, d2).map { it.name }
        assertEquals(3, real.toSet().size)                       // real catches get distinct pool names
        assertTrue(real.all { it in Dex.NAMES })
        assertEquals(listOf(1, 2, 3, 4), Dex.list(ctx).map { it.no })
        assertTrue(Dex.list(ctx).all { Regex("^[A-Za-z0-9_-]{1,64}$").matches(it.id) })   // the Worker's entry regex
        assertTrue(Dex.file(ctx, d2.id, "front.png").readBytes().contentEquals(png))
    }

    @Test fun survivesARestartAndKeepsAiState() {
        val e = Dex.add(ctx, "person", png, null, "front")
        Dex.savePreview(ctx, e.id, byteArrayOf(9))
        Dex.savePreview(ctx, e.id, byteArrayOf(8))
        Dex.saveSheet(ctx, e.id, byteArrayOf(7))
        val back = Dex.get(ctx, e.id)!!     // a fresh read from disk, as after an app restart
        assertEquals(listOf("ai/preview-fluff-1.webp", "ai/preview-fluff-2.webp"), back.ai.previews)
        assertEquals("ai/sheet-fluff-v12.webp", back.ai.sheet)
        assertTrue(back.ai.owned)
        assertEquals(e.name, back.name)
        assertTrue(Dex.file(ctx, e.id, "ai/preview-fluff-2.webp").readBytes().contentEquals(byteArrayOf(8)))
    }

    @Test fun corruptOrHalfWrittenEntriesAreSkippedAndTheirNumbersNotReused() {
        val e1 = Dex.add(ctx, "dog", png, null, "front").id
        val bad = Dex.dir(ctx, "e2").apply { mkdirs() }
        File(bad, "meta.json").writeText("{nope")
        Dex.dir(ctx, "e3").mkdirs()                                     // crash before meta.json
        File(Dex.dir(ctx, e1), "meta.json.tmp").writeText("partial")  // crash mid-write of e1
        assertEquals(listOf(e1), Dex.list(ctx).map { it.id })
        assertNull(Dex.get(ctx, "e2"))
        val next = Dex.add(ctx, "dog", png, null, "front")
        assertEquals(4, next.no)
        assertTrue(next.name in Dex.NAMES && next.name != Dex.list(ctx).first().name)
        assertFalse(File(Dex.dir(ctx, next.id), "meta.json.tmp").exists())   // written by rename
    }

    // an old purchase names the entry it was for: after a reinstall "e1" must not be another animal (r61 A16)
    @Test fun idsOfTwoInstallsNeverMeet() {
        val a = Dex.add(ctx, "dog", png, null, "front"); val a2 = Dex.add(ctx, "cat", png, null, "front")
        assertEquals(a.id.substringAfter('-'), a2.id.substringAfter('-'))
        Dex.root(ctx).deleteRecursively()   // "clear data"
        val b = Dex.add(ctx, "dog", png, null, "front")
        assertEquals(a.no, b.no)
        assertTrue(a.id != b.id)
        assertNull(Dex.get(ctx, a.id))
    }

    @Test fun entriesFromBeforeTheTagStillOpenAndKeepTheirNumbers() {
        val e = Dex.add(ctx, "dog", png, null, "front")
        val d = Dex.dir(ctx, "e7"); Dex.dir(ctx, e.id).renameTo(d)
        File(d, "meta.json").run { writeText(readText().replace(e.id, "e7").replace("\"no\":1", "\"no\":7")) }
        assertEquals("e7", Dex.get(ctx, "e7")!!.id)
        assertEquals(8, Dex.add(ctx, "cat", png, null, "front").no)
        assertTrue(Dex.delete(ctx, "e7"))
    }

    @Test fun speciesNamesAndTheirParticle() {
        val h = Dex.add(ctx, "hamster", png, null, "front")
        assertTrue(h.name in Dex.NAMES)
        assertEquals("햄스터를", Dex.withObject("햄스터"))
        assertEquals("곰을", Dex.withObject(Dex.kindName("bear")))
        assertEquals("사람을", Dex.withObject(Dex.kindName("person")))
    }

    @Test fun getRejectsIdsThatAreNotEntries() {
        assertNull(Dex.get(ctx, "../x"))
    }

    @Test fun groupNamesReadAsOne() {
        assertEquals("사람 둘", Dex.kindName("person+person"))
        assertEquals("사람과 고양이", Dex.kindName("person+cat"))
        assertEquals("사람 둘과 고양이", Dex.kindName("person+person+cat"))
        assertEquals("사람, 고양이와 강아지", Dex.kindName("person+cat+dog"))
        assertEquals("사람 셋을", Dex.withObject(Dex.kindName("person+person+person")))
        assertTrue(Dex.hasPerson("cat+person") && !Dex.hasPerson("cat+cat"))
    }

    // favourites first in star order, then newest first; a star on a deleted entry is skipped
    @Test fun orderPinsFavouritesThenNewestFirst() {
        val a = Dex.add(ctx, "dog", png, null, "front", now = 1000)
        val b = Dex.add(ctx, "cat", png, null, "front", now = 3000)
        val c = Dex.add(ctx, "dog", png, null, "front", now = 2000)
        val d = Dex.add(ctx, "critter", null, "monggeul", "dir0", now = 4000)
        val all = Dex.list(ctx)
        assertEquals(listOf(d.id, b.id, c.id, a.id), Dex.ordered(all, emptyList()).map { it.id })
        assertEquals(listOf(a.id, c.id, d.id, b.id), Dex.ordered(all, listOf(a.id, "e99", c.id)).map { it.id })
        Dex.setFav(ctx, c.id, true); Dex.setFav(ctx, a.id, true); Dex.setFav(ctx, c.id, false); Dex.setFav(ctx, c.id, true)
        assertEquals(listOf(a.id, c.id), Dex.favs(ctx))
        Dex.setFav(ctx, a.id, false); Dex.setFav(ctx, c.id, false)
    }
}
