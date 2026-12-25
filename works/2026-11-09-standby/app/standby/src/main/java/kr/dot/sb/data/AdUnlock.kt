package kr.dot.sb.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

object AdUnlock {
    const val WINDOW_MS = 30 * 60 * 1000L

    fun isOpen(nowMs: Long, untilMs: Long): Boolean = untilMs - nowMs in 1..WINDOW_MS

    fun grant(nowMs: Long): Long = nowMs + WINDOW_MS

    /** Whole minutes left, rounded up (30 right after the ad, 1 in the last minute); 0 = locked. */
    fun minutesLeft(nowMs: Long, untilMs: Long): Int = if (isOpen(nowMs, untilMs)) ((untilMs - nowMs + 59_999) / 60_000).toInt() else 0
}

/**
 * One trip through the ad sheet: asked, loading, ad on screen, closed. Every load has a number, so whatever a load that was
 * cancelled (or timed out) still reports later is ignored: its ad never opens over what the user is doing by then.
 */
class AdFlow {
    enum class Phase { CLOSED, ASKING, LOADING, SHOWING }

    var phase by mutableStateOf(Phase.CLOSED)
        private set
    /** The consent form is on screen: reading it is not loading time. */
    var reading by mutableStateOf(false)
    private var id = 0
    private var action: (() -> Unit)? = null

    fun ask(then: () -> Unit) { action = then; phase = Phase.ASKING }

    /** The user chose to watch: the number of this load. */
    fun load(): Int { phase = Phase.LOADING; return ++id }

    fun loading(load: Int): Boolean = phase == Phase.LOADING && id == load

    /** The ad of [load] arrived; true = open it now. */
    fun show(load: Int): Boolean = loading(load).also { if (it) phase = Phase.SHOWING }

    fun showing(load: Int): Boolean = phase == Phase.SHOWING && id == load

    /** The sheet's screen is gone (rotation, fold): drop what is asked or loading; an ad on screen still pays out. */
    fun abandon() { if (phase == Phase.ASKING || phase == Phase.LOADING) end(run = false) }

    /** The end of the trip, the user's cancel included; [run] = go on to what was asked for. */
    fun end(run: Boolean) {
        val then = action
        action = null
        id++
        reading = false
        phase = Phase.CLOSED
        if (run) then?.invoke()
    }
}
