package kr.dot.wherepark

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.clickable
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import java.io.File
import kr.dot.wherepark.car.CarLink
import kr.dot.wherepark.car.ExitNotifier
import kr.dot.wherepark.core.Car
import kr.dot.wherepark.ui.iAmDriver
import kr.dot.wherepark.ui.Rate
import kr.dot.wherepark.family.Referrer
import kr.dot.wherepark.ui.iDrive
import kr.dot.wherepark.family.GroupActivity
import kr.dot.wherepark.family.AddGroupActivity
import kr.dot.wherepark.core.isMine
import kr.dot.wherepark.core.Park
import kr.dot.wherepark.core.SpotParser
import kr.dot.wherepark.ads.AdAsk
import kr.dot.wherepark.ads.AdTicket
import kr.dot.wherepark.core.newCarId
import kr.dot.wherepark.core.Look
import kr.dot.wherepark.data.Api
import kr.dot.wherepark.data.ApiException
import kr.dot.wherepark.data.CarLinkStore
import kr.dot.wherepark.data.LinkAsk
import kr.dot.wherepark.family.josa
import kr.dot.wherepark.data.CarStore
import kr.dot.wherepark.data.GroupStore
import kr.dot.wherepark.data.LocalData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.runtime.produceState
import kr.dot.wherepark.data.Op
import kr.dot.wherepark.data.ParkStore
import kr.dot.wherepark.data.Prefs
import kr.dot.wherepark.data.SyncEngine
import kr.dot.wherepark.data.SyncQueue
import kr.dot.wherepark.data.WidgetRefresh
import kr.dot.wherepark.family.InviteActivity
import kr.dot.wherepark.family.JoinActivity
import kr.dot.wherepark.family.JoinRequest
import kr.dot.wherepark.family.Push
import kr.dot.wherepark.ui.AppActions
import kr.dot.wherepark.ui.AppPrefs
import kr.dot.wherepark.ui.LeaveDialog
import kr.dot.wherepark.ui.CarDraft
import kr.dot.wherepark.ui.CarEditScreen
import kr.dot.wherepark.ui.CarStep
import kr.dot.wherepark.ui.DetailActions
import kr.dot.wherepark.ui.DetailScreen
import kr.dot.wherepark.ui.EditActions
import kr.dot.wherepark.ui.HistoryScreen
import kr.dot.wherepark.ui.HomeData
import kr.dot.wherepark.ui.HomeScreen
import kr.dot.wherepark.ui.ListenActivity
import kr.dot.wherepark.ui.ListenModel
import kr.dot.wherepark.ui.Onboarding
import kr.dot.wherepark.ui.PlateScreen
import kr.dot.wherepark.ui.Pack
import kr.dot.wherepark.ui.Practice
import kr.dot.wherepark.ui.VoicePack
import kr.dot.wherepark.ui.Route
import kr.dot.wherepark.ui.SettingsActions
import kr.dot.wherepark.ui.SettingsScreen
import kr.dot.wherepark.ui.Step1
import kr.dot.wherepark.ui.StepCar
import kr.dot.wherepark.ui.StepPractice
import kr.dot.wherepark.ui.Wp
import kr.dot.wherepark.ui.WpTheme
import kr.dot.wherepark.widget.WidgetReceiver
import kr.dot.wherepark.widget.pinWidget

/** In-app screens (one Activity, a tiny back stack). Family, invite, join and widget settings stay their own Activities. */
sealed interface Nav {
    data object Home : Nav
    data class Detail(val carId: String) : Nav
    data class Plate(val carId: String) : Nav
    data class History(val carId: String) : Nav
    data object Settings : Nav
    data class Edit(val carId: String?) : Nav
    data class Onb(val step: Int) : Nav
}

class MainActivity : ComponentActivity() {
    private var stack by mutableStateOf(listOf<Nav>(Nav.Home))
    private var tick by mutableIntStateOf(0)
    private var bigText by mutableStateOf(false)
    private var joinLaunched = false
    private var requestShown = false  // an accepted join request opens its confirm screen once per launch
    private var carStep by mutableStateOf(CarStep(newCarId()))
    private var practice by mutableStateOf(Practice(Pack.UNKNOWN, null, null))
    private var draft: Pair<Nav.Edit, CarDraft>? = null
    private var draftLinkId: String? = null
    private var pendingShot: Pair<Park, File>? = null
    private val pack by lazy { VoicePack(this) { p -> carStep.packLoading = p == Pack.LOADING; practice = practice.copy(pack = p) } }
    private var linkAsk by mutableStateOf<Car?>(null)
    private var afterBt: (() -> Unit)? = null
    private var btPick by mutableStateOf<Pair<String, () -> Unit>?>(null)

    private val top get() = stack.last()
    private fun go(n: Nav) { stack = stack + n }
    /** Tabs of one car screen (v9 C): 자리 and 차 replace each other, so back leaves the car either way. */
    private fun swap(n: Nav) { stack = stack.dropLast(1) + n }

    /** plan-v5: the first car is free, every further one after a rewarded ad. */
    private val adGate = kr.dot.wherepark.ads.AdGate()
    private fun addCar() {
        if (CarStore.mine(this).isEmpty()) go(Nav.Edit(null))
        else adGate.request(this, AdAsk.car2 { go(Nav.Edit(null)) })
    }
    private fun back() { if (stack.size > 1) stack = stack.dropLast(1) else finish() }
    private fun reset(n: Nav) { stack = listOf(n) }

    private var afterNotif: (() -> Unit)? = null
    private val notifAsk = registerForActivityResult(ActivityResultContracts.RequestPermission()) { tick++; afterNotif.also { afterNotif = null }?.invoke() }
    private val btAsk = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) afterBt?.invoke(); afterBt = null }
    private val practiceRun = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val raw = r.data?.getStringExtra("raw")?.takeIf { it.isNotBlank() }
        practice = practiceNow(raw ?: practice.raw)
    }
    private val camera = registerForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val (p, f) = pendingShot ?: return@registerForActivityResult
        pendingShot = null
        if (ok) Thread { ListenModel(applicationContext, p.carId, null, "app").photoTaken(p, f); onUi { tick++ } }.start()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        joinLaunched = savedInstanceState?.getBoolean("join_launched") ?: false
        savedInstanceState?.getString("shot_car")?.let { c ->   // the camera app was in front when this process died
            val id = savedInstanceState.getLong("shot_park")
            val path = savedInstanceState.getString("shot_file")
            if (path != null) ParkStore.history(this, c).firstOrNull { it.id == id }?.let { pendingShot = it to File(path) }
        }
        enableEdgeToEdge()
        bigText = AppPrefs.bigText(this)
        route()
        openCar(intent)
        Referrer.arrived = { if (lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) route() }   // otherwise onResume does it
        if (savedInstanceState == null && top == Nav.Home && Rate.due(this, java.time.LocalDate.now().toEpochDay())) Rate.ask(this)
        setContent { WpTheme(bigText) { App(); BtPicker(); LinkAskDialog(); kr.dot.wherepark.ads.AdSheet(adGate) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        route()
        openCar(intent)
    }

    /** Widget row / dynamic shortcut "흰 차 어디?" -> that car's detail. */
    private fun openCar(i: Intent?) {
        val edit = i?.getStringExtra("edit_car")
        i?.removeExtra("edit_car")
        if (edit != null && top !is Nav.Onb && CarStore.cars(this).any { it.id == edit }) return reset(Nav.Home).also { go(Nav.Edit(edit)) }
        val id = i?.getStringExtra("car_id") ?: return
        i.removeExtra("car_id")
        if (top !is Nav.Onb && CarStore.cars(this).any { it.id == id }) reset(Nav.Home).also { go(Nav.Detail(id)) }
    }

    /** Step 0 (invisible): an invite code goes to the join screen once (it ends on the widget page); otherwise intro, car, practice. */
    private fun route() {
        when (val r = Onboarding.route(this, null)) {
            Route.Home -> { if (!Onboarding.done(this)) Onboarding.finish(this); if (top is Nav.Onb) reset(Nav.Home) }
            is Route.Join -> {
                if (top !is Nav.Onb && !Onboarding.done(this)) reset(Nav.Onb(1))
                if (!joinLaunched) {
                    joinLaunched = true
                    Referrer.markOffered(this)
                    startActivity(Intent(this, JoinActivity::class.java).setData(Uri.parse("https://dot-lab-parking.dotconnects.workers.dev/j#${r.code}")))
                }
            }
            is Route.Steps -> {
                if (top !is Nav.Onb) reset(Nav.Onb(if (r.hasCar) 3 else 1))   // closed after the car step: the car is there, do not ask for another
            }
        }
    }

    /** Pull when the app opens and (re)register the push token; with no token the 15-minute pull takes over. */
    override fun onResume() {
        super.onResume()
        route()
        tick++
        pack.check(download = false)   // look only: the system download sheet is shown once, on [시작하기] after the step-1 note (operator 2026-12-08)
        val app = applicationContext
        SyncQueue.flush(app)   // unsent spots go now, not after the retry's wait
        Thread {
            Push.start(app)
            // a group accepted my join request while I was away: ask on the join screen (never join blindly)
            if (!requestShown && JoinRequest.poll(app) is JoinRequest.Poll.Code) onUi {
                requestShown = true
                startActivity(Intent(this, JoinActivity::class.java))
            }
            // a merged pull refreshes widgets itself; otherwise refresh once here (re-reads the wallpaper colours, no broadcast for wallpaper changes)
            if (GroupStore.joined(app) && SyncEngine.pull(app)) onUi { tick++ } else WidgetRefresh.request(app)
            LinkAsk.next(app, CarStore.cars(app), GroupStore.me(app)?.id)?.let { c -> onUi { if (linkAsk == null && btPick == null) linkAsk = c } }
        }.start()
        publishShortcuts()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean("join_launched", joinLaunched)
        pendingShot?.let { (p, f) -> outState.putString("shot_car", p.carId); outState.putLong("shot_park", p.id); outState.putString("shot_file", f.path) }
    }

    /** Results of background work land only while this screen is alive. */
    private fun onUi(f: () -> Unit) = runOnUiThread { if (!isFinishing && !isDestroyed) f() }

    override fun onDestroy() {
        pack.close()
        if (isFinishing) Referrer.arrived = null
        super.onDestroy()
    }

    @Composable
    private fun App() {
        val t = tick
        BackHandler(stack.size > 1) { if (top is Nav.Edit) leaveEdit(::back) else back() }
        if (askLeave) LeaveDialog(stay = { askLeave = false; afterLeave = null }, leave = { askLeave = false; dropEdit(afterLeave ?: ::back) },
            save = { askLeave = false; saveEdit(afterLeave ?: ::back) })
        when (val n = top) {
            Nav.Home -> Home(t)
            is Nav.Detail -> CarOr(n.carId) { car -> Detail(car, t) }
            is Nav.Plate -> CarOr(n.carId) { car ->
                var copied by remember { mutableStateOf(false) }
                KeepScreenOn()
                PlateScreen(car, copied) { copy("plate", car.plate.orEmpty()); copied = true }
            }
            is Nav.History -> CarOr(n.carId) { car -> HistoryScreen(car, ParkStore.history(this, car.id), System.currentTimeMillis(), ::back) }
            Nav.Settings -> SettingsScreen(settingsActions())
            is Nav.Edit -> Edit(n)
            is Nav.Onb -> Onb(n.step)
        }
    }

    @Composable
    private fun CarOr(id: String, content: @Composable (Car) -> Unit) {
        val car = CarStore.cars(this).firstOrNull { it.id == id }
        if (car == null) { androidx.compose.runtime.LaunchedEffect(id) { reset(Nav.Home) }; return }
        content(car)
    }

    @Composable
    private fun KeepScreenOn() = DisposableEffect(Unit) {
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.attributes = window.attributes.apply { screenBrightness = 1f }
        onDispose {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            window.attributes = window.attributes.apply { screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE }
        }
    }

    // home

    @Composable
    private fun Home(t: Int) {
        val d = remember(t) { HomeData.load(this, System.currentTimeMillis(), WidgetReceiver.micReady(this)) }
        HomeScreen(d, AppActions(
            speak = ::listen, openCar = { go(Nav.Detail(it)) }, plate = { go(Nav.Plate(it)) }, settings = { go(Nav.Settings) },
            fixMic = { listen(null) }, addGroup = { startActivity(Intent(this, AddGroupActivity::class.java)) },
            addCar = ::addCar, linkBt = { id -> linkBt(id) { tick++ } },
            invite = { startActivity(Intent(this, InviteActivity::class.java).putExtra("groupId", it)) },
            answered = { key -> HomeData.answer(this, key, System.currentTimeMillis()); tick++ }, placeWidget = { pinWidget(this) },
            makeGroup = { startActivity(Intent(this, AddGroupActivity::class.java).putExtra(AddGroupActivity.CREATE, true)) },
            haveInvite = { startActivity(Intent(this, JoinActivity::class.java)) },
            closeRemoved = { GroupStore.dismissRemoved(this); tick++ },
        ))
    }

    private fun listen(carId: String?, mode: String? = null) {
        startActivity(Intent(this, ListenActivity::class.java).putExtra("from", "app").also { i ->
            carId?.let { i.putExtra("car_id", it) }; mode?.let { i.putExtra("mode", it) }
        })
    }

    // car detail

    @Composable
    private fun Detail(car: Car, t: Int) {
        val park = remember(car.id, t) { ParkStore.latest(this, car.id) }
        // local file, else the family member's upload (photo=true) fetched once and cached; off the main thread
        val photo by produceState<File?>(null, park?.id, park?.photo, t) {
            value = park?.let { p -> withContext(Dispatchers.IO) { LocalData.photo(applicationContext, p) } }
        }
        DetailScreen(car, park, photo, System.currentTimeMillis(), DetailActions(
            back = ::back, edit = { swap(Nav.Edit(car.id)) }, fix = { listen(car.id, "edit") }, speak = { listen(car.id) },
            plate = { go(Nav.Plate(car.id)) }, history = { go(Nav.History(car.id)) },
            photo = { park?.let(::takePhoto) }, took = { park?.let { drive { ExitNotifier.took(this, it) } } }, untook = { drive { ExitNotifier.untook(this, car.id) } }, openPhoto = { photo?.let(::viewPhoto) },
        ), park?.iAmDriver(GroupStore.me(this)?.id) ?: true, park?.iDrive(GroupStore.me(this)?.id) ?: false)
    }

    /** Full-screen look at the pillar photo in whatever viewer the phone has (read grant on the FileProvider uri). */
    private fun viewPhoto(f: File) {
        val uri = FileProvider.getUriForFile(this, "$packageName.files", f)
        val i = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "image/jpeg").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try { startActivity(i) } catch (_: android.content.ActivityNotFoundException) { Toast.makeText(this, "사진을 열 앱이 없어요", Toast.LENGTH_SHORT).show() }
    }

    private fun takePhoto(p: Park) {
        val f = ListenModel(applicationContext, p.carId, null, "app").photoFile(p)
        pendingShot = p to f
        try { camera.launch(FileProvider.getUriForFile(this, "$packageName.files", f)) } catch (_: Exception) { pendingShot = null }
    }

    /** [가져갔어요] and taking it back. */
    private fun drive(change: () -> Unit) {
        change()
        SyncQueue.kick(this)
        WidgetRefresh.request(applicationContext)
        tick++
    }

    // car edit

    @Composable
    private fun Edit(n: Nav.Edit) {
        val cars = remember(n, tick) { CarStore.cars(this) }
        val myCars = cars.filter { it.isMine(GroupStore.me(this)?.id) }
        val d = draft?.takeIf { it.first == n }?.second ?: run {
            val car = cars.firstOrNull { it.id == n.carId }
                ?: Car(newCarId(), CarStore.freshName(this), kr.dot.wherepark.ads.Unlocks.freeLook(myCars.map { it.color }.toSet()).id, null, (cars.maxOfOrNull { it.order } ?: -1) + 1)
            CarDraft(car, AppPrefs.lookOverride(this, car.id)).also { draft = n to it; draftLinkId = car.id }
        }
        val id = draftLinkId!!
        val car = cars.firstOrNull { it.id == id } ?: Car(id, d.name, d.color, null, 0)
        CarEditScreen(d, car, n.carId == null, tick >= 0 && CarLinkStore.address(this, id) != null, notifOn = tick >= 0 && notifOn(), a = EditActions(
            turnOnNotif = ::turnOnNotif,
            share = { g, on -> share(id, g, on) },
            save = { saveEdit(toSpot(n)) },
            back = { leaveEdit(::back) },
            cancel = { leaveEdit(toSpot(n)) },
            spot = { leaveEdit(toSpot(n)) },
            link = { linkBt(id) { tick++ } },
            unlink = { CarLink.unlink(this, id); tick++ },
            delete = { deleteCar(id) },
        ))
    }

    /** v13: 차 편집 saves only on [저장]; [취소] / back asks first when something changed. */
    private var askLeave by mutableStateOf(false)

    private fun editDirty(): Boolean {
        val (n, d) = draft ?: return false
        return top == n && d.changed()
    }

    private var afterLeave: (() -> Unit)? = null

    /** Where [취소]·[저장]·the 자리 tab go: an existing car back to its 자리 tab, a new car out of the screen. */
    private fun toSpot(n: Nav.Edit): () -> Unit = n.carId?.let { id -> { swap(Nav.Detail(id)) } } ?: ::back

    /** Leaving 차 편집 by any way (back, [취소], 자리 tab) asks first when something changed (operator 12-10: (a) ask on tab switch too). */
    private fun leaveEdit(then: () -> Unit) { if (editDirty()) { afterLeave = then; askLeave = true } else dropEdit(then) }

    /** Drop the draft; a Bluetooth link made for a new car that is never saved would linger, so it goes too. */
    private fun dropEdit(then: () -> Unit) {
        val id = draftLinkId
        if (draft?.first?.carId == null && id != null && CarStore.cars(this).none { it.id == id }) CarLink.unlink(this, id)
        draft = null; afterLeave = null; then()
    }

    private fun saveEdit(then: () -> Unit) {
        val (n, d) = draft ?: return
        if (!d.dirty(n.carId == null)) return
        val id = draftLinkId ?: return
        val old = CarStore.cars(this).firstOrNull { it.id == id }
        if (old != null && !old.isMine(GroupStore.me(this)?.id)) AppPrefs.setLookOverride(this, id, d.override)
        else saveDraft(leaving = true)
        Toast.makeText(this, "저장했어요", Toast.LENGTH_SHORT).show()
        draft = null; afterLeave = null; then()
    }

    private fun saveDraft(leaving: Boolean = false) {
        val (n, d) = draft ?: return
        if (top != n) return
        val id = draftLinkId ?: return
        val old = CarStore.cars(this).firstOrNull { it.id == id }
        if (old != null && !old.isMine(GroupStore.me(this)?.id)) return  // someone else's car: only its owner edits it
        if (d.name.isBlank()) { if (old == null && leaving) CarLink.unlink(this, id); return }
        val car = (old ?: Car(id, "", 0, null, (CarStore.cars(this).maxOfOrNull { it.order } ?: -1) + 1))
            .copy(name = d.name.trim(), color = d.color, plate = d.plate.trim().ifEmpty { null })
        if (car == old) return
        if (old == null && CarStore.mine(this).size >= 4) { Toast.makeText(this, "차는 4대까지예요", Toast.LENGTH_SHORT).show(); return }
        if (old == null) { CarStore.addMine(this, car); AdTicket.use(this, AdAsk.CAR) }
        else { synchronized(SyncQueue) { CarStore.upsert(this, car); SyncQueue.add(this, Op.PutCar(car)) }; SyncQueue.kick(this) }
        WidgetRefresh.request(applicationContext)
        publishShortcuts()
    }

    /** 이 차가 보이는 그룹 switch: local car.groups now, `Share` op to the server. */
    private fun share(carId: String, groupId: String, on: Boolean) {
        synchronized(SyncQueue) {
            val c = CarStore.cars(this).firstOrNull { it.id == carId } ?: return
            CarStore.upsert(this, c.copy(groups = if (on) (c.groups + groupId).distinct() else c.groups - groupId))
            SyncQueue.add(this, Op.Share(carId, groupId, on))
        }
        SyncQueue.kick(this)
        WidgetRefresh.request(applicationContext)
        tick++
    }

    private fun deleteCar(id: String) {
        draft = null
        synchronized(SyncQueue) { SyncQueue.add(this, Op.DelCar(id)) }
        CarStore.remove(this, id)
        ParkStore.clearCar(this, id)
        SyncQueue.kick(this)
        WidgetRefresh.request(applicationContext)
        publishShortcuts()
        reset(Nav.Home); go(Nav.Settings)
    }

    private fun notifOn() = getSystemService(android.app.NotificationManager::class.java).areNotificationsEnabled()

    /** Notifications are asked for where they are needed (linking a car, being in a group), not on the first screen. Goes on either way. */
    private fun withNotif(then: () -> Unit) {
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return then()
        afterNotif = then
        notifAsk.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    /** [켜기]: ask again while Android still shows the dialog, else the app's notification settings. */
    private fun turnOnNotif() {
        if (shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)) notifAsk.launch(Manifest.permission.POST_NOTIFICATIONS)
        else startActivity(Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, packageName))
    }

    /** Notifications, then BLUETOOTH_CONNECT, then our list of paired devices by name; the system dialog only confirms the pick. */
    private fun linkBt(carId: String, done: () -> Unit) {
        val run = { btPick = carId to done }
        withNotif { if (CarLink.hasPermission(this)) run() else { afterBt = run; btAsk.launch(Manifest.permission.BLUETOOTH_CONNECT) } }
    }

    /** After joining a group: one ask per car to link its Bluetooth on this phone too. */
    @Composable
    private fun LinkAskDialog() {
        val c = linkAsk ?: return
        val close = { linkAsk = null; LinkAsk.markAsked(applicationContext, c.id) }
        AlertDialog(
            onDismissRequest = { close() }, containerColor = Wp.SF,
            title = { Text(if (c.ownerName.isNullOrBlank()) "${josa(c.name, "을", "를")} 이 폰에도 연결할까요?" else "${c.ownerName}님 차를 이 폰에도 연결할까요?", color = Wp.FG) },
            text = { Text("차 블루투스를 연결해 두면 내릴 때 \"어디에 댔어요?\" 하고 물어봐요.", color = Wp.MU) },
            confirmButton = { TextButton({ close(); linkBt(c.id) { tick++ } }) { Text("연결", color = Wp.FG) } },
            dismissButton = { TextButton({ close() }) { Text("나중에", color = Wp.MU) } },
        )
    }

    @Composable
    private fun BtPicker() {
        val (carId, done) = btPick ?: return
        val list = remember(carId) { CarLink.paired(this) }
        val pick = { address: String? -> btPick = null; CarLink.associate(this, carId, address) { onUi(done) } }
        AlertDialog(
            onDismissRequest = { btPick = null }, containerColor = Wp.SF,
            title = { Text("차 블루투스 고르기", color = Wp.FG) },
            text = {
                androidx.compose.foundation.lazy.LazyColumn(androidx.compose.ui.Modifier.heightIn(max = 360.dp)) {
                    if (list.isEmpty()) item { Text("연결된 기기가 없어요. 블루투스를 켜고 차와 한 번 연결해 주세요.", color = Wp.MU) }
                    items(list.size) { i ->
                        val d = list[i]
                        androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.fillMaxWidth().clickable { pick(d.address) }.padding(vertical = 12.dp)) {
                            Text(d.name, color = Wp.FG, fontSize = 17.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                            if (d.car) Text("차량 오디오", color = Wp.MU, fontSize = 13.sp)
                        }
                    }
                }
            },
            confirmButton = { TextButton({ pick(null) }) { Text("목록에 없어요", color = Wp.MU) } },
            dismissButton = { TextButton({ btPick = null }) { Text("취소", color = Wp.MU) } },
        )
    }

    // settings

    private fun settingsActions() = SettingsActions(
        back = ::back,
        editCar = { if (it == null) addCar() else go(Nav.Edit(it)) },
        testNotice = {
            val cars = CarStore.cars(this)
            val car = cars.firstOrNull { CarLinkStore.address(this, it.id) != null } ?: cars.firstOrNull()
            when {
                !notifOn() -> turnOnNotif()
                car == null -> Toast.makeText(this, "차를 먼저 넣어 주세요", Toast.LENGTH_SHORT).show()
                else -> ExitNotifier.testNotice(this, car.id)
            }
        },
        group = { id -> startActivity(Intent(this, GroupActivity::class.java).putExtra("groupId", id)) },
        addGroup = { startActivity(Intent(this, AddGroupActivity::class.java)) },
        privacy = { runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(AppPrefs.PRIVACY_URL))) } },
        contact = ::contact,
        rate = { Rate.openStore(this) },
        bigText = { bigText = it },
        widget = { id -> startActivity(Intent(this, kr.dot.wherepark.widget.WidgetConfigActivity::class.java).putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID, id)) },
        deleteAll = ::deleteAll,
    )

    /** 내 데이터 지우기: leave every group on the server (deleteMe, best effort), then wipe this phone. */
    private fun deleteAll() {
        val app = applicationContext
        Thread {
            // the server must forget this member first: wiping the phone offline would orphan its server data (T-0203).
            // 401 = the server already forgot it, so the wipe goes ahead.
            if (GroupStore.joined(app)) {
                val r = runCatching { Api.deleteMe(app).getOrThrow() }
                if (r.isFailure && (r.exceptionOrNull() as? ApiException)?.status != 401) {
                    onUi { Toast.makeText(this, "서버에 닿지 않아 지우지 못했어요. 인터넷을 켜고 다시 해 주세요", Toast.LENGTH_LONG).show() }
                    return@Thread
                }
            }
            LocalData.wipe(app)
            app.getSystemService(ShortcutManager::class.java)?.removeAllDynamicShortcuts()
            WidgetRefresh.request(app)
            onUi {
                bigText = false
                carStep = CarStep(newCarId())   // the name and plate typed on the first run go too
                Toast.makeText(this, "모두 지웠어요", Toast.LENGTH_SHORT).show()
                joinLaunched = true  // a used invite code is gone with the prefs; do not reopen the join screen
                reset(Nav.Onb(1))
                route()
            }
        }.start()
    }

    private fun contact() {
        // names repeat ("엄마"): a clue to the group, not proof of who writes, and never an earlier install's number
        val body = GroupStore.auth(this)?.substringBefore('.')?.let { "\n\n지금 이 폰의 기기 번호: $it" }.orEmpty()
        // in the address itself: Gmail drops EXTRA_SUBJECT and EXTRA_TEXT of a mailto (seen 12-31)
        val i = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${AppPrefs.MAIL}?subject=${Uri.encode("어디댔어 ${BuildConfig.VERSION_NAME} 문의")}&body=${Uri.encode(body)}"))
        try { startActivity(i) } catch (_: android.content.ActivityNotFoundException) { copy("mail", AppPrefs.MAIL); Toast.makeText(this, "메일 앱이 없어 주소를 복사했어요. ${AppPrefs.MAIL}", Toast.LENGTH_LONG).show() }
    }

    private fun copy(label: String, text: String) =
        getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(label, text))

    // onboarding

    @Composable
    private fun Onb(step: Int) {
        when (step) {
            1 -> Step1 { pack.check(download = true, anyNetwork = true); go(Nav.Onb(2)) }   // step 1 tells the size, so any network
            2 -> StepCar(carStep, link = { linkBt(carStep.carId) { carStep.linked = CarLinkStore.address(this, carStep.carId) != null } },
                skip = {
                    val app = applicationContext; val id = carStep.carId  // a Bluetooth link made for a car that is never saved would linger
                    if (CarLinkStore.address(app, id) != null) Thread { CarLink.unlink(app, id) }.start()
                    go(Nav.Onb(3))
                }) {
                Onboarding.saveCar(this, Car(carStep.carId, carStep.car.trim().ifEmpty { CarStep.NAME }, carStep.look.id, carStep.plate.trim().ifEmpty { null }, 0))
                go(Nav.Onb(3))
            }
            else -> {
                // the pack arrives while this screen is up: look every 3 s until it is there
                androidx.compose.runtime.LaunchedEffect(practice.pack) {
                    while (practice.pack != Pack.READY && practice.pack != Pack.NO_RECOGNIZER) { pack.check(download = false); kotlinx.coroutines.delay(3_000) }
                }
                StepPractice(practice, speak = { practiceRun.launch(Intent(this, ListenActivity::class.java).putExtra("from", "practice")) },
                    save = ::saveAndStart, next = ::endOnboarding, getPack = { pack.check(download = true, anyNetwork = true) })
            }
        }
    }

    /** [저장하고 시작]: the practised sentence becomes the first record, through the normal save path. */
    private fun saveAndStart() {
        practice.raw?.let { raw -> ListenModel(applicationContext, CarStore.mine(this).firstOrNull()?.id, null, "app").run { result(raw); stop() } }
        endOnboarding()
    }

    private fun endOnboarding() {
        Onboarding.finish(this)
        reset(Nav.Home)
        tick++
    }

    private fun practiceNow(raw: String?): Practice =
        Practice(pack.state, raw, raw?.let { SpotParser.parse(it, CarStore.cars(this).map { c -> c.name }).spot })

    /** Long-press shortcuts: static "말로 남기기" (shortcuts.xml) + one "흰 차 어디?" per car -> its detail. */
    private fun publishShortcuts() {
        val sm = getSystemService(ShortcutManager::class.java) ?: return
        runCatching {
            sm.dynamicShortcuts = CarStore.cars(this).take(maxOf(0, sm.maxShortcutCountPerActivity - 1)).map { c ->
                ShortcutInfo.Builder(this, "car_${c.id}").setShortLabel("${c.name} 어디?")
                    .setIcon(Icon.createWithResource(this, R.drawable.ic_car))
                    .setIntent(Intent(this, MainActivity::class.java).setAction(Intent.ACTION_VIEW).putExtra("car_id", c.id)).build()
            }
        }
    }
}
