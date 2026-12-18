package br.ora5maps.core.api

import br.ora5maps.core.geo.LatLng
import br.ora5maps.core.station.Connector
import br.ora5maps.core.station.ConnectorType
import br.ora5maps.core.station.PriceParser
import br.ora5maps.core.station.Station
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.decodeFromStream
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.time.Instant

/** Postos do Brasil no Open Charge Map (chave no header `X-API-Key`). */
class OcmClient(
    private val http: OkHttpClient,
    private val apiKey: String,
    private val baseUrl: HttpUrl = "https://api.openchargemap.io/v3/".toHttpUrl(),
) : StationSource {

    @OptIn(ExperimentalSerializationApi::class)
    override suspend fun stationsBrazil(maxResults: Int): List<Station> {
        val url = baseUrl.newBuilder()
            .addPathSegment("poi")
            .addQueryParameter("countrycode", "BR")
            .addQueryParameter("maxresults", maxResults.toString())
            .addQueryParameter("compact", "false")
            .addQueryParameter("verbose", "false")
            .addQueryParameter("output", "json")
            .build()
        val req = Request.Builder().url(url).header("X-API-Key", apiKey).build()
        val pois = http.fetch(req, SERVICE) { body -> apiJson.decodeFromStream<List<OcmPoi>>(body.byteStream()) }
        return pois.mapNotNull { it.toStation() }
    }

    companion object {
        const val SERVICE = "Open Charge Map"
        private const val DC_CURRENT = 30

        /** CurrentTypeID 30 = DC; sem ele, conector só-DC ou nível 3 (carga rápida) também contam. */
        fun isDc(currentTypeId: Int?, levelId: Int?, type: ConnectorType): Boolean = when (currentTypeId) {
            30 -> true
            null -> type in DC_ONLY || levelId == 3
            else -> false
        }

        private val DC_ONLY = setOf(ConnectorType.CCS1, ConnectorType.CCS2, ConnectorType.CHADEMO)

        fun connectorType(id: Int?, title: String?): ConnectorType = when (id) {
            33 -> ConnectorType.CCS2
            25, 1036 -> ConnectorType.TYPE2
            2 -> ConnectorType.CHADEMO
            1 -> ConnectorType.TYPE1
            32 -> ConnectorType.CCS1
            else -> {
                val t = title.orEmpty()
                when {
                    t.contains("GB", ignoreCase = false) -> ConnectorType.GBT
                    t.contains("CCS") && t.contains("Type 2") -> ConnectorType.CCS2
                    t.contains("Type 2") -> ConnectorType.TYPE2
                    else -> ConnectorType.OTHER
                }
            }
        }
    }
}

@Serializable
private class OcmPoi(
    @SerialName("ID") val id: Long,
    @SerialName("UsageCost") val usageCost: String? = null,
    @SerialName("DateLastVerified") val dateLastVerified: String? = null,
    @SerialName("OperatorInfo") val operatorInfo: OcmTitle? = null,
    @SerialName("StatusType") val statusType: OcmStatus? = null,
    @SerialName("AddressInfo") val address: OcmAddress? = null,
    @SerialName("Connections") val connections: List<OcmConnection> = emptyList(),
) {
    fun toStation(): Station? {
        val a = address ?: return null
        val lat = a.latitude ?: return null
        val lon = a.longitude ?: return null
        val town = listOfNotNull(a.town, a.state).filter { it.isNotBlank() }.joinToString(" - ")
        return Station(
            id = "ocm-$id",
            name = a.title?.takeIf { it.isNotBlank() } ?: "Eletroposto",
            operator = operatorInfo?.title,
            pos = LatLng(lat, lon),
            address = listOfNotNull(a.line1, town.ifBlank { null }).joinToString(", "),
            connectors = connections.map { c ->
                Connector(
                    type = OcmClient.connectorType(c.typeId, c.type?.title),
                    kw = c.powerKw?.takeIf { it > 0 },
                    count = c.quantity ?: 1,
                    dc = OcmClient.isDc(c.currentTypeId, c.levelId, OcmClient.connectorType(c.typeId, c.type?.title)),
                )
            },
            priceText = usageCost,
            pricePerKwh = PriceParser.perKwh(usageCost),
            operational = statusType?.isOperational,
            lastVerifiedEpochMs = dateLastVerified?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() },
        )
    }
}

@Serializable
private class OcmTitle(@SerialName("Title") val title: String? = null)

@Serializable
private class OcmStatus(@SerialName("IsOperational") val isOperational: Boolean? = null)

@Serializable
private class OcmAddress(
    @SerialName("Title") val title: String? = null,
    @SerialName("AddressLine1") val line1: String? = null,
    @SerialName("Town") val town: String? = null,
    @SerialName("StateOrProvince") val state: String? = null,
    @SerialName("Latitude") val latitude: Double? = null,
    @SerialName("Longitude") val longitude: Double? = null,
)

@Serializable
private class OcmConnection(
    @SerialName("ConnectionTypeID") val typeId: Int? = null,
    @SerialName("ConnectionType") val type: OcmTitle? = null,
    @SerialName("PowerKW") val powerKw: Double? = null,
    @SerialName("Quantity") val quantity: Int? = null,
    @SerialName("CurrentTypeID") val currentTypeId: Int? = null,
    @SerialName("LevelID") val levelId: Int? = null,
)
