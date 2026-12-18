package br.ora5maps.app.auto

import br.ora5maps.app.AppContainer
import br.ora5maps.app.data.AppSettings
import br.ora5maps.app.trip.TripSession
import br.ora5maps.core.car.Ora5
import br.ora5maps.core.car.Ora5Version
import br.ora5maps.core.energy.ConsumptionModel
import br.ora5maps.core.geo.LatLng
import br.ora5maps.core.station.Station
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** O que as telas do carro leem na hora de montar o modelo (tudo síncrono). */
class CarDeps(
    val session: TripSession,
    val settings: StateFlow<AppSettings>,
    val model: StateFlow<ConsumptionModel>,
    val stations: StateFlow<List<Station>>,
    val me: StateFlow<LatLng?>,
    val now: () -> Long = System::currentTimeMillis,
    /** Mapa próprio na superfície; `null` nos testes. */
    val map: CarMapRenderer? = null,
    /** Rumo do GPS, para o carro no mapa quando não há rota. */
    val bearing: StateFlow<Float?> = MutableStateFlow(null),
) {
    /** Mapa próprio ligado e funcionando; senão, pinos do Android Auto. */
    fun ownMap(): Boolean = settings.value.carMapOwn && map?.fellBack != true

    companion object {
        fun from(c: AppContainer, scope: CoroutineScope, map: CarMapRenderer? = null): CarDeps {
            val start = SharingStarted.Eagerly
            return CarDeps(
                session = c.trip,
                settings = c.settings.settings.stateIn(scope, start, AppSettings()),
                model = combine(c.settings.settings, c.calibration.factor) { s, f -> ConsumptionModel(c.settings.car(s), f) }
                    .stateIn(scope, start, ConsumptionModel(Ora5.preset(Ora5Version.BEV58))),
                stations = c.stations.all().stateIn(scope, start, emptyList()),
                me = c.location.fixes.map { it?.pos }.stateIn(scope, start, null),
                map = map,
                bearing = c.location.fixes.map { it?.bearingDeg }.stateIn(scope, start, null),
            )
        }
    }
}
