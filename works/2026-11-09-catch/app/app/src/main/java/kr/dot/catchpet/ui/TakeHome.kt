package kr.dot.catchpet.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kr.dot.catchpet.dex.Dex
import kr.dot.catchpet.pet.PetPrefs
import kr.dot.catchpet.pet.PetService

/**
 * "홈 화면에 데려가기" in one go (r60 mockup 3): the overlay permission, then whether to hide while another app is used
 * (usage access), then "it is on the home screen". Coming back from the settings goes on by itself. Every way to put a
 * pet out opens this one sheet: the detail, the catch card (through the detail) and the pet settings' switch.
 * The state lives here, not in the composition: the app may be rebuilt while the player is in the settings.
 */
object TakeHome {
    enum class Step { ALLOW, COMING, HIDE, DONE }
    var id by mutableStateOf<String?>(null); private set
    var step by mutableStateOf(Step.ALLOW); internal set
    private var look: String? = null
    /** The usage-access settings were opened from the sheet: the next resume brings the answer. */
    internal var asked = false
    /** Back from those settings and it is still off. */
    var notYet by mutableStateOf(false); internal set

    fun open(ctx: Context, id: String, look: String? = null) {
        this.look = look; asked = false; notYet = false
        step = if (Settings.canDrawOverlays(ctx)) Step.COMING else Step.ALLOW
        this.id = id
    }
    fun close() { id = null }

    /** The pet comes out; then the hiding question, once in the app's life. */
    internal fun come(ctx: Context) {
        val pet = id ?: return
        setPet(ctx, pet)
        look?.let { Dex.setPetStyle(ctx, pet, it) }
        PetService.start(ctx)
        val prefs = PetPrefs.prefs(ctx)
        step = if (PetPrefs.usageGranted(ctx) || prefs.getBoolean("hide_asked", false)) Step.DONE else Step.HIDE
    }

    /** Back in the app: usage access on = answered, however it was switched on; still off after our settings trip = the page says so. */
    internal fun returned(ctx: Context, granted: Boolean) {
        if (!asked && !granted) return
        asked = false; notYet = !granted
        if (granted) hideAnswered(ctx, homeOnly = true)
    }

    /** [걷게 하기] on the last page: the usage-access page again, whatever was answered before (operator 12-28). */
    internal fun walk() { asked = false; notYet = false; step = Step.HIDE }

    internal fun hideAnswered(ctx: Context, homeOnly: Boolean) {
        PetPrefs.prefs(ctx).edit().putBoolean("hide_asked", true).apply()
        PetPrefs.setHomeOnly(ctx, homeOnly)
        PetService.start(ctx)   // it reads the place rules when it starts
        step = Step.DONE
    }
}

/** Drawn over whatever screen is up (App). */
@Composable
fun TakeHomeSheet() {
    val ctx = LocalContext.current
    val id = TakeHome.id ?: return
    val e = remember(id) { Dex.get(ctx, id) }
    if (e == null) { LaunchedEffect(id) { TakeHome.close() }; return }
    // asked before the pet comes out: its notification shows only if this is allowed (either answer goes on)
    val notify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { TakeHome.come(ctx) }
    LaunchedEffect(id, TakeHome.step) {
        if (TakeHome.step == TakeHome.Step.COMING) {
            if (ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) TakeHome.come(ctx)
            else notify.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        when (TakeHome.step) {
            TakeHome.Step.ALLOW -> if (Settings.canDrawOverlays(ctx)) TakeHome.step = TakeHome.Step.COMING
            TakeHome.Step.HIDE -> TakeHome.returned(ctx, PetPrefs.usageGranted(ctx))
            else -> {}
        }
    }
    androidx.activity.compose.BackHandler { TakeHome.close() }
    TakeHomePaper(e, TakeHome.step, walks = PetPrefs.usageGranted(ctx), onWalk = { TakeHome.walk() }, notYet = TakeHome.notYet,
        onAllow = { ctx.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}"))) },
        onHide = { TakeHome.asked = true; ctx.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) },
        onAnywhere = { TakeHome.hideAnswered(ctx, homeOnly = false) },
        onHome = {
            TakeHome.close()
            ctx.startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        },
        onClose = { TakeHome.close() })
}

@Composable
internal fun TakeHomePaper(
    e: Dex.Entry, step: TakeHome.Step, walks: Boolean,
    onAllow: () -> Unit, onHide: () -> Unit, onAnywhere: () -> Unit, onHome: () -> Unit, onClose: () -> Unit, notYet: Boolean = false, onWalk: () -> Unit = {},
) {
    val still = remember { MutableInteractionSource() }
    // a tap beside the paper closes only the last page: before that it would lose the player's place
    Box(Modifier.fillMaxSize().background(Color(0xBF1D150F)).clickable(still, null) { if (step == TakeHome.Step.DONE) onClose() }, contentAlignment = Alignment.BottomCenter) {
        if (step == TakeHome.Step.COMING) return@Box
        CompositionLocalProvider(LocalTextStyle provides LocalTextStyle.current.merge(TextStyle(fontFamily = Book.Body, color = Book.Ink, fontSize = 14.sp, lineHeight = 21.sp))) {
            Column(Modifier.widthIn(max = 480.dp).fillMaxWidth().clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)).background(Book.Paper)
                .clickable(still, null) {}.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (step) {
                    TakeHome.Step.ALLOW -> {
                        Text("홈 화면에 데려갈게요", fontFamily = Book.Display, fontSize = 22.sp)
                        SettingsPicture()
                        Text("다음 화면 목록에서 리얼뽑기를 찾아 켜 주세요. 돌아오면 바로 나와요.")
                        InkButton("허용하러 가기", onClick = onAllow)
                        Quiet("나중에", Modifier.align(Alignment.CenterHorizontally), onClose)
                    }
                    TakeHome.Step.HIDE -> {
                        Text("앱을 쓸 때는 숨어 있을까요?", fontFamily = Book.Display, fontSize = 22.sp)
                        Text("영상이나 키보드를 가리지 않게 홈 화면에서만 나와요. 목록에서 리얼뽑기를 한 번 더 켜 주세요.")
                        SettingsPicture()
                        Note("지금 열린 앱과 최근 7일 동안 쓴 앱을 폰 안에서만 봐요. 어디에도 보내지 않아요.")
                        if (notYet) Note("아직 안 켜졌어요. 목록에서 리얼뽑기를 켜고 돌아와 주세요.", color = Book.Warn)
                        InkButton("홈 화면에서만 나오기", onClick = onHide)
                        Column(Modifier.align(Alignment.CenterHorizontally), horizontalAlignment = Alignment.CenterHorizontally) {
                            Quiet("어디서나 같이 있기", onClick = onAnywhere)
                            Note("걷지는 않고 옆 벽 위쪽에 붙어 있어요")
                        }
                    }
                    else -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.size(56.dp)) { rememberPetFront(e)?.let { Image(it, e.name, Modifier.size(56.dp), contentScale = ContentScale.Fit) } }
                        Column(Modifier.weight(1f)) {
                            Text("${withSubject(e.name)} 홈에 가 있어요", fontFamily = Book.Display, fontSize = 18.sp)
                            if (!walks) {
                                Note("걷지 않고 옆 벽에 붙어 있어요")
                                Box(Modifier.padding(top = 8.dp)) { InkPill("걷게 하기", onClick = onWalk) }
                            }
                        }
                        InkPill("홈으로 가기", Book.Sun, onClick = onHome)
                    }
                }
            }
        }
    }
}

@Composable
private fun Quiet(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Text(text, modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp),
        color = Book.Muted, textDecoration = TextDecoration.Underline)
}

/** What to look for: a settings list with our row switched on. */
@Composable
private fun SettingsPicture() {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Book.Field).padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (i in 0..2) Row(
            Modifier.fillMaxWidth().height(if (i == 1) 42.dp else 26.dp).clip(RoundedCornerShape(9.dp)).background(if (i == 1) Color(0xFFFFE9A6) else Book.Paper).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            if (i == 1) {
                Text("리얼뽑기", fontFamily = Book.Display, fontSize = 15.sp)
                Box(Modifier.size(38.dp, 22.dp).clip(RoundedCornerShape(50)).background(Book.Leaf).padding(3.dp), contentAlignment = Alignment.CenterEnd) {
                    Box(Modifier.size(16.dp).clip(RoundedCornerShape(50)).background(Book.Paper))
                }
            } else {
                Box(Modifier.size(if (i == 0) 92.dp else 66.dp, 8.dp).clip(RoundedCornerShape(50)).background(Color(0xFFDDD2BD)))
                Box(Modifier.size(26.dp, 14.dp).clip(RoundedCornerShape(50)).background(Color(0xFFDDD2BD)))
            }
        }
    }
}
