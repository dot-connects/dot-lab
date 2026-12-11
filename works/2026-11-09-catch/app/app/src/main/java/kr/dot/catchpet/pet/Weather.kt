package kr.dot.catchpet.pet

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.util.Log
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

/**
 * The home pet's weather (phase C, mockup next7v4 screen 7): coarse location, taken only while the app is open, and
 * Open-Meteo (no key) asked by WorkManager: at once while there is no answer yet (weather or the pet just turned on,
 * a failed try retried with backoff), then at most once every 3 hours. Six states; the last answer is cached in prefs.
 */
object Weather {
    /** key, label, the one-line bubble while the act plays (mockup wx.js STATES). */
    class State(val key: String, val label: String, val line: String)
    val STATES = listOf(
        State("sun", "맑음", "햇볕 좋다~ 광합성 중"), State("hot", "더움", "더워… 녹는다"), State("cold", "추움", "추워! 털모자 푹"),
        State("snow", "눈", "눈 온다! 목도리 칭칭"), State("rain", "비", "비 와! 우산 챙겨"), State("dust", "미세먼지", "미세먼지 나빠… 마스크!"))
    fun of(key: String?): State? = STATES.firstOrNull { it.key == key }

    const val EVERY_MS = 3 * 3_600_000L
    /** An answer older than this is not shown any more (the phone was off, or the network gone, for half a day). */
    const val FRESH_MS = 12 * 3_600_000L

    /**
     * WMO weather code + temperature (°C) + particulates (µg/m³, null when unknown) -> state. Falling snow or rain
     * first, then dust at the Korean "나쁨" line (PM10 81+, PM2.5 36+), then heat and cold, else sun (clouds too).
     */
    fun state(code: Int, tempC: Double, pm10: Double?, pm25: Double?): String = when {
        code in 71..77 || code == 85 || code == 86 -> "snow"
        code in 51..67 || code in 80..82 || code in 95..99 -> "rain"
        (pm25 ?: 0.0) >= 36.0 || (pm10 ?: 0.0) >= 81.0 -> "dust"
        tempC >= 28.0 -> "hot"
        tempC <= 5.0 -> "cold"
        else -> "sun"
    }

    /** Time to ask again: never asked, 3 hours since the last try, or the clock went backwards. */
    fun due(lastTryMs: Long, nowMs: Long): Boolean = lastTryMs <= 0L || nowMs < lastTryMs || nowMs - lastTryMs >= EVERY_MS

    /** Open-Meteo answers -> state; the air answer may be missing (it fails on its own). */
    fun parse(forecast: String, air: String?): String {
        val c = JSONObject(forecast).getJSONObject("current")
        val a = air?.let { runCatching { JSONObject(it).getJSONObject("current") }.getOrNull() }
        fun num(o: JSONObject?, k: String) = o?.takeIf { it.has(k) && !it.isNull(k) }?.getDouble(k)
        return state(c.getInt("weather_code"), c.getDouble("temperature_2m"), num(a, "pm10"), num(a, "pm2_5"))
    }

    // --- prefs ---
    private fun p(ctx: Context) = PetPrefs.prefs(ctx)
    fun on(ctx: Context) = p(ctx).getBoolean("wx_on", false)
    fun granted(ctx: Context) = ctx.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** On: schedule the 3-hour fetch and take the location now. Off: cancel and forget the location and the answer. */
    fun setOn(ctx: Context, on: Boolean) {
        val wm = WorkManager.getInstance(ctx)
        if (on) {
            p(ctx).edit().putBoolean("wx_on", true).apply()
            val c = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).setRequiresBatteryNotLow(true).build()
            wm.enqueueUniquePeriodicWork("wx", ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<Fetch>(EVERY_MS, TimeUnit.MILLISECONDS).setConstraints(c).build())
            locate(ctx)
        } else {
            wm.cancelUniqueWork("wx"); wm.cancelUniqueWork("wx-now")
            p(ctx).edit().putBoolean("wx_on", false).remove("wx_why").remove("wx_lat").remove("wx_lon").remove("wx_state").remove("wx_at").remove("wx_try_at").apply()
        }
    }

    /** The cached state, or null when off, never fetched, or stale. */
    fun now(ctx: Context, nowMs: Long = System.currentTimeMillis()): State? {
        if (!on(ctx)) return null
        val at = p(ctx).getLong("wx_at", 0L)
        if (at <= 0L || nowMs - at > FRESH_MS || nowMs < at) return null
        return of(p(ctx).getString("wx_state", null))
    }

    /** What was last played and on which day (the act plays on a new state or on the first home visit of a day). */
    fun played(ctx: Context): Pair<String?, Long> = p(ctx).getString("wx_played", null) to p(ctx).getLong("wx_played_day", -1L)
    fun setPlayed(ctx: Context, key: String, day: Long) { p(ctx).edit().putString("wx_played", key).putLong("wx_played_day", day).apply() }

    /**
     * Takes the coarse location (only while the app is in front: no background location) and keeps it on the phone,
     * rounded to 0.01° (about 1 km). A moved location asks for the weather at once (still behind the 3-hour throttle).
     */
    @SuppressLint("MissingPermission")
    fun locate(ctx: Context) {
        if (!on(ctx) || !granted(ctx)) return
        val app = ctx.applicationContext
        val lm = app.getSystemService(LocationManager::class.java) ?: return
        val providers = listOf(LocationManager.FUSED_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)
            .filter { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }
        if (providers.isEmpty()) { why(app, "loc_off"); return }   // the phone's location switch is off
        fun keep(l: android.location.Location) {
            val lat = (l.latitude * 100).roundToInt() / 100f; val lon = (l.longitude * 100).roundToInt() / 100f
            p(app).edit().putFloat("wx_lat", lat).putFloat("wx_lon", lon).apply()
            why(app, null)
            fetchSoon(app)
        }
        // a recent fix from any provider answers at once; a fresh fix (up to ~30 s) replaces it when it comes
        providers.firstNotNullOfOrNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }?.let(::keep)
        fun ask(i: Int) {
            if (i >= providers.size) { if (!p(app).contains("wx_lat")) why(app, "no_loc"); return }
            runCatching { lm.getCurrentLocation(providers[i], null, app.mainExecutor) { loc -> if (loc != null) keep(loc) else ask(i + 1) } }
                .onFailure { Log.w("Weather", "locate ${providers[i]}", it); ask(i + 1) }
        }
        ask(0)
    }

    /** Why there is no answer yet, for the settings note: loc_off, no_loc, net; null = nothing wrong (still asking). */
    fun why(ctx: Context): String? = p(ctx).getString("wx_why", null)
    private fun why(ctx: Context, v: String?) { p(ctx).edit().putString("wx_why", v).apply() }

    /** Ask now (behind the network): weather turned on, the location moved, the pet turned on without an answer. */
    fun fetchSoon(ctx: Context) {
        val c = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        WorkManager.getInstance(ctx).enqueueUniqueWork("wx-now", ExistingWorkPolicy.KEEP, OneTimeWorkRequestBuilder<Fetch>().setConstraints(c).build())
    }

    private fun get(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000; c.readTimeout = 10_000
        try {
            check(c.responseCode == 200) { "HTTP ${c.responseCode}" }
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally { c.disconnect() }
    }

    /**
     * One Open-Meteo ask. With a fresh answer it waits the 3 hours (a failure too, the old answer stays); with none
     * (just turned on, or stale) it asks at once and a failure retries with WorkManager's backoff (30 s, 1 min, ...).
     */
    class Fetch(ctx: Context, params: WorkerParameters) : Worker(ctx, params) {
        override fun doWork(): Result {
            val ctx = applicationContext
            val pr = p(ctx)
            if (!on(ctx) || !pr.contains("wx_lat")) return Result.success()
            val now = System.currentTimeMillis()
            val fresh = now(ctx, now) != null
            if (fresh && !due(pr.getLong("wx_try_at", 0L), now)) return Result.success()
            val q = "latitude=${pr.getFloat("wx_lat", 0f)}&longitude=${pr.getFloat("wx_lon", 0f)}"
            return runCatching {
                val f = get("https://api.open-meteo.com/v1/forecast?$q&current=temperature_2m,weather_code")
                val a = runCatching { get("https://air-quality-api.open-meteo.com/v1/air-quality?$q&current=pm10,pm2_5") }.getOrNull()
                pr.edit().putString("wx_state", parse(f, a)).putLong("wx_at", now).putLong("wx_try_at", now).remove("wx_why").apply()
                Result.success()
            }.getOrElse {
                Log.w("Weather", "fetch", it)
                if (!fresh) why(ctx, "net")
                if (fresh) { pr.edit().putLong("wx_try_at", now).apply(); Result.success() } else Result.retry()
            }
        }
    }
}
