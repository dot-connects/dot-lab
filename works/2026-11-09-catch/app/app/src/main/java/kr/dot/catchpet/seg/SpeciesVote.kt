package kr.dot.catchpet.seg

/** Last five model passes; misses age out votes without voting for a held mask. */
class SpeciesVote {
    private val recent = ArrayDeque<String?>()
    private var last: String? = null

    fun update(species: String?): String? {
        recent.addLast(species)
        if (recent.size > 5) recent.removeFirst()
        val counts = recent.filterNotNull().groupingBy { it }.eachCount()
        val best = counts.values.maxOrNull()
        last = if (best == null) null else if (last != null && counts[last] == best) last
            else recent.lastOrNull { it != null && counts[it] == best }
        return last
    }

    fun clear() { recent.clear(); last = null }
}
