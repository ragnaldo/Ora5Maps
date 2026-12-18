package br.ora5maps.core.route

import br.ora5maps.core.Fixtures
import br.ora5maps.core.geo.Geo
import br.ora5maps.core.geo.LatLng
import br.ora5maps.core.offset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RouteTest {
    @Test fun spToRioStraightLine() = assertEquals(360.7, Geo.distanceKm(LatLng(-23.5505, -46.6333), LatLng(-22.9068, -43.1729)), 1.0)
    @Test fun bearingNorthIsZero() = assertEquals(0.0, Geo.bearingDeg(LatLng(0.0, 0.0), LatLng(1.0, 0.0)), 0.01)
    @Test fun bearingEastIs90() = assertEquals(90.0, Geo.bearingDeg(LatLng(0.0, 0.0), LatLng(0.0, 1.0)), 0.01)

    @Test fun segmentsCoverRoute() {
        val s = Fixtures.straightRoute(100.0).segments()
        assertEquals(100.0, s.sumOf { it.lengthKm }, 0.2); assertTrue(s.all { it.lengthKm in 0.4..1.6 })
    }

    @Test fun climbIsSigned() {
        val r = Fixtures.straightRoute(10.0, eleAtKm = { it * 10 }) // sobe 10 m/km
        assertTrue(r.segments().all { it.climbM > 0 }); assertEquals(100.0, r.segments().sumOf { it.climbM }, 1.0)
    }

    @Test fun segmentSpeedIsDistanceWeighted() {
        val r = Route(Fixtures.straightRoute(1.0, stepKm = 0.25).points.mapIndexed { i, p -> p.copy(speedKmh = if (i < 3) 60.0 else 120.0) })
        assertEquals(75.0, r.segments().single().speedKmh, 0.5)
    }

    @Test fun projectPointBesideRoute() {
        val r = Fixtures.straightRoute(50.0)
        val p = Geo.offset(r.positionAt(20.0), eastKm = 3.0)
        val pr = r.project(p); assertEquals(20.0, pr.routeKm, 0.3); assertEquals(3.0, pr.offsetKm, 0.1)
    }

    @Test fun sliceKeepsTail() = assertEquals(30.0, Fixtures.straightRoute(100.0).sliceFrom(70.0).distanceKm, 0.6)

    @Test fun cumulativeStartsAtZero() {
        val c = Fixtures.straightRoute(10.0).cumulativeKm
        assertEquals(0.0, c.first()); assertEquals(10.0, c.last(), 0.05)
    }
}
