package br.ora5maps.app.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.TypeConverter
import br.ora5maps.core.geo.LatLng
import br.ora5maps.core.station.Connector
import br.ora5maps.core.station.Station
import kotlinx.serialization.builtins.ListSerializer

@Entity(tableName = "stations")
data class StationEntity(
    @PrimaryKey val id: String,
    val name: String,
    val operator: String?,
    val lat: Double,
    val lon: Double,
    val address: String,
    val connectors: List<Connector>,
    val priceText: String?,
    val pricePerKwh: Double?,
    val operational: Boolean?,
    val lastVerifiedEpochMs: Long?,
    val isManual: Boolean,
    val isFavorite: Boolean,
) {
    fun toStation() = Station(
        id, name, operator, LatLng(lat, lon), address, connectors, priceText, pricePerKwh,
        operational, lastVerifiedEpochMs, isManual, isFavorite,
    )

    companion object {
        fun from(s: Station) = StationEntity(
            s.id, s.name, s.operator, s.pos.lat, s.pos.lon, s.address, s.connectors, s.priceText,
            s.pricePerKwh, s.operational, s.lastVerifiedEpochMs, s.isManual, s.isFavorite,
        )
    }
}

/** Conectores guardados como JSON numa coluna. */
class Converters {
    private val serializer = ListSerializer(Connector.serializer())

    @TypeConverter fun connectorsToJson(list: List<Connector>): String = appJson.encodeToString(serializer, list)
    @TypeConverter fun jsonToConnectors(s: String): List<Connector> =
        runCatching { appJson.decodeFromString(serializer, s) }.getOrDefault(emptyList())
}
