package kr.dot.sb.settings

import kr.dot.sb.model.AppConfig
import kr.dot.sb.model.PAGE_PHOTOS
import kr.dot.sb.model.PAGE_WIDGETS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PagesTest {
    private val c = AppConfig() // widgets, photos, clock + modular, desk, music, bed, book

    @Test fun visibleKeepsTheFullOrder() {
        assertEquals(listOf("widgets", "photos", "clock", "modular", "desk", "music", "bed", "book"), Pages.visible(c).map { it.id })
        assertEquals((0..7).toList(), Pages.visible(c).map { it.index })
    }

    @Test fun offPagesLeaveThePagerButKeepTheirIndex() {
        val off = Pages.setOn(Pages.setOn(c, PageRef(1), false), Pages.all(c)[4], false) // photos + desk off
        assertEquals(listOf("widgets", "clock", "modular", "music", "bed", "book"), Pages.visible(off).map { it.id })
        assertEquals(listOf(0, 2, 3, 5, 6, 7), Pages.visible(off).map { it.index })
        assertEquals(setOf(PAGE_PHOTOS), off.pagesOff)
        assertEquals(c, Pages.setOn(Pages.setOn(off, PageRef(1), true), Pages.all(off)[4], true))
    }

    @Test fun theClockPageCannotBeSwitchedOff() {
        assertEquals(c, Pages.setOn(c, PageRef(Pages.CLOCK), false))
    }

    @Test fun startFollowsVisiblePagesAndFallsBackToTheClock() {
        assertEquals(3, Pages.start(c.copy(startPage = 3)))               // modular, everything on
        val noWidgets = c.copy(pagesOff = setOf(PAGE_WIDGETS))
        assertEquals(2, Pages.start(noWidgets.copy(startPage = 3)))       // one page fewer in front
        assertEquals(1, Pages.start(noWidgets.copy(startPage = 0)))       // start page is off -> clock
        assertEquals(2, Pages.start(c.copy(startPage = 42)))              // deleted -> clock
        assertNull(Pages.position(noWidgets, 0))
    }

    private val none = Perm.entries.associateWith { false }

    @Test fun aNewInstallHasFourPagesAndNoCardTwice() {
        val f = kr.dot.sb.model.Presets.fresh()
        assertEquals(listOf("widgets", "clock", "desk", "bed"), Pages.visible(f).map { it.id })
        assertEquals(8, Pages.all(f).size)
        for (b in f.boards) assertEquals(b.id, b.slots.flatten().distinct().size, b.slots.flatten().size)
        assertEquals(f, ConfigCodec.decode(ConfigCodec.encode(f)))
    }

    @Test fun waitingPagesComeOnWithTheirGrant() {
        val f = kr.dot.sb.model.Presets.fresh()
        assertEquals(f, Pages.openWaiting(f, none, foldable = true))
        val heard = Pages.openWaiting(f, none + (Perm.NOTIFICATIONS to true), foldable = true)
        assertEquals(listOf("widgets", "clock", "desk", "music", "bed"), Pages.visible(heard).map { it.id })
        val photos = f.withPhotoFolders(listOf("content://t/tree/a"))
        assertEquals(listOf("widgets", "photos", "clock", "desk", "bed"), Pages.visible(Pages.openWaiting(photos, none, foldable = false)).map { it.id })
        assertTrue("book" in Pages.visible(Pages.openWaiting(photos, none, foldable = true)).map { it.id })
        assertTrue("modular" in Pages.visible(Pages.openWaiting(f, none + mapOf(Perm.NOTIFICATIONS to true, Perm.CALENDAR to true), foldable = false)).map { it.id })
    }

    @Test fun aPageTheUserSwitchedOffStaysOff() {
        val f = Pages.openWaiting(kr.dot.sb.model.Presets.fresh(), none + (Perm.NOTIFICATIONS to true), foldable = false)
        val off = Pages.setOn(f, Pages.all(f).first { it.id == "music" }, false)
        assertEquals(off, Pages.openWaiting(off, none + (Perm.NOTIFICATIONS to true), foldable = false))
        // an older save has no waiting pages: a grant changes nothing there
        val old = ConfigCodec.decode("""{"v":17,"pagesOff":["photos"],"photoFolders":["content://t/tree/a"]}""")
        assertEquals(old, Pages.openWaiting(old, Perm.entries.associateWith { true }, foldable = true))
        assertEquals(false, old.startFixed)
    }

    @Test fun deskIsNeverDeletedOtherBoardsAre() {
        val desk = c.boards.indexOfFirst { it.id == BoardOps.DESK }
        assertEquals(c, BoardOps.delete(c, desk))
        assertEquals(c.boards.size - 1, BoardOps.delete(c, 0).boards.size)
    }

    @Test fun deletedPresetsCanBeAddedAgain() {
        assertTrue(BoardOps.missingPresets(c).isEmpty())
        val gone = BoardOps.delete(c, 0)
        val again = BoardOps.missingPresets(gone).single()
        assertEquals("modular", again.id)
        assertEquals(c.boards.map { it.id }.toSet(), BoardOps.addPreset(gone, again).boards.map { it.id }.toSet())
    }
}
