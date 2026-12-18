package br.ora5maps.core.station

import br.ora5maps.core.car.CarProfile
import br.ora5maps.core.route.Route
import br.ora5maps.core.route.project
import kotlinx.serialization.Serializable

@Serializable
data class CorridorStation(val station: Station, val connector: Connector, val routeKm: Double, val offsetKm: Double)

private const val BBOX_MARGIN_DEG = 0.05

/**
 * Postos planejáveis a até [maxOffsetKm] da rota, em ordem de km.
 * Usa o conector, a potência mínima, "só DC" e o operador do filtro; ignora "só favoritos".
 */
fun corridor(
    route: Route,
    stations: List<Station>,
    car: CarProfile,
    filter: StationFilter,
    maxOffsetKm: Double = 5.0,
): List<CorridorStation> {
    if (route.points.size < 2) return emptyList()
    val minLat = route.points.minOf { it.pos.lat } - BBOX_MARGIN_DEG
    val maxLat = route.points.maxOf { it.pos.lat } + BBOX_MARGIN_DEG
    val minLon = route.points.minOf { it.pos.lon } - BBOX_MARGIN_DEG
    val maxLon = route.points.maxOf { it.pos.lon } + BBOX_MARGIN_DEG
    return stations.asSequence()
        .filter { it.pos.lat in minLat..maxLat && it.pos.lon in minLon..maxLon }
        .filter { filter.operator == null || it.operator == filter.operator }
        .mapNotNull { s ->
            val c = s.bestConnectorFor(car, filter) ?: return@mapNotNull null
            val p = route.project(s.pos)
            if (p.offsetKm > maxOffsetKm) null else CorridorStation(s, c, p.routeKm, p.offsetKm)
        }
        .sortedBy { it.routeKm }
        .toList()
}
