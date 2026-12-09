package kr.dot.sb

import kr.dot.sb.ui.theme.Themes
import kr.dot.sb.ui.theme.ThemeBackground
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import kr.dot.sb.model.Theme
import kr.dot.sb.ui.theme.ProvideTheme
import kr.dot.sb.ui.state.AgendaItem
import kr.dot.sb.ui.state.DayTemp
import kr.dot.sb.ui.state.HourTemp
import kr.dot.sb.ui.state.MediaInfo
import kr.dot.sb.ui.state.MediaKind
import kr.dot.sb.ui.state.NotifItem
import kr.dot.sb.ui.state.Photo
import kr.dot.sb.ui.state.StandbyState
import kr.dot.sb.ui.state.TimerState
import kr.dot.sb.ui.state.UsageInfo
import kr.dot.sb.ui.state.UsageSession
import kr.dot.sb.ui.state.UsageWindow
import kr.dot.sb.ui.state.WeatherCondition
import kr.dot.sb.ui.state.WeatherInfo
import org.robolectric.RuntimeEnvironment
import java.time.LocalDateTime

/**
 * Screenshot harness shared by all render tests. Each device is a Robolectric qualifier string; shots land in
 * standby/build/shots/<theme>/<group>/<name>-<device>.png (run with -Proborazzi.test.record=true).
 * Tests must use @GraphicsMode(NATIVE) and @Config(sdk = [34]).
 */
enum class Device(private val q: String, val label: String, val extra: Boolean = false) {
    FOLD_COVER_L("ko-rKR-w751dp-h475dp-land-xhdpi", "fold-cover-land"),
    FOLD_COVER_P("ko-rKR-w475dp-h751dp-port-xhdpi", "fold-cover-port"),
    FOLD_INNER("ko-rKR-w932dp-h704dp-land-xhdpi", "fold-inner"),
    BAR_L("ko-rKR-w780dp-h360dp-land-xxhdpi", "bar-land"),
    BAR_P("ko-rKR-w360dp-h780dp-port-xxhdpi", "bar-port"),
    FLIP("ko-rKR-w400dp-h362dp-land-xhdpi", "flip-cover"),
    // plan-r13 C6: overlay and panel checks only ([extra]: not in the page/board matrices, see [MAIN])
    FOLD_INNER_P("ko-rKR-w673dp-h841dp-port-xhdpi", "fold-inner-port", true),
    COVER_NARROW("ko-rKR-w360dp-h800dp-port-xxhdpi", "cover-narrow", true),
    FLIP_SMALL("ko-rKR-w300dp-h300dp-land-xhdpi", "flip-small", true);

    /** Robolectric qualifiers; English under `-Pshot.locale=en` (see [loc]). */
    val qualifiers: String get() = loc(q)

    companion object {
        /** The six devices every page and board matrix runs on. */
        val MAIN: List<Device> = entries.filter { !it.extra }
    }
}

/**
 * Themes every render matrix runs under (one PNG tree per theme: build/shots/<theme>/<group>/…): every theme, or the
 * comma list in `-Pshot.themes=IPHONE,DAYPAPER` while iterating (r9: ten themes × six devices is slow).
 */
val THEMES: List<Theme> = System.getProperty("shot.themes").orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }
    .mapNotNull { n -> Theme.entries.firstOrNull { it.name.equals(n, ignoreCase = true) } }
    .ifEmpty { Theme.entries.toList() }

/** `-Pshot.group=board,screens` captures only those groups; the rest of a matrix still runs (cheap) but writes nothing. */
private val GROUPS: Set<String> = System.getProperty("shot.group").orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
fun groupOn(group: String): Boolean = GROUPS.isEmpty() || group in GROUPS

/**
 * `-Pshot.locale=en` (T-0191, English store listing): every shot renders on an en-rUS phone with English fixture text
 * into build/shots-en/. Korean (the default) is unchanged.
 */
val EN: Boolean = System.getProperty("shot.locale") == "en"
val SHOTS_DIR: String = if (EN) "build/shots-en" else "build/shots"

/** [q] for the current shot language; English also moves the default locale, as a per-app language does on a phone. */
fun loc(q: String): String {
    if (!EN) return q
    java.util.Locale.setDefault(java.util.Locale.US)
    return q.replaceFirst("ko-rKR", "en-rUS")
}

/** Fixture text: Korean, or English under [EN]. */
private fun t(ko: String, en: String): String = if (EN) en else ko

fun shotPath(theme: Theme, group: String, name: String, device: Device? = null): String =
    "$SHOTS_DIR/${theme.name.lowercase()}/$group/$name${device?.let { "-" + it.label } ?: ""}.png"

/** Render [content] under [theme] (ambient for ClockFace; BoardView/StandbyRoot also take it from their AppConfig). */
fun ComposeContentTestRule.shot(
    group: String, name: String, device: Device, theme: Theme = Theme.IPHONE, night: Float = 0f,
    /** Runs after the first frame, before the capture (a tap that reveals an overlay). */
    act: (ComposeContentTestRule.() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    if (!groupOn(group)) return
    RuntimeEnvironment.setQualifiers(device.qualifiers)
    setContent { ProvideTheme(theme) { Box(Modifier.fillMaxSize()) { ThemeBackground(Themes.of(theme), night); content() } } }
    waitForIdle()
    act?.invoke(this)
    onRoot().captureRoboImage(shotPath(theme, group, name, device))
}

/** Deterministic sample data: 21:24 on 2026-11-09 (Mon), with every feed filled. (Not 9:41: that reads as Apple's.) */
object Fixtures {
    val now: LocalDateTime = LocalDateTime.of(2026, 11, 9, 21, 24)

    /** 앱 바로가기 (r14 C1): Robolectric has no launcher apps, so cards and the picker get generic drawn icons (no brand marks). */
    private val APP_ICONS = listOf(
        t("메모", "Notes") to "memo", t("캘린더", "Calendar") to "calendar", t("카메라", "Camera") to "camera", t("시계", "Clock") to "clock", t("음악", "Music") to "music",
        t("메시지", "Messages") to "message", t("지도", "Maps") to "maps", t("설정", "Settings") to "settings", t("갤러리", "Gallery") to "photos", t("날씨", "Weather") to "weather",
    )

    fun apps(): List<kr.dot.sb.ui.cards.AppEntry> = APP_ICONS.mapIndexed { i, (label, icon) ->
        // plan-r15 E6: two apps in three have a monochrome layer (테마 색); app.2, 5, 8 keep their colours
        kr.dot.sb.ui.cards.AppEntry("app.$i", label, image("icon_$icon.png"), if (i % 3 != 2) monoGlyph(i) else null)
    }

    /** A stand-in monochrome layer: a ring with [i]+1 dots (generic, no brand marks). */
    private fun monoGlyph(i: Int): ImageBitmap {
        val px = 144
        val b = android.graphics.Bitmap.createBitmap(px, px, android.graphics.Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(b)
        val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE; style = android.graphics.Paint.Style.STROKE; strokeWidth = 12f }
        c.drawCircle(px / 2f, px / 2f, px * 0.32f, p)
        p.style = android.graphics.Paint.Style.FILL
        val n = i % 3 + 1
        repeat(n) { k -> c.drawCircle(px / 2f + (k - (n - 1) / 2f) * 26f, px / 2f, 9f, p) }
        return b.asImageBitmap()
    }
    val appLookup: (android.content.Context, String) -> kr.dot.sb.ui.cards.AppEntry? = { _, pkg -> apps().firstOrNull { it.pkg == pkg } }

    /** r10 dropped the default D-day: shots keep drawing the D-day card with the old ("수능", 2026-11-19) entry. */
    val ddays = listOf(kr.dot.sb.model.DDay(t("수능", "Finals"), java.time.LocalDate.of(2026, 11, 19)))

    fun gradient(w: Int, h: Int, top: Int, bottom: Int, ridge: Int): ImageBitmap {
        val bmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(bmp)
        val p = android.graphics.Paint()
        p.shader = android.graphics.LinearGradient(0f, 0f, 0f, h.toFloat(), top, bottom, android.graphics.Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
        p.shader = null; p.color = ridge
        val path = android.graphics.Path().apply {
            moveTo(0f, h.toFloat())
            for (x in 0..w step 8) lineTo(x.toFloat(), h * 0.68f - h * 0.09f * kotlin.math.sin(x / w.toFloat() * 7f))
            lineTo(w.toFloat(), h.toFloat()); close()
        }
        c.drawPath(path, p)
        return bmp.asImageBitmap()
    }

    /** Real photos (Unsplash License, credits in test/resources/fixtures/NOTICE.md) so shots and the reel look lived-in. */
    private fun image(name: String): ImageBitmap =
        Fixtures::class.java.classLoader!!.getResourceAsStream("fixtures/$name")!!.use { android.graphics.BitmapFactory.decodeStream(it) }.asImageBitmap()

    val art: ImageBitmap by lazy { image("art.jpg") }
    val photo: ImageBitmap by lazy { image("photo.jpg") }
    val memoryPhoto: ImageBitmap by lazy { image("memory.jpg") }
    val cafe: ImageBitmap by lazy { image("cafe.jpg") }

    fun full(night: Float = 0f): StandbyState = StandbyState(
        now = now,
        night = night,
        media = MediaInfo("YouTube Music", "com.google.android.apps.youtube.music", MediaKind.MUSIC, t("새벽 드라이브", "Night Drive"), t("루멘 애비뉴", "Lumen Avenue"), art, true, 72_000, 186_000),
        // mockup "사용량" v3: left 80 / 51 / 100 / 91 %, pace .55 / .62; sessions busy · wait · idle · off
        usage = UsageInfo(
            UsageWindow(20, 1794230400, 0.55), UsageWindow(49, 1794308400, 0.62), UsageWindow(0, 1794192419), UsageWindow(9, 1794574925, 0.62), 1794228000,
            sessions = listOf(
                UsageSession("dev", "busy", 62, nowSec + 420), UsageSession("dev2", "wait", 35, nowSec + 120),
                UsageSession("sync", "idle", 18, null), UsageSession("lab", "off", null, null),
            ),
            bots = listOf("content" to "busy", "trading" to "idle"),
        ),
        weather = WeatherInfo(
            t("서울", "Seoul"), 7, WeatherCondition.CLOUDY, 11, 2,
            listOf(HourTemp(22, 6, WeatherCondition.CLOUDY), HourTemp(23, 5, WeatherCondition.CLOUDY), HourTemp(0, 5, WeatherCondition.NIGHT_CLEAR), HourTemp(1, 4, WeatherCondition.NIGHT_CLEAR), HourTemp(2, 4, WeatherCondition.FOG)),
            1794228000,
            days = listOf(
                DayTemp(now.toLocalDate().plusDays(1), 9, 0, WeatherCondition.CLEAR), DayTemp(now.toLocalDate().plusDays(2), 8, 3, WeatherCondition.RAIN),
                DayTemp(now.toLocalDate().plusDays(3), 6, -1, WeatherCondition.CLOUDY), DayTemp(now.toLocalDate().plusDays(4), 5, -3, WeatherCondition.CLEAR),
                DayTemp(now.toLocalDate().plusDays(5), 7, 1, WeatherCondition.PARTLY),
            ),
            sunrise = java.time.LocalTime.of(7, 5), sunset = java.time.LocalTime.of(17, 25),
        ),
        agenda = listOf(
            AgendaItem("09:30", t("팀 회의", "Team meeting"), 0xFF0A84FF), AgendaItem("13:00", t("병원 예약", "Doctor"), 0xFFFF9F0A), AgendaItem("17:00", t("엄마 생신 선물 사기", "Buy Mom's gift"), 0xFFBF5AF2),
            AgendaItem("19:00", t("헬스", "Gym"), 0xFF30D158), AgendaItem("22:30", t("독서 모임", "Book club"), 0xFFFF375F),
        ),
        upcoming = listOf(
            AgendaItem(t("종일", "All day"), t("IRP", "Pay rent"), 0xFF30D158, now.toLocalDate()), AgendaItem("09:30", t("팀 회의", "Team meeting"), 0xFF0A84FF, now.toLocalDate(), done = true),
            AgendaItem("22:30", t("독서 모임", "Book club"), 0xFFFF375F, now.toLocalDate()), AgendaItem("13:00", t("병원 예약", "Doctor"), 0xFFFF9C56, now.toLocalDate().plusDays(2)),
            AgendaItem(t("종일", "All day"), t("김장", "Camping trip"), 0xFF6FDC86, now.toLocalDate().plusDays(5)), AgendaItem(t("종일", "All day"), t("수능", "Finals"), 0xFFFF9F0A, now.toLocalDate().plusDays(10)),
            AgendaItem("18:00", t("엄마 생신", "Mom's birthday"), 0xFFBF5AF2, now.toLocalDate().plusDays(12)),
        ),
        nextAlarm = LocalDateTime.of(2026, 11, 10, 6, 30),
        timers = mapOf("desk-1" to TimerState(leftSec = 18 * 60 + 24, running = true)),
        photos = listOf(Photo(photo, t("올림픽공원", "Olympic Park"), t("2025년 10월 18일", "Oct 18, 2025"))),
        memory = Photo(memoryPhoto, t("광안리", "Gwangalli Beach"), t("2023년 11월 9일", "Nov 9, 2023"), yearsAgo = 3),
        notifications = notifs(),
        battery = kr.dot.sb.settings.Sample.sampleBattery(now),
        phone = kr.dot.sb.ui.state.PhoneControls(kr.dot.sb.ui.state.Ringer.VIBRATE, 0.55f, dnd = false, dndAccess = false, network = t("와이파이", "Wi-Fi")),
    )

    private val nowSec: Long get() = now.atZone(java.time.ZoneId.systemDefault()).toEpochSecond()

    private fun minutesAgo(m: Long) = now.atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli() - m * 60_000

    /** Mockup r6 shade, newest first; icons null = the letter plates (B: rings). */
    fun notifs(): List<NotifItem> = listOf(
        NotifItem("k1", t("카카오톡", "Chat"), "com.kakao.talk", t("엄마", "Mom"), t("저녁 먹었어? 내일 김장하러 올 수 있으면 연락 줘", "Had dinner? Call me if you can come over tomorrow"), minutesAgo(0), plateColor = 0xFFF5D000),
        NotifItem("k2", t("쿠팡", "Shop"), "com.coupang.mobile", t("배송 완료", "Delivered"), t("주문하신 상품이 문 앞에 도착했습니다", "Your package is at the door"), minutesAgo(12), plateColor = 0xFFE1393B),
        NotifItem("k3", t("캘린더", "Calendar"), "com.samsung.android.calendar", t("팀 회의", "Team meeting"), t("10:30 · 3층 회의실", "10:30 · Room 3"), minutesAgo(20), plateColor = 0xFF3478F6),
        NotifItem("k4", t("메시지", "Messages"), "com.samsung.android.messaging", t("민지", "Sam"), t("내일 몇 시에 만나?", "What time tomorrow?"), minutesAgo(60), plateColor = 0xFF34C759),
        NotifItem("k5", t("토스", "Bank"), "viva.republica.toss", t("입금 알림", "Deposit"), t("급여가 입금되었어요", "Your salary is in"), minutesAgo(120), plateColor = 0xFF1B64DA),
    )

    /** Twelve conversations, 엄마 three times (merged) and 회사 동기방 fourteen: fills every tier and overflows into "+N". */
    fun manyNotifs(): List<NotifItem> {
        val l = notifs()
        val more = listOf(
            NotifItem("m1", "카카오톡", "com.kakao.talk", "회사 동기방", "금요일 저녁 7시 강남역 고깃집 예약했어요. 못 오시는 분 말해주세요", minutesAgo(130), plateColor = 0xFFF5D000),
            NotifItem("m2", "당근", "com.towneers.www", "채팅 1개", "자전거 아직 판매 중인가요?", minutesAgo(180), plateColor = 0xFFFF7E36),
            NotifItem("m3", "Gmail", "com.google.android.gm", "네이버페이", "11월 카드 명세서가 도착했습니다", minutesAgo(1500), plateColor = 0xFFEA4335),
            NotifItem("m4", "인스타그램", "com.instagram.android", "jiwoo_k", "회원님의 사진을 좋아합니다", minutesAgo(1520), plateColor = 0xFFD6249F),
            NotifItem("m5", "배민", "com.sampleapp", "주문 접수", "가게에서 주문을 확인했어요", minutesAgo(1540), plateColor = 0xFF2AC1BC),
            NotifItem("m6", "YouTube", "com.google.android.youtube", "캐스터안TV", "새 동영상: 트리스탄 벡 심층 분석", minutesAgo(1560), plateColor = 0xFFFF0033),
            NotifItem("m7", "네이버", "com.nhn.android.search", "날씨", "내일 아침 영하 3도, 빙판길 주의", minutesAgo(1580), plateColor = 0xFF03C75A),
        )
        val mom = (1..2).map { i -> l[0].copy(key = "k1-$i", text = "배추는 아침에 절여놨어", postedAtEpochMs = l[0].postedAtEpochMs - i * 60_000) }
        val room = (1..13).map { i -> more[0].copy(key = "m1-$i", postedAtEpochMs = more[0].postedAtEpochMs - i * 60_000) }
        return l + more + mom + room
    }

    /** The phone hides KakaoTalk's content on the lock screen: the listener hands over the app name only. */
    fun hiddenNotifs(): List<NotifItem> = notifs().let { l -> listOf(l[0].copy(title = "카카오톡", text = "", hidden = true)) + l.drop(1) }
}
