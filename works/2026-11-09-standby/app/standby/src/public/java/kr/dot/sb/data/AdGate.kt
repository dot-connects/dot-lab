package kr.dot.sb.data

import android.app.Activity
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kr.dot.sb.BuildConfig
import kr.dot.sb.R
import kr.dot.sb.settings.ActionButton
import kr.dot.sb.settings.SK
import kr.dot.sb.settings.T

object AdGate {
    private const val PREFS = "ad_gate"
    private const val UNTIL = "unlockedUntil"

    fun isOpen(ctx: Context): Boolean = AdUnlock.isOpen(
        System.currentTimeMillis(), ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(UNTIL, 0L),
    )

    fun grant(ctx: Context) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putLong(UNTIL, AdUnlock.grant(System.currentTimeMillis())).apply()
    }
}

@Composable
fun rememberAdGate(): (() -> Unit) -> Unit {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<(() -> Unit)?>(null) }
    var loading by remember { mutableStateOf(false) }
    var showing by remember { mutableStateOf(false) }
    var requestId by remember { mutableIntStateOf(0) }

    fun finish(rewarded: Boolean, run: Boolean) {
        requestId++
        if (rewarded) AdGate.grant(ctx)
        val action = pending
        pending = null
        loading = false
        showing = false
        if (run) action?.invoke()
    }

    LaunchedEffect(loading) {
        if (loading) {
            delay(8_000)
            if (loading) finish(rewarded = false, run = true)
        }
    }

    if (pending != null && !showing) AlertDialog(
        shape = RoundedCornerShape(8.dp),
        onDismissRequest = { if (!loading) finish(rewarded = false, run = false) },
        containerColor = SK.surface,
        title = { T(stringResource(R.string.ad_gate_title), 18.sp, 700) },
        text = { T(stringResource(R.string.ad_gate_body), 15.sp, 400) },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ActionButton(stringResource(R.string.ad_gate_watch) + if (loading) "…" else "", {
                    if (!loading) {
                        loading = true
                        val id = ++requestId
                        val active = { loading && requestId == id }
                        // LocalContext may be a wrapper; no activity = no ad, let the user through
                        val activity = generateSequence(ctx) { (it as? android.content.ContextWrapper)?.baseContext }.firstNotNullOfOrNull { it as? Activity }
                        val consent = UserMessagingPlatform.getConsentInformation(ctx)
                        val requestAd = {
                            if (active() && consent.canRequestAds()) scope.launch {
                                withContext(Dispatchers.IO) { MobileAds.initialize(ctx) }
                                if (active()) RewardedAd.load(ctx, BuildConfig.REWARDED_AD_UNIT_ID, AdRequest.Builder().build(), object : RewardedAdLoadCallback() {
                                    override fun onAdFailedToLoad(error: LoadAdError) { if (active()) finish(false, true) }
                                    override fun onAdLoaded(ad: RewardedAd) {
                                        if (!active()) return
                                        loading = false
                                        showing = true
                                        var earned = false
                                        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
                                            override fun onAdDismissedFullScreenContent() { if (showing && requestId == id) finish(earned, earned) }
                                            override fun onAdFailedToShowFullScreenContent(error: AdError) { if (showing && requestId == id) finish(false, true) }
                                        }
                                        activity?.let { a -> ad.show(a) { earned = true } }
                                    }
                                })
                            } else if (active()) finish(false, true)
                        }
                        if (activity == null) finish(false, true)
                        else consent.requestConsentInfoUpdate(activity, ConsentRequestParameters.Builder().build(), {
                            if (active()) UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { requestAd() }
                        }, { requestAd() })
                    }
                }, enabled = !loading, padH = 14.dp)
                ActionButton(stringResource(R.string.ad_gate_cancel), { finish(false, false) }, primary = false, enabled = !loading, padH = 14.dp)
            }
        },
    )

    return remember(ctx) { { action -> if (AdGate.isOpen(ctx)) action() else pending = action } }
}
