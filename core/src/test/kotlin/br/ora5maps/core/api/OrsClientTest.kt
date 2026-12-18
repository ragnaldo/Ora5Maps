package br.ora5maps.core.api

import br.ora5maps.core.geo.LatLng
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class OrsClientTest {
    private val original = Locale.getDefault()
    private val server = MockWebServer().apply { start() }
    private val ors = OrsClient(testHttp, "chave-ors", server.url("/"))
    private val a = LatLng(-23.55, -46.63)
    private val b = LatLng(-22.9068, -43.1729)

    @AfterTest fun stop() { Locale.setDefault(original); runCatching { server.shutdown() } }

    // api.openrouteservice.org saiu do ar em 24/11/2026 (HTTP 410): tudo passou para api.heigit.org.
    @Test fun usesHeigitHost() = assertEquals("api.heigit.org", OrsClient.DEFAULT_BASE_URL.host)

    @Test fun routeUsesNewDirectionsPath() = runTest {
        server.enqueue(json("ors_route.json"))
        ors.route(a, b)
        assertEquals("/openrouteservice/v2/directions/driving-car/geojson", server.takeRequest().requestUrl!!.encodedPath)
    }

    @Test fun geocodeUsesPelias() = runTest {
        server.enqueue(json("ors_geocode.json"))
        ors.geocode("Queluz")
        assertEquals("/pelias/v1/search", server.takeRequest().requestUrl!!.encodedPath)
    }

    @Test fun ors401IsUnauthorized() = runTest {
        server.enqueue(MockResponse().setResponseCode(401))
        assertEquals("OpenRouteService", assertFailsWith<ApiError.Unauthorized> { ors.route(a, b) }.service)
    }

    @Test fun garbageBodyIsBadResponse() = runTest {
        server.enqueue(MockResponse().setResponseCode(200).setBody("<html>manutenção</html>"))
        assertFailsWith<ApiError.BadResponse> { ors.route(a, b) }
    }

    @Test fun networkFailureIsNetwork() = runTest {
        server.shutdown()
        assertFailsWith<ApiError.Network> { ors.route(a, b) }
    }

    @Test fun orsRouteHasElevationAndSpeeds() = runTest {
        server.enqueue(json("ors_route.json"))
        val r = ors.route(a, b)
        assertEquals(4, r.points.size)
        assertEquals(812.0, r.points[0].eleM, 0.1); assertEquals(90.0, r.points[0].speedKmh, 0.5)
        assertEquals(120.0, r.points[1].speedKmh, 0.5); assertEquals(50.0, r.points[2].speedKmh, 0.5)
        val req = server.takeRequest()
        assertEquals("chave-ors", req.getHeader("Authorization")); assertTrue(req.path!!.endsWith("v2/directions/driving-car/geojson"))
    }

    @Test fun orsBodyUsesDotsUnderPtBr() = runTest {
        Locale.setDefault(Locale("pt", "BR"))
        server.enqueue(json("ors_route.json"))
        ors.route(LatLng(-23.5, -46.6), b)
        val body = server.takeRequest().body.readUtf8()
        assertTrue(body.contains("[-46.6,-23.5]")); assertTrue(body.contains("\"elevation\":true"))
    }

    @Test fun geocodeReadsLabelsAndPositions() = runTest {
        server.enqueue(json("ors_geocode.json"))
        val places = ors.geocode("Rio de Janeiro")
        assertEquals("Rio de Janeiro, RJ, Brasil", places[0].label); assertEquals(-22.9068, places[0].pos.lat, 1e-9)
        val url = server.takeRequest().requestUrl!!
        assertEquals("BR", url.queryParameter("boundary.country")); assertEquals("Rio de Janeiro", url.queryParameter("text"))
    }
}
