package kr.dot.sb.platform

import android.content.Context
import android.content.Intent
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import kr.dot.sb.data.HostCallbacks
import kr.dot.sb.data.StandbyStateHolder
import kr.dot.sb.model.SleepSound
import kr.dot.sb.settings.SettingsActivity
import kr.dot.sb.ui.theme.switchFromPanel
import kr.dot.sb.ui.screens.StandbyRoot
import kr.dot.sb.ui.state.StandbyActions

/** A LifecycleOwner for a ComposeView outside an activity: the three owners Compose looks for. */
class ViewOwner : LifecycleOwner, SavedStateRegistryOwner, ViewModelStoreOwner {
    private val registry = LifecycleRegistry(this)
    private val saved = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry: SavedStateRegistry get() = saved.savedStateRegistry
    override val viewModelStore = ViewModelStore()

    init {
        saved.performAttach()
        saved.performRestore(null)
    }

    /** Owners go on the window's decor view so every view below finds them. */
    fun attachTo(root: View) {
        root.setViewTreeLifecycleOwner(this)
        root.setViewTreeSavedStateRegistryOwner(this)
        root.setViewTreeViewModelStoreOwner(this)
        registry.currentState = Lifecycle.State.RESUMED
    }

    fun destroy() {
        registry.currentState = Lifecycle.State.DESTROYED
        viewModelStore.clear()
    }
}

/** The one [StandbyActions] implementation. */
class HostActions(
    private val ctx: Context,
    private val holder: StandbyStateHolder,
    private val host: HostCallbacks,
) : StandbyActions {
    override fun mediaPlayPause() = holder.mediaPlayPause()
    override fun mediaNext() = holder.mediaNext()
    override fun mediaPrev() = holder.mediaPrev()
    override fun openMediaApp() { holder.mediaPackage?.let(::openApp) }
    override fun openApp(pkg: String) = host.unlockThen {
        ctx.packageManager.getLaunchIntentForPackage(pkg)?.let { runCatching { ctx.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
    }
    override fun openPhoto(uri: String) {
        host.unlockThen {
            runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(android.net.Uri.parse(uri), "image/*").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)) }
        }
    }
    override fun photoTheme(folder: String?) = holder.photoTheme(folder)
    override fun tipSeen(name: String) = kr.dot.sb.settings.ConfigStore.update(ctx) { it.copy(tipsSeen = it.tipsSeen + name) }
    override fun setLook(look: kr.dot.sb.ui.theme.Look) = kr.dot.sb.settings.ConfigStore.update(ctx) { it.switchFromPanel(look) }
    override fun openAlarmApp() = host.unlockThen {
        runCatching { ctx.startActivity(Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
    override fun setQuickAlarm(at: java.time.LocalDateTime) {
        // EXTRA_SKIP_UI: the clock app sets it silently (SET_ALARM is a normal permission); no handler = nothing happens
        runCatching {
            ctx.startActivity(
                Intent(android.provider.AlarmClock.ACTION_SET_ALARM).putExtra(android.provider.AlarmClock.EXTRA_HOUR, at.hour)
                    .putExtra(android.provider.AlarmClock.EXTRA_MINUTES, at.minute).putExtra(android.provider.AlarmClock.EXTRA_SKIP_UI, true)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }
    override fun setCardFace(boardId: String, slot: Int, index: Int, face: kr.dot.sb.model.FaceId) =
        kr.dot.sb.settings.ConfigStore.update(ctx) { kr.dot.sb.settings.BoardOps.setFace(it, face) }
    override fun setCalendarStyle(style: kr.dot.sb.model.CalendarStyle) =
        kr.dot.sb.settings.ConfigStore.update(ctx) { it.copy(calendarStyle = style) }
    override fun timerToggle(id: String) = holder.timerToggle(id)
    override fun timerReset(id: String) = holder.timerReset(id)
    override fun timerSwitch(id: String) = holder.timerSwitch(id)
    override fun timerSet(id: String, minutes: Int) = holder.timerSet(id, minutes)
    override fun sleepToggle() = holder.sleepToggle()
    override fun sleepPick(sound: SleepSound, toggle: Boolean) = holder.sleepPick(sound, toggle)
    override fun sleepMinutesNext() = holder.sleepMinutesNext()
    override fun alarmSnooze() = ListenerBus.snooze(ctx)
    override fun alarmStop() = ListenerBus.stop(ctx)
    override fun alarmClose() = holder.closeAlarm()
    override fun notificationTap(key: String) {
        val pi = holder.notificationIntentOf(key)
        val pkg = holder.notificationPackageOf(key)
        holder.dismissNotification()
        if (pi == null && pkg == null) return
        // like the system shade: unlock first, then the app's own tap intent; an app without one just opens
        host.unlockThen {
            if (pi != null && ListenerBus.open(ctx, key, pi)) return@unlockThen
            pkg?.let { ctx.packageManager.getLaunchIntentForPackage(it) }?.let { runCatching { ctx.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
        }
    }
    override fun notificationDismiss(key: String) = holder.dismissNotification()
    override fun notificationClear(keys: List<String>) = holder.clearNotifications(keys)
    override fun liveToggle() = holder.liveToggle()
    override fun retryFeeds() = holder.retryFeeds()
    override fun openSettings(section: String?) = host.unlockThen {
        // every entry from StandBy gets its own short-lived settings task: an open settings task would be brought
        // forward as it was (stale screen), and leaving this one goes straight back to StandBy
        val own = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK or Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
        ctx.startActivity(Intent(ctx, SettingsActivity::class.java).putExtra("section", section).addFlags(own))
    }
    override fun openExactAlarm() = host.unlockThen {
        val i = Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, android.net.Uri.parse("package:${ctx.packageName}"))
        runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
    override fun userActivity() = holder.touch()
    override fun pageChanged(page: Int) = holder.onPage(page)
    override fun setBrightness(value: Float) = holder.setUserBrightness(value)
    override fun moodShowing(on: Boolean) = holder.moodShowing(on)
    override fun moodDone() = holder.moodDone()
    override fun toggleNight() = holder.toggleNight()
    override fun setRinger(r: kr.dot.sb.ui.state.Ringer) = holder.setRinger(r)
    override fun setVolume(v: Float) = holder.setVolume(v)
    override fun setDnd(on: Boolean) = holder.setDnd(on)
    override fun openDndAccess() = host.unlockThen {
        runCatching { ctx.startActivity(Intent(android.provider.Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
    override fun exit() = host.finish()
}

/**
 * Own rotation (dreams cannot request an orientation, spec E4): the child gets width and height swapped for 90/270
 * and is turned about its centre; Compose maps touches through the layer, so hit testing follows.
 */
@Composable
fun RotatedBox(degrees: Int, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Layout(content, modifier) { measurables, c ->
        val swap = degrees % 180 != 0
        val cc = if (swap) Constraints.fixed(c.maxHeight, c.maxWidth) else Constraints.fixed(c.maxWidth, c.maxHeight)
        val placeables = measurables.map { it.measure(cc) }
        layout(c.maxWidth, c.maxHeight) {
            placeables.forEach { it.placeWithLayer((c.maxWidth - it.width) / 2, (c.maxHeight - it.height) / 2) { rotationZ = degrees.toFloat() } }
        }
    }
}

@Composable
fun HostContent(holder: StandbyStateHolder, actions: StandbyActions) {
    val state by holder.state.collectAsState()
    // r11 perf: handed down as a State, read only by the timer / media cards
    val ticks = holder.ticks.collectAsState()
    val config by holder.uiConfig.collectAsState()
    val rotation by holder.rotation.collectAsState()
    RotatedBox(rotation, Modifier.fillMaxSize().background(Color.Black)) { // literal-ok: display off = pure black
        val ctx = androidx.compose.ui.platform.LocalContext.current
        // colour edits made in the clocks page edit mode persist like settings edits
        androidx.compose.runtime.CompositionLocalProvider(kr.dot.sb.ui.state.LocalLiveTicks provides ticks) {
            StandbyRoot(state, config, actions, Modifier.fillMaxSize()) { face, style ->
                kr.dot.sb.settings.ConfigStore.update(ctx) { it.copy(styles = it.styles + (face to style)) }
            }
        }
    }
}
