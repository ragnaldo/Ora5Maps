package br.ora5maps.app.map

import androidx.test.ext.junit.runners.AndroidJUnit4
import br.ora5maps.app.data.CalibrationStore
import br.ora5maps.app.data.FakeOcm
import br.ora5maps.app.data.SettingsStore
import br.ora5maps.app.data.StationRepository
import br.ora5maps.app.data.tempPrefs
import br.ora5maps.app.data.testDb
import br.ora5maps.app.data.testStation
import br.ora5maps.app.testing.MainDispatcherRule
import br.ora5maps.app.testing.await
import br.ora5maps.core.geo.LatLng
import br.ora5maps.core.station.ConnectorType.CCS2
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(AndroidJUnit4::class)
class MapViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val here = LatLng(-23.20, -45.90)
    private val db = testDb()
    private val fakeOcm = FakeOcm()
    private val repo = StationRepository(db.stations()) { fakeOcm }
    private val settings = SettingsStore(tempPrefs())
    private val cal = CalibrationStore(tempPrefs("cal"))

    init {
        fakeOcm.result = listOf(
            testStation("ocm-perto", 120.0, LatLng(-23.11, -45.90), operator = "Rede A"),
            testStation("ocm-60kw", 60.0, LatLng(-23.30, -45.95), operator = "Rede B"),
            testStation("ocm-longe", 150.0, LatLng(-22.90, -43.17), operator = "Rede A"),
        )
        runBlocking { repo.refresh("k") }
    }

    private fun vm(location: Flow<Fix?> = MutableStateFlow(Fix(here, 30f))) =
        MapViewModel(settings, repo, cal, object : LocationSource { override val fixes = location })

    private val vm by lazy { vm() } // depois da MainDispatcherRule

    @Test fun permissionDeniedCentersBrazilWithoutCar() = runTest {
        val v = vm(location = flowOf(null))
        val s = v.state.await { it.visible.isNotEmpty() }
        assertNull(s.me); assertEquals(DEFAULT_CAMERA, s.camera)
    }

    @Test fun withFixFollowsCarTilted() = runTest {
        val s = vm.state.await { it.me != null }
        assertEquals(here, s.camera.center); assertEquals(45.0, s.camera.tiltDeg)
    }

    @Test fun draggingStopsFollowUntilRecenter() = runTest {
        vm.state.await { it.me != null && it.following }
        vm.onUserMovedMap()
        vm.state.await { !it.following }
        vm.recenter()
        vm.state.await { it.following }
    }

    @Test fun filterHidesSlowStations() = runTest {
        vm.state.await { it.visible.size == 3 }
        vm.setMinKw(100.0)
        assertFalse(vm.state.await { it.filter.minKw == 100.0 }.visible.any { it.id == "ocm-60kw" })
    }

    @Test fun arrivalFromLastSoc() = runTest {
        settings.update { it.copy(lastSocPct = 80.0) }
        vm.state.await { it.me != null && it.visible.isNotEmpty() }
        vm.select("ocm-perto")
        val s = vm.state.await { it.arrivalSocPct != null }
        assertTrue(s.arrivalSocPct!! in 70.0..80.0); assertTrue(s.minutesTo80!! >= 0.0)
    }

    @Test fun manualStationSaved() = runTest {
        vm.addManual(LatLng(-23.0, -45.0), "Posto do sítio", CCS2, 60.0, true)
        assertTrue(repo.all().first().any { it.isManual && it.name == "Posto do sítio" && it.id.startsWith("manual-") })
    }

    @Test fun operatorFilter() = runTest {
        vm.state.await { it.visible.size == 3 }
        vm.setOperator("Rede A")
        val s = vm.state.await { it.filter.operator == "Rede A" }
        assertTrue(s.visible.isNotEmpty() && s.visible.all { it.operator == "Rede A" })
        assertEquals(listOf("Rede A", "Rede B"), s.operators)
    }

    @Test fun favoriteToggles() = runTest {
        vm.favorite("ocm-perto")
        assertTrue(repo.all().first().first { it.id == "ocm-perto" }.isFavorite)
        vm.toggleFavorites()
        assertEquals(listOf("ocm-perto"), vm.state.await { it.filter.favoritesOnly && it.visible.size == 1 }.visible.map { it.id })
    }
}
