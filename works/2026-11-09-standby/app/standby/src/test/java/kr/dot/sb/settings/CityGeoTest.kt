package kr.dot.sb.settings

import kr.dot.sb.model.City
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CityGeoTest {
    private val body = """
        {"results":[
          {"id":2988507,"name":"Paris","latitude":48.85341,"longitude":2.3488,"timezone":"Europe/Paris",
           "country":"France","admin1":"Île-de-France","feature_code":"PPLC"},
          {"id":4717560,"name":"Paris","latitude":33.66094,"longitude":-95.55551,"timezone":"America/Chicago",
           "country":"United States","admin1":"Texas","feature_code":"PPLA2"},
          {"id":1,"name":"Nowhere","latitude":1.0,"longitude":2.0,"country":"X"}
        ],"generationtime_ms":0.5}
    """.trimIndent()

    @Test fun parsesNameCoordinatesZoneAndPlace() {
        val hits = CityGeo.parse(body)
        assertEquals(City("Paris", 48.85341, 2.3488, "Europe/Paris"), hits[0].city)
        assertEquals("Île-de-France, France", hits[0].place)
        assertEquals("Texas, United States", hits[1].place)
        assertEquals(null, hits[2].city.zone)   // no timezone in the result: the world clock falls back to the phone's zone
        assertEquals("X", hits[2].place)
    }

    @Test fun noResultsKeyIsAnEmptyList() {
        assertTrue(CityGeo.parse("""{"generationtime_ms":0.3}""").isEmpty())
    }

    @Test fun urlEncodesTheQueryAndAsksInTheAppLanguage() {
        val u = CityGeo.url("뉴 욕", "ko")
        assertTrue(u, u.startsWith("https://geocoding-api.open-meteo.com/v1/search?name=%EB%89%B4+%EC%9A%95"))
        assertTrue(u, u.contains("&language=ko") && u.contains("&count=8") && u.contains("&format=json"))
    }

    @Test fun builtInSuggestionsFollowTheLanguage() {
        assertEquals("서울", Cities.suggest("ko").first().name)
        assertEquals("Tokyo", Cities.suggest("en").first().name)
        assertTrue(Cities.suggest("en").all { it.zone != null })
    }

    @Test fun offlineSearchMatchesEitherLanguage() {
        assertEquals("서울", Cities.search("서", "ko").first().name)
        assertEquals("Seoul", Cities.search("seo", "en").first().name)
        assertEquals("London", Cities.search("런던", "en").first().name)   // a Korean name still finds the city, shown in English
    }
}
