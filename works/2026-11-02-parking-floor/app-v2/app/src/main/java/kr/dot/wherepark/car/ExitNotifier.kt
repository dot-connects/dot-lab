package kr.dot.wherepark.car

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.util.Log
import kr.dot.wherepark.core.Park
import kr.dot.wherepark.core.ParkState
import kr.dot.wherepark.data.CarLinkStore
import kr.dot.wherepark.data.CarStore
import kr.dot.wherepark.data.GroupStore
import kr.dot.wherepark.data.Op
import kr.dot.wherepark.data.ParkStore
import kr.dot.wherepark.data.Prefs
import kr.dot.wherepark.data.SyncQueue
import kr.dot.wherepark.data.WidgetRefresh
import kr.dot.wherepark.family.Push
import kr.dot.wherepark.ui.ListenActivity
import org.json.JSONObject

/** What the exit notification shows; [actions] are the button labels in order. */
data class ExitNotice(val carId: String, val title: String, val text: String, val actions: List<String>)

/** "Where did you park?" prompt when a linked car's Bluetooth drops, and the driving state when it comes back. */
object ExitNotifier {
    const val CH_EXIT = "car_exit"
    const val A_SPEAK = "말하기"
    const val A_FLOOR = "층 고르기"
    const val A_NOT = "안 댔어요"
    const val A_OFF = "이 차 알림 끄기"
    const val ACT_NOT = "kr.dot.wherepark.EXIT_NOT"
    const val ACT_OFF = "kr.dot.wherepark.EXIT_OFF"
    const val THROTTLE_MS = 30 * 60_000L
    const val REAPPEAR_MS = 2 * 60_000L
    /** Unloading and walking home takes longer than 10 minutes; saving the spot or driving off removes it earlier. */
    const val TIMEOUT_MS = 3 * 60 * 60_000L
    const val OFF_AFTER = 3
    /** A PARKED record this young means the driver just said where the car is: no "어디에 댔어요?". */
    const val FRESH_PARK_MS = 10 * 60_000L
    private const val KEY = "wp_exit"

    @Volatile var now: () -> Long = System::currentTimeMillis
    @Volatile var post: (Context, ExitNotice) -> Unit = ::postNotice
    @Volatile var cancel: (Context, String) -> Unit = ::cancelNotice

    fun enabled(ctx: Context, carId: String) = Push.enabled(ctx, "exit:$carId")
    fun setEnabled(ctx: Context, carId: String, on: Boolean) = Push.setEnabled(ctx, "exit:$carId", on)

    private fun carOf(ctx: Context, address: String) = CarLinkStore.carOf(ctx, CarLink.norm(address))

    private fun slot(ctx: Context, carId: String): JSONObject = Prefs.obj(ctx, KEY).optJSONObject(carId) ?: JSONObject()
    private fun putSlot(ctx: Context, carId: String, s: JSONObject) =
        synchronized(SyncQueue) { Prefs.put(ctx, KEY, Prefs.obj(ctx, KEY).put(carId, s)) }

    fun onDisappeared(ctx: Context, address: String) {
        val carId = carOf(ctx, address) ?: return
        val t = now()
        val s = slot(ctx, carId).put("gone", t)
        val last = ParkStore.latest(ctx, carId)
        val fresh = last != null && last.state == ParkState.PARKED && t - last.atMs < FRESH_PARK_MS
        val send = enabled(ctx, carId) && !fresh && t - s.optLong("notified", -THROTTLE_MS) >= THROTTLE_MS
        if (send) s.put("notified", t)
        putSlot(ctx, carId, s)
        last?.takeIf { it.state == ParkState.DRIVING && s.optLong("drivingAt", 0) > it.atMs }?.let { p ->
            // this phone began the drive and the car just vanished: remember it as LEFT (the group sees "내림, 위치 미입력")
            ParkStore.save(ctx, p.copy(state = ParkState.LEFT, drivingBy = null, leftAt = t))
            SyncQueue.add(ctx, Op.State(carId, ParkState.LEFT, p.id, t))
            SyncQueue.kick(ctx)
            // saving a non-DRIVING record resets the spacing (clearDriving); this one is ours, so the notice below still counts
            if (send) putSlot(ctx, carId, slot(ctx, carId).put("notified", t))
        }
        WidgetRefresh.request(ctx)  // the widget switches to "내림" right away
        if (send) post(ctx, notice(ctx, carId))
    }

    fun onAppeared(ctx: Context, address: String) {
        val carId = carOf(ctx, address) ?: return
        val s = slot(ctx, carId)
        val gone = s.optLong("gone", 0)
        s.remove("gone")
        cancel(ctx, carId)
        if (gone != 0L && now() - gone < REAPPEAR_MS) {
            s.remove("notified")  // a flicker must not use up the 30 minutes
            putSlot(ctx, carId, s)
            ParkStore.latest(ctx, carId)?.takeIf { it.state == ParkState.LEFT && it.leftAt == gone }?.let { p ->
                ParkStore.save(ctx, p.copy(state = ParkState.DRIVING, drivingBy = GroupStore.me(ctx)?.name, leftAt = null))
                SyncQueue.add(ctx, Op.State(carId, ParkState.DRIVING, p.id))
                SyncQueue.kick(ctx)
            }
            return WidgetRefresh.request(ctx)  // "내림" -> back to 운행 중
        }
        val p = ParkStore.latest(ctx, carId)
        putSlot(ctx, carId, s)
        if (p == null) return
        if (p.state == ParkState.DRIVING) {
            // Already DRIVING (someone else's unrecorded drive, or a push that beat the connect): this phone is in the car now,
            // so its own leaving must still show "내림" (a passenger phone may show it too — harmless, it can record the spot).
            markDriving(ctx, carId)
            return WidgetRefresh.request(ctx)
        }
        // No "gone" record (process restarted, or first connect): only count it as driving when the park is at least 2 minutes old.
        if (gone == 0L && now() - p.atMs < REAPPEAR_MS) return
        markDriving(ctx, carId)
        ParkStore.save(ctx, p.copy(state = ParkState.DRIVING, drivingBy = GroupStore.me(ctx)?.name))
        SyncQueue.add(ctx, Op.State(carId, ParkState.DRIVING, p.id))
        SyncQueue.kick(ctx)
        WidgetRefresh.request(ctx)
    }

    /** Remembers when this phone set DRIVING (also the [가져갔어요] button)so a later disappearance can be told from an old one. */
    fun markDriving(ctx: Context, carId: String) = putSlot(ctx, carId, slot(ctx, carId).put("drivingAt", now()).also { it.remove("gone"); it.remove("notified") })

    /** [가져갔어요]: the same change as the Bluetooth reconnect. */
    fun took(ctx: Context, p: Park) = synchronized(SyncQueue) {
        markDriving(ctx, p.carId)
        ParkStore.save(ctx, p.copy(state = ParkState.DRIVING, drivingBy = GroupStore.me(ctx)?.name))
        SyncQueue.add(ctx, Op.State(p.carId, ParkState.DRIVING, parkId = p.id))
    }

    /**
     * The car did not go anywhere: [가져갔어요] pressed by mistake, or sat in it for a moment ("내림", [B2 C 37 그대로 있어요]). The same
     * record stands parked again (saving it also forgets the drive on this phone); the family's phones take it as a drive called off.
     */
    fun untook(ctx: Context, carId: String) = synchronized(SyncQueue) {
        val p = ParkStore.latest(ctx, carId)?.takeIf { it.state != ParkState.PARKED } ?: return@synchronized
        ParkStore.save(ctx, p.copy(state = ParkState.PARKED, drivingBy = null, drivingById = null, leftAt = null))
        SyncQueue.add(ctx, Op.State(carId, ParkState.PARKED, parkId = p.id))
        putSlot(ctx, carId, slot(ctx, carId).also { it.remove("gone") })   // or driving off within 2 minutes reads as a flicker and is lost
        cancel(ctx, carId)   // "어디에 댔어요?" is answered
    }

    /** A new park (or a server value that is not DRIVING) ends the drive: an old drivingAt must not match a later one. It also resets the 30-minute spacing. */
    fun clearDriving(ctx: Context, carId: String) = synchronized(SyncQueue) {
        val s = slot(ctx, carId)
        if (s.has("drivingAt") || s.has("notified")) putSlot(ctx, carId, s.also { it.remove("drivingAt"); it.remove("notified") })
    }

    /** "안 댔어요": counts in a row (a new park record resets the count). */
    fun notParked(ctx: Context, carId: String) {
        val s = slot(ctx, carId)
        val latest = ParkStore.latest(ctx, carId)?.id ?: 0L
        val n = (if (s.optLong("parkId", 0) == latest) s.optInt("nots", 0) else 0) + 1
        putSlot(ctx, carId, s.put("nots", n).put("parkId", latest))
        cancel(ctx, carId)
    }

    /** Drops every per-car trace: throttle/count slot and the "exit:" setting (keys of Push, "wp_notif"). */
    fun forget(ctx: Context, carId: String) = synchronized(SyncQueue) {
        Prefs.put(ctx, KEY, Prefs.obj(ctx, KEY).also { it.remove(carId) })
        Prefs.put(ctx, "wp_notif", Prefs.obj(ctx, "wp_notif").also { it.remove("exit:$carId") })
        cancel(ctx, carId)
    }

    fun turnOff(ctx: Context, carId: String) {
        setEnabled(ctx, carId, false)
        cancel(ctx, carId)
    }

    private fun notice(ctx: Context, carId: String): ExitNotice {
        val s = slot(ctx, carId)
        val latest = ParkStore.latest(ctx, carId)?.id ?: 0L
        val nots = if (s.optLong("parkId", 0) == latest) s.optInt("nots", 0) else 0
        val name = CarStore.cars(ctx).firstOrNull { it.id == carId }?.name ?: "차"
        // Android shows at most 3 actions: after 3 "안 댔어요" the off switch takes that slot
        val actions = listOf(A_SPEAK, A_FLOOR, if (nots >= OFF_AFTER) A_OFF else A_NOT)
        return ExitNotice(carId, "${name}에서 내렸어요", "어디에 댔어요?", actions)
    }

    /** The settings [알림 시험] button: ignores the toggle and the throttle. */
    fun testNotice(ctx: Context, carId: String) = post(ctx, notice(ctx, carId))

    private fun id(carId: String) = "x$carId".hashCode()

    internal fun cancelNotice(ctx: Context, carId: String) = ctx.getSystemService(NotificationManager::class.java).cancel(id(carId))

    internal fun postNotice(ctx: Context, n: ExitNotice) {
        if (ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        fun listen(manual: Boolean) = Intent(ctx, ListenActivity::class.java)
            .putExtra("bt_car_id", n.carId).putExtra("from", "notif").also { if (manual) it.putExtra("mode", "manual") }
        fun activity(label: String, i: Intent) = PendingIntent.getActivity(ctx, "$label${n.carId}".hashCode(), i, flags)
        fun broadcast(label: String, act: String) = PendingIntent.getBroadcast(
            ctx, "$label${n.carId}".hashCode(), Intent(ctx, ExitActionReceiver::class.java).setAction(act).putExtra("car_id", n.carId), flags,
        )
        try {
            val b = Notification.Builder(ctx, CH_EXIT).setSmallIcon(kr.dot.wherepark.R.drawable.ic_car)
                .setContentTitle(n.title).setContentText(n.text).setAutoCancel(true).setTimeoutAfter(TIMEOUT_MS)
                .setContentIntent(activity(A_SPEAK, listen(false)))
            n.actions.forEach { a ->
                val pi = when (a) {
                    A_SPEAK -> activity(a, listen(false))
                    A_FLOOR -> activity(a, listen(true))
                    A_NOT -> broadcast(a, ACT_NOT)
                    else -> broadcast(a, ACT_OFF)
                }
                b.addAction(Notification.Action.Builder(null, a, pi).build())
            }
            ctx.getSystemService(NotificationManager::class.java).notify(id(n.carId), b.build())
        } catch (e: RuntimeException) {
            Log.w("wp-exit", "notify failed: $e")
        }
    }
}

class ExitActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val carId = intent.getStringExtra("car_id") ?: return
        when (intent.action) {
            ExitNotifier.ACT_NOT -> ExitNotifier.notParked(context, carId)
            ExitNotifier.ACT_OFF -> ExitNotifier.turnOff(context, carId)
        }
    }
}
