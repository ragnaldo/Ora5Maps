package br.ora5maps.app.trip

import androidx.test.ext.junit.runners.AndroidJUnit4
import br.ora5maps.app.data.tempPrefs
import br.ora5maps.app.testing.MainDispatcherRule
import br.ora5maps.app.testing.TestContainer
import br.ora5maps.app.testing.await
import br.ora5maps.app.testing.straightRoute
import br.ora5maps.core.api.ApiError
import br.ora5maps.core.api.WeatherSample
import br.ora5maps.core.energy.ConsumptionModel
import br.ora5maps.core.plan.PlanRequest
import br.ora5maps.core.plan.PlanResult
import br.ora5maps.core.plan.TripPlanner
import br.ora5maps.core.plan.TripProgress
import br.ora5maps.core.route.positionAt
import br.ora5maps.core.station.corridor
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException
import kotlin.math.roundToInt
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(AndroidJUnit4::class)
class TripSessionTest {
    @get:Rule val main = MainDispatcherRule()

    private val route = straightRoute(432.0)
    private val container = TestContainer(route, listOf(120.0, 180.0, 220.0, 245.0, 300.0))
    private val store = tempPrefs("trip")
    private val session by lazy { TripSession(store, container) }

    private val planned: Pair<PlanRequest, PlanResult.Ok> by lazy {
        runBlocking {
            val s = container.settings.settings.first()
            val car = container.settings.car(s)
            val c = corridor(route, container.stations.all().first(), car, s.filter)
            val req = PlanRequest(route, 92.0, departureEpochMs = 1_797_588_000_000L)
            req to (TripPlanner(ConsumptionModel(car)).plan(req, c) as PlanResult.Ok)
        }
    }

    private suspend fun started() { session.start(planned.first, planned.second) }

    @Test fun sessionSurvivesRestart() = runTest {
        started()
        val again = TripSession(store, container)
        assertEquals(planned.second, again.active.await { it != null }!!.plan)
    }

    @Test fun replanOfflineUsesSavedRoute() = runTest {
        started()
        container.orsFake.error = ApiError.Network(IOException())
        container.meteoFake.error = ApiError.Network(IOException())
        session.onLocation(route.positionAt(100.0))
        val r = session.replanFromHere()
        assertTrue(r is PlanUi.Ready, "got $r")
        assertEquals(0, container.orsFake.calls)
        assertEquals(332.0, r.route.distanceKm, 1.0)
        assertEquals(0.0, session.active.value!!.currentKm, 1e-9)
    }

    @Test fun replanSavesNewForecast() = runTest {
        started()
        session.onLocation(route.positionAt(100.0))
        session.replanFromHere()
        assertTrue(session.active.value!!.request.weather.isNotEmpty())
    }

    @Test fun replanOfflineKeepsOldForecast() = runTest {
        val wet = listOf(WeatherSample(route.positionAt(200.0), 0L, 15.0, 0.0, 0.0, 5.0))
        session.start(planned.first.copy(weather = wet), planned.second)
        container.meteoFake.error = ApiError.Network(IOException())
        session.onLocation(route.positionAt(100.0))
        session.replanFromHere()
        assertEquals(wet, session.active.value!!.request.weather)
    }

    @Test fun updateSocThenNextLeg() = runTest {
        started()
        session.onLocation(route.positionAt(150.0)); session.updateSoc(25.0)
        assertTrue(session.active.value!!.needsReplan)
        session.nextLeg()
        assertEquals(1, session.active.value!!.legIndex)
    }

    @Test fun stopClearsSavedTrip() = runTest {
        started(); session.stop()
        assertNull(session.active.value)
        val again = TripSession(store, container); again.awaitLoaded()
        assertNull(again.active.value)
    }

    @Test fun lineShowsNextStopAndKm() {
        val (req, plan) = planned
        val model = ConsumptionModel(runBlocking { container.settings.car(container.settings.settings.first()) })
        val t = TripProgress.onPosition(TripProgress.start(req, plan), route.positionAt(150.0), model)
        val stop = plan.stops.first()
        assertEquals("Viagem ativa · próxima parada ${stop.station.name} em ${(stop.routeKm - 150.0).roundToInt()} km", activeTripLine(t))
    }
}
