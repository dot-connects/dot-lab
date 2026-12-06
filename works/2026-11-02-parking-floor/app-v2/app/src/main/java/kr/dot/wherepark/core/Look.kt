package kr.dot.wherepark.core

import kotlin.random.Random

/**
 * The picture a car is drawn with: one of 30 shapes in one of that shape's 4 two-tone paints (design v11).
 * Stored in [Car.color] as a small non-negative id so it syncs through the Worker unchanged; the colours older app
 * versions wrote there are ARGB ints (negative) and read as [DEFAULT].
 */
data class Look(val shape: Int, val paint: Int) {
    val id: Int get() = shape * 16 + paint
    val shapeKey: String get() = SHAPES[shape]
    val paintKey: String get() = PAINTS_OF[shape][paint]
    /** Drawable name under res/drawable-nodpi. */
    val res: String get() = "car_${shapeKey}_${paintKey}"

    companion object {
        val SHAPES = listOf("luxury", "supercar", "offroad", "sports", "coupesuv", "ev", "convertible", "sedan", "suv",
            "boxcar", "hatch", "van", "pickup", "jeep", "classic", "truck", "moto", "scooter",
            // 1.3.0 (operator 12-06): 캠핑카, 대형 SUV, PBV 밴, 버스, 미니버스, 전기 세단, 카트, 크루저 오토바이, 레이싱카, 카라반, 대형트럭
            "camper", "suv3", "pbv", "bus", "minibus", "evsedan", "cart", "cruiser", "racing", "caravan", "bigtruck",
            "motorhome")   // 모터홈 캠핑카 (operator photo 12-06)
        val PAINTS_OF: List<List<String>> = listOf(
            listOf("ink", "grey", "white", "blue"),          // luxury
            listOf("orange", "white", "ink", "butter"),      // supercar
            listOf("cream", "ink", "orange", "sage"),        // offroad
            listOf("grey", "orange", "white", "blue"),       // sports
            listOf("sage", "grey", "ink", "white"),          // coupesuv
            listOf("white", "grey", "sage", "blue"),         // ev
            listOf("butter", "blue", "white", "orange"),     // convertible
            listOf("cream", "ink", "sage", "white"),         // sedan
            listOf("grey", "blue", "cream", "sage"),         // suv
            listOf("cream", "sage", "blue", "butter"),       // boxcar
            listOf("butter", "grey", "cream", "sage"),       // hatch
            listOf("cream", "grey", "sage", "blue"),         // van
            listOf("orange", "white", "ink", "sage"),        // pickup
            listOf("sage", "cream", "orange", "grey"),       // jeep
            listOf("blue", "cream", "sage", "butter"),       // classic
            listOf("white", "blue", "grey", "orange"),       // truck
            listOf("ink", "cream", "orange", "sage"),        // moto
            listOf("cream", "sage", "blue", "butter"),       // scooter
            listOf("cream", "sage", "blue", "white"),        // camper
            listOf("grey", "ink", "white", "blue"),          // suv3
            listOf("white", "grey", "sage", "butter"),       // pbv
            listOf("cream", "blue", "orange", "sage"),       // bus
            listOf("white", "grey", "blue", "ink"),          // minibus
            listOf("white", "ink", "grey", "blue"),          // evsedan
            listOf("cream", "sage", "white", "butter"),      // cart
            listOf("ink", "orange", "cream", "blue"),        // cruiser
            listOf("orange", "white", "ink", "blue"),        // racing
            listOf("cream", "white", "sage", "butter"),      // caravan
            listOf("white", "blue", "orange", "grey"),       // bigtruck
            listOf("white", "cream", "sage", "blue"),        // motorhome
        )
        /** Body and roof colours of each paint, for the paint chips. */
        val PAINT_COLORS: Map<String, Pair<Long, Long>> = mapOf(
            "cream" to (0xFFF3EBDD to 0xFFFF6A13), "ink" to (0xFF2B2A28 to 0xFFCFCAC2),
            "grey" to (0xFFCFCAC2 to 0xFF2B2A28), "sage" to (0xFFA9B7A0 to 0xFFF3EBDD),
            "blue" to (0xFF9DB4C8 to 0xFFF3EBDD), "butter" to (0xFFF2D27A to 0xFFF3EBDD),
            "orange" to (0xFFFF6A13 to 0xFF2B2A28), "white" to (0xFFF7F5F0 to 0xFF2B2A28),
        )
        val DEFAULT = Look(SHAPES.indexOf("sedan"), 0)
        /** Expensive cars for the start screen parade. */
        val PARADE = listOf("luxury" to "ink", "supercar" to "orange", "offroad" to "cream", "sports" to "grey",
            "coupesuv" to "sage", "ev" to "white", "convertible" to "butter")
            .map { (s, p) -> SHAPES.indexOf(s).let { i -> Look(i, PAINTS_OF[i].indexOf(p)) } }

        fun valid(shape: Int, paint: Int) = shape in SHAPES.indices && paint in PAINTS_OF[shape].indices

        fun fromColor(color: Int): Look {
            if (color < 0) return DEFAULT
            val l = Look(color / 16, color % 16)
            return if (valid(l.shape, l.paint)) l else DEFAULT
        }

        /** Any look but [notIds]; falls back to any look when everything is excluded. */
        fun random(rnd: Random, notIds: Set<Int> = emptySet()): Look {
            val all = SHAPES.indices.flatMap { s -> PAINTS_OF[s].indices.map { Look(s, it) } }
            return all.filter { it.id !in notIds }.ifEmpty { all }.random(rnd)
        }
    }
}
