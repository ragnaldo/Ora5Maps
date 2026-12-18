package br.ora5maps.app.car

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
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
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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

/** Lado maior da foto guardada no celular. */
const val PHOTO_MAX_PX = 1600

/** Maior potência de 2 que ainda deixa o lado maior com pelo menos [targetPx]. */
fun sampleSizeFor(width: Int, height: Int, targetPx: Int): Int {
    val longest = maxOf(width, height)
    var s = 1
    while (longest / (s * 2) >= targetPx) s *= 2
    return s
}

/** Lê a imagem já reduzida para cerca de [targetPx] no lado maior (não estoura memória). */
fun decodeSampled(path: String, targetPx: Int): Bitmap? {
    val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, b)
    if (b.outWidth <= 0 || b.outHeight <= 0) return null
    return BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sampleSizeFor(b.outWidth, b.outHeight, targetPx) })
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
                runCatching { savePhoto(uri) }.getOrNull()
            } ?: return@launch
            settings.update { it.copy(carPhotoPath = path) }
        }
    }

    /** Copia a foto já reduzida (JPEG, lado maior [PHOTO_MAX_PX]); não sendo imagem, `null`. */
    private fun savePhoto(uri: Uri): String? {
        val r = app.contentResolver
        val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        r.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, b) }
        if (b.outWidth <= 0 || b.outHeight <= 0) return null
        val opts = BitmapFactory.Options().apply { inSampleSize = sampleSizeFor(b.outWidth, b.outHeight, PHOTO_MAX_PX) }
        val decoded = r.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, opts) } ?: return null
        val longest = maxOf(decoded.width, decoded.height)
        val bmp = if (longest <= PHOTO_MAX_PX) decoded else {
            val k = PHOTO_MAX_PX.toFloat() / longest
            Bitmap.createScaledBitmap(decoded, (decoded.width * k).roundToInt(), (decoded.height * k).roundToInt(), true)
        }
        val tmp = File(app.filesDir, "$PHOTO_FILE.tmp")
        tmp.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        val dest = File(app.filesDir, PHOTO_FILE)
        if (!tmp.renameTo(dest)) { tmp.copyTo(dest, overwrite = true); tmp.delete() }
        return dest.absolutePath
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
