package kr.dot.wherepark.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.util.Log
import kr.dot.wherepark.core.isMine
import kr.dot.wherepark.family.Push
import androidx.work.Worker
import androidx.work.WorkerParameters

class SyncWorker(ctx: Context, params: WorkerParameters) : Worker(ctx, params) {
    override fun doWork(): Result = if (SyncEngine.run(applicationContext)) Result.success() else Result.retry()
}

/**
 * Contracts section 3 in one place; SyncWorker is a thin shell so tests can call [run] with a fake Api.transport.
 * [run], [pull] and Push.pullAndNotify hold this object's lock: one exchange at a time, so nothing is sent twice and an older answer
 * never lands after a newer one. It is always taken before SyncQueue's lock, never inside it, and never on the main thread.
 */
object SyncEngine {
    @Volatile var notify: (Context, String) -> Unit = ::postNotice

    /** true = done (also when there is nothing to do), false = retry later. The only place a family is created (from pendingGroup). */
    @Synchronized fun run(ctx: Context): Boolean {
        if (!GroupStore.joined(ctx)) return true
        var guard = 0
        while (guard++ < 1000) {
            val op = SyncQueue.ops(ctx).firstOrNull() ?: break
            val auth = GroupStore.auth(ctx) ?: break
            // pick and mark under one lock: an undo that lands first replaces the op and we skip this one
            if (op is Op.PutPark && SyncQueue.ifCurrent(ctx, op) { ParkStore.markSendStarted(ctx, op.park.id); SyncQueue.keepOver(ctx, op); true } == null) continue
            SyncQueue.inFlight = op.key to op.seq
            val (status, body) = try { Api.exec(ctx, op, auth) } finally { SyncQueue.inFlight = null }
            if (!settle(ctx, op, auth, status, body)) return false
        }
        if (!GroupStore.joined(ctx)) return true
        pull(ctx)
        if (SyncQueue.ops(ctx).isNotEmpty()) SyncQueue.kick(ctx)  // something was added while we ran
        return true
    }

    /** GET state, merge unless the queue changed meanwhile. */
    @Synchronized fun pull(ctx: Context): Boolean {
        val gen = SyncQueue.generation(ctx)
        val st = Api.state(ctx).getOrNull() ?: return false
        return Merge.state(ctx, st, gen).also { if (it) WidgetRefresh.request(ctx) }
    }

    /** Applies one response. Drops and local writes happen only while [op] is still the queue's op for its key. false = retry. */
    private fun settle(ctx: Context, op: Op, auth: String, status: Int, body: org.json.JSONObject?): Boolean {
        var notice: String? = null
        var refresh = false
        var news: Pair<ApiState, Push.Seen>? = null
        when {
            status in 200..299 -> SyncQueue.ifCurrent(ctx, op) { SyncQueue.drop(ctx, op.key, op.seq) }
            status == 409 -> SyncQueue.ifCurrent(ctx, op) {
                SyncQueue.drop(ctx, op.key, op.seq)
                if (op is Op.PutCar && body?.str("error") == "cars") {
                    CarStore.remove(ctx, op.car.id); ParkStore.clearCar(ctx, op.car.id)
                    notice = "차는 4대까지예요"
                } else if (op is Op.PutCar && body?.str("error") == "id") {
                    CarStore.setLocalOnly(ctx, CarStore.localOnly(ctx) + op.carId)
                    notice = "그룹과 나누지 못한 차가 있어요 (${op.car.name}). 이 폰에만 남아 있어요"
                } else if (op is Op.Undo && op.carId in SyncQueue.pendingParks(ctx)) {
                    // the undone spot never reached the server, and an earlier one goes out next: the server's older one must not replace it
                } else {
                    body?.optJSONObject("park")?.let {
                        val p = Wire.park(it, op.carId)
                        val before = Push.seen(ctx)
                        ParkStore.setFromServer(ctx, op.carId, p); refresh = true
                        // the pull after this finds nothing changed: say here that the family's spot replaced mine
                        CarStore.cars(ctx).firstOrNull { c -> c.id == op.carId }?.let { c -> news = ApiState(GroupStore.me(ctx), emptyList(), listOf(c), mapOf(c.id to p)) to before }
                    }
                }
            }
            status == 401 -> GroupStore.dropIfSame(ctx, auth)
            status == 400 || status == 403 || status == 404 || status == 413 -> {
                Log.w("wp-sync", "dropped ${op.key}: $status")
                SyncQueue.ifCurrent(ctx, op) {
                    SyncQueue.drop(ctx, op.key, op.seq)
                    if (status == 404 && body?.str("error") == "car" && op !is Op.PutCar && op !is Op.DelCar && op !is Op.Share) {
                        val car = CarStore.cars(ctx).firstOrNull { it.id == op.carId }
                        if (car != null && !car.isMine(GroupStore.me(ctx)?.id)) {
                            SyncQueue.dropCar(ctx, car.id)
                            CarStore.remove(ctx, car.id); ParkStore.clearCar(ctx, car.id)
                            notice = "이 차는 이제 그룹에 없어요. 저장하지 못했어요"
                        }
                    }
                    // the server never stored this car: keep it (and its history) on this phone, say so
                    if (status != 403 && op is Op.PutCar && CarStore.cars(ctx).any { it.id == op.car.id }) {
                        CarStore.setLocalOnly(ctx, CarStore.localOnly(ctx) + op.car.id)
                        notice = "그룹과 나누지 못한 차가 있어요 (${op.car.name}). 이 폰에만 남아 있어요"
                    }
                }
            }
            else -> return false
        }
        notice?.let { notify(ctx, it) }
        news?.let { (st, before) -> Push.notifyMerged(ctx, st, before) }
        if (refresh) WidgetRefresh.request(ctx)
        return true
    }

    private fun postNotice(ctx: Context, text: String) {
        try {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel("sync", "동기화", NotificationManager.IMPORTANCE_DEFAULT))
            nm.notify(
                text.hashCode(),
                android.app.Notification.Builder(ctx, "sync").setSmallIcon(kr.dot.wherepark.R.drawable.ic_car).setContentTitle("어디댔어").setContentText(text).build(),
            )
        } catch (e: RuntimeException) {
            Log.w("wp-sync", "notice failed: $e")
        }
    }
}
