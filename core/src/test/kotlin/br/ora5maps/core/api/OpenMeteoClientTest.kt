package br.ora5maps.core.api

import br.ora5maps.core.geo.LatLng
import okhttp3.mockwebserver.MockResponse
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockWebServer
import java.util.Locale
import kotlin.test.assertFailsWith
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class OpenMeteoClientTest {
    private val original = Locale.getDefault()
    private val server = MockWebServer().apply { start() }
    private val meteo = OpenMeteoClient(testHttp, server.url("/"))
    private val pos = LatLng(-23.0, -45.0)
    private val T_10H00 = 1_797_588_000_000L
    private val T_10H20 = T_10H00 + 20 * 60_000L

    @AfterTest fun stop() { Locale.setDefault(original); server.shutdown() }

    @Test fun wrongShapeIsBadResponse() = runTest {
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"hourly": "x"}"""))
        assertFailsWith<ApiError.BadResponse> { meteo.forecast(listOf(pos to T_10H20)) }
    }

    @Test fun meteoPicksNearestHour() = runTest {
        server.enqueue(json("open_meteo.json"))
        val w = meteo.forecast(listOf(pos to T_10H20)).single()
        assertEquals(31.0, w.tempC, 1e-9); assertEquals(0.7, w.precipMm, 1e-9); assertEquals(180.0, w.windFromDeg, 1e-9)
        assertEquals(T_10H00, w.epochMs)
    }

    @Test fun multiplePointsInOneCallWithDots() = runTest {
        Locale.setDefault(Locale("pt", "BR"))
        server.enqueue(json("open_meteo_multi.json"))
        val w = meteo.forecast(listOf(pos to T_10H00, LatLng(-22.0, -44.5) to T_10H00))
        assertEquals(listOf(21.0, 26.0), w.map { it.tempC })
        val url = server.takeRequest().requestUrl!!
        assertEquals("-23.0000,-22.0000", url.queryParameter("latitude")); assertEquals("-45.0000,-44.5000", url.queryParameter("longitude"))
    }
}
