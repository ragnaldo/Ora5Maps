package br.ora5maps.core.api

import br.ora5maps.core.station.ConnectorType
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OcmClientTest {
    private val server = MockWebServer().apply { start() }
    private val client = OcmClient(testHttp, "chave-ocm", server.url("/v3/"))

    @AfterTest fun stop() = server.shutdown()

    @Test fun ocmParsesConnectorsAndPrice() = runTest {
        server.enqueue(json("ocm_br.json"))
        val s = client.stationsBrazil().first()
        assertEquals("ocm-1001", s.id); assertEquals(ConnectorType.CCS2, s.connectors[0].type); assertTrue(s.connectors[0].dc)
        assertEquals(2.10, s.pricePerKwh!!, 1e-9)
        val req = server.takeRequest()
        assertEquals("chave-ocm", req.getHeader("X-API-Key"))
        assertEquals("BR", req.requestUrl!!.queryParameter("countrycode"))
    }

    @Test fun ocmMapsFieldsAndUnknowns() = runTest {
        server.enqueue(json("ocm_br.json"))
        val (a, b) = client.stationsBrazil()
        assertEquals("Eletroposto Queluz", a.name); assertEquals("Rede A", a.operator); assertEquals(true, a.operational)
        assertEquals(ConnectorType.TYPE2, a.connectors[1].type); assertFalse(a.connectors[1].dc); assertEquals(22.0, a.connectors[1].kw)
        assertTrue(a.address.contains("Queluz")); assertTrue(a.lastVerifiedEpochMs!! > 0)
        assertEquals(ConnectorType.OTHER, b.connectors[0].type); assertNull(b.connectors[0].kw)
        assertEquals(ConnectorType.GBT, b.connectors[1].type); assertEquals(false, b.operational); assertNull(b.pricePerKwh)
    }

    @Test fun dcInferredWhenCurrentTypeMissing() = runTest {
        server.enqueue(json("ocm_no_current.json"))
        val c = client.stationsBrazil().single().connectors
        assertTrue(c[0].dc, "CCS2 sem CurrentTypeID é DC")
        assertFalse(c[1].dc, "Tipo 2 nível 2 é AC")
        assertTrue(c[2].dc, "nível 3 é DC")
    }

    @Test fun garbageBodyIsBadResponse() = runTest {
        server.enqueue(MockResponse().setResponseCode(200).setBody("<html>manutenção</html>"))
        assertFailsWith<ApiError.BadResponse> { client.stationsBrazil() }
    }

    @Test fun ocm403IsUnauthorized() = runTest {
        server.enqueue(MockResponse().setResponseCode(403))
        assertFailsWith<ApiError.Unauthorized> { client.stationsBrazil() }
    }

    @Test fun ocm500IsHttp() = runTest {
        server.enqueue(MockResponse().setResponseCode(500))
        assertEquals(500, assertFailsWith<ApiError.Http> { client.stationsBrazil() }.code)
    }
}
