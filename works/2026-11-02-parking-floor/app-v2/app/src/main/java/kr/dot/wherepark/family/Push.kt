package kr.dot.wherepark.family

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.google.android.gms.tasks.Tasks
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import java.util.concurrent.TimeUnit
import kr.dot.wherepark.BuildConfig
import kr.dot.wherepark.MainActivity
import kr.dot.wherepark.R
import kr.dot.wherepark.core.ParkState
import kr.dot.wherepark.core.Spot
import kr.dot.wherepark.core.placed
import kr.dot.wherepark.core.restAfterSpotWords
import kr.dot.wherepark.data.CarStore
import kr.dot.wherepark.data.Api
import kr.dot.wherepark.data.ApiState
import kr.dot.wherepark.data.GroupStore
import kr.dot.wherepark.data.Merge
import kr.dot.wherepark.data.ParkStore
import kr.dot.wherepark.data.Prefs
import kr.dot.wherepark.data.SyncEngine
import kr.dot.wherepark.data.SyncQueue
import kr.dot.wherepark.data.WidgetRefresh
import kr.dot.wherepark.ui.big

/** One notice about the group: [title] is the bold line, [silent] = change what is already there without a sound. */
data class Notice(val channel: String, val id: Int, val title: String, val text: String, val carId: String?, val silent: Boolean = false)

/**
 * Group push. Firebase is set up by hand from BuildConfig FB_* (gitignored firebase.properties), so without those values
 * the app still builds and a 15-minute pull ("wp-pull") keeps the family in sync; with a token the same pull slows to every 3 hours (a push can be missed).
 */
object Push {
    const val PULL_WORK = "wp-pull"
    const val CH_PARK = "family_park"
    const val CH_DRIVE = "family_drive"
    const val CH_JOIN = "family_join"
    private const val KEY = "wp_notif"
    private const val SENT_KEY = "wp_fcm_sent"
    private const val SENT_AT_KEY = "wp_fcm_sent_at"
    private const val TOLD = "wp_told"

    @Volatile var post: (Context, Notice) -> Unit = ::postNotification
    @Volatile var withdraw: (Context, Int) -> Unit = { ctx, id -> ctx.getSystemService(NotificationManager::class.java).cancel(id) }

    private val configured: Boolean get() = BuildConfig.FB_APP_ID.isNotEmpty()

    /** Setting keys: "park:<carId>", "drive:<carId>", "join". Default: every key on. */
    fun enabled(ctx: Context, key: String): Boolean =
        Prefs.obj(ctx, KEY).let { if (it.has(key)) it.getBoolean(key) else true }

    fun setEnabled(ctx: Context, key: String, on: Boolean) =
        synchronized(SyncQueue) { Prefs.put(ctx, KEY, Prefs.obj(ctx, KEY).put(key, on)) }

    const val RESEND_MS = 24 * 3_600_000L

    /** Same token+auth uploaded less than 24 h ago: the server has it; older uploads are repeated (a server-side loss would otherwise stay). */
    internal fun skipPut(sent: String?, stamp: String, sentAt: Long, now: Long) = sent == stamp && now - sentAt < RESEND_MS

    /** Background thread only (blocks on the token). Uploads the token, or falls back to the 15-minute pull when there is none. */
    fun start(ctx: Context) {
        // not in a group: nothing to pull, so no 15-minute wake-ups (joining calls start again)
        if (GroupStore.auth(ctx) == null) { WorkManager.getInstance(ctx).cancelUniqueWork(PULL_WORK); return }
        val token = token(ctx)
        // same token for the same member as last time: the server already has it, no PUT on every app open
        val stamp = token?.let { t -> GroupStore.auth(ctx)?.let { "$t|$it" } }
        val sp = Prefs.sp(ctx)
        if (stamp != null && skipPut(sp.getString(SENT_KEY, null), stamp, sp.getLong(SENT_AT_KEY, 0), System.currentTimeMillis())) { schedulePull(ctx, slow = true); return }
        if (token != null && Api.setFcmToken(ctx, token)) {
            stamp?.let { sp.edit().putString(SENT_KEY, it).putLong(SENT_AT_KEY, System.currentTimeMillis()).apply() }
            schedulePull(ctx, slow = true)
        } else schedulePull(ctx, slow = token != null)   // a token whose PUT failed keeps the 3-hour pull; 15 min only without push
    }

    fun token(ctx: Context): String? {
        if (!configured) return null
        return try {
            if (FirebaseApp.getApps(ctx).isEmpty()) {
                FirebaseApp.initializeApp(
                    ctx,
                    FirebaseOptions.Builder().setApiKey(BuildConfig.FB_API_KEY).setApplicationId(BuildConfig.FB_APP_ID)
                        .setProjectId(BuildConfig.FB_PROJECT_ID).setGcmSenderId(BuildConfig.FB_SENDER_ID).build(),
                )
            }
            Tasks.await(FirebaseMessaging.getInstance().token, 10, TimeUnit.SECONDS)
        } catch (e: Exception) {
            Log.w("wp-push", "no token: ${e.javaClass.simpleName}")
            null
        }
    }

    /** [slow] = a push token is registered: pull every 3 h as a safety net instead of every 15 min. */
    fun schedulePull(ctx: Context, slow: Boolean = false) {
        val req = PeriodicWorkRequestBuilder<PullWorker>(if (slow) 3L else 15L, if (slow) TimeUnit.HOURS else TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build()
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(PULL_WORK, ExistingPeriodicWorkPolicy.UPDATE, req)
    }

    /**
     * Pushes within 3 s coalesce into one pull ([PushPullWorker]); a newer one restarts the wait. Not KEEP: a push that lands while
     * the pull is already reading the state would be dropped, and a fixed floor would stay wrong here until the 3-hour pull.
     */
    fun handle(ctx: Context, data: Map<String, String>) {
        val type = data["type"] ?: return
        if (type != "park" && type != "cars" && type != "members") return
        kr.dot.wherepark.data.Works.enqueue(ctx, "wp-pushpull", ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<PushPullWorker>().setInitialDelay(3, TimeUnit.SECONDS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build())
    }

    /** One generation-guarded pull, then widget refresh; Merge.state posts the notices. false = retry. */
    fun pullAndNotify(ctx: Context): Boolean = synchronized(SyncEngine) {
        val gen = SyncQueue.generation(ctx)
        val st = Api.state(ctx).getOrNull() ?: return false
        if (Merge.state(ctx, st, gen)) WidgetRefresh.request(ctx)  // false = queue changed: the next pull merges and notifies
        true
    }

    private fun parkId(carId: String) = "p$carId".hashCode()
    private fun driveId(carId: String) = "d$carId".hashCode()

    /** This phone changed the spot itself: what it was told about the car before is old. */
    fun withdrawAll(ctx: Context, carId: String) { withdraw(ctx, parkId(carId)); withdraw(ctx, driveId(carId)) }

    /**
     * While my own save waits, the family's newer spot is not stored here, so every pull finds it "new" again: remember what was told
     * until it is stored. True = told already.
     */
    private fun toldBefore(ctx: Context, carId: String, what: String, waiting: Boolean): Boolean = synchronized(SyncQueue) {
        val o = Prefs.obj(ctx, TOLD)
        val same = o.optString(carId) == what
        if (waiting && !same) Prefs.put(ctx, TOLD, o.put(carId, what))
        if (!waiting && o.has(carId)) Prefs.put(ctx, TOLD, o.also { it.remove(carId) })
        same
    }

    /** What this phone knew right before a merge; [pending] = cars it changed itself and has not sent yet. Read under the queue lock. */
    class Seen(val parks: Map<String, kr.dot.wherepark.core.Park?>, val members: Set<String>, val pending: Set<String>)

    fun seen(ctx: Context) = Seen(
        CarStore.cars(ctx).associate { it.id to ParkStore.latest(ctx, it.id) },
        GroupStore.groups(ctx).flatMap { g -> g.members.map { it.id } }.toSet(),
        SyncQueue.pendingParks(ctx),
    )

    /** Notices for what came in, against [before]: by Merge.state for every pull path, by SyncEngine for the one car whose save lost. */
    fun notifyMerged(ctx: Context, st: ApiState, before: Seen) {
        // nothing known yet (first pull after joining): the family's old spots are not news
        if (before.members.isEmpty()) return
        val oldParks = before.parks
        val oldMembers = before.members
        val meId = st.me?.id ?: GroupStore.me(ctx)?.id
        // every car, my own too (operator 12-03: a family member saved where MY car was and I heard nothing); only what this
        // phone did itself stays silent
        st.cars.forEach { car ->
            val p = st.parks[car.id]
            val old = oldParks[car.id]
            val parkId = parkId(car.id); val driveId = driveId(car.id)
            // changed here and still on its way: the server shows the spot from before it. Only another, newer record is news.
            if (car.id in before.pending && (p == null || p.id == old?.id || p.atMs <= (old?.atMs ?: 0L))) return@forEach
            // undone: no record left, or an older one is back (the server refuses a new record older than the last). Whoever saved
            // the older one, what this phone was told about the undone record is wrong now.
            if (p == null || (old != null && old.id != p.id && p.atMs < old.atMs)) {
                if (old != null) { withdraw(ctx, parkId); if (old.state == ParkState.DRIVING) withdraw(ctx, driveId) }
                return@forEach
            }
            if (old?.id == p.id && old.state != ParkState.PARKED && p.state == ParkState.PARKED) return@forEach withdraw(ctx, driveId)  // the drive was taken back
            if (old?.id == p.id && old.state == p.state) {
                // a repeat, or the same record with the spot fixed: the notice follows without a sound, also for a spot I saved (my own
                // fix is already in [old]). No name: the server keeps who saved it, not who fixed it.
                if (p.state == ParkState.PARKED && old.spot != p.spot) {
                    if (enabled(ctx, "park:${car.id}"))
                        post(ctx, Notice(CH_PARK, parkId, parkTitle(p.spot, car.name), parkLine("자리를 고쳤어요", p.spot), car.id, silent = true))
                    else withdraw(ctx, parkId)   // one from before the switch went off would keep the old spot
                }
                return@forEach
            }
            if (p.state != ParkState.PARKED) withdraw(ctx, parkId)      // the car is not there any more
            if (p.state != ParkState.DRIVING) withdraw(ctx, driveId)    // nor on the road
            val byMe = meId != null && (if (p.state == ParkState.DRIVING) (p.drivingById ?: p.byId) else p.byId) == meId
            if (byMe) return@forEach
            // someone else saved where the car is: this phone's own "어디 댔어요?" question for it is answered
            if (p.state == ParkState.PARKED) kr.dot.wherepark.car.ExitNotifier.cancel(ctx, car.id)
            if (toldBefore(ctx, car.id, "${p.id}:${p.state}", waiting = car.id in before.pending)) return@forEach
            when (p.state) {
                ParkState.DRIVING -> if (enabled(ctx, "drive:${car.id}"))
                    post(ctx, Notice(CH_DRIVE, driveId, "나갔어요 · ${car.name}", whoText(p.drivingOther, p.drivingBy ?: p.byName, "가져갔어요"), car.id))
                ParkState.PARKED -> if (enabled(ctx, "park:${car.id}"))
                    post(ctx, Notice(CH_PARK, parkId, parkTitle(p.spot, car.name), parkLine(whoText(p.byOther, p.byName, "댔어요"), p.spot), car.id))
                    else withdraw(ctx, parkId)
                ParkState.LEFT -> {}
            }
        }
        if (enabled(ctx, "join")) st.groups.forEach { g ->
            g.members.filter { it.id !in oldMembers && !it.me }.forEach {
                post(ctx, Notice(CH_JOIN, "j${it.id}".hashCode(), "어디댔어", "${josa(it.name, "이", "가")} '${g.name}' 그룹에 들어왔어요", null)) }
        }
    }

    /** The bold line: the spot first, so a big font cuts the car name and not the spot. A memo alone stands in for the spot. */
    private fun parkTitle(spot: Spot, car: String): String {
        val (a, b) = spot.big()
        val where = "$a $b".trim().ifEmpty { spot.memo.orEmpty() }
        return listOf(where, car).filter { it.isNotBlank() }.joinToString(" · ")
    }

    /** "아빠가 댔어요 · 엘리베이터 옆": the memo without the words the bold line already says. */
    private fun parkLine(what: String, spot: Spot): String =
        listOf(what, if (spot.placed) spot.restAfterSpotWords() else "").filter { it.isNotBlank() }.joinToString(" · ")

    internal fun whoText(other: Boolean, who: String, did: String) = if (other) "다른 그룹에서 $did" else "${josa(who, "이", "가")} $did"

    /** Called once from App.onCreate. */
    fun createChannels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_PARK, "그룹에서 댔을 때", NotificationManager.IMPORTANCE_DEFAULT))
        nm.createNotificationChannel(NotificationChannel(CH_DRIVE, "그룹에서 가져갔을 때", NotificationManager.IMPORTANCE_DEFAULT))
        nm.createNotificationChannel(NotificationChannel(kr.dot.wherepark.car.ExitNotifier.CH_EXIT, "차에서 내리면 묻기", NotificationManager.IMPORTANCE_HIGH))
        nm.createNotificationChannel(NotificationChannel(CH_JOIN, "그룹 참여", NotificationManager.IMPORTANCE_DEFAULT))
    }

    internal fun postNotification(ctx: Context, n: Notice) {
        if (ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        try {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            val notification = NotificationCompat.Builder(ctx, n.channel).setSmallIcon(R.drawable.ic_car)
                .setContentTitle(n.title).setContentText(n.text).setStyle(NotificationCompat.BigTextStyle().bigText(n.text)).setAutoCancel(true).setSilent(n.silent)
            if (n.carId != null) notification.setContentIntent(PendingIntent.getActivity(
                ctx, n.id, Intent(ctx, MainActivity::class.java).setAction(Intent.ACTION_VIEW).putExtra("car_id", n.carId),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            ))
            nm.notify(n.id, notification.build())
        } catch (e: RuntimeException) {
            Log.w("wp-push", "notify failed: $e")
        }
    }
}

class PullWorker(ctx: Context, params: WorkerParameters) : Worker(ctx, params) {
    override fun doWork(): Result {
        if (!GroupStore.joined(applicationContext)) return Result.success()
        return if (SyncEngine.pull(applicationContext)) Result.success() else Result.retry()  // pull() already refreshes the widgets
    }
}

class PushPullWorker(ctx: Context, params: WorkerParameters) : Worker(ctx, params) {
    override fun doWork(): Result =
        if (!GroupStore.joined(applicationContext) || Push.pullAndNotify(applicationContext)) Result.success() else Result.retry()
}

class PushService : FirebaseMessagingService() {
    override fun onMessageReceived(message: RemoteMessage) {
        try {
            Push.handle(this, message.data)
        } catch (e: Exception) {
            Log.w("wp-push", "handle failed: ${e.javaClass.simpleName}")
        }
    }

    override fun onNewToken(token: String) {
        // not in a group: no pull to schedule (Push.start cancels it for the same reason)
        if (GroupStore.auth(this) == null) return
        Push.schedulePull(this, slow = Api.setFcmToken(this, token))
    }
}
