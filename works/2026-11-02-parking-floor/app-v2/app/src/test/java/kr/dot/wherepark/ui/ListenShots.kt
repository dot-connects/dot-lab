package kr.dot.wherepark.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import kr.dot.wherepark.Device
import kr.dot.wherepark.core.Floor
import kr.dot.wherepark.core.Park
import kr.dot.wherepark.core.ParkState
import kr.dot.wherepark.core.Spot
import kr.dot.wherepark.data.CarStore
import kr.dot.wherepark.data.FakeNet
import kr.dot.wherepark.data.Kit
import kr.dot.wherepark.shot
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The listen sheet's states at the mockup phone size -> app-v2/shots/listen/ (mockups/v3/final section 4). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class ListenShots {
    @get:Rule val rule = createComposeRule()
    private val ctx get() = Kit.ctx()

    @Before fun setUp() {
        Kit.reset(FakeNet(), mutableListOf())
        CarStore.upsert(ctx, Kit.car("w", 0).copy(name = "흰 차", color = look("sedan", "white")))
        CarStore.upsert(ctx, Kit.car("g", 1).copy(name = "회색 차", color = look("suv", "grey")))
    }

    private fun look(shape: String, paint: String) = kr.dot.wherepark.core.Look.SHAPES.indexOf(shape).let { kr.dot.wherepark.core.Look(it, kr.dot.wherepark.core.Look.PAINTS_OF[it].indexOf(paint)).id }

    /** For the store: the same sheet over the home screen it opens from. */
    private fun overHome(name: String, m: ListenModel) {
        val now = 1_798_436_160_000L
        listOf(Kit.park("w", now - 7_440_000).copy(byName = "아빠"), Kit.park("g", now - 70_000_000, floor = 4).copy(byName = "엄마", spot = Spot(Floor.Under(4), "A", 12, null, null)))
            .forEach { kr.dot.wherepark.data.ParkStore.setFromServer(ctx, it.carId, it) }
        kr.dot.wherepark.data.CarLinkStore.set(ctx, "w", "AA:BB")
        val d = HomeData.load(ctx, now, micReady = true).copy(soloGroup = null)
        rule.shot("listen", name, Device.MOCK_PHONE) {
            ListenSheet(m, SheetActions()) { Box(Modifier.fillMaxSize().background(Color(0xFFE9E7E3))) { HomeScreen(d, AppActions()) } }
        }
    }
    @Test fun storeListening() = overHome("store-listening", model().apply { state = Sheet.Listening("엘리베이터 옆", rms = 10f, heard = "지하 2층 C 37") })
    @Test fun storeSaved() = overHome("store-saved", model().apply { state = Sheet.Saved(Park(1, "w", b2c37, 1, "m1", "나", null, false, ParkState.PARKED), ListenModel.SENT) })

    private fun model(from: String = "widget") = ListenModel(ctx, "w", null, from)

    private fun render(name: String, m: ListenModel) = rule.shot("listen", name, Device.MOCK_PHONE) {
        ListenSheet(m, SheetActions()) { Box(Modifier.fillMaxSize().background(Color(0xFFE9E7E3))) }
    }

    private val b2c37 = Spot(Floor.Under(2), "C", 37, null, "지하 2층 C구역 37번 엘리베이터 옆")

    /** Mockup option C moment: "H1 B타워 3층 계단 옆에" said, still listening. */
    @Test fun listening() = render("1-listening", model().apply { state = Sheet.Listening("계단 옆에", rms = 10f, heard = "H1 B타워 3층") })

    @Test fun listeningEmpty() = render("1b-listening-empty", model().apply { state = Sheet.Listening() })

    @Test fun saved() = render("2-saved", model().apply {
        state = Sheet.Saved(Park(1, "w", b2c37, 1, "m1", "나", null, false, ParkState.PARKED), ListenModel.SENT)
    })

    /** Spoken through the real path: listen, 정지, saved with the gentle "지하예요?" row. */
    @Test fun savedAsk() = render("2b-saved-ask", model().apply { result("h1 b타워 3층 계단 옆에 있어"); stop() })

    @Test fun savedAskZone() = render("2c-saved-ask-zone", model().apply { result("지하 2층 이 구역 이 번"); stop() })

    @Test fun savedAskFloors() = render("2d-saved-ask-floors", model().apply { result("1층이랑 2층 사이 계단"); stop() })

    @Test fun savedSentenceOnly() = render("2e-saved-sentence", model().apply { result("엘베 내려서 바로 앞"); stop() })

    /** r61 W5 at 200 % font: three buttons wrap, the timer goes, nothing is cut. */
    private fun big(name: String, m: ListenModel) = rule.shot("listen", name, Device.MOCK_PHONE) {
        val d = androidx.compose.ui.platform.LocalDensity.current
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d.density, 2f)) {
            ListenSheet(m, SheetActions()) { Box(Modifier.fillMaxSize().background(Color(0xFFE9E7E3))) }
        }
    }
    @Test fun listeningFont200() = big("1-listening-font200", model().apply { state = Sheet.Listening("엘리베이터", rms = 10f, heard = "지하 2층 C 37") })
    @Test fun savedFont200() = big("2-saved-font200", model().apply { state = Sheet.Saved(Park(1, "w", b2c37, 1, "m1", "나", null, false, ParkState.PARKED), ListenModel.SENT) })
    @Test fun memoFont200() = big("2e-saved-sentence-font200", model().apply { result("엘리베이터 옆에 댔어"); stop() })

    @Test fun manual() = render("3-manual", model().apply {
        state = Sheet.Manual(ManualWhy.FAILED, b2c37.copy(memo = null), listOf(Floor.Under(2), Floor.Under(3)))
    })

    @Test fun practice() = render("5-practice", model("practice").apply { result("지하 2층 C 37"); stop() })

    @Test fun noPack() = render("6-nopack", model().apply { packMissing() })

    @Test fun askMic() = render("7-askmic", model().apply { micDenied(0) })
}
