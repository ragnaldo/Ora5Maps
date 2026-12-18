package br.ora5maps.core.station

import br.ora5maps.core.car.Ora5
import br.ora5maps.core.car.Ora5Version
import br.ora5maps.core.geo.Geo
import br.ora5maps.core.geo.LatLng
import br.ora5maps.core.offset
import br.ora5maps.core.route.Route
import br.ora5maps.core.route.positionAt

val bev58 = Ora5.preset(Ora5Version.BEV58)

fun station(
    vararg connectors: Connector,
    operational: Boolean? = true,
    id: String = "s",
    pos: LatLng = LatLng(-23.0, -46.0),
    operator: String? = null,
) = Station(
    id = id, name = "Posto $id", operator = operator, pos = pos, address = "Rua A, 1",
    connectors = connectors.toList(), priceText = null, pricePerKwh = null,
    operational = operational, lastVerifiedEpochMs = null,
)

/** Posto CCS2 a [offsetKm] a leste do km [km] da rota; id "s<km>". */
fun at(route: Route, km: Double, offsetKm: Double = 0.5, kw: Double = 120.0, id: String = "s${km.toInt()}") =
    station(Connector(ConnectorType.CCS2, kw, 2, true), id = id, pos = Geo.offset(route.positionAt(km), eastKm = offsetKm))
