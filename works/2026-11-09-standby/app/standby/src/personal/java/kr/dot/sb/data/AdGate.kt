package kr.dot.sb.data

import android.content.Context
import androidx.compose.runtime.Composable

object AdGate {
    fun isOpen(ctx: Context): Boolean = true

    /** Nothing to count: this build has no ads. */
    @Suppress("UNUSED_PARAMETER")
    fun minutesLeft(ctx: Context): Int = 0

    @Suppress("UNUSED_PARAMETER")
    fun consentAsked(ctx: Context): Boolean = false

    @Suppress("UNUSED_PARAMETER")
    fun openConsent(ctx: Context, failed: () -> Unit) = Unit
}

@Composable
fun rememberAdGate(): (() -> Unit) -> Unit = { action -> action() }
