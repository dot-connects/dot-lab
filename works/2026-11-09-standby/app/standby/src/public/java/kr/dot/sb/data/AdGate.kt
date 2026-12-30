package kr.dot.sb.data

import android.app.Activity
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kr.dot.sb.BuildConfig
import kr.dot.sb.settings.AdSheet
import kr.dot.sb.settings.ConfigStore

object AdGate {
    private const val PREFS = "ad_gate"
    private const val UNTIL = "unlockedUntil"

    private fun until(ctx: Context): Long = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(UNTIL, 0L)

    fun isOpen(ctx: Context): Boolean = AdUnlock.isOpen(System.currentTimeMillis(), until(ctx))

    fun minutesLeft(ctx: Context): Int = AdUnlock.minutesLeft(System.currentTimeMillis(), until(ctx))

    fun grant(ctx: Context) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putLong(UNTIL, AdUnlock.grant(System.currentTimeMillis())).apply()
    }

    /**
     * Someone answered the consent form before (Europe, UK): only they get the row that opens it again. The form leaves its answer
     * in the default preferences (IAB TCF); the SDK's own consentStatus is unknown until a request is made in this process.
     */
    fun consentAsked(ctx: Context): Boolean =
        !ctx.getSharedPreferences("${ctx.packageName}_preferences", Context.MODE_PRIVATE).getString("IABTCF_TCString", null).isNullOrEmpty()

    /** The consent choices again; [failed] = it could not be shown (offline, or no form is needed here any more). */
    fun openConsent(ctx: Context, failed: () -> Unit) {
        val activity = activityOf(ctx) ?: return failed()
        UserMessagingPlatform.getConsentInformation(activity).requestConsentInfoUpdate(activity, ConsentRequestParameters.Builder().build(), {
            UserMessagingPlatform.showPrivacyOptionsForm(activity) { error -> if (error != null) failed() }
        }, { failed() })
    }
}

private fun activityOf(ctx: Context): Activity? = generateSequence(ctx) { (it as? android.content.ContextWrapper)?.baseContext }.firstNotNullOfOrNull { it as? Activity }

/** An ad that is not there after this long lets the user through. */
private const val LOAD_MS = 8_000L

/**
 * Runs an action at once while the 30 minutes are open, else asks with [AdSheet] first. The ad starts only from its
 * [광고 보기]; one that cannot load lets the action through, one closed early does not.
 */
@Composable
fun rememberAdGate(): (() -> Unit) -> Unit {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val flow = remember { AdFlow() }
    val config by ConfigStore.flow(ctx).collectAsState()

    LaunchedEffect(flow.phase, flow.reading) { if (flow.phase == AdFlow.Phase.LOADING && !flow.reading) { delay(LOAD_MS); flow.end(run = true) } }
    DisposableEffect(flow) { onDispose { flow.abandon() } }

    fun watch() {
        if (flow.phase != AdFlow.Phase.ASKING) return
        val load = flow.load()
        fun pass() { if (flow.loading(load)) flow.end(run = true) }
        // LocalContext may be a wrapper; no activity = no ad, let the user through
        val activity = activityOf(ctx) ?: return pass()
        val consent = UserMessagingPlatform.getConsentInformation(ctx)
        fun request() {
            if (!flow.loading(load)) return
            if (!consent.canRequestAds()) return pass()
            scope.launch {
                withContext(Dispatchers.IO) { MobileAds.initialize(ctx) }
                if (flow.loading(load)) RewardedAd.load(ctx, BuildConfig.REWARDED_AD_UNIT_ID, AdRequest.Builder().build(), object : RewardedAdLoadCallback() {
                    override fun onAdFailedToLoad(error: LoadAdError) = pass()
                    override fun onAdLoaded(ad: RewardedAd) {
                        if (!flow.show(load)) return // cancelled or timed out meanwhile
                        var earned = false
                        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
                            override fun onAdDismissedFullScreenContent() { if (flow.showing(load)) { if (earned) AdGate.grant(ctx); flow.end(run = earned) } }
                            override fun onAdFailedToShowFullScreenContent(error: AdError) { if (flow.showing(load)) flow.end(run = true) }
                        }
                        ad.show(activity) { earned = true }
                    }
                })
            }
        }
        consent.requestConsentInfoUpdate(activity, ConsentRequestParameters.Builder().build(), {
            when {
                !flow.loading(load) -> {}
                consent.consentStatus != ConsentInformation.ConsentStatus.REQUIRED -> request()
                else -> UserMessagingPlatform.loadConsentForm(activity, { form ->
                    if (flow.loading(load)) { flow.reading = true; form.show(activity) { flow.reading = false; request() } }
                }, { request() })
            }
        }, { request() })
    }

    if (flow.phase == AdFlow.Phase.ASKING || flow.phase == AdFlow.Phase.LOADING)
        AdSheet(config, flow.phase == AdFlow.Phase.LOADING, ::watch) { flow.end(run = false) }

    return remember(ctx) { { action -> if (AdGate.isOpen(ctx)) action() else flow.ask(action) } }
}
