package kr.dot.sb.settings

import kr.dot.sb.model.AppConfig
import kr.dot.sb.model.FaceId
import kr.dot.sb.ui.theme.clockStyle
import org.junit.Assert.assertEquals
import org.junit.Test

/** T-0214: a settings screen saves only what it changed, onto the config as it is at [저장]. */
class DraftMergeTest {
    private val base = AppConfig()

    @Test fun draftChangesWin() {
        val draft = base.copy(nightStartHour = 21, nightEndHour = 6)
        assertEquals(draft, Draft.merge(base, draft, base))
    }

    @Test fun writesMadeElsewhereWhileEditingSurvive() {
        // a tip seen and a photo folder added while the night screen was open
        val latest = base.copy(tipsSeen = setOf("night"), photoFolders = listOf("content://tree/a"))
        val draft = base.copy(nightStartHour = 21)
        val saved = Draft.merge(base, draft, latest)
        assertEquals(21, saved.nightStartHour)
        assertEquals(setOf("night"), saved.tipsSeen)
        assertEquals(listOf("content://tree/a"), saved.photoFolders)
    }

    @Test fun untouchedDraftSavesNothing() {
        val latest = base.copy(tipsSeen = setOf("x"))
        assertEquals(latest, Draft.merge(base, base, latest))
    }

    @Test fun dirtyOnlyWhenTheDraftDiffers() {
        assertEquals(false, Draft.dirty(base, base))
        assertEquals(true, Draft.dirty(base, base.copy(nightStartHour = 23)))
    }

    @Test fun anotherFacesStyleChangedMeanwhileSurvives() {
        val led = base.clockStyle(FaceId.LED); val lcd = base.clockStyle(FaceId.LCD)
        val draft = base.copy(styles = base.styles + (FaceId.LED to led.copy(color = 0xFF00FF00)))
        val latest = base.copy(styles = base.styles + (FaceId.LCD to lcd.copy(color = 0xFFFF0000)))
        val saved = Draft.merge(base, draft, latest)
        assertEquals(0xFF00FF00, saved.clockStyle(FaceId.LED).color)
        assertEquals(0xFFFF0000, saved.clockStyle(FaceId.LCD).color)
    }

    @Test fun clockEditSavesOnlyThePickedFields() {
        // the clock edit picked a colour; meanwhile the settings changed the same face's size
        val b = base.clockStyle(FaceId.LED)
        val saved = ConfigCodec.mergeStyle(b, b.copy(color = 0xFF00FF00), b.copy(sizePct = 80))
        assertEquals(0xFF00FF00, saved.color)
        assertEquals(80, saved.sizePct)
    }
}
