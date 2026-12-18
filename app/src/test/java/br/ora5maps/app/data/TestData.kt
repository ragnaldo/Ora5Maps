package br.ora5maps.app.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import br.ora5maps.core.api.ApiError
import br.ora5maps.core.api.StationSource
import br.ora5maps.core.geo.LatLng
import br.ora5maps.core.station.Connector
import br.ora5maps.core.station.ConnectorType
import br.ora5maps.core.station.Station
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File
import java.nio.file.Files

class FakeOcm : StationSource {
    var result: List<Station> = emptyList()
    var error: ApiError? = null
    var calls = 0
    override suspend fun stationsBrazil(maxResults: Int): List<Station> {
        calls++
        error?.let { throw it }
        return result
    }
}

fun testStation(id: String, kw: Double? = 120.0, pos: LatLng = LatLng(-23.0, -46.0), name: String = "Posto $id", operator: String? = null) =
    Station(
        id = id, name = name, operator = operator, pos = pos, address = "Rua A, 1",
        connectors = listOf(Connector(ConnectorType.CCS2, kw, 2, true)), priceText = null, pricePerKwh = null,
        operational = true, lastVerifiedEpochMs = null,
    )

fun tempPrefs(name: String = "prefs"): DataStore<Preferences> {
    val dir: File = Files.createTempDirectory("ora5").toFile()
    return PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + SupervisorJob())) {
        File(dir, "$name.preferences_pb")
    }
}

/** Room em memória com executores diretos: Flows emitem na hora (testes determinísticos). */
fun testDb(): AppDatabase = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
    .allowMainThreadQueries()
    .setQueryExecutor { it.run() }
    .setTransactionExecutor { it.run() }
    .build()
