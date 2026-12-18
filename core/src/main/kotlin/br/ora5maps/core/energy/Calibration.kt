package br.ora5maps.core.energy

import kotlinx.serialization.Serializable

/** Viagem real registrada. [predictedKwh] é a previsão sem o fator pessoal. */
@Serializable
data class TripRecord(val epochMs: Long, val distanceKm: Double, val predictedKwh: Double, val actualKwh: Double)

object TripRecords {
    fun fromKmPerKwh(epochMs: Long, distanceKm: Double, kmPerKwh: Double, predictedKwh: Double) =
        TripRecord(epochMs, distanceKm, predictedKwh, distanceKm / kmPerKwh)

    fun fromKwhPer100(epochMs: Long, distanceKm: Double, kwhPer100: Double, predictedKwh: Double) =
        TripRecord(epochMs, distanceKm, predictedKwh, distanceKm * kwhPer100 / 100.0)

    fun fromSoc(
        epochMs: Long, distanceKm: Double, socStartPct: Double, socEndPct: Double,
        usableKwh: Double, predictedKwh: Double,
    ) = TripRecord(epochMs, distanceKm, predictedKwh, usableKwh * (socStartPct - socEndPct) / 100.0)
}

/** Fator pessoal: média de real ÷ previsto, pesando distância e recência. */
object Calibration {
    const val MIN_KM = 20.0
    const val DECAY = 0.8
    const val MIN_FACTOR = 0.8
    const val MAX_FACTOR = 1.5

    fun factor(records: List<TripRecord>): Double {
        val valid = records
            .filter { it.distanceKm >= MIN_KM && it.predictedKwh > 0 && it.actualKwh > 0 }
            .sortedByDescending { it.epochMs }
        if (valid.isEmpty()) return 1.0
        var num = 0.0
        var den = 0.0
        var recency = 1.0
        for (r in valid) {
            val w = r.distanceKm * recency
            num += w * (r.actualKwh / r.predictedKwh)
            den += w
            recency *= DECAY
        }
        return (num / den).coerceIn(MIN_FACTOR, MAX_FACTOR)
    }
}
