package kr.dot.sb.data

import android.content.Context
import androidx.compose.runtime.Composable

object AdGate {
    fun isOpen(ctx: Context): Boolean = true
}

@Composable
fun rememberAdGate(): (() -> Unit) -> Unit = { action -> action() }
