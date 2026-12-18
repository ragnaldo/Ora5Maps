package br.ora5maps.core.plan

import br.ora5maps.core.Fixtures
import br.ora5maps.core.api.WeatherSample
import br.ora5maps.core.weather.Weather
import br.ora5maps.core.energy.ConsumptionModel
import br.ora5maps.core.geo.Geo
import br.ora5maps.core.offset
import br.ora5maps.core.route.positionAt
import br.ora5maps.core.station.StationFilter
import br.ora5maps.core.station.at
import br.ora5maps.core.station.bev58
import br.ora5maps.core.station.corridor
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val route = Fixtures.straightRoute(432.0)
private val model = ConsumptionModel(bev58)

/** % gastos entre dois km na reta plana a 100 km/h. */
private fun pctFor(a: Double, b: Double) = model.kwhPerKm(100.0) * (b - a) / bev58.usableKwh * 100.0

private fun trip(start: Double = 92.0): ActiveTrip {
    val c = corridor(route, listOf(at(route, 245.0)), bev58, StationFilter())
    val req = PlanRequest(route, start, departureEpochMs = 1_700_000_000_000L)
    return TripProgress.start(req, TripPlanner(model).plan(req, c) as PlanResult.Ok)
}

private fun at(km: Double) = TripProgress.onPosition(trip(), route.positionAt(km), model)

class TripProgressTest {
    @Test fun estimateUsesPlanWeather() {
        val dep = 1_700_000_000_000L
        val wet = listOf(WeatherSample(route.positionAt(216.0), dep, tempC = 15.0, windKmh = 0.0, windFromDeg = 0.0, precipMm = 5.0))
        val req = PlanRequest(route, 92.0, departureEpochMs = dep, weather = wet)
        val c = corridor(route, listOf(at(route, 200.0)), bev58, StationFilter())
        val plan = TripPlanner(model).plan(req, c) { Weather.conditionsFor(it, wet) } as PlanResult.Ok
        val t = TripProgress.onPosition(TripProgress.start(req, plan), route.positionAt(plan.stops[0].routeKm), model)
        assertEquals(plan.stops[0].arrivalSocPct, TripProgress.estimatedSocPct(t, model), 0.5)
    }

    @Test fun estimateAfter150km() {
        val t2 = at(150.0)
        assertEquals(150.0, t2.currentKm, 0.5)
        assertEquals(92.0 - pctFor(0.0, 150.0), TripProgress.estimatedSocPct(t2, model), 0.5)
    }

    @Test fun lowerSocTriggersReplan() {
        val t = TripProgress.onSocUpdate(at(150.0), 25.0, model)
        assertTrue(t.needsReplan); assertEquals(150.0, t.socAnchorKm, 0.5); assertEquals(25.0, t.socAnchorPct)
        assertEquals(25.0, TripProgress.estimatedSocPct(t, model), 1e-6)
    }

    @Test fun socAsPlannedNoReplan() {
        val t = at(150.0)
        assertFalse(TripProgress.onSocUpdate(t, TripProgress.estimatedSocPct(t, model), model).needsReplan)
    }

    @Test fun offRouteFlag() {
        val t = TripProgress.onPosition(at(50.0), Geo.offset(route.positionAt(60.0), eastKm = 3.0), model)
        assertTrue(t.offRoute); assertEquals(50.0, t.currentKm, 0.5)
        assertFalse(TripProgress.onPosition(t, route.positionAt(61.0), model).offRoute)
    }

    @Test fun nextStopAndKm() {
        val t = at(150.0)
        assertEquals("s245", TripProgress.nextStop(t)!!.station.id)
        assertEquals(95.0, TripProgress.kmToNext(t), 0.5)
    }

    @Test fun nextLegAnchorsAtStopTarget() {
        val t = TripProgress.nextLeg(at(245.0))
        val stop = t.plan.stops[0]
        assertEquals(1, t.legIndex); assertNull(TripProgress.nextStop(t))
        assertEquals(stop.targetSocPct, t.socAnchorPct); assertEquals(245.0, t.socAnchorKm, 0.5)
        assertEquals(432.0 - 245.0, TripProgress.kmToNext(t), 0.5)
    }

    @Test fun jsonRoundTrip() {
        val t = at(150.0)
        assertEquals(t, Json.decodeFromString<ActiveTrip>(Json.encodeToString(ActiveTrip.serializer(), t)))
    }

    @Test fun minutesAt100kmh() = assertEquals(60.0, TripProgress.minutesBetween(trip(), 0.0, 100.0, model), 0.5)

    @Test fun arrivalAtNextStop() {
        val t = at(150.0)
        assertEquals(TripProgress.estimatedSocPct(t, model) - pctFor(150.0, 245.0), TripProgress.arrivalAtNextPct(t, model), 0.5)
    }
}
