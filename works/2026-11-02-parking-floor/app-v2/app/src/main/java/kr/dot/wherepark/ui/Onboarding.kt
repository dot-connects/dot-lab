package kr.dot.wherepark.ui

import android.appwidget.AppWidgetManager
import android.content.Context
import kr.dot.wherepark.core.Look
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kr.dot.wherepark.core.Car
import kr.dot.wherepark.core.Floor
import kr.dot.wherepark.core.Spot
import kr.dot.wherepark.core.placed
import kr.dot.wherepark.data.CarStore
import kr.dot.wherepark.data.GroupStore
import kr.dot.wherepark.data.Op
import kr.dot.wherepark.data.Prefs
import kr.dot.wherepark.data.SyncQueue
import kr.dot.wherepark.family.Referrer
import kr.dot.wherepark.widget.WidgetSpecs
import kr.dot.wherepark.widget.preview

sealed interface Route {
    data class Join(val code: String) : Route
    /** [hasCar] = the car step was done before the app was closed: go on after it. */
    data class Steps(val hasCar: Boolean) : Route
    data object Home : Route
}

/**
 * First run (r61 W4): intro, car, practice, home; group and widget are offered by the home bands. An invite code (Install Referrer or
 * link) goes straight to joining, which ends on the widget page (JoinActivity): someone in a group never sees these steps.
 */
object Onboarding {
    fun done(ctx: Context): Boolean = Prefs.sp(ctx).getString("wp_onboarded", null) != null
    fun finish(ctx: Context) = Prefs.put(ctx, "wp_onboarded", "1")

    fun route(ctx: Context, linkCode: String?): Route {
        if (GroupStore.joined(ctx)) return Route.Home
        if (done(ctx)) {   // Play's answer can come after the steps are over: still ask, once
            val late = Referrer.pendingCode(ctx)
            return if (linkCode == null && late != null && !Referrer.offered(ctx)) Route.Join(late) else Route.Home
        }
        val code = linkCode ?: Referrer.pendingCode(ctx)
        return if (code != null) Route.Join(code) else Route.Steps(CarStore.mine(ctx).isNotEmpty())
    }

    /** Car step end: stored, queued, and shared into every group I already belong to (nothing is created otherwise). */
    fun saveCar(ctx: Context, car: Car) { CarStore.addMine(ctx, car) }
}

/** Car step inputs; the car id exists before saving so the Bluetooth link can be stored against it. */
class CarStep(val carId: String) {
    var look by mutableStateOf(kr.dot.wherepark.ads.Unlocks.freeLook())
    var car by mutableStateOf(NAME)
    var plate by mutableStateOf("")
    var linked by mutableStateOf(false)
    var packLoading by mutableStateOf(false)
    companion object { const val NAME = "내 차" }
}

/** Practice step: the voice pack and what the practice sheet reported. */
data class Practice(val pack: Pack, val raw: String?, val spot: Spot?) {
    /** The example read back ("지하 2층 C37"): practice, so it must not become the first record. */
    val example: Boolean get() = spot != null && spot.floor == Floor.Under(2) && spot.zone == "C" && spot.number == 37 && spot.pillar == null
}

@Composable
private fun Head(text: String) = Text(text, Modifier.trimLine(31.2.sp), style = ts(26.sp, FontWeight.ExtraBold, lh = 1.2f, family = gro(800), ls = (-0.02).em))

@Composable
private fun Para(text: String, modifier: Modifier = Modifier, center: Boolean = false) =
    Text(text, modifier, style = ts(15.sp, color = Wp.MU), textAlign = if (center) TextAlign.Center else TextAlign.Start)

@Composable
private fun Caption(text: String, color: Color = Wp.MU, size: Float = 13f) =
    Text(text, Modifier.fillMaxWidth(), style = ts(size.sp, color = color), textAlign = TextAlign.Center)

@Composable
fun Step1(start: () -> Unit) = WScreen(null, gap = 18.dp, footer = {
    Btn("시작하기", BtnKind.ACC, onClick = start)
    Caption("음성 파일이 없으면 한 번 받아요(약 38MB)", size = 12.5f)
}) {
    // centred while it fits, scrolls when the window is short
    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), Arrangement.Center, Alignment.CenterHorizontally) {
        Parade(Look.PARADE)
        Text("차를 대고\n말로 남기면", Modifier.padding(top = 22.dp).trimLine(31.2.sp, 2), style = ts(26.sp, FontWeight.ExtraBold, lh = 1.2f, family = gro(800), ls = (-0.02).em), textAlign = TextAlign.Center)
        Para("홈 화면에 크게 떠요.\n가족 폰에도 같이 보여요.", Modifier.padding(top = 10.dp), center = true)
    }
}

/** Nothing to type and nothing locked: a nickname is filled in and only the four open shapes turn. */
@Composable
fun StepCar(s: CarStep, link: () -> Unit, skip: () -> Unit, next: () -> Unit) = WScreen(null, gap = 14.dp, scroll = true, footer = {
    Btn("다음", BtnKind.ACC, onClick = next)
    Btn("다음에 하기", BtnKind.GHOST, onClick = skip)
    Caption("차는 나중에 더 넣을 수 있어요")
}) {
    Steps(1)
    Head("어느 차예요?")
    CarPicker(s.look, { s.look = it }, freeOnly = true)
    FieldCard("별명", s.car, { s.car = it.take(10) }, placeholder = CarStep.NAME)
    FieldCard("차량번호 (선택)", s.plate, { s.plate = it.take(12) }, placeholder = "12가 3456", underline = false)
    WCard(onClick = link) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(44.dp).clip(CircleShape).background(Wp.BG), Alignment.Center) { Ic(if (s.linked) "check" else "bt", 22.dp, if (s.linked) Wp.OK else Wp.FG) }
            Column {
                Text(if (s.linked) "차 블루투스 연결됨" else "차 블루투스 연결", style = ts(15.sp, FontWeight.SemiBold))
                Text("내리면 \"어디에 댔어요?\" 하고 물어봐요", style = ts(13.sp, color = Wp.MU))
            }
        }
    }
    if (s.packLoading) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(Wp.OK))
        Text("지하에서도 알아듣게 음성 파일 받는 중", style = ts(13.sp, color = Wp.OK))
    }
}

@Composable
fun StepPractice(p: Practice, speak: () -> Unit, save: () -> Unit, next: () -> Unit, getPack: () -> Unit = {}) {
    val placed = p.spot?.placed == true
    WScreen(null, gap = 12.dp, scroll = true, footer = {
        if (p.example) Btn("시작하기", BtnKind.ACC, onClick = next)
        else {
            if (placed) Btn("저장하고 시작", BtnKind.ACC, onClick = save)
            Btn(if (placed) "그냥 시작" else "건너뛰기", BtnKind.GHOST, onClick = next)
        }
        Caption((if (p.example) "연습이라 저장하지 않아요\n" else "") + "말소리는 폰 밖으로 나가지 않아요")
    }) {
        Steps(2)
        Head("한번 말해 보세요")
        Para("\"지하 2층 C37\"처럼 말하면 돼요.")
        if (p.raw != null) WCard {
            Text("이렇게 들렸어요 · \"${p.raw}\"", style = ts(13.sp, color = Wp.MU))
            if (p.spot != null && placed) {
                val (a, b) = p.spot.big()
                SpotLine(a, b)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Ic("check", 16.dp, Wp.OK, stroke = 2.4f)
                    Text("잘 들려요", style = ts(14.sp, FontWeight.SemiBold, Wp.OK))
                }
            } else {
                Text("층도 같이 말해 보세요", style = ts(14.5.sp, FontWeight.SemiBold))
                Text("예: 지하 2층 C 37", style = ts(13.sp, color = Wp.MU))
            }
        }
        Column(Modifier.fillMaxWidth().padding(vertical = 28.dp), Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) {
            val on = p.pack == Pack.READY || p.pack == Pack.UNKNOWN
            Box((if (on) Modifier.shadow(5.dp, CircleShape) else Modifier).size(84.dp).clip(CircleShape).background(if (on) Wp.ACC else Wp.LN)
                .clickable(enabled = on, onClick = speak).semantics { contentDescription = "말해 보기" }, Alignment.Center) { Ic("micw", 30.dp, if (on) Color.White else Wp.MU) }
            val (title, sub) = when (p.pack) {
                Pack.LOADING -> "음성 파일 받는 중이에요" to "다 받으면 바로 말할 수 있어요"
                Pack.MISSING -> "음성 파일이 필요해요" to "한 번만 받으면 지하에서도 알아들어요"
                Pack.NO_RECOGNIZER -> "이 폰에선 말로 저장할 수 없어요" to "층과 번호를 골라서 넣을 수 있어요"
                else -> (if (p.raw == null) "말해 보기" else "다시 말해 보기") to null
            }
            Text(title, Modifier.padding(top = 8.dp), style = if (p.raw != null && on) ts(13.5.sp, color = Wp.MU) else ts(14.5.sp, FontWeight.SemiBold), textAlign = TextAlign.Center)
            if (sub != null) Text(sub, style = ts(13.sp, color = Wp.MU), textAlign = TextAlign.Center)
            if (p.pack == Pack.MISSING) Box(Modifier.padding(top = 8.dp)) { Choice("지금 받기(38MB)", false, getPack) }
        }
    }
}
