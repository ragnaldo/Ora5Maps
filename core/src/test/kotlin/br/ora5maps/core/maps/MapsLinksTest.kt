package br.ora5maps.core.maps

import br.ora5maps.core.geo.LatLng
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MapsLinksTest {
    private val original = Locale.getDefault()
    private val o = LatLng(-23.5505, -46.6333)
    private val d = LatLng(-22.9068, -43.1729)
    private val p1 = LatLng(-23.2, -45.9)
    private val p2 = LatLng(-22.53, -44.77)
    private val p3 = LatLng(-22.7, -44.3)
    private val p4 = LatLng(-22.8, -43.9)
    private fun fmt(p: LatLng) = String.format(Locale.US, "%.6f,%.6f", p.lat, p.lon)

    @AfterTest fun restore() = Locale.setDefault(original)

    @Test fun linksUseDotsAndLimitWaypoints() {
        Locale.setDefault(Locale("pt", "BR"))
        assertEquals("geo:0,0?q=-22.906800,-43.172900(Rio)", MapsLinks.geoUri(LatLng(-22.9068, -43.1729), "Rio"))
        assertTrue(MapsLinks.fullRoute(o, d, listOf(p1, p2)).contains("waypoints=${fmt(p1)}%7C${fmt(p2)}"))
        assertFalse(MapsLinks.fullRoute(o, d, listOf(p1, p2, p3, p4)).contains("waypoints"))
    }

    @Test fun tooManyStopsLinksFirstLegOnly() {
        val url = MapsLinks.fullRoute(o, d, listOf(p1, p2, p3, p4))
        assertTrue(url.contains("destination=${fmt(p1)}")); assertTrue(url.contains("origin=${fmt(o)}")); assertTrue(url.contains("travelmode=driving"))
    }

    @Test fun navigationUri() = assertEquals("google.navigation:q=-22.906800,-43.172900", MapsLinks.navigationUri(d))

    @Test fun labelParenthesesRemoved() = assertEquals("geo:0,0?q=-22.906800,-43.172900(Posto A Rede B)", MapsLinks.geoUri(d, "Posto A (Rede B)"))
}
