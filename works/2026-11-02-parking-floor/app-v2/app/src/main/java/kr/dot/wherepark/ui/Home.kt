package kr.dot.wherepark.ui

import android.appwidget.AppWidgetManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt
import kr.dot.wherepark.core.Car
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import kr.dot.wherepark.data.Group
import kr.dot.wherepark.core.isMine
import kr.dot.wherepark.core.CarResolver
import kr.dot.wherepark.core.Park
import kr.dot.wherepark.core.ParkState
import kr.dot.wherepark.core.Look
import kr.dot.wherepark.data.CarLinkStore
import kr.dot.wherepark.data.CarStore
import kr.dot.wherepark.data.GroupStore
import kr.dot.wherepark.data.Op
import kr.dot.wherepark.data.ParkStore
import kr.dot.wherepark.data.Prefs
import kr.dot.wherepark.widget.WidgetReceiver
import kr.dot.wherepark.data.SyncQueue

enum class CardKind { NONE, PENDING, OK, DRIVING, LEFT, OLD }
enum class CardLine { MEMO, PENDING, BT, NOMIC, LEFT }

/** One home card's content (spec 8.3 "앱 홈 카드" column). */
data class CardUi(val kind: CardKind, val tag: String?, val who: String?, val whenText: String?, val line: CardLine?, val lineText: String?)

object HomeCards {
    private val ZONE: ZoneId = ZoneId.of("Asia/Seoul")
    const val OTHER_GROUP = "다른 그룹"
    const val EMPTY = "아직 기록이 없어요. 마이크를 눌러 말해 보세요"
    const val NOMIC = "마이크 · 음성 파일이 필요해요"

    fun days(atMs: Long, nowMs: Long): Long =
        ChronoUnit.DAYS.between(Instant.ofEpochMilli(atMs).atZone(ZONE).toLocalDate(), Instant.ofEpochMilli(nowMs).atZone(ZONE).toLocalDate())

    /** "오늘 14:32" · "어제 19:05" · "11월 16일 14:32". */
    fun whenFull(atMs: Long, nowMs: Long): String {
        val at = Instant.ofEpochMilli(atMs).atZone(ZONE)
        val hm = "%d:%02d".format(at.hour, at.minute)
        return when (days(atMs, nowMs)) {
            0L -> "오늘 $hm"
            1L -> "어제 $hm"
            else -> "${at.monthValue}월 ${at.dayOfMonth}일 $hm"
        }
    }

    fun hm(atMs: Long): String = Instant.ofEpochMilli(atMs).atZone(ZONE).let { "%d:%02d".format(it.hour, it.minute) }

    /** "2시간 4분째"; the app and detail only (widgets never show elapsed time). */
    fun ago(atMs: Long, nowMs: Long): String {
        val m = ((nowMs - atMs) / 60_000).coerceAtLeast(0)
        return when {
            m < 1 -> "방금"
            m < 60 -> "${m}분째"
            m < 1440 -> if (m % 60 == 0L) "${m / 60}시간째" else "${m / 60}시간 ${m % 60}분째"
            else -> "${m / 1440}일째"
        }
    }

    /** Order: no record, driving, waiting to send, 2+ calendar days old, normal. The line under it: pending, bluetooth, mic, memo. */
    fun of(park: Park?, pending: Boolean, micReady: Boolean, linked: Boolean, nowMs: Long, driver: Boolean = true): CardUi {
        val nomic = if (micReady) null else CardLine.NOMIC
        if (park == null) return CardUi(CardKind.NONE, null, null, null, nomic, if (nomic != null) NOMIC else null)
        val kind = when {
            park.state == ParkState.LEFT -> CardKind.LEFT
            park.state == ParkState.DRIVING -> CardKind.DRIVING
            pending -> CardKind.PENDING
            days(park.atMs, nowMs) >= 2 -> CardKind.OLD
            else -> CardKind.OK
        }
        val tag = when (kind) {
            CardKind.DRIVING -> listOf(if (park.drivingOther) OTHER_GROUP else park.drivingBy ?: park.byName).filter { it.isNotBlank() }.joinToString("") { "$it " } + "운행 중"
            CardKind.LEFT -> "내림"
            CardKind.PENDING -> "전송 대기"
            CardKind.OLD -> "${days(park.atMs, nowMs)}일 전"
            else -> ago(park.atMs, nowMs)
        }
        val whenText = if (kind == CardKind.PENDING && nowMs - park.atMs < 60_000) "방금" else whenFull(park.atMs, nowMs)
        val (line, text) = when {
            kind == CardKind.PENDING -> CardLine.PENDING to "신호가 잡히면 그룹에 보내요"
            kind == CardKind.LEFT -> (if (driver) CardLine.LEFT else CardLine.MEMO) to "${hm(park.leftAt ?: park.atMs)} 내림 · " + if (driver) "어디 댔는지 말해 주세요" else "위치 미입력"
            kind == CardKind.DRIVING && linked -> CardLine.BT to "블루투스가 다시 연결됐어요"
            nomic != null -> nomic to NOMIC
            park.spot.memo != null -> CardLine.MEMO to park.spot.memo
            else -> null to null
        }
        return CardUi(kind, tag, if (park.byOther) OTHER_GROUP else park.byName.ifBlank { null }, whenText, line, text)
    }
}

/** On the driver's phone (the one that saw the car leave) a LEFT card asks "어디 댔는지"; elsewhere it only says the spot is unknown. */
fun Park.iAmDriver(meId: String?) = state == ParkState.LEFT && !drivingOther && (drivingById == null || drivingById == meId)

/** This phone's user has the car now, so they may take [가져갔어요] back. */
fun Park.iDrive(meId: String?) = state == ParkState.DRIVING && !drivingOther && (drivingById == null || drivingById == meId)

object HomeOrder {
    /** (my cars by order, others' cars by latest park desc with parkless last in server order, each with its "{owner}님 차 · {group}" label). */
    fun arrange(cars: List<Car>, parks: Map<String, Park?>, groups: List<Group>, meId: String?): Pair<List<Car>, List<Pair<Car, String>>> {
        val mine = cars.filter { it.isMine(meId) }.sortedBy { it.order }
        val others = cars.filter { !it.isMine(meId) }.sortedByDescending { parks[it.id]?.atMs ?: Long.MIN_VALUE }
        return mine to others.map { c ->
            val shared = groups.filter { it.id in c.groups }
            val where = when { shared.isEmpty() -> ""; shared.size == 1 -> " · ${shared[0].name}"; else -> " · ${shared[0].name} 외 ${shared.size - 1}" }
            c to "${c.ownerName.orEmpty()}님 차$where"
        }
    }
}

/** Everything the home screen shows, read from the stores in one go. */
data class HomeData(
    val cars: List<Car>, val parks: Map<String, Park?>, val pending: Set<String>, val linked: Set<String>,
    val micReady: Boolean, val now: Long, val removed: Boolean, val sayTo: Car?,
    val others: List<Pair<Car, String>> = emptyList(), val meId: String? = null,
    /** A group of mine with nobody else in it yet (the "아직 혼자예요" band). */
    val soloGroup: Group? = null,
    /** Offers made once (the widget one twice, [widgetOpen]), one at a time, gone when answered: put the widget out, show it to the family; [askBt] = the one car that asks about Bluetooth. */
    val askWidget: Boolean = false, val askGroup: Boolean = false, val askBt: String? = null,
) {
    companion object {
        const val ASK_WIDGET = "wp_ask_widget"
        const val ASK_GROUP = "wp_ask_group"
        const val ASK_BT = "wp_ask_bt"
        private fun open(ctx: Context, key: String) = Prefs.sp(ctx).getString(key, null) == null

        /** The widget offer: until [나중에], then once more after the next spot I save myself ([parks] = the cars' latest records). */
        internal fun widgetOpen(ctx: Context, parks: Collection<Park?>, me: String?): Boolean {
            val v = Prefs.sp(ctx).getString(ASK_WIDGET, null) ?: return true
            val later = v.toLongOrNull() ?: return false
            return parks.any { it != null && it.atMs > later && !it.byOther && (it.byId.isEmpty() || it.byId == me) }
        }

        /** An offer was turned down. The widget one keeps when, the first time ([widgetOpen]); after the second it is over. */
        fun answer(ctx: Context, key: String, now: Long) = Prefs.put(ctx, key, if (key != ASK_WIDGET) "1" else if (open(ctx, key)) now else "never")

        fun load(ctx: Context, now: Long, micReady: Boolean): HomeData {
            val all = CarStore.cars(ctx)
            val me = GroupStore.me(ctx)?.id
            val parks = all.associate { it.id to ParkStore.latest(ctx, it.id) }
            val (mine, others) = HomeOrder.arrange(all, parks, GroupStore.groups(ctx), me)
            val pend = if (GroupStore.joined(ctx))
                SyncQueue.ops(ctx).filterIsInstance<Op.PutPark>().map { it.carId }.toSet() else emptySet()
            return HomeData(
                mine, parks, pend, all.filter { CarLinkStore.address(ctx, it.id) != null }.map { it.id }.toSet(), micReady, now,
                GroupStore.removed(ctx), CarResolver.resolve(null, null, null, all, ParkStore.lastUsedCarId(ctx), me), others, me,
                GroupStore.groups(ctx).firstOrNull { it.members.size <= 1 },
                askWidget = all.isNotEmpty() && widgetOpen(ctx, parks.values, me) && AppWidgetManager.getInstance(ctx).isRequestPinAppWidgetSupported && WidgetReceiver.realIds(ctx).isEmpty(),
                askGroup = all.isNotEmpty() && open(ctx, ASK_GROUP) && GroupStore.groups(ctx).isEmpty(),
                askBt = mine.firstOrNull()?.id?.takeIf { open(ctx, ASK_BT) && mine.none { CarLinkStore.address(ctx, it.id) != null } },
            )
        }
    }
}

/** Callbacks the Activity runs (navigation, system screens). Defaults do nothing so screenshots can render screens alone. */
class AppActions(
    val speak: (String?) -> Unit = {},
    val openCar: (String) -> Unit = {},
    val plate: (String) -> Unit = {},
    val settings: () -> Unit = {},
    val fixMic: () -> Unit = {},
    val addGroup: () -> Unit = {},
    val addCar: () -> Unit = {},
    val invite: (String) -> Unit = {},
    val linkBt: (String) -> Unit = {},
    /** An offer was turned down ([HomeData.ASK_WIDGET]…), see [HomeData.answer]. */
    val answered: (String) -> Unit = {},
    val placeWidget: () -> Unit = {},
    val makeGroup: () -> Unit = {},
    val haveInvite: () -> Unit = {},
    val closeRemoved: () -> Unit = {},
)

/** Compose keeps a line as tall as the font; CSS line-height under 1 (.spot .f .95) trims it. */
fun Modifier.trimLine(lineHeight: TextUnit, lines: Int = 1) = layout { m, c ->
    val p = m.measure(c)
    val trim = ((p.height - lines * lineHeight.toPx()) / 2).roundToInt().coerceAtLeast(0)
    layout(p.width, p.height - 2 * trim) { p.place(0, -trim) }
}

/** Mockup .spot: floor 64/900 + rest 32/800 on one baseline (44/24 in the state grid). */
@Composable
fun SpotLine(a: String, b: String, big: Boolean = true, color: Color = Wp.FG, trailing: (@Composable () -> Unit)? = null) {
    val fs = if (big) 64.sp else 44.sp
    val ss = if (big) 32.sp else 24.sp
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        // the readout takes what the trailing pill leaves; a long zone/number shrinks to fit instead of clipping
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(a, Modifier.alignByBaseline().fitWidth().trimLine(fs * .95f), style = ts(fs, FontWeight.Black, color, lh = .95f, family = gro(900), ls = (-0.03).em), maxLines = 1)
            if (b.isNotEmpty()) Text(b, Modifier.alignByBaseline().weight(1f, fill = false).fitWidth(), style = ts(ss, FontWeight.ExtraBold, color, family = gro(800), ls = (-0.02).em), maxLines = 1)
        }
        if (trailing != null) Box(Modifier.align(Alignment.CenterVertically)) { trailing() }
    }
}

@Composable
fun WhoLine(who: String?, whenText: String?) = Text(buildAnnotatedString {
    if (who != null) { withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(who) }; append(" ") }
    withStyle(SpanStyle(color = Wp.MU)) { append(whenText.orEmpty()) }
}, style = ts(14.5.sp))

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun HomeCard(car: Car, park: Park?, ui: CardUi, acts: AppActions, big: Boolean = true, chips: Boolean = true, label: String? = null, askBt: Boolean = false) {
    WCard(onClick = { acts.openCar(car.id) }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(label ?: car.name, Modifier.weight(1f), style = ts(13.5.sp, color = Wp.MU), maxLines = 1)
            ui.tag?.let { t -> Tag(t, if (ui.kind == CardKind.OK) Wp.OK else Wp.MU, icon = if (ui.kind == CardKind.PENDING) "up" else null) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                if (park == null) {
                    SpotLine("–", "", big, Wp.MU)
                    Text(HomeCards.EMPTY, style = ts(14.5.sp, color = Wp.MU))
                } else {
                    val (a, b) = park.spot.big()
                    Box(Modifier.alpha(if (ui.kind == CardKind.DRIVING) .4f else 1f)) { SpotLine(a, b, big) }
                    WhoLine(ui.who, ui.whenText)
                }
            }
            CarImage(CarArt.lookOf(LocalContext.current, car), Modifier.width(if (big) 124.dp else 96.dp).height(if (big) 78.dp else 60.dp))
        }
        ui.line?.let { l ->
            val icon = when (l) { CardLine.PENDING -> "up"; CardLine.BT -> "bt"; CardLine.NOMIC, CardLine.LEFT -> "mic"; CardLine.MEMO -> "note" }
            MemoLine(icon, ui.lineText.orEmpty(), onClick = if (l == CardLine.NOMIC) acts.fixMic else null, trail = if (l == CardLine.NOMIC) ({
                Text("켜기", Modifier.padding(horizontal = 4.dp), style = ts(13.5.sp, FontWeight.Bold))
            }) else null)
        }
        if (askBt) BtAsk(link = { acts.linkBt(car.id) }, no = { acts.answered(HomeData.ASK_BT) })
        if (chips) FlowRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Chip(null, { acts.speak(car.id) }, label = "${car.name} 자리 말하기", icon = "mic")
            if (!car.plate.isNullOrBlank()) Chip(car.plate, { acts.plate(car.id) }, label = "차량번호 크게", icon = "car", iconTint = Wp.FG)
        }
    }
}

/** The Bluetooth question on one car of mine until it is answered: what it is for, then the answers on their own line (two with a huge font). */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun BtAsk(link: () -> Unit, no: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(10.dp)).background(Wp.BG).padding(start = 10.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 40.dp).padding(top = 4.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Ic("bt", 16.dp, Wp.MU)
            Text("차에서 내리면 어디 댔는지 물어볼까요?", Modifier.weight(1f), style = ts(13.5.sp))
        }
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Box(Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = link).padding(horizontal = 10.dp), Alignment.Center) { Text("블루투스 연결", style = ts(13.5.sp, FontWeight.Bold)) }
            Box(Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = no).padding(horizontal = 8.dp), Alignment.Center) { Text("괜찮아요", style = ts(13.5.sp, color = Wp.MU)) }
        }
    }
}

/** A top band (mockup has none; contracts section 3 asks for it): text + up to two actions. */
@Composable
fun Band(text: String, sub: String?, actions: List<Pair<String, () -> Unit>>, quiet: Pair<String, () -> Unit>? = null) = WCard {
    Text(text, style = ts(15.sp, FontWeight.Bold))
    if (sub != null) Text(sub, style = ts(13.sp, color = Wp.MU))
    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        actions.forEachIndexed { i, (t, f) -> Btn(t, if (i == 0) BtnKind.DARK else BtnKind.GHOST, Modifier.weight(1f), h = 44.dp, size = 13.5.sp, onClick = f) }
    }
    quiet?.let { (t, f) -> Quiet(t, Modifier.align(Alignment.CenterHorizontally), f) }
}

/** Mockup section 3 "홈 (확정 · 카드 목록)": one card per car, a big orange mic, "흰 차에 저장" under it. */
@Composable
fun HomeScreen(d: HomeData, acts: AppActions) = WScreen(null, gap = 10.dp, footer = {
    val to = d.sayTo
    Box(
        Modifier.align(Alignment.CenterHorizontally).size(84.dp).shadow(5.dp, CircleShape, ambientColor = Wp.ACC, spotColor = Color(0x55000000))
            .clip(CircleShape).background(Wp.ACC).clickable { acts.speak(null) }
            .semantics { contentDescription = "${to?.name ?: "내 차"}에 말로 저장" },
        Alignment.Center,
    ) { Ic("micw", 30.dp, Color.White) }
    Row(Modifier.align(Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(buildAnnotatedString {
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(to?.name ?: "내 차") }
            append("에 저장")
        }, style = ts(13.5.sp))
    }
}) {
    TopBar("어디댔어", null, action = { RoundIcon("gear", "설정", onClick = acts.settings) }, lead = { Brand(34.dp, 10.dp) })
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        when {   // one at a time
            d.removed -> Band("그룹에서 나가게 됐어요", "내 차와 기록은 이 폰에 남아 있어요", listOf("그룹 추가" to acts.addGroup, "알겠어요" to acts.closeRemoved))
            d.askWidget -> Band("홈 화면에 놓을까요?", "앱을 안 열어도 자리가 보여요", listOf("놓기" to acts.placeWidget, "나중에" to { acts.answered(HomeData.ASK_WIDGET) }))
            d.askGroup -> Band("가족 폰에도 띄울까요?", "링크만 보내면 돼요. 가입은 없어요", listOf("초대하기" to acts.makeGroup, "초대받았어요" to acts.haveInvite),
                quiet = "괜찮아요" to { acts.answered(HomeData.ASK_GROUP) })
            d.soloGroup != null -> Band("아직 혼자예요", "'${d.soloGroup.name}' 그룹에 가족을 불러 보세요", listOf("초대하기" to { acts.invite(d.soloGroup.id) }))
        }
        if (d.cars.isEmpty() && d.others.isEmpty()) WCard(onClick = acts.addCar) {
            Text("차를 넣어 주세요", style = ts(15.sp, FontWeight.Bold))
            Text("차를 하나 넣으면 어디 댔는지 말로 남길 수 있어요", style = ts(13.sp, color = Wp.MU))
            Text("차 추가 ›", Modifier.padding(top = 6.dp), style = ts(14.sp, FontWeight.Bold))
        }
        d.cars.forEach { c ->
            val p = d.parks[c.id]
            HomeCard(c, p, HomeCards.of(p, c.id in d.pending, d.micReady, c.id in d.linked && p?.iDrive(d.meId) == true, d.now, p?.iAmDriver(d.meId) ?: true), acts, askBt = c.id == d.askBt)
        }
        var all by remember { mutableStateOf(false) }
        (if (all) d.others else d.others.take(3)).forEach { (c, label) ->
            val p = d.parks[c.id]
            HomeCard(c, p, HomeCards.of(p, c.id in d.pending, d.micReady, c.id in d.linked && p?.iDrive(d.meId) == true, d.now, false), acts, label = label)
        }
        if (!all && d.others.size > 3) Btn("${d.others.size - 3}대 더 보기", BtnKind.GHOST, h = 44.dp, size = 14.sp, onClick = { all = true })
    }
}
