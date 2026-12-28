package kr.dot.catchpet.ui

import android.content.Context
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kr.dot.catchpet.ar.Critters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kr.dot.catchpet.dex.Dex
import java.io.ByteArrayOutputStream
import java.util.concurrent.Executors

enum class Screen { CATCH, DEX, DETAIL, PET }

/** The whole app: one screen at a time, switched by a single state. Back goes to the catch screen. */
@Composable
fun App(openSeq: Int = 0, openTo: String = "pet") {
    val ctx = LocalContext.current
    var screen by rememberSaveable { mutableStateOf(Screen.CATCH) }
    // the pet's cloud said "펫 설정", or a widget's [뽑기] / [도감]
    androidx.compose.runtime.LaunchedEffect(openSeq) {
        if (openSeq > 0) screen = when (openTo) { "dex" -> Screen.DEX; "catch" -> Screen.CATCH; else -> Screen.PET }
    }
    // a purchase left over from a crash or a failed draw is finished on start and every resume (spec-release 2, review M1)
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) { kr.dot.catchpet.billing.Billing.resume(ctx); kr.dot.catchpet.ai.AiWork.resumeFree(ctx) }
    // first launch: the three intro cards, then the catch screen (which asks for the camera)
    var intro by rememberSaveable { mutableStateOf(!Intro.seen(ctx)) }
    if (intro) { IntroScreen { intro = false }; return }
    var entryId by rememberSaveable { mutableStateOf<String?>(null) }
    val sink = remember { DexSink(ctx.applicationContext) }
    val critters = remember { Critters(ctx.applicationContext) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    // the catch card's big button: that one's own page, and a fur critter (a pet already) on to the home screen
    fun make(b: Brag) {
        scope.launch {
            repeat(20) {   // the entry is written on its own thread and may land a moment later
                val e = withContext(Dispatchers.IO) { Dex.list(ctx).firstOrNull { if (b.critterId != null) it.critterId == b.critterId else it.critterId == null && it.name == b.name } }
                if (e != null) {
                    entryId = e.id; screen = Screen.DETAIL
                    if (b.critterId != null) TakeHome.open(ctx, e.id)
                    return@launch
                }
                delay(100)
            }
            screen = Screen.DEX
        }
    }
    BackHandler(enabled = screen != Screen.CATCH) {
        // the pet settings open from the dex (or the pet's cloud): back lands in the dex, like the detail (operator 11-27)
        screen = if (screen == Screen.DETAIL || screen == Screen.PET) Screen.DEX else Screen.CATCH
    }
    when (screen) {
        Screen.CATCH -> {
            androidx.compose.runtime.LaunchedEffect(Unit) { sink.refresh() }
            CatchScreen(sink, critters, sink.count, onMake = { make(it) }) { screen = Screen.DEX }
        }
        Screen.DEX -> DexScreen(
            onOpen = { entryId = it; screen = Screen.DETAIL },
            onPet = { screen = Screen.PET },
            onBack = { screen = Screen.CATCH },
        )
        Screen.DETAIL -> DetailScreen(entryId ?: "", onPet = { screen = Screen.PET }, onCatch = { screen = Screen.CATCH }) { screen = Screen.DEX }
        Screen.PET -> PetScreen { screen = Screen.DEX }
    }
    TakeHomeSheet()
}

/**
 * Catches go to the Dex. The count moves at once (the capsule shows it); the PNG and the file writes run on one
 * background thread, in catch order, so the frame loop never waits on the disk.
 */
class DexSink(private val ctx: Context) : CatchSink {
    private val critters = HashSet<String>()
    private val names = HashSet<String>()
    var count by mutableIntStateOf(0); private set

    init { load(Dex.list(ctx)) }

    private fun load(all: List<Dex.Entry>) {
        critters.clear(); critters += all.mapNotNull { it.critterId }
        names.clear(); names += all.map { it.name }
        count = all.size
    }

    /** Re-read the dex after the pending writes (deleting in the dex left the rail count high, review 11-15). */
    fun refresh() {
        writes.execute {
            val all = runCatching { Dex.list(ctx) }.getOrNull() ?: return@execute
            main.post { load(all) }
        }
    }

    override fun onCaught(kind: String, png: Bitmap?, critterId: String?, label: String, cap: Int, line: String?): Caught {
        val grew = critterId == null || critters.add(critterId)
        if (grew) count++
        val name = if (critterId != null) Dex.critterName(ctx, critterId) else Dex.cuteName(names)
        names += name
        writes.execute {
            val bytes = png?.let { b -> ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray() }
            runCatching {
                val e = Dex.add(ctx, kind, bytes, critterId, label, name = name, cap = cap)
                if (critterId == null && line != null) Dex.saveCard(ctx, e.id, line, emptyList())   // the AI line replaces it when it comes
            }
                .onFailure { android.util.Log.e("DexSink", "save failed", it) }
        }
        // the floating pet greets a new friend next time it talks (spec-extras 1)
        if (grew) kr.dot.catchpet.pet.PetPrefs.setFriend(ctx, name)
        return Caught(grew, name, if (critterId == null) null else Dex.furCount(ctx, critters.size))
    }

    private companion object {
        val writes = Executors.newSingleThreadExecutor()
        val main = android.os.Handler(android.os.Looper.getMainLooper())
    }
}
