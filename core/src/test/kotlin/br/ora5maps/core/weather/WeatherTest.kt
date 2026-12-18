package br.ora5maps.core.weather

import br.ora5maps.core.Fixtures
import br.ora5maps.core.api.WeatherSample
import br.ora5maps.core.geo.LatLng
import br.ora5maps.core.route.Segment
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WeatherTest {
    @Test fun headwind() {
        assertEquals(20.0, Weather.headwindKmh(0.0, 20.0, 0.0), 1e-9); assertEquals(-20.0, Weather.headwindKmh(0.0, 20.0, 180.0), 1e-9)
        assertEquals(0.0, Weather.headwindKmh(0.0, 20.0, 90.0), 1e-9)
    }

    @Test fun samplePointsEvery50kmWithTimes() {
        val r = Fixtures.straightRoute(120.0, speedKmh = 100.0)
        val pts = Weather.samplePoints(r, 0L)
        assertEquals(4, pts.size) // km 0, 50, 100 e o fim
        assertEquals(30.0, pts[1].second / 60_000.0, 1.0)
        assertEquals(r.points.last().pos, pts.last().first)
    }

    @Test fun conditionsFromNearestSample() {
        val seg = Segment(0.0, 1.0, 0.0, 0.0, 100.0, LatLng(-23.0, -45.0))
        val near = WeatherSample(LatLng(-23.01, -45.0), 0L, 33.0, 20.0, 0.0, 0.6)
        val far = WeatherSample(LatLng(-20.0, -40.0), 0L, 10.0, 0.0, 0.0, 0.0)
        val c = Weather.conditionsFor(seg, listOf(far, near))
        assertEquals(33.0, c.tempC); assertEquals(20.0, c.headwindKmh, 1e-9); assertTrue(c.raining)
        assertFalse(Weather.conditionsFor(seg, listOf(near.copy(precipMm = 0.4))).raining)
        assertEquals(25.0, Weather.conditionsFor(seg, emptyList()).tempC)
    }
}
