package kr.dot.catchpet.ui

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties

/**
 * Said once, before the camera is first turned on (operator 12-28): a caught animal's photo goes out for its line. Until
 * [알겠어요] the camera stays off and no photo leaves for a line (AiWork.card).
 */
object PhotoNotice {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("catchpet", Context.MODE_PRIVATE)
    fun seen(ctx: Context) = prefs(ctx).getBoolean("photo_told", false)
    fun done(ctx: Context) { prefs(ctx).edit().putBoolean("photo_told", true).commit() }
}

@Composable
internal fun PhotoNoticeDialog(onClose: () -> Unit, onOk: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,   // the back key: the camera stays off, asked again when it is turned on
        properties = DialogProperties(dismissOnClickOutside = false),
        containerColor = Book.Paper,
        title = { Text("사진 한 장을 보내요", fontFamily = Book.Display, color = Book.Ink) },
        text = { Text("진짜 강아지·고양이를 뽑으면 그 사진 한 장을 보내 한마디를 받아 와요. 카메라 영상은 폰 밖으로 나가지 않아요.", fontFamily = Book.Body, color = Book.Ink) },
        confirmButton = { InkPill("알겠어요", Book.Sun, onClick = onOk) },
    )
}

/** Where a person's photo goes next: kept on this phone, or sent out for an AI picture. */
enum class PersonUse { DEX, AI, SHARE }

/**
 * A face photo is personal information (operator 11-13): before a caught person goes into the dex, and before a
 * person's photo is sent for an AI picture, the player confirms the person agreed. onDone(true) only when ticked.
 */
@Composable
fun PersonConsent(use: PersonUse, onDone: (Boolean) -> Unit) {
    var agreed by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { onDone(false) },
        containerColor = Book.Paper, textContentColor = Book.Ink,
        title = { Text(when (use) { PersonUse.DEX -> "사람을 뽑았어요"; PersonUse.AI -> "사람 사진으로 그림 그리기"; PersonUse.SHARE -> "사람이 나온 사진이에요" }, fontFamily = Book.Display, color = Book.Ink) },
        text = {
            Column {
                Text(
                    if (use == PersonUse.SHARE)
                        "자랑하기를 누르면 이 사진이 고른 앱으로 보내져요. 찍힌 사람에게 보내도 된다고 허락받은 경우에만 보내 주세요."
                    else if (use == PersonUse.DEX)
                        "얼굴이 나온 사진은 개인정보예요. 이 사진은 이 폰의 도감에만 저장돼요. 찍힌 사람에게 허락받은 경우에만 넣어 주세요."
                    else
                        "그림을 그리려면 이 사진이 우리 서버를 거쳐 OpenAI 로 보내져요. 우리 서버는 사진을 저장하지 않고, " +
                            "OpenAI 는 안전 점검을 위해 최대 30일 보관할 수 있어요. 찍힌 사람에게 허락받은 경우에만 그려 주세요.",
                )
                Row(
                    Modifier.padding(top = 12.dp).clickable { agreed = !agreed },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = agreed, onCheckedChange = { agreed = it },
                        colors = androidx.compose.material3.CheckboxDefaults.colors(checkedColor = Book.Leaf, uncheckedColor = Book.Ink, checkmarkColor = androidx.compose.ui.graphics.Color.White))
                    Text("이 사람에게 허락받았어요")
                }
            }
        },
        confirmButton = {
            InkPill(when (use) { PersonUse.DEX -> "도감에 넣기"; PersonUse.AI -> "그리기"; PersonUse.SHARE -> "보내기" }, if (agreed) Book.Sun else Book.Field, onClick = if (agreed) ({ onDone(true) }) else null)
        },
        dismissButton = { InkPill(if (use == PersonUse.DEX) "버리기" else "취소", onClick = { onDone(false) }) },
    )
}
