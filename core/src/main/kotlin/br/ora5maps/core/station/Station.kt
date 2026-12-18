package br.ora5maps.core.station

import br.ora5maps.core.car.CarProfile
import br.ora5maps.core.geo.LatLng
import kotlinx.serialization.Serializable

/** [kw] `null` = potência desconhecida. */
@Serializable
data class Connector(val type: ConnectorType, val kw: Double?, val count: Int, val dc: Boolean)

@Serializable
data class Station(
    val id: String,
    val name: String,
    val operator: String?,
    val pos: LatLng,
    val address: String,
    val connectors: List<Connector>,
    val priceText: String?,
    val pricePerKwh: Double?,
    val operational: Boolean?,
    val lastVerifiedEpochMs: Long?,
    val isManual: Boolean = false,
    val isFavorite: Boolean = false,
)

@Serializable
data class StationFilter(
    val connectors: Set<ConnectorType> = setOf(ConnectorType.CCS2),
    val minKw: Double = 50.0,
    val dcOnly: Boolean = false,
    val operator: String? = null,
    val favoritesOnly: Boolean = false,
)

/**
 * Filtro do **mapa**. Mostra também o que o planejador nunca usa: potência
 * desconhecida, conector desconhecido (`OTHER`) e posto fora de operação.
 */
fun Station.matches(f: StationFilter): Boolean {
    if (f.operator != null && operator != f.operator) return false
    if (f.favoritesOnly && !isFavorite) return false
    return connectors.any { c ->
        (c.type in f.connectors || c.type == ConnectorType.OTHER) &&
            (c.kw == null || c.kw >= f.minKw) &&
            (!f.dcOnly || c.dc)
    }
}

/** Filtro do **planejador**: só conector conhecido, com potência, compatível e em operação. */
fun Station.bestConnectorFor(car: CarProfile, f: StationFilter): Connector? {
    if (operational == false) return null
    return connectors
        .filter { c ->
            c.kw != null && c.type in f.connectors && c.type in car.connectors &&
                c.kw >= f.minKw && (!f.dcOnly || c.dc)
        }
        .maxByOrNull { it.kw!! }
}
