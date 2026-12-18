package br.ora5maps.app.trip

import android.Manifest
import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import br.ora5maps.app.data.tempPrefs
import br.ora5maps.app.testing.MainDispatcherRule
import br.ora5maps.app.testing.TestContainer
import br.ora5maps.app.testing.straightRoute
import br.ora5maps.core.energy.ConsumptionModel
import br.ora5maps.core.plan.PlanRequest
import br.ora5maps.core.plan.PlanResult
import br.ora5maps.core.plan.TripPlanner
import br.ora5maps.core.station.corridor
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import kotlin.test.assertEquals
import kotlin.test.assertNull

@RunWith(AndroidJUnit4::class)
class TripTrackingTest {
    @get:Rule val main = MainDispatcherRule()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val route = straightRoute(432.0)
    private val container = TestContainer(route, listOf(120.0, 180.0, 220.0, 245.0, 300.0))
    private val store = tempPrefs("trip-tracking")

    private suspend fun savedTrip() {
        val s = container.settings.settings.first()
        val car = container.settings.car(s)
        val req = PlanRequest(route, 92.0, departureEpochMs = 1_797_588_000_000L)
        val plan = TripPlanner(ConsumptionModel(car)).plan(req, corridor(route, container.stations.all().first(), car, s.filter))
        TripSession(store, container).start(req, plan as PlanResult.Ok)
    }

    @Test fun restoredTripRestartsTracking() = runTest {
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        savedTrip()
        TripTrackingService.resume(app, TripSession(store, container))
        assertEquals(TripTrackingService::class.java.name, shadowOf(app).nextStartedService?.component?.className)
    }

    @Test fun noTripNoTracking() = runTest {
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        TripTrackingService.resume(app, TripSession(store, container))
        assertNull(shadowOf(app).nextStartedService)
    }

    @Test fun warnsWhenLocationIsOff() {
        assertEquals("Sem localização: a carga não é acompanhada", trackingWarning(hasLocation = false))
        assertNull(trackingWarning(hasLocation = true))
    }
}
