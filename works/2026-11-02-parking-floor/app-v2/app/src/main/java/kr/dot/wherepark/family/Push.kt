package kr.dot.wherepark.family

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.util.Log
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
import kr.dot.wherepark.core.isMine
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
import kr.dot.wherepark.ui.short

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

    @Volatile var post: (Context, String, Int, String, String?) -> Unit = ::postNotification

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

    /** Pushes within 3 s coalesce into one pull ([PushPullWorker]); the first one wins (KEEP). */
    fun handle(ctx: Context, data: Map<String, String>) {
        val type = data["type"] ?: return
        if (type != "park" && type != "cars" && type != "members") return
        try {
            WorkManager.getInstance(ctx).enqueueUniqueWork(
                "wp-pushpull", ExistingWorkPolicy.KEEP,
                OneTimeWorkRequestBuilder<PushPullWorker>().setInitialDelay(3, TimeUnit.SECONDS)
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build(),
            )
        } catch (_: IllegalStateException) {
            // WorkManager not initialised (plain unit tests)
        }
    }

    /** One generation-guarded pull, then widget refresh; Merge.state posts the notices. false = retry. */
    fun pullAndNotify(ctx: Context): Boolean {
        val gen = SyncQueue.generation(ctx)
        val st = Api.state(ctx).getOrNull() ?: return false
        if (Merge.state(ctx, st, gen)) WidgetRefresh.request(ctx)  // false = queue changed: the next pull merges and notifies
        return true
    }

    /** What this phone knew right before a merge. */
    class Seen(val parks: Map<String, kr.dot.wherepark.core.Park?>, val members: Set<String>)

    fun seen(ctx: Context) = Seen(
        CarStore.cars(ctx).associate { it.id to ParkStore.latest(ctx, it.id) },
        GroupStore.groups(ctx).flatMap { g -> g.members.map { it.id } }.toSet(),
    )

    /** Notices for what a merge brought in, against [before]. Called by Merge.state for every pull path. */
    fun notifyMerged(ctx: Context, st: ApiState, before: Seen) {
        // nothing known yet (first pull after joining): the family's old spots are not news
        if (before.members.isEmpty()) return
        val oldParks = before.parks
        val oldMembers = before.members
        val meId = st.me?.id ?: GroupStore.me(ctx)?.id
        // every car, my own too (operator 12-03: a family member saved where MY car was and I heard nothing); only what this
        // phone did itself stays silent
        st.cars.forEach { car ->
            val p = st.parks[car.id] ?: return@forEach
            val old = oldParks[car.id]
            if (old?.id == p.id && old.state == p.state) return@forEach  // an undo or a repeat: nothing new
            val byMe = meId != null && (if (p.state == ParkState.DRIVING) (p.drivingById ?: p.byId) else p.byId) == meId
            if (byMe) return@forEach
            // someone else saved where the car is: this phone's own "어디 댔어요?" question for it is answered
            if (p.state == ParkState.PARKED) kr.dot.wherepark.car.ExitNotifier.cancel(ctx, car.id)
            when (p.state) {
                ParkState.DRIVING -> if (enabled(ctx, "drive:${car.id}"))
                    post(ctx, CH_DRIVE, "d${car.id}".hashCode(), driveText(p.drivingOther, p.drivingBy ?: p.byName, car.name), car.id)
                ParkState.PARKED -> if (enabled(ctx, "park:${car.id}"))
                    post(ctx, CH_PARK, "p${car.id}".hashCode(), listOf(parkText(p.byOther, p.byName, car.name), p.spot.short(), p.spot.memo.orEmpty()).filter { it.isNotBlank() }.joinToString(" · "), car.id)
                ParkState.LEFT -> {}
            }
        }
        if (enabled(ctx, "join")) st.groups.forEach { g ->
            g.members.filter { it.id !in oldMembers && !it.me }.forEach { post(ctx, CH_JOIN, "j${it.id}".hashCode(), "${josa(it.name, "이", "가")} '${g.name}' 그룹에 들어왔어요", null) }
        }
    }

    internal fun driveText(other: Boolean, who: String, car: String) =
        if (other) "다른 그룹에서 ${josa(car, "을", "를")} 가져갔어요" else "${josa(who, "이", "가")} 운행을 시작했어요"

    internal fun parkText(other: Boolean, who: String, car: String) =
        if (other) "다른 그룹에서 ${josa(car, "을", "를")} 댔어요" else "${josa(who, "이", "가")} ${josa(car, "을", "를")} 댔어요"

    /** Called once from App.onCreate. */
    fun createChannels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_PARK, "그룹에서 댔을 때", NotificationManager.IMPORTANCE_DEFAULT))
        nm.createNotificationChannel(NotificationChannel(CH_DRIVE, "그룹에서 가져갔을 때", NotificationManager.IMPORTANCE_DEFAULT))
        nm.createNotificationChannel(NotificationChannel(kr.dot.wherepark.car.ExitNotifier.CH_EXIT, "차에서 내리면 묻기", NotificationManager.IMPORTANCE_HIGH))
        nm.createNotificationChannel(NotificationChannel(CH_JOIN, "그룹 참여", NotificationManager.IMPORTANCE_DEFAULT))
    }

    internal fun postNotification(ctx: Context, channel: String, id: Int, text: String, carId: String?) {
        if (ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        try {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            val notification = Notification.Builder(ctx, channel).setSmallIcon(R.drawable.ic_car)
                .setContentTitle("어디댔어").setContentText(text).setStyle(Notification.BigTextStyle().bigText(text)).setAutoCancel(true)
            if (carId != null) notification.setContentIntent(PendingIntent.getActivity(
                ctx, id, Intent(ctx, MainActivity::class.java).setAction(Intent.ACTION_VIEW).putExtra("car_id", carId),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            ))
            nm.notify(id, notification.build())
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
