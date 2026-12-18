package br.ora5maps.app.testing

import br.ora5maps.app.data.testStation
import br.ora5maps.core.api.ApiError
import br.ora5maps.core.api.Place
import br.ora5maps.core.api.RouteService
import br.ora5maps.core.api.WeatherSample
import br.ora5maps.core.api.WeatherService
import br.ora5maps.core.geo.Geo
import br.ora5maps.core.geo.LatLng
import br.ora5maps.core.route.Route
import br.ora5maps.core.route.RoutePoint
import br.ora5maps.core.route.positionAt
import br.ora5maps.core.station.Station
import kotlin.math.PI
import kotlin.math.cos

private const val KM_PER_DEG = Geo.EARTH_RADIUS_KM * PI / 180.0
val START = LatLng(-23.55, -46.63)

/** Linha reta para o norte, 100 km/h, plana. */
fun straightRoute(km: Double, stepKm: Double = 0.5): Route =
    Route((0..Math.round(km / stepKm).toInt()).map { i ->
        RoutePoint(LatLng(START.lat + i * stepKm / KM_PER_DEG, START.lon), 0.0, 100.0)
    })

/** Posto CCS2 120 kW a 0,5 km a leste do km [km]; id "s<km>". */
fun stationAt(route: Route, km: Double, name: String = "Posto ${km.toInt()}"): Station {
    val p = route.positionAt(km)
    return testStation("s${km.toInt()}", 120.0, LatLng(p.lat, p.lon + 0.5 / (KM_PER_DEG * cos(p.lat * PI / 180.0))), name)
}

class FakeOrs(var route: Route = straightRoute(432.0)) : RouteService {
    var error: ApiError? = null
    var calls = 0
    var places = listOf(Place("Rio de Janeiro, RJ", route.points.last().pos))
    override suspend fun route(from: LatLng, to: LatLng): Route { calls++; error?.let { throw it }; return route }
    override suspend fun geocode(text: String): List<Place> { error?.let { throw it }; return places }
}

class FakeMeteo : WeatherService {
    var error: ApiError? = null
    override suspend fun forecast(points: List<Pair<LatLng, Long>>): List<WeatherSample> {
        error?.let { throw it }
        return points.map { WeatherSample(it.first, it.second, 28.0, 0.0, 0.0, 0.0) }
    }
}
