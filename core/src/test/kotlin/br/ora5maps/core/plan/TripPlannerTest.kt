package br.ora5maps.core.plan

import br.ora5maps.core.Fixtures
import br.ora5maps.core.car.chargeMinutes
import br.ora5maps.core.energy.ConsumptionModel
import br.ora5maps.core.plan.PlanResult.NoPath
import br.ora5maps.core.plan.PlanResult.Ok
import br.ora5maps.core.station.StationFilter
import br.ora5maps.core.station.at
import br.ora5maps.core.station.bev58
import br.ora5maps.core.station.corridor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val DEP = 1_700_000_000_000L

private data class St(val id: String, val km: Double, val kw: Double)

private fun st(id: String, km: Double, kw: Double) = St(id, km, kw)

private val model = ConsumptionModel(bev58)

private fun plan(
    km: Double,
    start: Double,
    stationsKm: List<Double> = emptyList(),
    stations: List<St> = emptyList(),
    required: Set<String> = emptySet(),
    overrides: Map<String, Double> = emptyMap(),
): PlanResult {
    val r = Fixtures.straightRoute(km)
    val list = stationsKm.map { at(r, it) } + stations.map { at(r, it.km, kw = it.kw, id = it.id) }
    val c = corridor(r, list, bev58, StationFilter())
    val req = PlanRequest(r, start, departureEpochMs = DEP, requiredStopIds = required, targetOverrides = overrides)
    return TripPlanner(model).plan(req, c)
}

class TripPlannerTest {
    @Test fun noStopWhenReachable() {
        val r = plan(200.0, start = 90.0); r as Ok
        assertTrue(r.stops.isEmpty()); assertTrue(r.arrivalSocPct >= 15.0)
    }

    @Test fun oneStopSpRioLike() {
        val r = plan(432.0, start = 92.0, stationsKm = listOf(120.0, 180.0, 245.0, 300.0)) as Ok
        assertEquals(1, r.stops.size); assertEquals(245.0, r.stops[0].routeKm, 1.0); assertTrue(r.stops[0].targetSocPct <= 80.0)
    }

    @Test fun reserveRespectedEverywhere() {
        val r = plan(600.0, start = 85.0, stationsKm = (40..560 step 40).map { it.toDouble() }) as Ok
        assertTrue(r.socProfile.all { it.socPct >= 15.0 - 1e-6 })
    }

    @Test fun prefersFasterStation() {
        val r = plan(432.0, start = 92.0, stations = listOf(st("lento", 240.0, 50.0), st("rapido", 245.0, 120.0))) as Ok
        assertEquals("rapido", r.stops.single().station.id)
    }

    @Test fun above80OnlyWhenNeeded() {
        val sozinho = plan(500.0, start = 100.0, stationsKm = listOf(250.0)) as Ok
        assertTrue(sozinho.stops.single().above80)
        val comOutro = plan(500.0, start = 100.0, stationsKm = listOf(250.0, 330.0)) as Ok
        assertTrue(comOutro.stops.none { it.above80 })
    }

    @Test fun noPathReportsGap() {
        val r = plan(500.0, start = 80.0, stationsKm = listOf(100.0)) as NoPath
        assertEquals(100.0, r.gapFromKm, 30.0); assertEquals(500.0, r.gapToKm, 1.0)
    }

    @Test fun requiredStopUsed() {
        val r = plan(432.0, start = 92.0, stationsKm = listOf(220.0, 245.0), required = setOf("s220")) as Ok
        assertEquals("s220", r.stops.single().station.id)
    }

    @Test fun targetOverrideApplied() {
        val r = plan(432.0, start = 92.0, stationsKm = listOf(245.0), overrides = mapOf("s245" to 90.0)) as Ok
        assertEquals(90.0, r.stops.single().targetSocPct, 1e-6)
    }

    @Test fun totalsConsistent() {
        val r = plan(432.0, start = 92.0, stationsKm = listOf(245.0)) as Ok
        assertEquals(r.driveMinutes + r.chargeMinutes, r.totalMinutes, 1e-6)
        assertTrue(kotlin.math.abs(DEP + (r.totalMinutes * 60_000).toLong() - r.arrivalEpochMs) <= 1000)
        assertEquals(r.stops.single().kwhAdded * 1.05 * 2.0, r.totalCost, 0.01)
    }

    @Test fun stopChargeIncludesOverheadAndSocProfileHasStopPoints() {
        val r = plan(432.0, start = 92.0, stationsKm = listOf(245.0)) as Ok
        val s = r.stops.single()
        assertEquals(bev58.chargeMinutes(s.arrivalSocPct, s.targetSocPct, 120.0, true) + STOP_OVERHEAD_MIN, s.chargeMinutes, 1e-6)
        assertEquals(2, r.socProfile.count { kotlin.math.abs(it.km - s.routeKm) < 1e-6 })
    }

    @Test fun rawKwhWithoutFactor() {
        val r = TripPlanner(ConsumptionModel(bev58, 1.2)).plan(
            PlanRequest(Fixtures.straightRoute(100.0), 90.0, departureEpochMs = DEP), emptyList()) as Ok
        assertEquals(r.totalKwh / 1.2, r.rawKwhNoFactor, 1e-6)
    }
}
