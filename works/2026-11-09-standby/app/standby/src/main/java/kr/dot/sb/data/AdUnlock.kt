package kr.dot.sb.data

object AdUnlock {
    const val WINDOW_MS = 30 * 60 * 1000L

    fun isOpen(nowMs: Long, untilMs: Long): Boolean = untilMs - nowMs in 1..WINDOW_MS

    fun grant(nowMs: Long): Long = nowMs + WINDOW_MS
}
