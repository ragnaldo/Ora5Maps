package br.ora5maps.app.trip

import androidx.test.ext.junit.runners.AndroidJUnit4
import br.ora5maps.app.data.CalibrationStore
import br.ora5maps.app.data.FakeOcm
import br.ora5maps.app.data.SettingsStore
import br.ora5maps.app.data.StationRepository
import br.ora5maps.app.data.tempPrefs
import br.ora5maps.app.data.testDb
import br.ora5maps.app.map.Fix
import br.ora5maps.app.map.LocationSource
import br.ora5maps.app.testing.FakeMeteo
import br.ora5maps.app.testing.FakeOrs
import br.ora5maps.app.testing.MainDispatcherRule
import br.ora5maps.app.testing.START
import br.ora5maps.app.testing.await
import br.ora5maps.app.testing.stationAt
import br.ora5maps.app.testing.straightRoute
import br.ora5maps.core.api.ApiError
import br.ora5maps.core.api.Place
import br.ora5maps.core.plan.PlanRequest
import br.ora5maps.core.plan.PlanResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@RunWith(AndroidJUnit4::class)
class PlanViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val route = straightRoute(432.0)
    private val fakeOrs = FakeOrs(route)
    private val fakeMeteo = FakeMeteo()
    private val settings = SettingsStore(tempPrefs())
    private val cal = CalibrationStore(tempPrefs("cal"))
    private val location = MutableStateFlow<Fix?>(Fix(START, 0f))
    private var started: Pair<PlanRequest, PlanResult.Ok>? = null

    private fun repoWith(stationsKm: List<Double>): StationRepository {
        val ocm = FakeOcm().apply { result = stationsKm.map { stationAt(route, it) } }
        return StationRepository(testDb().stations()) { ocm }.also { runBlocking { it.refresh("k") } }
    }

    private val repo = repoWith(listOf(120.0, 180.0, 220.0, 245.0, 300.0))

    private fun vm(r: StationRepository = repo) = PlanViewModel(
        settings, cal, r, { fakeOrs }, fakeMeteo, object : LocationSource { override val fixes = location },
        onStartTrip = { req, plan -> started = req to plan },
        now = { 1_797_588_000_000L },
    )

    private val vm by lazy { vm() }

    private val form = PlanForm(
        origin = Place("São Paulo", START), destination = Place("Rio", route.points.last().pos),
        socPct = 92.0, reservePct = 15.0, maxChargePct = 80.0,
    )

    init { runBlocking { settings.update { it.copy(orsKey = "chave") } } }

    private suspend fun planAndWait(v: PlanViewModel = vm, f: PlanForm = form): PlanUi {
        v.plan(f); return v.ui.await { it !is PlanUi.Loading && it !is PlanUi.Idle }
    }

    @Test fun successShowsTotals() = runTest {
        val r = planAndWait() as PlanUi.Ready
        assertTrue(r.result.totalMinutes > 0); assertEquals(1, r.result.stops.size)
        assertEquals(92.0, settings.settings.first().lastSocPct)
    }

    @Test fun missingKey() = runTest {
        settings.update { it.copy(orsKey = "") }
        assertEquals("Cadastre a chave do OpenRouteService em Ajustes", (planAndWait() as PlanUi.Error).message)
    }

    @Test fun badKey() = runTest {
        fakeOrs.error = ApiError.Unauthorized("OpenRouteService")
        assertEquals("Confira a chave do OpenRouteService em Ajustes", (planAndWait() as PlanUi.Error).message)
    }

    @Test fun noLocationNeedsOrigin() = runTest {
        location.value = null
        assertTrue(planAndWait(f = form.copy(origin = null)) is PlanUi.Error)
    }

    @Test fun currentLocationUsedWhenNoOrigin() = runTest {
        assertTrue(planAndWait(f = form.copy(origin = null)) is PlanUi.Ready)
    }

    @Test fun offlineKeepsLastPlan() = runTest {
        planAndWait(); fakeOrs.error = ApiError.Network(IOException())
        val e = planAndWait() as PlanUi.Error
        assertEquals("Sem conexão: não deu para calcular a rota", e.message); assertNotNull(e.last)
    }

    @Test fun offlineAfterEditKeepsLastPlan() = runTest {
        planAndWait(); vm.reset(); fakeOrs.error = ApiError.Network(IOException())
        val e = planAndWait() as PlanUi.Error
        assertEquals("Sem conexão: não deu para calcular a rota", e.message); assertNotNull(e.last)
    }

    @Test fun searchWithBadKeyTellsWhy() = runTest {
        fakeOrs.error = ApiError.Unauthorized("OpenRouteService")
        vm.search("Rio")
        assertEquals("Confira a chave do OpenRouteService em Ajustes", vm.searchMessage.await { it != null })
    }

    @Test fun searchOfflineTellsWhy() = runTest {
        fakeOrs.error = ApiError.Network(IOException())
        vm.search("Rio")
        assertEquals("Sem conexão: não deu para buscar o endereço", vm.searchMessage.await { it != null })
    }

    @Test fun tripCarriesPlanForecast() = runTest {
        planAndWait(); vm.startTrip()
        assertTrue(started!!.first.weather.isNotEmpty())
    }

    @Test fun weatherFailureStillPlans() = runTest {
        fakeMeteo.error = ApiError.Network(IOException())
        assertEquals("sem previsão do tempo", (planAndWait() as PlanUi.Ready).weatherNote)
    }

    @Test fun noPathMessage() = runTest {
        val r = planAndWait(vm(repoWith(emptyList())))
        assertTrue(r is PlanUi.NoPath); assertEquals("Falta posto entre o km 0 e o km 432", noPathText(r as PlanUi.NoPath))
    }

    @Test fun swapStopReplans() = runTest {
        planAndWait(); val calls = fakeOrs.calls
        vm.swapStop(0, "s220")
        val r = vm.ui.await { it is PlanUi.Ready && it.result.stops[0].station.id == "s220" } as PlanUi.Ready
        assertEquals("s220", r.result.stops[0].station.id); assertEquals(calls, fakeOrs.calls)
    }

    @Test fun setTargetReplans() = runTest {
        planAndWait()
        vm.setTarget("s245", 90.0)
        val r = vm.ui.await { it is PlanUi.Ready && it.result.stops.any { s -> s.targetSocPct > 89.9 } } as PlanUi.Ready
        assertEquals(90.0, r.result.stops.single().targetSocPct, 1e-6)
    }

    @Test fun setTargetKeepsSwappedStop() = runTest {
        val r0 = planAndWait(f = form.copy(socPct = 65.0)) as PlanUi.Ready
        val ids = r0.result.stops.map { it.station.id }
        assertEquals(2, ids.size, "plano base: $ids")
        val other = listOf("s180", "s220", "s245", "s300").first { it !in ids }
        vm.swapStop(1, other)
        vm.ui.await { it is PlanUi.Ready && it.result.stops.any { s -> s.station.id == other } }
        vm.setTarget(ids[0], 90.0)
        val r = vm.ui.await { it is PlanUi.Ready && it.result.stops.any { s -> s.targetSocPct > 89.9 } } as PlanUi.Ready
        assertTrue(r.result.stops.any { it.station.id == other }, "troca desfeita: ${r.result.stops.map { it.station.id }}")
    }

    @Test fun startTripAndMapsLink() = runTest {
        planAndWait()
        vm.startTrip()
        assertNotNull(started)
        assertTrue(vm.mapsLink()!!.contains("waypoints="))
    }
}
