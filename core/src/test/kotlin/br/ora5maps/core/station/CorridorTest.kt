package br.ora5maps.core.station

import br.ora5maps.core.Fixtures
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals

class CorridorTest {
    @Test fun corridorKeepsNearAndSorts() {
        val r = Fixtures.straightRoute(300.0)
        val c = corridor(r, listOf(at(r, 200.0, 2.0), at(r, 50.0, 1.0), at(r, 120.0, 9.0)), bev58, StationFilter())
        assertEquals(listOf(50.0, 200.0), c.map { it.routeKm.roundToInt().toDouble() })
        assertEquals(1.0, c.first().offsetKm, 0.05)
    }

    @Test fun corridorSkipsUnplannable() {
        val r = Fixtures.straightRoute(100.0)
        val broken = at(r, 40.0).copy(operational = false)
        assertEquals(listOf("s60"), corridor(r, listOf(broken, at(r, 60.0)), bev58, StationFilter()).map { it.station.id })
    }
}
