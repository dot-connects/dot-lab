package kr.dot.wherepark.data

import kr.dot.wherepark.core.Car
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LinkAskTest {
    private fun car(id: String, owner: String?, vararg g: String) = Car(id, id, 0, null, 0, owner, owner, g.toList())

    @Test fun asksFirstUnlinkedUnaskedCarOfTheGroup() {
        val cars = listOf(car("mine", "me", "g"), car("a", "dad", "g"), car("b", "mom", "g"), car("c", "x", "other"))
        assertEquals("a", LinkAsk.pick(cars, "g", "me", emptySet(), emptySet())?.id)
        assertEquals("b", LinkAsk.pick(cars, "g", "me", setOf("a"), emptySet())?.id)
        assertEquals("b", LinkAsk.pick(cars, "g", "me", emptySet(), setOf("a"))?.id)
        assertNull(LinkAsk.pick(cars, "g", "me", setOf("a"), setOf("b")))
    }
}
