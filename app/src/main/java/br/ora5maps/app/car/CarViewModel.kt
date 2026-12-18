package br.ora5maps.app.car

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.ora5maps.app.data.AppSettings
import br.ora5maps.app.data.CalibrationStore
import br.ora5maps.app.data.SettingsStore
import br.ora5maps.app.trip.TripSession
import br.ora5maps.core.car.CarOverrides
import br.ora5maps.core.car.CarProfile
import br.ora5maps.core.car.Ora5Version
import br.ora5maps.core.energy.Calibration
import br.ora5maps.core.energy.TripRecord
import br.ora5maps.core.energy.TripRecords
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

const val PHOTO_FILE = "ora5_photo.jpg"

data class CarUi(
    val version: Ora5Version,
    val car: CarProfile,
    val inmetroKm: Double,
    val todayKm: Int,
    val factor: Double,
    val trips: Int,
    val history: List<TripRecord>,
    val photo: String?,
)

/** O que o dono anotou de uma viagem real. */
sealed interface RegisterInput {
    val km: Double
    data class KmPerKwh(override val km: Double, val kmPerKwh: Double) : RegisterInput
    data class KwhPer100(override val km: Double, val kwhPer100: Double) : RegisterInput
    data class Soc(override val km: Double, val startPct: Double, val endPct: Double) : RegisterInput
}

class CarViewModel(
    private val settings: SettingsStore,
    private val calibration: CalibrationStore,
    private val trip: TripSession,
    context: Context,
    private val now: () -> Long = System::currentTimeMillis,
) : ViewModel() {
    private val app = context.applicationContext

    private fun build(s: AppSettings, records: List<TripRecord>): CarUi {
        val car = settings.car(s)
        val factor = Calibration.factor(records)
        return CarUi(
            version = s.version,
            car = car,
            inmetroKm = car.inmetroKm,
            todayKm = (car.usableKwh / (car.baseKwhPerKm * factor)).roundToInt(),
            factor = factor,
            trips = records.size,
            history = records.sortedByDescending { it.epochMs },
            photo = s.carPhotoPath,
        )
    }

    val ui: StateFlow<CarUi> = combine(settings.settings, calibration.records, ::build)
        .stateIn(viewModelScope, SharingStarted.Eagerly, build(AppSettings(), emptyList()))

    fun setVersion(v: Ora5Version) {
        viewModelScope.launch { settings.update { it.copy(version = v) } }
    }

    /** Ficha editada vale só para a versão escolhida. */
    fun edit(o: CarOverrides) {
        viewModelScope.launch { settings.update { it.copy(overrides = it.overrides + (it.version to o)) } }
    }

    fun setPhoto(uri: Uri) {
        viewModelScope.launch {
            val path = withContext(Dispatchers.IO) {
                runCatching {
                    val dest = File(app.filesDir, PHOTO_FILE)
                    app.contentResolver.openInputStream(uri)!!.use { input -> dest.outputStream().use { input.copyTo(it) } }
                    dest.absolutePath
                }.getOrNull()
            } ?: return@launch
            settings.update { it.copy(carPhotoPath = path) }
        }
    }

    fun registerTrip(input: RegisterInput) {
        viewModelScope.launch {
            val s = settings.settings.first()
            val car = settings.car(s)
            val perKm = trip.active.value?.plan?.let { p -> if (p.distanceKm > 0) p.rawKwhNoFactor / p.distanceKm else null }
                ?: trip.lastRawKwhPerKm(now())
                ?: car.baseKwhPerKm
            val predicted = input.km * perKm
            val t = now()
            val record = when (input) {
                is RegisterInput.KmPerKwh -> TripRecords.fromKmPerKwh(t, input.km, input.kmPerKwh, predicted)
                is RegisterInput.KwhPer100 -> TripRecords.fromKwhPer100(t, input.km, input.kwhPer100, predicted)
                is RegisterInput.Soc -> TripRecords.fromSoc(t, input.km, input.startPct, input.endPct, car.usableKwh, predicted)
            }
            calibration.add(record)
        }
    }
}
