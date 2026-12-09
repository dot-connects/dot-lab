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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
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

/** One rewarded ad, loaded on demand. Callbacks come on the main thread. */
object Rewarded {
    // ACT test period: Google's sample rewarded unit only (plan-v5). The real AdMob unit goes in before production.
    private const val UNIT = "ca-app-pub-3940256099942544/5224354917"

    fun show(act: Activity, onReward: () -> Unit, onFail: (String) -> Unit) {
        MobileAds.initialize(act) {}
        RewardedAd.load(act, UNIT, AdRequest.Builder().build(), object : RewardedAdLoadCallback() {
            override fun onAdLoaded(ad: RewardedAd) {
                var earned = false
                ad.fullScreenContentCallback = object : FullScreenContentCallback() {
                    override fun onAdDismissedFullScreenContent() { if (earned) onReward() else onFail("광고를 끝까지 보면 열려요") }
                    override fun onAdFailedToShowFullScreenContent(e: AdError) { onFail("광고를 띄우지 못했어요. 잠시 뒤 다시 해 주세요") }
                }
                if (act.isFinishing || act.isDestroyed) return
                ad.show(act) { earned = true }
            }
            override fun onAdFailedToLoad(e: LoadAdError) { onFail("광고를 불러오지 못했어요. 인터넷 연결을 확인해 주세요") }
        })
    }
}

/** What the confirm sheet says before an ad, and what happens after it. [look] = a car picture instead of [icon]. */
class AdAsk(val title: String, val body: String, val ok: String, val icon: String = "car", val look: Look? = null,
            val cancel: () -> Unit = {}, val reward: () -> Unit) {
    companion object {
        fun shape(look: Look, name: String, reward: () -> Unit) =
            AdAsk("$name 모양을 열까요?", "짧은 광고 하나 보면 이 모양을 계속 쓸 수 있어요.", "광고 보고 열기", look = look, reward = reward)
        fun car2(reward: () -> Unit) = AdAsk("두 번째 차를 추가할까요?", "짧은 광고 하나 보면 바로 추가돼요.", "광고 보고 추가", "car", reward = reward)
        fun invite(cancel: () -> Unit, reward: () -> Unit) =
            AdAsk("가족을 한 명 더 초대할까요?", "짧은 광고 하나 보면 초대 링크가 만들어져요.", "광고 보고 초대", "person", cancel = cancel, reward = reward)
        fun group(reward: () -> Unit) = AdAsk("새 그룹을 만들까요?", "짧은 광고 하나 보면 바로 만들어져요.", "광고 보고 만들기", "group", reward = reward)
    }
}

/** Holds the open ask of one screen; [AdSheet] draws it. */
class AdGate {
    var ask by mutableStateOf<AdAsk?>(null)
    var busy by mutableStateOf(false)
}

/** Shape names on the sheet (Look keeps keys only). */
val SHAPE_NAMES = mapOf("luxury" to "럭셔리", "supercar" to "슈퍼카", "offroad" to "오프로드", "sports" to "스포츠카", "coupesuv" to "쿠페 SUV",
    "ev" to "전기차", "convertible" to "오픈카", "sedan" to "세단", "suv" to "SUV", "boxcar" to "박스카", "hatch" to "해치백", "van" to "밴",
    "pickup" to "픽업", "jeep" to "지프", "classic" to "클래식카", "truck" to "트럭", "moto" to "오토바이", "scooter" to "스쿠터",
    "camper" to "캠핑카", "suv3" to "대형 SUV", "pbv" to "PBV 밴", "bus" to "버스", "minibus" to "미니버스", "evsedan" to "전기 세단",
    "cart" to "카트", "cruiser" to "크루저", "racing" to "레이싱카", "caravan" to "카라반", "bigtruck" to "대형 트럭", "motorhome" to "모터홈")

fun shapeName(shape: Int): String = Look.SHAPES.getOrNull(shape)?.let { SHAPE_NAMES[it] ?: it } ?: "이"

/** Confirm sheet (mockup A): picture, title, one line, the orange ad button, 취소. Plays the ad and runs the reward. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdSheet(gate: AdGate) {
    val a = gate.ask ?: return
    val ctx = LocalContext.current
    val act = ctx as? Activity ?: return
    fun close() { if (!gate.busy) { gate.ask = null; a.cancel() } }
    ModalBottomSheet(onDismissRequest = ::close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Wp.SF, dragHandle = { Box(Modifier.padding(top = 10.dp).size(40.dp, 5.dp).clip(CircleShape).background(Wp.LN)) }) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (a.look != null) CarImage(a.look, Modifier.width(200.dp).height(125.dp))
            else Box(Modifier.size(64.dp).clip(CircleShape).background(Wp.BG), Alignment.Center) { Ic(a.icon, 32.dp) }
            Text(a.title, style = ts(20.sp, FontWeight.ExtraBold), textAlign = TextAlign.Center)
            Text(a.body, style = ts(15.sp, color = Wp.MU), textAlign = TextAlign.Center)
            Btn(if (gate.busy) "광고 불러오는 중…" else a.ok, BtnKind.ACC, Modifier.padding(top = 6.dp), enabled = !gate.busy,
                lead = if (gate.busy) null else ({ Ic("play", 16.dp, Wp.ON_ACC, stroke = 2.2f) })) {
                gate.busy = true
                Rewarded.show(act, onReward = { gate.busy = false; gate.ask = null; a.reward() },
                    onFail = { msg -> gate.busy = false; gate.ask = null; a.cancel(); Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show() })
            }
            Box(Modifier.heightIn(min = 44.dp).clip(CircleShape).clickable(enabled = !gate.busy, onClick = ::close).padding(horizontal = 20.dp), Alignment.Center) {
                Text("취소", style = ts(15.sp, FontWeight.Medium, Wp.MU))
            }
        }
    }
}
