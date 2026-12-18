package br.ora5maps.core.api

import br.ora5maps.core.geo.LatLng
import br.ora5maps.core.route.Route
import br.ora5maps.core.route.RoutePoint
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/** Rotas com altitude e busca de endereços no OpenRouteService. */
class OrsClient(
    private val http: OkHttpClient,
    private val apiKey: String,
    private val baseUrl: HttpUrl = DEFAULT_BASE_URL,
) : RouteService {

    override suspend fun route(from: LatLng, to: LatLng): Route {
        // Números saem pelo kotlinx.serialization: sempre com ponto, qualquer que seja o idioma.
        val body = buildJsonObject {
            putJsonArray("coordinates") {
                addJsonArray { add(from.lon); add(from.lat) }
                addJsonArray { add(to.lon); add(to.lat) }
            }
            put("elevation", true)
            put("instructions", true)
        }.toString()
        val req = Request.Builder()
            .url(baseUrl.newBuilder().addPathSegments("openrouteservice/v2/directions/driving-car/geojson").build())
            .header("Authorization", apiKey)
            .header("Accept", "application/json, application/geo+json")
            .post(body.toRequestBody("application/json".toMediaType()))
            .build()
        val res = http.fetch(req, SERVICE) { apiJson.decodeFromString<OrsRouteResponse>(it.string()) }
        val feature = res.features.firstOrNull() ?: throw ApiError.Http(204)
        val coords = feature.geometry.coordinates
        val speeds = DoubleArray(coords.size) { DEFAULT_SPEED_KMH }
        for (seg in feature.properties.segments) for (step in seg.steps) {
            val (a, b) = step.wayPoints.let { it.getOrElse(0) { 0 } to it.getOrElse(1) { 0 } }
            val v = if (step.duration > 0) step.distance / step.duration * 3.6 else DEFAULT_SPEED_KMH
            for (k in a until minOf(b, coords.size)) speeds[k] = v
        }
        if (coords.size >= 2) speeds[coords.size - 1] = speeds[coords.size - 2]
        return Route(coords.mapIndexed { i, c ->
            RoutePoint(LatLng(c[1], c[0]), c.getOrElse(2) { 0.0 }, speeds[i])
        })
    }

    override suspend fun geocode(text: String): List<Place> {
        val url = baseUrl.newBuilder()
            .addPathSegments("pelias/v1/search")
            .addQueryParameter("api_key", apiKey)
            .addQueryParameter("text", text)
            .addQueryParameter("boundary.country", "BR")
            .addQueryParameter("size", "5")
            .build()
        val res = http.fetch(Request.Builder().url(url).build(), SERVICE) {
            apiJson.decodeFromString<OrsGeocodeResponse>(it.string())
        }
        return res.features.mapNotNull { f ->
            val c = f.geometry.coordinates
            if (c.size < 2) null else Place(f.properties.label ?: text, LatLng(c[1], c[0]))
        }
    }

    companion object {
        /** api.openrouteservice.org saiu do ar em 24/11/2026; a mesma chave vale aqui. */
        val DEFAULT_BASE_URL: HttpUrl = "https://api.heigit.org/".toHttpUrl()
        const val SERVICE = "OpenRouteService"
        const val DEFAULT_SPEED_KMH = 50.0
    }
}

@Serializable private class OrsRouteResponse(val features: List<OrsRouteFeature> = emptyList())
@Serializable private class OrsRouteFeature(val geometry: OrsLine, val properties: OrsRouteProps = OrsRouteProps())
@Serializable private class OrsLine(val coordinates: List<List<Double>> = emptyList())
@Serializable private class OrsRouteProps(val segments: List<OrsSegment> = emptyList())
@Serializable private class OrsSegment(val steps: List<OrsStep> = emptyList())
@Serializable private class OrsStep(
    val distance: Double = 0.0,
    val duration: Double = 0.0,
    @SerialName("way_points") val wayPoints: List<Int> = emptyList(),
)

@Serializable private class OrsGeocodeResponse(val features: List<OrsPlaceFeature> = emptyList())
@Serializable private class OrsPlaceFeature(val geometry: OrsPoint, val properties: OrsPlaceProps = OrsPlaceProps())
@Serializable private class OrsPoint(val coordinates: List<Double> = emptyList())
@Serializable private class OrsPlaceProps(val label: String? = null)
