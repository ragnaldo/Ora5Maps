package br.ora5maps.app.map

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.ora5maps.app.data.CalibrationStore
import br.ora5maps.app.data.SettingsStore
import br.ora5maps.app.data.StationRepository
import br.ora5maps.core.car.chargeMinutes
import br.ora5maps.core.energy.ConsumptionModel
import br.ora5maps.core.geo.Geo
import br.ora5maps.core.geo.LatLng
import br.ora5maps.core.plan.DETOUR_ROAD_FACTOR
import br.ora5maps.core.station.Connector
import br.ora5maps.core.station.ConnectorType
import br.ora5maps.core.station.Station
import br.ora5maps.core.station.StationFilter
import br.ora5maps.core.station.bestConnectorFor
import br.ora5maps.core.station.matches
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

data class CameraTarget(val center: LatLng, val zoom: Double, val tiltDeg: Double = 0.0)

/** Sem localização: Brasil inteiro. */
val DEFAULT_CAMERA = CameraTarget(LatLng(-14.2, -51.9), zoom = 4.0)

data class MapUiState(
    val filter: StationFilter,
    val visible: List<Station>,
    val selected: Station?,
    val me: Fix?,
    val arrivalSocPct: Double?,
    val minutesTo80: Double?,
    val camera: CameraTarget,
    val operators: List<String> = emptyList(),
    val totalStations: Int = 0,
    /** A câmera acompanha o carro até o dono arrastar o mapa. */
    val following: Boolean = true,
)

class MapViewModel(
    private val settings: SettingsStore,
    private val repo: StationRepository,
    calibration: CalibrationStore,
    location: LocationSource,
) : ViewModel() {

    private val filterOverride = MutableStateFlow<StationFilter?>(null)
    private val selectedId = MutableStateFlow<String?>(null)
    private val following = MutableStateFlow(true)

    val state: StateFlow<MapUiState> = combine(
        settings.settings,
        repo.all(),
        location.fixes.onStart { emit(null) },
        calibration.factor,
        combine(filterOverride, selectedId, following) { f, s, fo -> Triple(f, s, fo) },
    ) { s, all, fix, factor, (override, selId, follow) ->
        val filter = override ?: s.filter
        val selected = selId?.let { id -> all.firstOrNull { it.id == id } }
        val car = settings.car(s)
        var arrival: Double? = null
        var to80: Double? = null
        if (fix != null && selected != null) {
            val model = ConsumptionModel(car, factor)
            val kwh = Geo.distanceKm(fix.pos, selected.pos) * DETOUR_ROAD_FACTOR * model.kwhPerKm(60.0)
            arrival = (s.lastSocPct - kwh / car.usableKwh * 100.0).coerceAtLeast(0.0)
            val best = selected.bestConnectorFor(car, StationFilter(connectors = car.connectors, minKw = 0.0))
            to80 = best?.let { c -> car.chargeMinutes(arrival, 80.0, c.kw ?: 0.0, c.dc) }
        }
        MapUiState(
            filter = filter,
            visible = all.filter { it.matches(filter) },
            selected = selected,
            me = fix,
            arrivalSocPct = arrival,
            minutesTo80 = to80,
            camera = fix?.let { CameraTarget(it.pos, 14.0, 45.0) } ?: DEFAULT_CAMERA,
            operators = all.mapNotNull { it.operator }.filter { it.isNotBlank() }.distinct().sorted(),
            totalStations = all.size,
            following = follow,
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        MapUiState(StationFilter(), emptyList(), null, null, null, null, DEFAULT_CAMERA),
    )

    private fun editFilter(f: (StationFilter) -> StationFilter) {
        filterOverride.value = f(filterOverride.value ?: state.value.filter)
    }

    fun toggleConnector(t: ConnectorType) = editFilter { f ->
        f.copy(connectors = if (t in f.connectors) f.connectors - t else f.connectors + t)
    }

    fun setMinKw(kw: Double) = editFilter { it.copy(minKw = kw) }
    fun toggleDcOnly() = editFilter { it.copy(dcOnly = !it.dcOnly) }
    fun toggleFavorites() = editFilter { it.copy(favoritesOnly = !it.favoritesOnly) }
    fun setOperator(name: String?) = editFilter { it.copy(operator = name) }
    fun select(id: String?) { selectedId.value = id }
    /** O dono arrastou o mapa: a câmera para de seguir o carro. */
    fun onUserMovedMap() { following.value = false }
    fun recenter() { following.value = true }

    fun favorite(id: String) {
        val current = state.value.visible.firstOrNull { it.id == id }?.isFavorite
            ?: state.value.selected?.takeIf { it.id == id }?.isFavorite ?: false
        viewModelScope.launch { repo.setFavorite(id, !current) }
    }

    fun addManual(pos: LatLng, name: String, type: ConnectorType, kw: Double, dc: Boolean) {
        val s = Station(
            id = "manual-${UUID.randomUUID()}",
            name = name.ifBlank { "Posto cadastrado" },
            operator = null,
            pos = pos,
            address = "Cadastrado por você",
            connectors = listOf(Connector(type, kw, 1, dc)),
            priceText = null,
            pricePerKwh = null,
            operational = true,
            lastVerifiedEpochMs = System.currentTimeMillis(),
            isManual = true,
        )
        viewModelScope.launch { repo.addManual(s) }
    }
}
