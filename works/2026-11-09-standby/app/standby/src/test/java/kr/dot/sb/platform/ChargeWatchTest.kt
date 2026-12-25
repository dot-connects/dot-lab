package kr.dot.sb.platform

import android.app.job.JobScheduler
import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import kr.dot.sb.data.StandbyStateHolder
import kr.dot.sb.data.HostCallbacks
import kr.dot.sb.data.StartEvent
import kr.dot.sb.data.StartPolicy
import kr.dot.sb.settings.ConfigStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/** r56: the charge start without notification access, and the start page a stand session may not overwrite. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ChargeWatchTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private val jobs get() = ctx.getSystemService(JobScheduler::class.java)
    private val handled get() = ctx.getSharedPreferences("charge_start", Context.MODE_PRIVATE).getBoolean("plugHandled", false)

    @Suppress("DEPRECATION")
    private fun plugged(p: Int) = ctx.sendStickyBroadcast(Intent(Intent.ACTION_BATTERY_CHANGED).putExtra(BatteryManager.EXTRA_PLUGGED, p))

    @Before fun reset() {
        ConfigStore.forgetMemory(); jobs.cancelAll()
        ctx.getSharedPreferences("charge_start", Context.MODE_PRIVATE).edit().clear().commit()
        ListenerBus.listener = null
        shadowOf(ctx as android.app.Application).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        screen(false)
    }

    private val main get() = shadowOf(Looper.getMainLooper())
    private val shown get() = ctx.getSharedPreferences("charge_start", Context.MODE_PRIVATE).getBoolean("shown", false)
    private fun screen(on: Boolean) = shadowOf(ctx.getSystemService(android.os.PowerManager::class.java)).setIsInteractive(on)
    private fun pending() = jobs.allPendingJobs.map { it.id }

    /** Every case of the look: only a dark, plugged phone whose stand has not been up yet shows it. */
    @Test fun watchTable() {
        for (plugged in listOf(true, false)) for (on in listOf(true, false)) for (alive in listOf(true, false)) for (up in listOf(true, false)) {
            val want = when {
                !plugged -> StartPolicy.Watch.UNPLUGGED
                !on && !alive && !up -> StartPolicy.Watch.SHOW
                else -> StartPolicy.Watch.WAIT
            }
            assertEquals("plugged=$plugged on=$on alive=$alive shown=$up", want, StartPolicy.watch(plugged, on, alive, up))
        }
    }

    /** Plugged in while in use, screen off a minute later: it comes up. Closed again, the same charge brings nothing. */
    @Test fun pluggedWhileInUseComesUpOnceTheScreenIsOff() {
        plugged(BatteryManager.BATTERY_PLUGGED_USB); screen(true)
        ChargeStart.onEvent(ctx, StartEvent.JOB)
        var done = 0
        ChargeStart.onWatch(ctx, now = true) { done++ }
        main.idleFor(Duration.ofSeconds(60))
        assertFalse("someone is at the phone", shown)
        screen(false); ctx.sendBroadcast(Intent(Intent.ACTION_SCREEN_OFF))
        main.idleFor(Duration.ofSeconds(40))
        assertTrue(shown)
        assertEquals(1, done)
        assertEquals("the next look is only for the unplug", listOf(ChargeStart.WATCH_ID), pending())
        val n = shadowOf(ctx.getSystemService(android.app.NotificationManager::class.java))
        ctx.getSystemService(android.app.NotificationManager::class.java).cancelAll()
        ChargeStart.onWatch(ctx, now = false) { done++ }
        main.idleFor(Duration.ofSeconds(40))
        assertEquals("closed by the user: not again in this charge", 0, n.size())
    }

    /** Off the charger for a moment after a session, back on: a new plug session, so the charging job waits again. */
    @Test fun aReplugSoonAfterASessionStartsANewOne() {
        plugged(BatteryManager.BATTERY_PLUGGED_WIRELESS)
        ChargeStart.onEvent(ctx, StartEvent.JOB); ChargeStart.markShown(ctx)
        ChargeStart.onWatch(ctx, now = true) {}
        main.idleFor(Duration.ofSeconds(20))
        plugged(0); ctx.sendBroadcast(Intent(Intent.ACTION_POWER_DISCONNECTED))
        main.idleFor(Duration.ofSeconds(4))
        assertFalse(handled); assertFalse(shown)
        assertEquals("the charging job alone waits for the next plug-in", listOf(true), jobs.allPendingJobs.map { it.isRequireCharging })
    }

    @Test fun aLookFindsTheUnplugAndAFlapIsNone() {
        plugged(BatteryManager.BATTERY_PLUGGED_USB); screen(true)
        ChargeStart.onEvent(ctx, StartEvent.JOB)
        plugged(0)
        ChargeStart.onWatch(ctx, now = false) {}
        assertTrue(handled)
        plugged(BatteryManager.BATTERY_PLUGGED_USB)
        main.idleFor(Duration.ofSeconds(4))
        assertTrue("a flap", handled)
        plugged(0)
        ChargeStart.onWatch(ctx, now = false) {}
        main.idleFor(Duration.ofSeconds(4))
        assertFalse(handled)
    }

    @Test fun nothingIsScheduledWithoutNotifications() {
        plugged(BatteryManager.BATTERY_PLUGGED_USB)
        shadowOf(ctx as android.app.Application).denyPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        ChargeStart.watch(ctx, now = true)
        assertEquals(emptyList<Int>(), pending())
    }

    @Test fun swipingOnTheStandKeepsAPickedStartPage() {
        val host = object : HostCallbacks {
            override fun finish() {}
            override fun setBrightness(b: Float) {}
            override fun unlockThen(block: () -> Unit) {}
            override fun openGlow() {}
        }
        val h = StandbyStateHolder(ctx, host, ownRotation = false)
        h.onPage(4)
        assertEquals("never picked: the last page seen", 4, ConfigStore.flow(ctx).value.startPage)
        ConfigStore.update(ctx) { it.copy(startPage = 2, startFixed = true) }
        h.onPage(6)
        assertEquals(2, ConfigStore.flow(ctx).value.startPage)
        ConfigStore.forgetMemory()
        assertTrue(ConfigStore.flow(ctx).value.startFixed)
    }
}
