package kr.dot.wherepark.family

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kr.dot.wherepark.MainActivity
import kr.dot.wherepark.R
import kr.dot.wherepark.core.isMine
import kr.dot.wherepark.data.ApiException
import androidx.compose.foundation.layout.padding
import kr.dot.wherepark.data.CarStore
import kr.dot.wherepark.data.GroupStore
import kr.dot.wherepark.ui.AppPrefs
import kr.dot.wherepark.ui.Brand
import kr.dot.wherepark.ui.Btn
import kr.dot.wherepark.ui.BtnKind
import kr.dot.wherepark.ui.Choice
import kr.dot.wherepark.ui.FieldCard
import kr.dot.wherepark.ui.Onboarding
import kr.dot.wherepark.ui.Pack
import kr.dot.wherepark.ui.Quiet
import kr.dot.wherepark.ui.VoicePack
import kr.dot.wherepark.ui.WScreen
import kr.dot.wherepark.ui.Wp
import kr.dot.wherepark.ui.WpTheme
import kr.dot.wherepark.ui.gro
import kr.dot.wherepark.ui.trimLine
import kr.dot.wherepark.ui.ts
import kr.dot.wherepark.widget.pinWidget

/**
 * The join screen's state, UI-free so tests can drive it. [bg] runs network work, [main] posts results back.
 * Every state write happens on the main thread; a peek answer for a code that is no longer current is dropped.
 */
class JoinModel(private val ctx: Context, private val bg: (() -> Unit) -> Unit = { Thread(it).start() }, private val main: (() -> Unit) -> Unit) {
    var code by mutableStateOf<String?>(null); private set
    var typed by mutableStateOf("")
    var peek by mutableStateOf<Pair<String, Int>?>(null); private set
    var error by mutableStateOf<String?>(null); private set
    var name by mutableStateOf("")
    var busy by mutableStateOf(false); private set
    var finished by mutableStateOf(false); private set
    /** The group just joined, for the "which of my cars" step. */
    var joinedGroup: String? = null; private set
    /** 그룹에게 요청하기: the request this phone is waiting on, and whether the name box for it is open. */
    var waiting by mutableStateOf(JoinRequest.pending(ctx)); private set
    var asking by mutableStateOf(false)
    /** The current code came from an accepted request: the screen asks "<그룹> · N명에 들어갈까요?" before joining. */
    var fromRequest by mutableStateOf(false); private set
    /** Who accepted the request, shown above the confirm so a stranger's accept is recognisable. */
    var acceptedBy by mutableStateOf<String?>(null); private set
    private var polling = false  // not [busy]: a poll must not disable the code entry

    /** A code from a link, the clipboard or typing; [request] = the one a group made for my own join request. */
    fun useCode(c: String?, request: Boolean = false) {
        if (c == null || c == code) return
        code = c; peek = null; error = null
        fromRequest = request
        bg {
            val r = JoinFlow.peek(c)
            main {
                if (code != c) return@main  // a newer code took over
                r.fold({ peek = it; if (!request) dropRequest() }, { code = null; error = if (request) requestFailed(it) else message(it, "코드가 만료됐거나 잘못됐어요") })
            }
        }
    }

    /** A working invite link beats my own open request (r61 W11): otherwise the waiting screen would hide the invite for good. */
    private fun dropRequest() {
        val w = waiting ?: return
        JoinRequest.withdraw(ctx, bg)
        waiting = null; acceptedBy = null
        if (name.isBlank()) name = w.name
    }

    /** Main thread. A second tap while the first join runs does nothing. */
    fun join() {
        if (busy) return
        val c = code ?: return
        busy = true
        error = null
        val n = name
        bg {
            val r = JoinFlow.join(ctx, c, n)
            main { r.fold({ joined(it) }, { busy = false; error = if (fromRequest) requestFailed(it) else message(it, "코드가 만료됐거나 잘못됐어요. 새 초대를 받아 주세요") }) }
        }
    }

    private fun joined(groupId: String) {
        joinedGroup = groupId
        kr.dot.wherepark.data.LinkAsk.arm(ctx, groupId)
        waiting = null; fromRequest = false  // Api.join already cleared the stored request
        Referrer.consume(ctx)
        finished = true
    }

    /** Stores a new request under [name] and hands it to [share] (KakaoTalk); the screen switches to waiting. */
    fun request(name: String, share: (PendingRequest) -> Unit) {
        if (name.isBlank()) return
        AppPrefs.setMyName(ctx, name.trim())
        asking = false; error = null
        waiting = JoinRequest.start(ctx, name).also(share)
    }

    /** [취소] while waiting and [아니요] on the confirm: withdraw on the server (best effort) and forget locally. */
    fun cancelRequest() {
        JoinRequest.withdraw(ctx, bg)
        waiting = null; fromRequest = false; error = null
        if (!busy) { code = null; peek = null }
    }

    /** One poll of the waiting request. Accepted -> peek the code and ask; never joins by itself. */
    fun poll() {
        if (polling || waiting == null || code != null) return
        polling = true
        bg {
            val p = JoinRequest.poll(ctx)
            main {
                polling = false
                waiting = JoinRequest.pending(ctx)
                when (p) {
                    is JoinRequest.Poll.Code -> if (waiting != null && code == null) { acceptedBy = p.byName; name = p.name; useCode(p.code, request = true) }
                    is JoinRequest.Poll.Failed -> error = if (p.status == 429) "잠시 뒤 다시 확인할게요" else "인터넷 연결을 확인해 주세요"
                    JoinRequest.Poll.Waiting -> error = null
                    JoinRequest.Poll.None -> {}
                }
            }
        }
    }

    /** A refused code (400/404) ends the request; a full group, 429 or offline keeps it for later. */
    private fun requestFailed(e: Throwable): String = when ((e as? ApiException)?.status) {
        400, 404 -> { JoinRequest.withdraw(ctx, bg); waiting = null; fromRequest = false; code = null; peek = null; "요청이 만료됐어요. 다시 보내 주세요" }
        409 -> if (AddGroupCopy.known(e)) AddGroupCopy.error(e) else "그룹이 꽉 찼어요"
        429 -> "잠시 뒤 다시 확인할게요"
        else -> "인터넷 연결을 확인해 주세요"
    }

    /** Offline (status 0) or a server error = connection; a 4xx = the code itself. */
    private fun message(e: Throwable, codeProblem: String) = when {
        AddGroupCopy.known(e) -> AddGroupCopy.error(e)
        e is ApiException && e.status in 400..499 -> codeProblem
        else -> "인터넷 연결을 확인해 주세요"
    }
}

/** 받는 쪽 (mockup section 6): group name + head count only, then my name (only without a device yet) -> [들어가기]. Without a code: paste box. */
@Composable
internal fun JoinScreen(m: JoinModel, clip: String?, ask: () -> Unit = {}, share: (PendingRequest) -> Unit = {}, tapJoin: () -> Unit) = WScreen(null, gap = 18.dp) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val needName = !GroupStore.joined(ctx)
    // WScreen pads for the keyboard; the scroll keeps the focused field and the button under it reachable above it
    Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()), Arrangement.spacedBy(18.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        Brand(88.dp, 24.dp)
        val w = m.waiting
        val rp = m.peek
        if (m.fromRequest && rp != null) {
            m.acceptedBy?.let { Text("${it}님이 받아 줬어요", style = ts(15.sp, color = Wp.MU), textAlign = TextAlign.Center) }
            Text("${rp.first} · ${rp.second}명에 들어갈까요?", style = ts(22.sp, FontWeight.ExtraBold, lh = 1.25f, family = gro(800), ls = (-0.02).em), textAlign = TextAlign.Center)
            Btn(if (m.busy) "들어가는 중" else "들어가기", BtnKind.ACC, enabled = !m.busy, onClick = tapJoin)
            Btn("아니요", BtnKind.GHOST, enabled = !m.busy) { m.cancelRequest() }
            m.error?.let { Text(it, style = ts(13.sp, color = Wp.DANGER), textAlign = TextAlign.Center) }
            return@Column
        }
        if (w != null) {
            Text("그룹 사람이 [받기]를 누르면 바로 들어가요", style = ts(22.sp, FontWeight.ExtraBold, lh = 1.25f, family = gro(800), ls = (-0.02).em), textAlign = TextAlign.Center)
            if (m.fromRequest) Text("그룹을 확인하는 중이에요", style = ts(13.sp, color = Wp.MU))
            Btn("다시 보내기", BtnKind.KAKAO) { share(w) }
            Btn("취소", BtnKind.GHOST) { m.cancelRequest() }
            m.error?.let { Text(it, style = ts(13.sp, color = Wp.DANGER), textAlign = TextAlign.Center) }
            return@Column
        }
        Text("그룹 초대를 받았어요", Modifier.trimLine(31.2.sp), style = ts(26.sp, FontWeight.ExtraBold, lh = 1.2f, family = gro(800), ls = (-0.02).em), textAlign = TextAlign.Center)
        val p = m.peek
        if (p != null) {
            Text("${p.first} · ${p.second}명", style = ts(18.sp, FontWeight.SemiBold))
            Text("들어가면 그룹 차의 주차 자리가\n이 폰 위젯에도 보여요", style = ts(15.sp, color = Wp.MU), textAlign = TextAlign.Center)
            if (needName) NamePicker(m.name) { m.name = it }
            Btn(if (m.busy) "들어가는 중" else "들어가기", BtnKind.ACC, enabled = !m.busy && (!needName || m.name.isNotBlank()), onClick = tapJoin)
            Text("내 위치는 공유되지 않아요. 차 자리만 보여요", style = ts(13.sp, color = Wp.MU), textAlign = TextAlign.Center)
        } else {
            Text("받은 초대 코드를 넣어 주세요", style = ts(15.sp, color = Wp.MU))
            FieldCard("초대 코드", m.typed, { m.typed = it; m.useCode(JoinCode.fromText(it)) }, placeholder = "K7QM-28XP-4HDA", size = 18.sp,
                keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Characters))
            if (m.code != null && m.error == null) Text("초대를 확인하는 중이에요", style = ts(13.sp, color = Wp.MU))
            clip?.let { c -> Btn("복사한 코드 붙여 넣기 ($c)", BtnKind.GHOST) { m.typed = c; m.useCode(c) } }
            if (m.asking) {
                NamePicker(m.name) { m.name = it }
                Btn("요청 보내기", BtnKind.KAKAO, enabled = m.name.isNotBlank()) { m.request(m.name) { share(it) } }
            } else if (GroupStore.groups(ctx).size < AddGroupCopy.MAX_GROUPS) Btn("그룹에게 요청하기", BtnKind.GHOST, onClick = ask)
        }
        m.error?.let { Text(it, style = ts(13.sp, color = Wp.DANGER), textAlign = TextAlign.Center) }
    }
}

private val NAMES = listOf("아빠", "엄마", "딸", "아들")

/** "그룹에 보일 내 이름": four taps' worth of families, or [직접 쓰기]. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NamePicker(name: String, change: (String) -> Unit) {
    var own by remember { mutableStateOf(name.isNotBlank() && name !in NAMES) }
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
        Text("그룹에 보일 내 이름", style = ts(13.sp, color = Wp.MU))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            NAMES.forEach { n -> Choice(n, !own && name == n) { own = false; change(n) } }
            Choice("직접 쓰기", own) { if (!own) { own = true; change("") } }
        }
        if (own) FieldCard("이름", name, { change(it.take(12)) }, placeholder = "할머니", size = 18.sp, valuePad = 4.dp)
        if (name.isBlank()) Text(if (own) "이름을 써 주세요" else "이름을 먼저 골라 주세요", style = ts(13.sp, color = Wp.MU))   // why the button below is off
    }
}

/**
 * The last page for someone who came in through an invite (r61 W7): they only need to see the spot, so no car and no practice step.
 * [pack] shows the voice file on its way (they may drive one day too); [getPack] = not on Wi-Fi, ask first.
 */
@Composable
internal fun WidgetPage(cars: List<String>, pack: Pack, place: () -> Unit, later: () -> Unit, getPack: () -> Unit) = WScreen(null, gap = 12.dp, footer = {
    Btn("홈 화면에 놓기", BtnKind.ACC, onClick = place)
    Btn("나중에", BtnKind.GHOST, onClick = later)
}) {
    Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        Image(painterResource(R.drawable.widget_preview), null, Modifier.fillMaxWidth().shadow(8.dp, RoundedCornerShape(22.dp)).clip(RoundedCornerShape(22.dp)), contentScale = ContentScale.FillWidth)
        Text("홈 화면에 놓으면\n끝이에요", Modifier.padding(top = 10.dp), style = ts(26.sp, FontWeight.ExtraBold, lh = 1.25f, family = gro(800), ls = (-0.02).em), textAlign = TextAlign.Center)
        Text("가족이 차를 대면 여기에 바로 떠요", style = ts(15.sp, color = Wp.MU), textAlign = TextAlign.Center)
        if (cars.isNotEmpty()) Text("${josa(cars.joinToString(" · "), "을", "를")} 같이 봐요", style = ts(13.sp, color = Wp.MU), textAlign = TextAlign.Center)
        when (pack) {
            Pack.LOADING -> Text("말로 저장할 때 쓸 음성 파일도 받고 있어요(38MB)", style = ts(13.sp, color = Wp.OK), textAlign = TextAlign.Center)
            Pack.MISSING -> Quiet("말로 저장할 음성 파일 받기(38MB)", onClick = getPack)
            else -> {}
        }
    }
}

/** Link (autoVerify, singleTask) or pasted code -> peek -> name -> join -> (first run) the widget page. */
class JoinActivity : ComponentActivity() {
    private lateinit var model: JoinModel
    private var clip by mutableStateOf<String?>(null)
    private var clipRead = false
    private var page by mutableStateOf(false)      // the widget page
    private var placing = false                    // the launcher's "add widget" dialog is up: go home when it closes
    private var packNow by mutableStateOf(Pack.UNKNOWN)
    private val pack by lazy { VoicePack(this) { packNow = it } }
    private var afterNotif: (() -> Unit)? = null
    private val notifAsk = registerForActivityResult(ActivityResultContracts.RequestPermission()) { afterNotif.also { afterNotif = null }?.invoke() }
    private var picking by mutableStateOf<Set<String>?>(null)  // after a join: which of my cars the new group sees (all off)
    private val handler = Handler(Looper.getMainLooper())
    private val poller = object : Runnable {
        override fun run() { model.poll(); handler.postDelayed(this, 10_000) }  // 10 s: the poll route allows 10 calls a minute per IP
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        model = JoinModel(applicationContext, main = { f -> runOnUiThread { if (!isFinishing && !isDestroyed) f() } })
        model.useCode(JoinCode.fromUri(intent?.data) ?: Referrer.pendingCode(this))
        if (intent?.getBooleanExtra(ASK, false) == true && model.waiting == null) ask()
        setContent {
            WpTheme(AppPrefs.bigText(this)) {
                val on = picking
                if (page) WidgetPage(CarStore.cars(this).filterNot { it.isMine(GroupStore.me(this)?.id) }.map { it.name }, packNow,
                    place = { if (pinWidget(this)) placing = true else leave() }, later = ::leave, getPack = { pack.check(download = true, anyNetwork = true) })
                else if (on != null) {
                    val mine = CarStore.mine(this)
                    WScreen("내 차도 보일까요?", scroll = true) {
                        CarPicker(mine, on) { id -> picking = if (id in on) on - id else on + id }
                        Text("나중에 차 화면에서 바꿀 수 있어요", Modifier.padding(horizontal = 4.dp), style = ts(13.sp, color = Wp.MU))
                        Btn("완료", BtnKind.ACC) { model.joinedGroup?.let { AddGroupCopy.share(applicationContext, on, it) }; picking = null; end() }
                    }
                } else JoinScreen(model, clip, ask = ::ask, share = ::share) { model.join() }
                LaunchedEffect(model.finished) { if (model.finished) withNotif { if (CarStore.mine(this@JoinActivity).isNotEmpty()) picking = emptySet() else end() } }
            }
        }
    }

    /** Polls every 10 s while visible (the first poll right away); a request with no answer just waits. */
    override fun onResume() {
        super.onResume()
        if (placing) return leave()
        if (page) pack.check(download = false)
        handler.post(poller)
    }
    override fun onDestroy() { if (page) pack.close(); super.onDestroy() }
    override fun onPause() { handler.removeCallbacks(poller); super.onPause() }

    /** [그룹에게 요청하기]: the stored name goes straight to sharing; without one the name box opens first. */
    private fun ask() {
        val name = AppPrefs.myName(this) ?: GroupStore.me(this)?.name
        if (name.isNullOrBlank()) model.asking = true else model.request(name, ::share)
    }

    private fun share(r: PendingRequest) = JoinRequest.link(r).let { InviteShare.sendKakao(this, it, JoinRequest.message(it)) }

    /** singleTask: a second invite link while this screen is open lands here. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        model.useCode(JoinCode.fromUri(intent.data))
    }

    /** The clipboard can only be read while focused (Android 10+); read it once, on the first focus. */
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && !clipRead) { clipRead = true; if (model.code == null) clip = InviteShare.clipboardCode(this) }
    }

    companion object { const val ASK = "ask" }

    /** In a group now, so the group's notices are worth asking for. Goes on either way. */
    private fun withNotif(then: () -> Unit) {
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return then()
        afterNotif = then
        notifAsk.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    /** Joined: the first run ends on the widget page, anyone else goes home. */
    private fun end() {
        if (Onboarding.done(this)) return done()
        page = true
        pack.check(download = true)   // on Wi-Fi only; the page offers it otherwise
    }

    private fun leave() { Onboarding.finish(this); done() }

    private fun done() {
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        finish()
    }
}
