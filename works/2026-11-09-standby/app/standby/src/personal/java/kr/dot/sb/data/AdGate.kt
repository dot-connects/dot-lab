package kr.dot.sb.data

import android.content.Context
import androidx.compose.runtime.Composable

object AdGate {
    fun isOpen(ctx: Context): Boolean = true

    /** Nothing to count: this build has no ads. */
    @Suppress("UNUSED_PARAMETER")
    fun minutesLeft(ctx: Context): Int = 0
}

@Composable
fun rememberAdGate(): (() -> Unit) -> Unit = { action -> action() }
