package br.ora5maps.core.api

import br.ora5maps.core.geo.LatLng
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.decodeFromJsonElement
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.Locale
import kotlin.math.abs

/** Previsão horária de vários pontos numa chamada só (Open-Meteo, sem chave). */
class OpenMeteoClient(
    private val http: OkHttpClient,
    private val baseUrl: HttpUrl = "https://api.open-meteo.com/".toHttpUrl(),
) : WeatherService {

    override suspend fun forecast(points: List<Pair<LatLng, Long>>): List<WeatherSample> {
        if (points.isEmpty()) return emptyList()
        fun coords(sel: (LatLng) -> Double) = points.joinToString(",") { String.format(Locale.US, "%.4f", sel(it.first)) }
        val url = baseUrl.newBuilder()
            .addPathSegments("v1/forecast")
            .addQueryParameter("latitude", coords { it.lat })
            .addQueryParameter("longitude", coords { it.lon })
            .addQueryParameter("hourly", "temperature_2m,precipitation,wind_speed_10m,wind_direction_10m")
            .addQueryParameter("wind_speed_unit", "kmh")
            .addQueryParameter("timezone", "UTC")
            .addQueryParameter("timeformat", "unixtime")
            .addQueryParameter("forecast_days", "3")
            .build()
        val hourly = http.fetch(Request.Builder().url(url).build(), SERVICE) {
            val element = apiJson.parseToJsonElement(it.string())
            // Um ponto: objeto; vários: lista, na mesma ordem.
            val entries: List<JsonElement> = if (element is JsonArray) element else listOf(element)
            entries.map { e -> apiJson.decodeFromJsonElement<MeteoEntry>(e).hourly }
        }
        return points.mapIndexedNotNull { i, (pos, epochMs) ->
            val h = hourly.getOrNull(i) ?: return@mapIndexedNotNull null
            if (h.time.isEmpty()) return@mapIndexedNotNull null
            val k = h.time.indices.minBy { abs(h.time[it] * 1000 - epochMs) }
            WeatherSample(
                pos = pos,
                epochMs = h.time[k] * 1000,
                tempC = h.temperature.getOrElse(k) { 25.0 },
                windKmh = h.windSpeed.getOrElse(k) { 0.0 },
                windFromDeg = h.windDirection.getOrElse(k) { 0.0 },
                precipMm = h.precipitation.getOrElse(k) { 0.0 },
            )
        }
    }

    companion object {
        const val SERVICE = "Open-Meteo"
    }
}

@Serializable private class MeteoEntry(val hourly: MeteoHourly = MeteoHourly())
@Serializable private class MeteoHourly(
    val time: List<Long> = emptyList(),
    @SerialName("temperature_2m") val temperature: List<Double> = emptyList(),
    val precipitation: List<Double> = emptyList(),
    @SerialName("wind_speed_10m") val windSpeed: List<Double> = emptyList(),
    @SerialName("wind_direction_10m") val windDirection: List<Double> = emptyList(),
)
