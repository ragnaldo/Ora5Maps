package br.ora5maps.core.api

import br.ora5maps.core.geo.LatLng
import br.ora5maps.core.route.Route
import br.ora5maps.core.station.Station
import kotlinx.serialization.Serializable

/** Fonte de postos (Open Charge Map). Interface para trocar por um falso nos testes. */
interface StationSource {
    suspend fun stationsBrazil(maxResults: Int = 20000): List<Station>
}

@Serializable
data class Place(val label: String, val pos: LatLng)

/** Rotas e endereços (OpenRouteService). */
interface RouteService {
    suspend fun route(from: LatLng, to: LatLng): Route
    suspend fun geocode(text: String): List<Place>
}

@Serializable
data class WeatherSample(
    val pos: LatLng,
    val epochMs: Long,
    val tempC: Double,
    val windKmh: Double,
    val windFromDeg: Double,
    val precipMm: Double,
)

/** Previsão do tempo (Open-Meteo). */
interface WeatherService {
    suspend fun forecast(points: List<Pair<LatLng, Long>>): List<WeatherSample>
}

internal val apiJson = kotlinx.serialization.json.Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
    explicitNulls = false
}
