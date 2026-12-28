package kr.dot.catchpet.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * After a catch (felt mockup v5.2 screen 2, operator 11-28): "새로 뽑았다!" ribbon, the 자랑하기 card itself, the
 * buttons right under the card (the way to a pet big, [자랑하기] and [계속 뽑기] small: operator 12-28), then
 * "도감에 넣었어요 ›" (opens the dex), all centred over the dimmed game. Taps outside do nothing: it stays until a button is pressed.
 */
@Composable
fun BragCard(b: Brag, onClose: () -> Unit, onDex: () -> Unit, onMake: () -> Unit = {}, onShare: () -> Unit) {
    val ctx = LocalContext.current
    val card by produceState<ImageBitmap?>(null, b) {
        suspend fun draw() = withContext(Dispatchers.Default) { runCatching { ShareCard.render(b.ready(ctx)).asImageBitmap() }.getOrNull() }
        value = draw()
        // the AI line (spec-release 10) arrives later and takes the place of the phone's own (Quip, which has no tags);
        // a person's photo never leaves for it
        val pic = b.pic
        if (b.tags.isEmpty() && b.critterId == null && !b.person && pic != null) {
            kr.dot.catchpet.ai.AiWork.card(ctx, b.name, b.kind, pic)?.let { (l, t) -> b.line = l; b.tags = t; value = draw() }
        }
    }
    // entrance (mockup firstCard): the dim, the card springs up, the ribbon drops in, the buttons rise
    val fade = remember { Animatable(0f) }
    val cardK = remember { Animatable(0f) }
    val ribK = remember { Animatable(0f) }
    val btnK = remember { Animatable(0f) }
    LaunchedEffect(b) {
        launch { fade.animateTo(1f, tween(260)) }
        launch { cardK.animateTo(1f, tween(620, 60, CubicBezierEasing(.25f, 1f, .5f, 1f))) }
        launch { ribK.animateTo(1f, tween(560, 160, CubicBezierEasing(.3f, 1.2f, .5f, 1f))) }
        launch { btnK.animateTo(1f, tween(320, 760)) }
    }
    Box(
        Modifier.fillMaxSize().graphicsLayer { alpha = fade.value }.background(Color(0xBF1D150F))
            // swallow every tap so the claw underneath does not move
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
        contentAlignment = Alignment.Center,
    ) {
        Column(Modifier.safeDrawingPadding().padding(horizontal = 24.dp, vertical = 16.dp).widthIn(max = 420.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Box(Modifier.graphicsLayer {
                val k = ribK.value
                alpha = k.coerceIn(0f, 1f); translationY = (1f - k) * -50.dp.toPx(); rotationZ = -2f - 12f * (1f - k)
            }.felt(Color(0xFFE0794A), 12.dp, stitch = true).padding(horizontal = 24.dp, vertical = 6.dp)) {
                Text(if (b.again) "또 만났다!" else "새로 뽑았다!", fontFamily = Book.Display, fontSize = 26.sp, color = Color(0xFFFFFAF0))
            }
            Spacer(Modifier.height(16.dp))
            Box(Modifier.fillMaxWidth(0.82f).aspectRatio(4f / 5f).graphicsLayer {
                val k = cardK.value
                alpha = (k * 1.6f).coerceIn(0f, 1f); translationY = (1f - k) * 40.dp.toPx()
                val s = 0.72f + 0.28f * k; scaleX = s; scaleY = s; rotationZ = -6f * (1f - k)
            }.clip(RoundedCornerShape(18.dp)).background(Book.Grass)) {
                card?.let { Image(it, "자랑 카드", Modifier.fillMaxSize()) }
            }
            Column(Modifier.fillMaxWidth(0.86f).padding(top = 18.dp).graphicsLayer {
                alpha = btnK.value; translationY = (1f - btnK.value) * 14.dp.toPx()
            }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                // a fur critter is a pet as it is; a real thing is made into one first (operator 12-28)
                InkButton(if (b.critterId != null) "홈 화면에 데려가기" else "펫으로 만들기", onClick = onMake)
                Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    InkPill("자랑하기", onClick = onShare)
                    Text("계속 뽑기", Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onClose).padding(horizontal = 8.dp, vertical = 8.dp),
                        fontSize = 14.sp, color = Color(0xD9FFFAF0), textDecoration = TextDecoration.Underline)
                }
                Text(
                    "도감에 넣었어요 ›",
                    Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onDex).padding(6.dp),
                    fontSize = 12.sp, color = Color(0xD9FFFAF0),
                )
            }
        }
    }
}
