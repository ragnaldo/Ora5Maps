package br.ora5maps.app.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import br.ora5maps.core.car.CarOverrides
import br.ora5maps.core.car.CarProfile
import br.ora5maps.core.car.Ora5
import br.ora5maps.core.car.Ora5Version
import br.ora5maps.core.car.with
import br.ora5maps.core.station.StationFilter
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable

/** Ajustes do dono. Chaves de API ficam só aqui, no celular. */
@Serializable
data class AppSettings(
    val ocmKey: String = "",
    val orsKey: String = "",
    val priceDc: Double = 2.0,
    val priceAc: Double = 1.0,
    val reservePct: Double = 15.0,
    val maxChargePct: Double = 80.0,
    val filter: StationFilter = StationFilter(),
    val version: Ora5Version = Ora5Version.BEV58,
    val overrides: Map<Ora5Version, CarOverrides> = emptyMap(),
    val lastSocPct: Double = 80.0,
    val carPhotoPath: String? = null,
    val carMapOwn: Boolean = true,
)

class SettingsStore(
    private val store: DataStore<Preferences>,
    private val defaultOcmKey: String = "",
    private val defaultOrsKey: String = "",
) {
    private val key = stringPreferencesKey("settings")

    /** Chaves embutidas no APK (keys.properties) valem enquanto o dono não digitar outras. */
    private fun withDefaults(s: AppSettings) =
        s.copy(ocmKey = s.ocmKey.ifBlank { defaultOcmKey }, orsKey = s.orsKey.ifBlank { defaultOrsKey })

    val settings: Flow<AppSettings> = store.data.map { p ->
        withDefaults(p[key]?.let { runCatching { appJson.decodeFromString<AppSettings>(it) }.getOrNull() } ?: AppSettings())
    }

    suspend fun update(f: (AppSettings) -> AppSettings) {
        store.edit { p ->
            val cur = p[key]?.let { runCatching { appJson.decodeFromString<AppSettings>(it) }.getOrNull() } ?: AppSettings()
            p[key] = appJson.encodeToString(AppSettings.serializer(), f(cur))
        }
    }

    /** Perfil do carro escolhido, com as edições do dono. */
    fun car(s: AppSettings): CarProfile = Ora5.preset(s.version).with(s.overrides[s.version] ?: CarOverrides())
}
