package kr.dot.sb.settings

import kr.dot.sb.model.City
import org.json.JSONObject
import java.net.URLEncoder
import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs

/**
 * Built-in cities: the offline list and the suggestions shown before typing. Each has its Korean and English name and
 * its IANA zone (the world clock shows that zone's time). Online search is [CityGeo].
 */
object Cities {
    private class Entry(val ko: String, val en: String, val lat: Double, val lon: Double, val zone: String) {
        fun city(lang: String) = City(if (lang == "ko") ko else en, lat, lon, zone)
        fun matches(q: String) = ko.contains(q) || en.contains(q, ignoreCase = true)
    }

    private const val SEOUL_ZONE = "Asia/Seoul"
    private fun kr(ko: String, en: String, lat: Double, lon: Double) = Entry(ko, en, lat, lon, SEOUL_ZONE)

    private val KOREA = listOf(
        kr("서울", "Seoul", 37.5665, 126.9780), kr("부산", "Busan", 35.1796, 129.0756), kr("대구", "Daegu", 35.8714, 128.6014),
        kr("인천", "Incheon", 37.4563, 126.7052), kr("광주", "Gwangju", 35.1595, 126.8526), kr("대전", "Daejeon", 36.3504, 127.3845),
        kr("울산", "Ulsan", 35.5384, 129.3114), kr("세종", "Sejong", 36.4800, 127.2890), kr("수원", "Suwon", 37.2636, 127.0286),
        kr("성남", "Seongnam", 37.4200, 127.1265), kr("고양", "Goyang", 37.6584, 126.8320), kr("용인", "Yongin", 37.2411, 127.1776),
        kr("창원", "Changwon", 35.2272, 128.6811), kr("청주", "Cheongju", 36.6424, 127.4890), kr("전주", "Jeonju", 35.8242, 127.1480),
        kr("천안", "Cheonan", 36.8151, 127.1139), kr("포항", "Pohang", 36.0190, 129.3435), kr("제주", "Jeju", 33.4996, 126.5312),
        kr("춘천", "Chuncheon", 37.8813, 127.7298), kr("강릉", "Gangneung", 37.7519, 128.8761), kr("원주", "Wonju", 37.3422, 127.9202),
        kr("목포", "Mokpo", 34.8118, 126.3922), kr("여수", "Yeosu", 34.7604, 127.6622), kr("안동", "Andong", 36.5684, 128.7294),
        kr("김해", "Gimhae", 35.2285, 128.8890), kr("평택", "Pyeongtaek", 36.9921, 127.1129), kr("속초", "Sokcho", 38.2070, 128.5918),
        kr("경주", "Gyeongju", 35.8562, 129.2247), kr("군산", "Gunsan", 35.9676, 126.7369),
    )
    private val WORLD = listOf(
        Entry("도쿄", "Tokyo", 35.6762, 139.6503, "Asia/Tokyo"), Entry("베이징", "Beijing", 39.9042, 116.4074, "Asia/Shanghai"),
        Entry("싱가포르", "Singapore", 1.3521, 103.8198, "Asia/Singapore"), Entry("방콕", "Bangkok", 13.7563, 100.5018, "Asia/Bangkok"),
        Entry("두바이", "Dubai", 25.2048, 55.2708, "Asia/Dubai"), Entry("파리", "Paris", 48.8566, 2.3522, "Europe/Paris"),
        Entry("런던", "London", 51.5074, -0.1278, "Europe/London"), Entry("뉴욕", "New York", 40.7128, -74.0060, "America/New_York"),
        Entry("로스앤젤레스", "Los Angeles", 34.0522, -118.2437, "America/Los_Angeles"),
        Entry("호놀룰루", "Honolulu", 21.3069, -157.8583, "Pacific/Honolulu"), Entry("시드니", "Sydney", -33.8688, 151.2093, "Australia/Sydney"),
        // after the ones [suggest] shows; without them [forZone] gives these zones a neighbour's capital
        Entry("타이베이", "Taipei", 25.0330, 121.5654, "Asia/Taipei"), Entry("홍콩", "Hong Kong", 22.3193, 114.1694, "Asia/Hong_Kong"),
        Entry("마닐라", "Manila", 14.5995, 120.9842, "Asia/Manila"), Entry("쿠알라룸푸르", "Kuala Lumpur", 3.1390, 101.6869, "Asia/Kuala_Lumpur"),
        Entry("자카르타", "Jakarta", -6.2088, 106.8456, "Asia/Jakarta"), Entry("뉴델리", "New Delhi", 28.6139, 77.2090, "Asia/Kolkata"),
        Entry("카라치", "Karachi", 24.8607, 67.0011, "Asia/Karachi"), Entry("다카", "Dhaka", 23.8103, 90.4125, "Asia/Dhaka"),
    )
    private val ALL = KOREA + WORLD

    /**
     * The built-in city for a phone in [zone] (a new install's weather city), Korean-named like every default until
     * `NewNames.relocalize`: the zone's own city, else the closest clock within 3 h, the same continent first. null =
     * Seoul's zone or nothing fits: the default Seoul stays.
     * ponytail: the clock is a rough stand-in for distance (Chicago gets New York); more built-in cities make it finer.
     */
    fun forZone(zone: String): City? {
        fun hours(id: String) = runCatching { ZoneId.of(id).rules.getOffset(JANUARY).totalSeconds / 3600.0 }.getOrNull()
        val here = hours(zone) ?: return null
        val all = listOf(KOREA.first()) + WORLD
        val near = all.filter { abs(hours(it.zone)!! - here) <= 3 }
        val e = all.firstOrNull { it.zone == zone }
            ?: near.minWithOrNull(compareBy({ it.zone.substringBefore('/') != zone.substringBefore('/') }, { abs(hours(it.zone)!! - here) }))
        return e?.takeIf { it.zone != SEOUL_ZONE }?.city("ko")
    }

    /** Offsets are compared on one fixed northern-winter day, so the answer does not change with the season. */
    private val JANUARY = Instant.parse("2026-01-15T00:00:00Z")

    /** Before typing. Korean: the same eight as before i18n; other languages lead with the world cities. */
    fun suggest(lang: String, limit: Int = 8): List<City> =
        (if (lang == "ko") KOREA.take(5) + WORLD.take(3) else WORLD + KOREA.take(1)).take(limit).map { it.city(lang) }

    /** Offline match on either name, shown in [lang]. */
    fun search(query: String, lang: String, limit: Int = 8): List<City> {
        val q = query.trim()
        return if (q.isEmpty()) suggest(lang, limit) else ALL.filter { it.matches(q) }.take(limit).map { it.city(lang) }
    }

    /** A built-in city saved under its Korean or English name takes the name in [lang]; any other city stays. */
    fun inLanguage(c: City, lang: String): City =
        ALL.firstOrNull { (it.ko == c.name || it.en == c.name) && it.lat == c.lat && it.lon == c.lon }?.let { e ->
            val name = if (lang == "ko") e.ko else e.en
            if (name == c.name) c else c.copy(name = name)
        } ?: c

    /** A saved city from before zones were stored (same name, same place): its zone, else null. */
    fun zoneOf(c: City): String? = c.zone ?: ALL.firstOrNull { (it.ko == c.name || it.en == c.name) && it.lat == c.lat && it.lon == c.lon }?.zone
}

/** One online search result: the city to save and the region/country line shown under its name. */
data class CityHit(val city: City, val place: String)

/** Open-Meteo geocoding (same provider as the weather). Only the typed name and the app language are sent. */
object CityGeo {
    fun url(query: String, lang: String): String =
        "https://geocoding-api.open-meteo.com/v1/search?name=" + URLEncoder.encode(query.trim(), "UTF-8") +
            "&count=8&language=$lang&format=json"

    fun parse(body: String): List<CityHit> {
        val arr = JSONObject(body).optJSONArray("results") ?: return emptyList()
        return (0 until arr.length()).map { i ->
            val r = arr.getJSONObject(i)
            val zone = r.optString("timezone").takeIf { it.isNotEmpty() }
            val place = listOf(r.optString("admin1"), r.optString("country")).filter { it.isNotEmpty() }.joinToString(", ")
            CityHit(City(r.getString("name"), r.getDouble("latitude"), r.getDouble("longitude"), zone), place)
        }
    }
}
