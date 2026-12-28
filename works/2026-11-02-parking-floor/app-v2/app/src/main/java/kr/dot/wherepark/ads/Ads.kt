package kr.dot.wherepark.ads

import android.app.Activity
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import kotlinx.coroutines.delay
import kr.dot.wherepark.BuildConfig
import kr.dot.wherepark.core.Look
import kr.dot.wherepark.data.CarStore
import kr.dot.wherepark.data.Prefs
import kr.dot.wherepark.ui.Btn
import kr.dot.wherepark.ui.BtnKind
import kr.dot.wherepark.ui.CarArt
import kr.dot.wherepark.ui.CarImage
import kr.dot.wherepark.ui.Ic
import kr.dot.wherepark.ui.Wp
import kr.dot.wherepark.ui.ts

/**
 * Car shapes behind a rewarded ad (plan-v5): 4 shapes free, any other opens for good after one ad.
 * A shape some car on this phone already wears counts as open, so nobody loses a look they had before 1.5.0.
 */
object Unlocks {
    val FREE = setOf("sedan", "suv", "hatch", "van")
    private const val KEY = "wp_unlocked"
    private const val HIDE = "wp_hide_locked"

    /** Bumped on every change, read by [open] so composables re-check after an unlock. */
    private var version by mutableIntStateOf(0)

    private fun saved(ctx: Context): Set<String> = Prefs.sp(ctx).getString(KEY, null)?.split(',')?.filter { it.isNotEmpty() }?.toSet().orEmpty()

    fun open(ctx: Context, shape: Int): Boolean {
        check(version >= 0)
        val k = Look.SHAPES.getOrNull(shape) ?: return true
        return k in FREE || k in saved(ctx) ||
            CarStore.cars(ctx).any { Look.fromColor(it.color).shape == shape || CarArt.lookOf(ctx, it).shape == shape }
    }

    /** A random look among the free shapes (new cars start on one, so nobody opens the picker on a locked shape). */
    fun freeLook(notIds: Set<Int> = emptySet()): Look = Look.random(kotlin.random.Random.Default,
        notIds + Look.SHAPES.indices.filter { Look.SHAPES[it] !in FREE }.flatMap { s -> Look.PAINTS_OF[s].indices.map { Look(s, it).id } })
            .let { if (Look.SHAPES[it.shape] in FREE) it else Look.DEFAULT }

    /** Every open shape at once (one read of the car list), for screens that check all 30. */
    fun openSet(ctx: Context): Set<Int> {
        check(version >= 0)
        val keep = saved(ctx)
        val worn = CarStore.cars(ctx).flatMap { listOf(Look.fromColor(it.color).shape, CarArt.lookOf(ctx, it).shape) }.toSet()
        return Look.SHAPES.indices.filter { Look.SHAPES[it] in FREE || Look.SHAPES[it] in keep || it in worn }.toSet()
    }

    fun anyLocked(ctx: Context): Boolean = openSet(ctx).size < Look.SHAPES.size

    fun unlock(ctx: Context, shape: Int) {
        Prefs.put(ctx, KEY, (saved(ctx) + Look.SHAPES[shape]).joinToString(","), sync = true)
        version++
    }

    fun hide(ctx: Context): Boolean = check(version >= 0).let { Prefs.sp(ctx).getString(HIDE, null) != null }
    fun setHide(ctx: Context, on: Boolean) { Prefs.put(ctx, HIDE, if (on) "1" else null); version++ }
}

/** A loaded rewarded ad. [show] calls [earned] when the reward is due, then [closed]; [failed] = it could not be shown at all. */
interface Ad { fun show(act: Activity, earned: () -> Unit, closed: () -> Unit, failed: () -> Unit) }

/** One rewarded ad, loaded on demand. Callbacks come on the main thread. The unit id is per build type (app/build.gradle.kts). */
object Rewarded {
    /** [answer] gets the ad, or null when there is none (no fill, offline, the new account still under review). */
    fun load(act: Activity, answer: (Ad?) -> Unit) {
        MobileAds.initialize(act) {}
        RewardedAd.load(act, BuildConfig.AD_REWARDED, AdRequest.Builder().build(), object : RewardedAdLoadCallback() {
            override fun onAdLoaded(ad: RewardedAd) = answer(object : Ad {
                override fun show(act: Activity, earned: () -> Unit, closed: () -> Unit, failed: () -> Unit) {
                    ad.fullScreenContentCallback = object : FullScreenContentCallback() {
                        override fun onAdDismissedFullScreenContent() = closed()
                        override fun onAdFailedToShowFullScreenContent(e: AdError) = failed()
                    }
                    ad.show(act) { earned() }
                }
            })
            override fun onAdFailedToLoad(e: LoadAdError) = answer(null)
        })
    }
}

/** An ad watched to the end pays for one job until that job is done: going back or failing offline must not cost a second ad. */
object AdTicket {
    private const val KEY = "wp_ad_ticket"
    private fun all(ctx: Context): Set<String> = Prefs.sp(ctx).getString(KEY, null)?.split(',')?.filter { it.isNotEmpty() }?.toSet().orEmpty()
    private fun write(ctx: Context, s: Set<String>) = Prefs.put(ctx, KEY, s.joinToString(",").ifEmpty { null }, sync = true)
    fun has(ctx: Context, key: String) = key in all(ctx)
    fun add(ctx: Context, key: String) = write(ctx, all(ctx) + key)
    fun use(ctx: Context, key: String) { if (has(ctx, key)) write(ctx, all(ctx) - key) }
}

/**
 * What the confirm sheet says before an ad, and what happens after it. [look] = a car picture instead of [icon].
 * [key] = the job the ad pays for ([AdTicket]); [pass] = the job goes on without an ad when none can be loaded.
 */
class AdAsk(val key: String, val title: String, val body: String, val ok: String, val icon: String = "car", val look: Look? = null, val pass: Boolean = true,
            val cancel: () -> Unit = {}, val reward: () -> Unit) {
    companion object {
        const val CAR = "car"
        const val GROUP = "group"
        fun inviteKey(groupId: String) = "invite:$groupId"

        fun shape(look: Look, name: String, reward: () -> Unit) =
            AdAsk("shape:${look.shape}", "$name 모양을 열까요?", "짧은 광고 하나 보면 이 모양을 계속 쓸 수 있어요.", "광고 보고 열기", look = look, pass = false, reward = reward)
        fun car2(reward: () -> Unit) = AdAsk(CAR, "차를 한 대 더 추가할까요?", "짧은 광고 하나 보면 추가할 수 있어요.", "광고 보고 추가", "car", reward = reward)
        fun invite(groupId: String, cancel: () -> Unit, reward: () -> Unit) =
            AdAsk(inviteKey(groupId), "가족을 한 명 더 초대할까요?", "짧은 광고 하나 보면 초대 링크가 만들어져요.", "광고 보고 초대", "person", cancel = cancel, reward = reward)
        fun group(reward: () -> Unit) = AdAsk(GROUP, "새 그룹을 만들까요?", "짧은 광고 하나 보면 만들 수 있어요.", "광고 보고 만들기", "group", reward = reward)
    }
}

/** Only over the screen that asked: an ad that arrives after the user went elsewhere is dropped. */
private fun inFront(act: Activity) = (act as? LifecycleOwner)?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.RESUMED) ?: !act.isFinishing

/** Holds the open ask of one screen and runs its ad; [AdSheet] draws it. Main thread only. */
class AdGate(private val load: (Activity, (Ad?) -> Unit) -> Unit = Rewarded::load, private val visible: (Activity) -> Boolean = ::inFront) {
    var ask by mutableStateOf<AdAsk?>(null); private set
    var busy by mutableStateOf(false); private set
    /** No ad right now for something that stays locked: the sheet says so and offers another try. */
    var none by mutableStateOf(false); private set
    var say: (String) -> Unit = {}
    private var run = 0   // answers of an older run are ignored
    private var showing = false   // the ad is on screen: the wait for it is over

    /** Opens the sheet, or does the job at once when its ad was already watched. */
    fun request(ctx: Context, a: AdAsk) { if (AdTicket.has(ctx, a.key)) a.reward() else { ask = a; busy = false; none = false } }

    fun start(act: Activity) {
        val a = ask ?: return
        if (busy) return
        if (AdTicket.has(act, a.key)) { end(); return a.reward() }   // watched already: [다시 해 보기] must not ask for another
        busy = true; none = false
        val mine = ++run
        load(act) answer@{ ad ->
            if (mine != run) return@answer
            when {
                ad == null -> noAd()
                !visible(act) -> { run++; busy = false }
                else -> {
                    var earned = false
                    showing = true
                    ad.show(act, earned = { earned = true; AdTicket.add(act, a.key) },
                        closed = { if (mine == run) { end(); if (earned) a.reward() else { a.cancel(); say("광고를 끝까지 보면 열려요") } } },
                        failed = { if (mine == run) noAd() })
                }
            }
        }
    }

    fun cancel() { val a = ask ?: return; end(); a.cancel() }

    /** Waited long enough for an ad to load: the same as no ad. The time an ad itself takes does not count. */
    fun giveUp() { if (busy && !showing) noAd() }

    private fun end() { run++; ask = null; busy = false; none = false; showing = false }
    private fun noAd() {
        showing = false
        val a = ask ?: return
        if (a.pass) { end(); say(PASSED); a.reward() } else { run++; busy = false; none = true }
    }

    companion object {
        const val PASSED = "이번엔 광고 없이 열었어요"
        const val SLOW_MS = 8_000L
        const val GIVE_UP_MS = 20_000L
    }
}

/** Shape names on the sheet (Look keeps keys only). */
val SHAPE_NAMES = mapOf("luxury" to "럭셔리", "supercar" to "슈퍼카", "offroad" to "오프로드", "sports" to "스포츠카", "coupesuv" to "쿠페 SUV",
    "ev" to "전기차", "convertible" to "오픈카", "sedan" to "세단", "suv" to "SUV", "boxcar" to "박스카", "hatch" to "해치백", "van" to "밴",
    "pickup" to "픽업", "jeep" to "지프", "classic" to "클래식카", "truck" to "트럭", "moto" to "오토바이", "scooter" to "스쿠터",
    "camper" to "캠핑카", "suv3" to "대형 SUV", "pbv" to "PBV 밴", "bus" to "버스", "minibus" to "미니버스", "evsedan" to "전기 세단",
    "cart" to "카트", "cruiser" to "크루저", "racing" to "레이싱카", "caravan" to "카라반", "bigtruck" to "대형 트럭", "motorhome" to "모터홈")

fun shapeName(shape: Int): String = Look.SHAPES.getOrNull(shape)?.let { SHAPE_NAMES[it] ?: it } ?: "이"

/** Confirm sheet (mockup A): picture, title, one line, the orange ad button, 취소 (works while the ad loads too). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdSheet(gate: AdGate) {
    val a = gate.ask ?: return
    val ctx = LocalContext.current
    val act = ctx as? Activity ?: return
    LaunchedEffect(gate) { gate.say = { Toast.makeText(ctx, it, Toast.LENGTH_SHORT).show() } }
    ModalBottomSheet(onDismissRequest = gate::cancel, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Wp.SF, dragHandle = { Box(Modifier.padding(top = 10.dp).size(40.dp, 5.dp).clip(CircleShape).background(Wp.LN)) }) {
        AdSheetBody(a, gate.busy, gate.none, start = { gate.start(act) }, giveUp = gate::giveUp, cancel = gate::cancel)
    }
}

@Composable
internal fun AdSheetBody(a: AdAsk, busy: Boolean, none: Boolean, start: () -> Unit, giveUp: () -> Unit = {}, cancel: () -> Unit) {
    var slow by remember(busy) { mutableStateOf(false) }
    if (busy) LaunchedEffect(Unit) { delay(AdGate.SLOW_MS); slow = true; delay(AdGate.GIVE_UP_MS - AdGate.SLOW_MS); giveUp() }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (a.look != null) CarImage(a.look, Modifier.width(200.dp).height(125.dp))
        else Box(Modifier.size(64.dp).clip(CircleShape).background(Wp.BG), Alignment.Center) { Ic(a.icon, 32.dp) }
        Text(a.title, style = ts(20.sp, FontWeight.ExtraBold), textAlign = TextAlign.Center)
        Text(when { none -> "지금은 광고가 없어요.\n잠시 뒤에 다시 해 주세요."; slow -> "인터넷이 느려요.\n더 기다리거나 취소할 수 있어요."; else -> a.body },
            style = ts(15.sp, color = Wp.MU), textAlign = TextAlign.Center)
        Btn(when { busy -> "광고 불러오는 중…"; none -> "다시 해 보기"; else -> a.ok }, BtnKind.ACC, Modifier.padding(top = 6.dp), enabled = !busy,
            lead = if (busy) null else ({ Ic("play", 16.dp, Wp.ON_ACC, stroke = 2.2f) }), onClick = start)
        Box(Modifier.heightIn(min = 44.dp).clip(CircleShape).clickable(onClick = cancel).padding(horizontal = 20.dp), Alignment.Center) {
            Text("취소", style = ts(15.sp, FontWeight.Medium, Wp.MU))
        }
    }
}
