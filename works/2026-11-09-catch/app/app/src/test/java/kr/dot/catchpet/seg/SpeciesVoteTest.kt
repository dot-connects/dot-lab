package kr.dot.catchpet.seg

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SpeciesVoteTest {
    @Test fun aNoisyPassDoesNotRenameTheAnimalAndOldVotesExpire() {
        val vote = SpeciesVote()
        for (s in listOf("dog", "dog", "dog", "horse")) vote.update(s)
        assertEquals("dog", vote.update("horse"))
        assertEquals("horse", vote.update("horse"))
        repeat(5) { vote.update("cat") }
        assertEquals("cat", vote.update(null))
    }

    @Test fun tiesKeepThePreviousWinnerOrTheNewestTiedName() {
        val vote = SpeciesVote()
        assertEquals("dog", vote.update("dog"))
        assertEquals("dog", vote.update("cat"))
        assertEquals("cat", vote.update("cat"))
        vote.clear()
        for (s in listOf("dog", "horse", "cat", "bird", "cow")) vote.update(s)
        assertEquals("cow", vote.update(null))
    }

    @Test fun missesAreNotVotesAndAnExpiredTrackCannotNameTheNextAnimal() {
        val vote = SpeciesVote()
        repeat(5) { vote.update("dog") }
        repeat(4) { vote.update(null) }
        assertEquals("cat", vote.update("cat"))
        repeat(4) { vote.update(null) }
        assertNull(vote.update(null))
        vote.update("dog")
        vote.clear()
        assertEquals("hamster", vote.update("hamster"))
    }
}
