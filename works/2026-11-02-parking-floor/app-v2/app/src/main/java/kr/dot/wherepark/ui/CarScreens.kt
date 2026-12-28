package kr.dot.wherepark.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import java.io.File
import androidx.compose.foundation.layout.width
import kr.dot.wherepark.core.Car
import kr.dot.wherepark.core.Look
import kr.dot.wherepark.core.isMine
import kr.dot.wherepark.data.GroupStore
import kr.dot.wherepark.family.Push
import kr.dot.wherepark.family.josa
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.mutableIntStateOf
import kr.dot.wherepark.core.Park
import kr.dot.wherepark.core.ParkState

/** 차 상세 (mockup section 5): spot with [고치기], who/when/elapsed, memo, photo, plate + photo buttons, 내 기록, [가져갔어요]. */
class DetailActions(
    val back: () -> Unit = {}, val edit: () -> Unit = {}, val fix: () -> Unit = {}, val speak: () -> Unit = {}, val plate: () -> Unit = {},
    val photo: () -> Unit = {}, val history: () -> Unit = {}, val took: () -> Unit = {}, val untook: () -> Unit = {}, val openPhoto: () -> Unit = {},
)

@Composable
fun DetailScreen(car: Car, park: Park?, photo: File?, now: Long, a: DetailActions, driver: Boolean = true, iDrive: Boolean = false) =
    WScreen(car.name, onBack = a.back, scroll = true, footer = {
        Btn("새 자리 말하기", BtnKind.DARK, onClick = a.speak)
        if (park != null && park.state == ParkState.LEFT) {
            // the one who drove got out where the car stood before: the old spot in words, so nobody brings back a wrong one
            if (driver) park.spot.big().let { (x, y) -> Btn("${"$x $y".trim().ifEmpty { "그 자리" }} 그대로 있어요", BtnKind.GHOST, onClick = a.untook) }
        } else if (park != null) {
            val driving = park.state == ParkState.DRIVING
            // pressed by mistake, or a wrong Bluetooth: the one who has the car can take it back
            if (iDrive) Btn("가져갔어요 되돌리기", BtnKind.GHOST, onClick = a.untook)
            else Btn(if (driving) "운행 중이에요" else "가져갔어요", BtnKind.GHOST, enabled = !driving, onClick = a.took)
        }
    }) {
        CarTabs(spot = true, toSpot = {}, toCar = a.edit)
        WCard {
            if (park == null) {
                SpotLine("–", "", color = Wp.MU)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("아직 기록이 없어요", Modifier.weight(1f), style = ts(14.5.sp, color = Wp.MU))
                    CarImage(CarArt.lookOf(LocalContext.current, car), Modifier.width(96.dp).height(60.dp))
                }
            } else {
                val (x, y) = park.spot.big()
                Box(Modifier.semantics(mergeDescendants = true) { role = Role.Button; contentDescription = "층과 칸 고치기" }.clickable(onClick = a.fix)) {
                    SpotLine(x, y, trailing = { EditPill("고치기", "pen", a.fix) })
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f)) { WhoLine(if (park.byOther) HomeCards.OTHER_GROUP else park.byName.ifBlank { null }, HomeCards.whenFull(park.atMs, now) + when (park.state) {
                    ParkState.DRIVING -> " · 운행 중"
                    ParkState.LEFT -> "\n${HomeCards.hm(park.leftAt ?: park.atMs)} 내림 · 위치 미입력"   // its own line: beside the car it broke in the middle
                    else -> " · " + HomeCards.ago(park.atMs, now)
                }) }
                CarImage(CarArt.lookOf(LocalContext.current, car), Modifier.width(96.dp).height(60.dp))
                }
                park.spot.memo?.let { MemoLine("note", it) }
                if (photo != null) {
                    val bmp by androidx.compose.runtime.produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, photo.path, photo.lastModified()) {
                        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            BitmapFactory.decodeFile(photo.path, BitmapFactory.Options().apply { inSampleSize = 4 })?.asImageBitmap()
                        }
                    }
                    bmp?.let { b -> Image(b, "주차 사진", Modifier.padding(top = 10.dp).fillMaxWidth().height(96.dp).clip(RoundedCornerShape(14.dp))
                        .clickable(onClickLabel = "사진 크게 보기", role = Role.Button, onClick = a.openPhoto), contentScale = ContentScale.Crop) }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Btn(if (car.plate.isNullOrBlank()) "차량번호 넣기" else car.plate!!, BtnKind.NT, Modifier.weight(1f), onClick = if (car.plate.isNullOrBlank()) a.edit else a.plate)
            if (park != null) Btn(if (photo != null) "사진 바꾸기" else "사진 넣기", BtnKind.NT, Modifier.weight(1f), onClick = a.photo)
        }
        WList { Li("내 기록", last = true, right = "나만 보여요 ›", onClick = a.history) }
    }

/** v9 C (operator 12-10): one car screen, two tabs; 자리 = the spot, 차 = what used to be the gear's edit screen. */
@Composable
fun CarTabs(spot: Boolean, toSpot: () -> Unit, toCar: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(CircleShape).background(Color(0xFFDCD9D3)).padding(4.dp)) {
        listOf("자리" to true, "차" to false).forEach { (label, isSpot) ->
            val on = spot == isSpot
            Box(Modifier.weight(1f).heightIn(min = 40.dp).then(if (on) Modifier.lift(CircleShape, 1.dp) else Modifier).clip(CircleShape)
                .background(if (on) Wp.SF else Color.Transparent)
                .clickable(enabled = !on) { if (isSpot) toSpot() else toCar() }
                .semantics { role = Role.Tab; selected = on }, Alignment.Center) {
                Text(label, style = ts(15.sp, FontWeight.Bold, if (on) Wp.FG else Wp.MU))
            }
        }
    }
}

/** Mockup .spot .edit: 44 dp pill on the page colour. */
@Composable
private fun EditPill(text: String, icon: String, onClick: () -> Unit) {
    Row(Modifier.heightIn(min = 44.dp).clip(CircleShape).background(Wp.BG).clickable(onClick = onClick).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Ic(icon, 15.dp, Wp.MU)
        Text(text, style = ts(13.sp, color = Wp.MU))
    }
}

/** "12가 3456" -> "3456" (most garage kiosks take the last four digits). */
fun plateTail(plate: String): String = plate.filter(Char::isDigit).takeLast(4)

/** 차량번호 크게 (mockup section 5): white page, plate box, last four digits huge, [번호 복사]. The Activity keeps the screen on; system back leaves. */
@Composable
fun PlateScreen(car: Car, copied: Boolean, copy: () -> Unit) {
    val plate = car.plate.orEmpty()
    WScreen(null, bg = Color.White, gap = 18.dp, footer = {
        Box(Modifier.fillMaxWidth().height(52.dp).clip(CircleShape).background(Color(0xFF111111)).clickable(onClick = copy), Alignment.Center) {
            Text(if (copied) "복사했어요" else "번호 복사", style = ts(15.5.sp, FontWeight.SemiBold, Color.White))
        }
        Text("화면이 꺼지지 않게 밝게 켜 둘게요", Modifier.fillMaxWidth(), style = ts(13.sp, color = Color(0xFF777777)), textAlign = TextAlign.Center)
    }) {
        // centred while it fits, scrolls when the window is short; both numbers shrink to the width they get
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), Arrangement.spacedBy(18.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
            Text("${car.name} · 기계에 이 번호를 넣으세요", Modifier.fillMaxWidth(), style = ts(15.sp, color = Color(0xFF555555)), textAlign = TextAlign.Center)
            Box(Modifier.fillMaxWidth().border(3.dp, Color(0xFF111111), RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 10.dp), Alignment.Center) {
                Text(plate, Modifier.fitWidth(), style = ts(46.sp, FontWeight.ExtraBold, Color(0xFF111111), family = gro(800), ls = .02.em), maxLines = 1)
            }
            Text(plateTail(plate), Modifier.fitWidth().trimLine(99.sp), style = ts(110.sp, FontWeight.Black, lh = .9f, family = gro(900), ls = (-0.03).em), maxLines = 1)
            Text("뒤 네 자리만 넣는 기계가 많아요", Modifier.fillMaxWidth(), style = ts(14.sp, color = Color(0xFF555555)), textAlign = TextAlign.Center)
        }
    }
}

/** 내 기록: this phone's last 50 records of the car (never sent anywhere as a list). */
@Composable
fun HistoryScreen(car: Car, history: List<Park>, now: Long, back: () -> Unit) = WScreen("내 기록", onBack = back) {
    Text("${car.name} · 이 폰에만 남아요", style = ts(13.5.sp, color = Wp.MU))
    if (history.isEmpty()) Text("아직 기록이 없어요", style = ts(14.5.sp, color = Wp.MU))
    else Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        WList {
            history.forEachIndexed { i, p ->
                Li(p.spot.short(), last = i == history.lastIndex, sub = listOfNotNull(p.byName.ifBlank { null }, HomeCards.whenFull(p.atMs, now), p.spot.memo).joinToString(" · "))
            }
        }
    }
}

/** 차 편집 (spec 5.6): mine = edit + 알림 + 그룹 switches + delete; someone else's = read-only + 알림 + Bluetooth. Saved when leaving. */
class EditActions(val save: () -> Unit = {}, val back: () -> Unit = {}, val cancel: () -> Unit = {}, val spot: () -> Unit = {}, val link: () -> Unit = {}, val unlink: () -> Unit = {}, val delete: () -> Unit = {}, val share: (String, Boolean) -> Unit = { _, _ -> }, val turnOnNotif: () -> Unit = {})

class CarDraft(car: Car, overrideNow: Int? = null) {
    var name by mutableStateOf(car.name)
    var color by mutableStateOf(car.color)
    var plate by mutableStateOf(car.plate.orEmpty())
    /** Someone else's car: this phone's own look, applied only on 저장 (v13). */
    var override by mutableStateOf(overrideNow)
    private val start = listOf(car.name, car.color, car.plate.orEmpty(), overrideNow)
    /** Edited since it was opened: leaving asks first. A new car with its filled-in name untouched does not. */
    fun changed(): Boolean = listOf(name, color, plate, override) != start
    /** Something to save; a car with no name cannot be saved. */
    fun dirty(isNew: Boolean): Boolean = name.isNotBlank() && (isNew || changed())
}

@Composable
fun CarEditScreen(draft: CarDraft, car: Car, isNew: Boolean, linked: Boolean, notifOn: Boolean = true, a: EditActions) {
    val ctx = LocalContext.current
    var confirm by remember { mutableStateOf(false) }
    var v by remember { mutableIntStateOf(0) }   // bumped by each alarm switch so the rows re-read Push
    val groups = GroupStore.groups(ctx)
    val mine = car.isMine(GroupStore.me(ctx)?.id)
    val shownIn = groups.filter { it.id in car.groups }
    // plan-v5: a locked shape has to be opened (ad) before it can be saved
    val shown = if (mine) Look.fromColor(draft.color) else draft.override?.let(Look::fromColor) ?: Look.fromColor(car.color)
    val dirty = draft.dirty(isNew) && kr.dot.wherepark.ads.Unlocks.open(ctx, shown.shape)
    WScreen(if (isNew) "차 추가" else if (mine) draft.name.ifBlank { car.name.ifBlank { "차" } } else car.name, onBack = a.back, scroll = true,
        action = { SaveCancel(dirty, a.cancel, a.save) }) {
        if (!isNew) CarTabs(spot = false, toSpot = a.spot, toCar = {})
        if (mine) {
            CarPicker(Look.fromColor(draft.color), { draft.color = it.id })
            FieldCard("별명", draft.name, { draft.name = it.take(10) }, placeholder = "흰 차", underline = false)
            FieldCard("차량번호 (선택)", draft.plate, { draft.plate = it.take(12) }, placeholder = "12가 3456", underline = false,
                keyboard = KeyboardOptions(keyboardType = KeyboardType.Text))
        } else {
            // someone else's car: pick how it looks on this phone; the owner's pick stays the default
            CarPicker(draft.override?.let(Look::fromColor) ?: Look.fromColor(car.color), { draft.override = it.id })
            Text(if (draft.override == null) "${car.ownerName.orEmpty()}님이 고른 모양이에요. 바꾸면 이 폰에서만 바뀌어요."
                else "이 폰에서만 바꾼 모양이에요.", Modifier.padding(horizontal = 4.dp), style = ts(13.sp, color = Wp.MU))
            if (draft.override != null) WList { Li("${car.ownerName.orEmpty()}님 설정으로 되돌리기", last = true, onClick = { draft.override = null }) }
            WList {
                Li(car.name, sub = "${car.ownerName.orEmpty()}님 차")
                Li("차량번호", last = true, right = car.plate ?: "없음")
            }
            Text("${shownIn.joinToString("·") { it.name }} 그룹에서 같이 봐요. 이름·번호는 차 주인만 바꿀 수 있어요.", Modifier.padding(horizontal = 4.dp), style = ts(13.sp, color = Wp.MU))
        }
        WCard {
            Text("이 차의 블루투스", style = ts(13.sp, color = Wp.MU))
            Text(if (linked) "연결됨" else "연결 안 함", style = ts(17.sp, FontWeight.SemiBold))
            Text("끊기면 \"어디에 댔어요?\" 알림을 보내고, 다시 연결되면 \"운행 중\"으로 바꿔요", style = ts(12.5.sp, color = Wp.MU))
            Box(Modifier.padding(top = 8.dp)) {
                if (linked) Btn("연결 끊기", BtnKind.GHOST, h = 44.dp, size = 14.sp, onClick = a.unlink)
                else Btn("차 블루투스 연결", BtnKind.NT, h = 44.dp, size = 14.sp, lead = { Ic("bt", 18.dp) }, onClick = a.link)
            }
        }
        val alarms = buildList {
            if (mine || linked) add("차에서 내리면 물어보기" to "exit:${car.id}")
            if (car.groups.isNotEmpty()) { add("그룹에서 댔을 때" to "park:${car.id}"); add("그룹에서 가져갔을 때" to "drive:${car.id}") }
        }
        if (alarms.isNotEmpty() && !isNew) {
            Sect("알림 · 이 폰에만")
            if (!notifOn) WList { Li("알림이 꺼져 있어요", last = true, sub = "아래를 켜 둬도 알림이 안 와요", right = "켜기", rightColor = Wp.FG, rightBold = true, onClick = a.turnOnNotif) }
            WList { alarms.forEachIndexed { i, (label, key) -> ToggleLi(label, v >= 0 && Push.enabled(ctx, key), last = i == alarms.lastIndex) { Push.setEnabled(ctx, key, it); v++ } } }
        }
        if (mine && !isNew && groups.isNotEmpty()) {
            Sect("이 차가 보이는 그룹")
            WList { groups.forEachIndexed { i, g -> ToggleLi(g.name, g.id in car.groups, last = i == groups.lastIndex) { a.share(g.id, it) } } }
            if (shownIn.size >= 2) Text("두 그룹 모두 같은 자리를 봐요. 누가 대든 마지막 자리 하나로 맞춰져요.", Modifier.padding(horizontal = 4.dp), style = ts(13.sp, color = Wp.MU))
        }
        if (mine && !isNew) Btn("이 차 지우기", BtnKind.GHOST, fg = Wp.DANGER, onClick = { confirm = true })
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        text = { Text("${josa(draft.name, "을", "를")} 지울까요?" + if (car.groups.isNotEmpty()) " 그룹 폰에서도 사라져요." else "") },
        confirmButton = { TextButton({ confirm = false; a.delete() }) { Text("지우기", color = Wp.DANGER) } },
        dismissButton = { TextButton({ confirm = false }) { Text("취소", color = Wp.FG) } },
        containerColor = Wp.SF,
    )
}
