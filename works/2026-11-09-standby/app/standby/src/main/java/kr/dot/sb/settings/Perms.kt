package kr.dot.sb.settings

import android.Manifest
import android.app.Activity
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.core.app.NotificationManagerCompat
import kr.dot.sb.R
import kr.dot.sb.data.UsageApps
import kr.dot.sb.model.AppConfig
import kr.dot.sb.model.AppSource
import kr.dot.sb.model.CardType

/**
 * The things StandBy needs the user to grant, mockup `PERMS` order (r10 checklist). Photos need none (plan-r15
 * B1). plan-r15 F3/F7: [ko] names the effect, [why] says what you get, [need] is the [PermLine] at the feature.
 */
enum class Perm(@StringRes val koRes: Int, @StringRes val whyRes: Int, @StringRes val buttonRes: Int, @StringRes val needRes: Int) {
    /** plan-r16 T9: a warning, not a grant: "missing" while the system screen saver is on and set to ours. */
    SCREEN_SAVER(R.string.clock_perm_saver, R.string.clock_perm_saver_why, R.string.clock_perm_open_settings, R.string.clock_perm_saver_need),
    NOTIFICATIONS(R.string.clock_perm_notif, R.string.clock_perm_notif_why, R.string.clock_perm_allow, R.string.clock_perm_notif_need),
    POST(R.string.clock_perm_post, R.string.clock_perm_post_why, R.string.clock_perm_allow, R.string.clock_perm_post_need),
    FULL_SCREEN(R.string.clock_perm_fullscreen, R.string.clock_perm_fullscreen_why, R.string.clock_perm_allow, R.string.clock_perm_fullscreen_need),
    EXACT_ALARM(R.string.clock_perm_alarms, R.string.clock_perm_alarms_why, R.string.clock_perm_allow, R.string.clock_perm_alarms_need),
    CALENDAR(R.string.clock_perm_calendar, R.string.clock_perm_calendar_why, R.string.clock_perm_allow, R.string.clock_perm_calendar_need),
    BATTERY(R.string.clock_perm_battery, R.string.clock_perm_battery_why, R.string.clock_perm_open_settings_on, R.string.clock_perm_battery_need),
    USAGE(R.string.clock_perm_usage, R.string.clock_perm_usage_why, R.string.clock_perm_allow, R.string.clock_perm_usage_need),
    ;

    // Composable getters keep the old `perm.ko` / `.why` / `.button` / `.need` call sites compiling.
    val ko: String @Composable get() = stringResource(koRes)
    val why: String @Composable get() = stringResource(whyRes)
    val button: String @Composable get() = stringResource(buttonRes)
    val need: String @Composable get() = stringResource(needRes)

    companion object {
        /**
         * What "충전하면 자동으로 켜기" cannot do without (ChargeRules.decide): no POST = nothing is posted, no FULL_SCREEN =
         * only a notification that waits for a tap.
         */
        val START_NEEDS = listOf(POST, FULL_SCREEN)

        /**
         * The first run's walk: [START_NEEDS], then the listener. Without the listener the charging job alone starts it:
         * later (up to minutes), and only when the phone was not in use at the plug-in (nothing hears the screen go off).
         */
        val CHARGE_START = START_NEEDS + NOTIFICATIONS

        /** How many of [START_NEEDS] are still to allow; 0 = plugging in really brings the clock up. */
        fun startLeft(granted: Map<Perm, Boolean>): Int = START_NEEDS.count { granted[it] != true }
    }
}

object Perms {
    /**
     * What is still to allow for what is on now: the charge start, a set-early glow, and the card on top of each slot of the
     * pages that are on. Everything else is asked where its feature is and never counted.
     */
    fun wanted(c: AppConfig, granted: Map<Perm, Boolean>): List<Perm> {
        val pages = Pages.visible(c).flatMap { p -> p.board?.slots ?: if (p.index == 0) listOf(c.widgetLeft, c.widgetRight) else emptyList() }
        val cards = pages.mapNotNull { it.firstOrNull() }.toSet()
        return buildList {
            if (c.startOnCharge) { addAll(Perm.START_NEEDS); add(Perm.SCREEN_SAVER) }
            if (CardType.MUSIC in cards || CardType.NOTIF in cards) add(Perm.NOTIFICATIONS)
            if (CardType.AGENDA in cards) add(Perm.CALENDAR)
            if (CardType.APPS in cards && c.appsCard.appSource != AppSource.PICKED) add(Perm.USAGE)
            if (c.glowStartMinBefore > 0) add(Perm.EXACT_ALARM)
        }.filter { granted[it] != true }
    }

    /** A page that is on shows photos and no folder is picked. */
    fun wantsFolder(c: AppConfig): Boolean = c.photoFolders.isEmpty() && (kr.dot.sb.data.Needs.photos(c) || kr.dot.sb.data.Needs.memory(c))

    /** Usage access is listed only while an app card takes its apps from usage history. */
    fun forConfig(config: AppConfig): List<Perm> {
        val cards = config.widgetLeft + config.widgetRight + config.boards.flatMap { it.slots.flatten() }
        val usage = CardType.APPS in cards && config.appsCard.appSource != AppSource.PICKED
        return (Perm.START_NEEDS + Perm.entries).distinct().filter { it != Perm.USAGE || usage }
    }

    fun granted(ctx: Context): Map<Perm, Boolean> {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val pm = ctx.getSystemService(PowerManager::class.java)
        fun has(p: String) = ctx.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED
        return mapOf(
            Perm.SCREEN_SAVER to !screenSaverWarning(
                runCatching { Settings.Secure.getInt(ctx.contentResolver, "screensaver_enabled") }.getOrNull(),
                runCatching { Settings.Secure.getString(ctx.contentResolver, "screensaver_components") }.getOrNull(),
                ctx.packageName,
            ),
            Perm.NOTIFICATIONS to (ctx.packageName in NotificationManagerCompat.getEnabledListenerPackages(ctx)),
            Perm.POST to has(Manifest.permission.POST_NOTIFICATIONS),
            Perm.CALENDAR to has(Manifest.permission.READ_CALENDAR),
            Perm.FULL_SCREEN to (nm?.canUseFullScreenIntent() == true),
            Perm.EXACT_ALARM to (am?.canScheduleExactAlarms() == true),
            Perm.BATTERY to (pm?.isIgnoringBatteryOptimizations(ctx.packageName) == true),
            Perm.USAGE to UsageApps.granted(ctx),
        )
    }

    /**
     * plan-r16 T9: the screen saver is on and set to us, so a timeout starts our black stub instead of turning the panel
     * off. Unreadable settings = no warning.
     */
    fun screenSaverWarning(enabled: Int?, components: String?, pkg: String): Boolean =
        enabled == 1 && components.orEmpty().split(',').any { it.trim().substringBefore('/') == pkg }

    private fun pkg(ctx: Context) = Uri.parse("package:${ctx.packageName}")

    /** Screen saver page: the public action first, then the AOSP activity One UI hides behind it (same as the probe app). */
    private fun dreamIntents() = listOf(
        Intent(Settings.ACTION_DREAM_SETTINGS),
        Intent().setComponent(ComponentName("com.android.settings", "com.android.settings.Settings\$DreamSettingsActivity")),
    )

    /** Intent that opens the system page for [p]; null for runtime permissions (requested in-app). */
    fun intents(ctx: Context, p: Perm): List<Intent> = when (p) {
        Perm.SCREEN_SAVER -> dreamIntents()
        // this app's own switch; the list of every app where a phone has no such page
        Perm.NOTIFICATIONS -> listOf(
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, ComponentName(ctx, kr.dot.sb.platform.Listener::class.java).flattenToString()),
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS),
        )
        Perm.USAGE -> listOf(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, pkg(ctx)), Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        Perm.FULL_SCREEN -> listOf(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, pkg(ctx)), Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg(ctx)))
        Perm.EXACT_ALARM -> listOf(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, pkg(ctx)), Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg(ctx)))
        Perm.BATTERY -> listOf(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS), Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg(ctx)))
        Perm.CALENDAR -> listOf(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg(ctx)))
        Perm.POST -> listOf(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName), Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg(ctx)))
    }

    /** Asked in-app; empty = a system page. */
    fun runtimePermissions(p: Perm): List<String> = when (p) {
        Perm.POST -> listOf(Manifest.permission.POST_NOTIFICATIONS)
        Perm.CALENDAR -> listOf(Manifest.permission.READ_CALENDAR)
        else -> emptyList()
    }

    /** The system page for [p]; false (after a toast) when none opens. */
    fun open(activity: Activity, p: Perm): Boolean {
        for (i in intents(activity, p)) if (runCatching { activity.startActivity(i) }.isSuccess) return true
        Toast.makeText(activity, activity.getString(R.string.clock_perm_open_failed), Toast.LENGTH_LONG).show()
        return false
    }

    /** Fold or Flip: has a hinge sensor. The mood-light settings only make sense there. */
    fun isFoldable(ctx: Context): Boolean = ctx.packageManager.hasSystemFeature("android.hardware.sensor.hinge_angle")

    /**
     * Fold, Flip or bar phone, for the preview's 커버|안쪽 toggle.
     * ponytail: Samsung model prefix (SM-F7xx = Flip); any other hinge phone counts as a Fold. Read the display sizes
     * (WindowManager) if a non-Samsung flip shows up.
     */
    fun phone(ctx: Context): Phone = when {
        !isFoldable(ctx) -> Phone.BAR
        android.os.Build.MODEL.startsWith("SM-F7") -> Phone.FLIP
        else -> Phone.FOLD
    }
}

/**
 * plan-r13 B1 [차례로 켜기]: one pass over the missing permissions, each opened once. [advance] is called with the step
 * that just finished (null to start); a report for any other step is a repeat (runtime callback and onResume both fire)
 * and is ignored.
 */
data class PermWalk(val asked: Set<Perm> = emptySet(), val current: Perm? = null, val done: Boolean = false) {
    fun advance(from: Perm?, missing: List<Perm>): PermWalk {
        if (done || from != current) return this
        val n = next(missing, asked) ?: return copy(current = null, done = true)
        return copy(asked = asked + n, current = n)
    }

    companion object {
        fun next(missing: List<Perm>, asked: Set<Perm>): Perm? = missing.firstOrNull { it !in asked }

        /**
         * Whether the first run (plan-r15 F3) opens: until it was done once, except for a config saved before r13 (v <= 10:
         * the app was in use before the first run existed). The install times do not count: Play may update the app before it
         * is opened the first time. [again] = 정보 › 처음 설정으로 asked for it (F8).
         */
        fun starts(done: Boolean, storedVersion: Int?, again: Boolean = false): Boolean =
            !done && (again || storedVersion == null || storedVersion > 10)
    }
}
