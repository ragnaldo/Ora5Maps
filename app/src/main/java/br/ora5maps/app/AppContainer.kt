package br.ora5maps.app

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import br.ora5maps.app.data.AppDatabase
import br.ora5maps.app.data.CalibrationStore
import br.ora5maps.app.data.SettingsStore
import br.ora5maps.app.data.StationRepository
import br.ora5maps.app.map.FusedLocationSource
import br.ora5maps.app.map.LocationSource
import br.ora5maps.app.trip.TripSession
import br.ora5maps.core.api.OcmClient
import br.ora5maps.core.api.OpenMeteoClient
import br.ora5maps.core.api.OrsClient
import br.ora5maps.core.api.RouteService
import br.ora5maps.core.api.StationSource
import br.ora5maps.core.api.WeatherService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/** Dependências do app. Interface para os testes trocarem por falsos. */
interface AppContainer {
    val settings: SettingsStore
    val calibration: CalibrationStore
    val stations: StationRepository
    val http: OkHttpClient
    fun ocm(key: String): StationSource
    fun ors(key: String): RouteService
    val meteo: WeatherService
    val location: LocationSource
    val trip: TripSession
}

class DefaultAppContainer(context: Context) : AppContainer {
    private val app = context.applicationContext
    private val ioScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    override val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()

    private val db = Room.databaseBuilder(app, AppDatabase::class.java, "ora5maps.db").build()

    override val settings = SettingsStore(
        PreferenceDataStoreFactory.create(scope = ioScope) { app.preferencesDataStoreFile("settings") },
        defaultOcmKey = BuildConfig.DEFAULT_OCM_KEY,
        defaultOrsKey = BuildConfig.DEFAULT_ORS_KEY,
    )
    override val calibration = CalibrationStore(
        PreferenceDataStoreFactory.create(scope = ioScope) { app.preferencesDataStoreFile("calibration") }
    )
    override val stations = StationRepository(db.stations()) { ocm(it) }

    override fun ocm(key: String): StationSource = OcmClient(http, key)
    override fun ors(key: String): RouteService = OrsClient(http, key)
    override val meteo: WeatherService = OpenMeteoClient(http)
    override val location: LocationSource = FusedLocationSource(app)
    override val trip: TripSession by lazy {
        TripSession(PreferenceDataStoreFactory.create(scope = ioScope) { app.preferencesDataStoreFile("trip") }, this)
    }
}
