package br.ora5maps.app.testing

import br.ora5maps.app.AppContainer
import br.ora5maps.app.data.CalibrationStore
import br.ora5maps.app.data.FakeOcm
import br.ora5maps.app.data.SettingsStore
import br.ora5maps.app.data.StationRepository
import br.ora5maps.app.data.tempPrefs
import br.ora5maps.app.data.testDb
import br.ora5maps.app.map.Fix
import br.ora5maps.app.map.LocationSource
import br.ora5maps.app.trip.TripSession
import br.ora5maps.core.route.Route
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient

/** Relógio fixo dos testes (18/12/2026). */
const val TEST_NOW = 1_797_588_000_000L

/** Container com falsos: ORS, Open-Meteo e OCM em memória, postos já no cache. */
class TestContainer(
    route: Route = straightRoute(432.0),
    stationsKm: List<Double> = emptyList(),
    names: Map<Double, String> = emptyMap(),
) : AppContainer {
    override val settings = SettingsStore(tempPrefs())
    override val calibration = CalibrationStore(tempPrefs("cal"))
    val ocmFake = FakeOcm().apply { result = stationsKm.map { km -> names[km]?.let { stationAt(route, km, it) } ?: stationAt(route, km) } }
    override val stations = StationRepository(testDb().stations()) { ocmFake }.also { runBlocking { it.refresh("k") } }
    override val http = OkHttpClient()
    override fun ocm(key: String) = ocmFake
    val orsFake = FakeOrs(route)
    override fun ors(key: String) = orsFake
    val meteoFake = FakeMeteo()
    override val meteo = meteoFake
    val locationFlow = MutableStateFlow<Fix?>(null)
    override val location = object : LocationSource { override val fixes = locationFlow }
    override val trip: TripSession by lazy { TripSession(tempPrefs("trip"), this, now = { TEST_NOW }) }
}
