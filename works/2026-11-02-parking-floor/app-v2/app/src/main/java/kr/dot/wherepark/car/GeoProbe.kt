package kr.dot.wherepark.car

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import android.os.SystemClock
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kr.dot.wherepark.core.Geo
import kotlin.coroutines.resume

/**
 * One GPS fix at the moment a spot is saved (1.2.0). The app offers to keep it only when the phone itself says the
 * fix is good, so underground garages (no fix, or a wide Wi-Fi guess) never ask. Nothing runs without the
 * location permission, and nothing is kept unless the user taps 남기기.
 */
object GeoProbe {
    const val MAX_ACC_M = 15f
    const val MAX_AGE_MS = 30_000L

    fun shouldOffer(acc: Float?, ageMs: Long): Boolean = acc != null && acc > 0f && acc <= MAX_ACC_M && ageMs in 0..MAX_AGE_MS

    /** Android 12+ ignores a FINE request made without COARSE, so both always go together. */
    val PERMS = arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)

    fun granted(ctx: Context) = ctx.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** A fresh fix good enough to offer, or null (no permission, no fix in [timeoutMs], or too coarse). */
    suspend fun offer(ctx: Context, timeoutMs: Long = 5_000): Geo? {
        if (!granted(ctx)) return null
        val lm = ctx.getSystemService(LocationManager::class.java) ?: return null
        val provider = listOf(LocationManager.FUSED_PROVIDER, LocationManager.GPS_PROVIDER).firstOrNull { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }
            ?: return null
        val loc = withTimeoutOrNull(timeoutMs) { current(ctx, lm, provider) } ?: return null
        val age = (SystemClock.elapsedRealtimeNanos() - loc.elapsedRealtimeNanos) / 1_000_000
        return if (loc.hasAccuracy() && shouldOffer(loc.accuracy, age)) Geo(loc.latitude, loc.longitude, loc.accuracy) else null
    }

    @Suppress("MissingPermission")   // checked in offer()
    private suspend fun current(ctx: Context, lm: LocationManager, provider: String): Location? = suspendCancellableCoroutine { k ->
        val cancel = CancellationSignal()
        k.invokeOnCancellation { cancel.cancel() }
        runCatching { lm.getCurrentLocation(provider, cancel, ctx.mainExecutor) { if (k.isActive) k.resume(it) } }
            .onFailure { if (k.isActive) k.resume(null) }
    }
}
