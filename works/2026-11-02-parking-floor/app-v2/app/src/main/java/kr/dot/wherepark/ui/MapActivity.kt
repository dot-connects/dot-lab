package kr.dot.wherepark.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.BitmapDrawable
import android.location.Location
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay
import kr.dot.wherepark.BuildConfig
import kr.dot.wherepark.car.GeoProbe
import kr.dot.wherepark.core.Car
import kr.dot.wherepark.core.Geo
import kr.dot.wherepark.core.Look
import kr.dot.wherepark.core.Park
import kr.dot.wherepark.core.ParkRules
import kr.dot.wherepark.core.ParkState
import kr.dot.wherepark.data.CarStore
import kr.dot.wherepark.data.ParkStore
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polygon
import org.osmdroid.views.overlay.mylocation.GpsMyLocationProvider
import org.osmdroid.views.overlay.mylocation.MyLocationNewOverlay
import kotlin.math.roundToInt

/**
 * Where the car was left on a map (1.2.0, design v10/v11): the car's own picture as the pin, the GPS error as an
 * orange circle, my position and the distance to the car while this screen is open, and walking directions handed to
 * KakaoMap or Naver Map. OSM tiles, no key. My location runs only here, in the foreground.
 */
class MapActivity : ComponentActivity() {
    companion object {
        const val CAR = "car_id"
        fun intent(ctx: Context, carId: String): Intent = Intent(ctx, MapActivity::class.java).putExtra(CAR, carId)

        /** "약 80m" / "약 1.2km". */
        fun distanceText(m: Float): String = if (m < 1000) "약 ${(m / 10).roundToInt() * 10}m" else "약 ${"%.1f".format(m / 1000)}km"
    }

    private var granted by mutableStateOf(false)
    private val ask = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted = GeoProbe.granted(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Configuration.getInstance().apply {
            userAgentValue = "${BuildConfig.APPLICATION_ID}/${BuildConfig.VERSION_NAME}"
            osmdroidBasePath = cacheDir.resolve("osm"); osmdroidTileCache = cacheDir.resolve("osm/tiles")
        }
        val carId = intent.getStringExtra(CAR) ?: return finish()
        val car = CarStore.cars(this).firstOrNull { it.id == carId } ?: return finish()
        val park = ParkStore.latest(this, carId)?.takeIf { it.geo != null && it.state == ParkState.PARKED } ?: return finish()
        granted = GeoProbe.granted(this)
        if (!granted && savedInstanceState == null) ask.launch(GeoProbe.PERMS)
        setContent { MapScreen(car, park, park.geo!!, granted, onBack = ::finish, open = ::openRoute) }
    }

    private fun openRoute(kakao: Boolean, g: Geo) {
        val app = if (kakao) "kakaomap://route?ep=${g.lat},${g.lng}&by=FOOT"
            else "nmap://route/walk?dlat=${g.lat}&dlng=${g.lng}&dname=${Uri.encode("내 차")}&appname=${BuildConfig.APPLICATION_ID}"
        val web = if (kakao) "https://map.kakao.com/link/to/${Uri.encode("내 차")},${g.lat},${g.lng}"
            else "https://map.naver.com/p/directions/-/${g.lng},${g.lat},${Uri.encode("내 차")}/-/walk"
        try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(app))) }
        catch (_: ActivityNotFoundException) { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(web))) }
    }
}

@Composable
private fun MapScreen(car: Car, park: Park, g: Geo, granted: Boolean, onBack: () -> Unit, open: (Boolean, Geo) -> Unit) {
    var me by remember { mutableStateOf<Location?>(null) }
    var overlay by remember { mutableStateOf<MyLocationNewOverlay?>(null) }
    LaunchedEffect(overlay, granted) {
        while (true) { me = overlay?.myLocationProvider?.lastKnownLocation; delay(2_000) }
    }
    Box(Modifier.fillMaxSize().background(Wp.BG)) {
        AndroidView(factory = { ctx ->
            MapView(ctx).apply {
                setTileSource(TileSourceFactory.MAPNIK)
                setMultiTouchControls(true)
                zoomController.setVisibility(org.osmdroid.views.CustomZoomButtonsController.Visibility.NEVER)
                val at = GeoPoint(g.lat, g.lng)
                controller.setZoom(18.5); controller.setCenter(at)
                overlays.add(Polygon(this).apply {
                    points = Polygon.pointsAsCircle(at, g.acc.toDouble())
                    fillPaint.color = 0x29FF6A13; outlinePaint.color = 0x99FF6A13.toInt(); outlinePaint.strokeWidth = 4f
                    infoWindow = null
                })
                overlays.add(Marker(this).apply {
                    position = at; setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                    icon = BitmapDrawable(resources, pin(ctx, Look.fromColor(car.color))); infoWindow = null
                })
            }
        }, update = { map ->
            if (granted && overlay == null) overlay = MyLocationNewOverlay(GpsMyLocationProvider(map.context), map).also { it.enableMyLocation(); map.overlays.add(it) }
        }, modifier = Modifier.fillMaxSize(), onRelease = { overlay?.disableMyLocation(); it.onDetach() })
        // my location only while the screen is in front
        val owner = androidx.compose.ui.platform.LocalLifecycleOwner.current
        androidx.compose.runtime.DisposableEffect(owner, overlay) {
            val o = androidx.lifecycle.LifecycleEventObserver { _, e ->
                when (e) {
                    androidx.lifecycle.Lifecycle.Event.ON_RESUME -> overlay?.enableMyLocation()
                    androidx.lifecycle.Lifecycle.Event.ON_PAUSE -> overlay?.disableMyLocation()
                    else -> Unit
                }
            }
            owner.lifecycle.addObserver(o)
            onDispose { owner.lifecycle.removeObserver(o) }
        }
        Text("© OpenStreetMap", Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(6.dp).background(Color(0xBFFFFFFF), RoundedCornerShape(4.dp)).padding(horizontal = 4.dp),
            style = ts(10.sp, color = Color(0xFF555555)))
        Box(Modifier.statusBarsPadding().padding(12.dp).size(44.dp).shadow(2.dp, CircleShape).clip(CircleShape).background(Color.White).clickable(onClick = onBack),
            Alignment.Center) { Ic("back", 22.dp, desc = "뒤로") }
        Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(10.dp).fillMaxWidth().shadow(4.dp, RoundedCornerShape(22.dp))
            .clip(RoundedCornerShape(22.dp)).background(Wp.SF).padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("${car.name} · ${park.byName} · ${ParkRules.whenLabel(park.atMs, System.currentTimeMillis())}", style = ts(13.sp, color = Wp.MU))
            val (a, b) = park.spot.big()
            if (a.isNotEmpty()) SpotLine(a, b, big = false)
            park.spot.memo?.let { Text(it, style = ts(15.sp, FontWeight.Medium)) }
            me?.let { m ->
                val d = FloatArray(1); Location.distanceBetween(m.latitude, m.longitude, g.lat, g.lng, d)
                Text("차까지 ${MapActivity.distanceText(d[0])}", style = ts(17.sp, FontWeight.Bold))
            }
            Text("위치 오차 약 ${g.acc.roundToInt()}m · 주차 칸은 메모와 사진을 봐 주세요", style = ts(12.5.sp, color = Wp.MU))
            Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Btn("카카오맵 길찾기", BtnKind.KAKAO, Modifier.weight(1f), h = 46.dp, size = 14.sp) { open(true, g) }
                Btn("네이버지도", BtnKind.NT, Modifier.weight(1f), h = 46.dp, size = 14.sp) { open(false, g) }
            }
        }
    }
}

/** White rounded tag with the car's picture and a small tail, about 72x60 dp. */
private fun pin(ctx: Context, look: Look): Bitmap {
    val d = ctx.resources.displayMetrics.density
    val w = (72 * d).roundToInt(); val h = (60 * d).roundToInt(); val tail = 8 * d
    val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = Canvas(out)
    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE; setShadowLayer(3 * d, 0f, d, 0x40000000) }
    c.drawRoundRect(RectF(2 * d, 2 * d, w - 2 * d, h - tail), 14 * d, 14 * d, p)
    c.drawPath(android.graphics.Path().apply { moveTo(w / 2f - tail, h - tail - 1); lineTo(w / 2f, h.toFloat() - 1); lineTo(w / 2f + tail, h - tail - 1); close() }, p)
    val id = CarArt.res(ctx, look)
    if (id != 0) ctx.getDrawable(id)?.let { dr -> dr.setBounds((6 * d).toInt(), (6 * d).toInt(), w - (6 * d).toInt(), (h - tail - 4 * d).toInt()); dr.draw(c) }
    return out
}
