package br.ora5maps.app.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import br.ora5maps.core.energy.Calibration
import br.ora5maps.core.energy.TripRecord
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.ListSerializer

/** Histórico de viagens reais e o fator pessoal de consumo. */
class CalibrationStore(private val store: DataStore<Preferences>) {
    private val key = stringPreferencesKey("trip_records")
    private val serializer = ListSerializer(TripRecord.serializer())

    private fun decode(s: String?): List<TripRecord> =
        s?.let { runCatching { appJson.decodeFromString(serializer, it) }.getOrNull() } ?: emptyList()

    val records: Flow<List<TripRecord>> = store.data.map { decode(it[key]) }
    val factor: Flow<Double> = records.map { Calibration.factor(it) }

    suspend fun add(r: TripRecord) {
        store.edit { p -> p[key] = appJson.encodeToString(serializer, decode(p[key]) + r) }
    }
}
