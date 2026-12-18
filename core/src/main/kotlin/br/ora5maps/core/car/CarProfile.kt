package br.ora5maps.core.car

import br.ora5maps.core.station.ConnectorType
import kotlinx.serialization.Serializable
import kotlin.math.max
import kotlin.math.min

@Serializable
enum class Ora5Version { BEV58, BEV45 }

@Serializable
data class CarProfile(
    val version: Ora5Version,
    val nominalKwh: Double,
    val inmetroKm: Double,
    val wltpKm: Double,
    val dcPeakKw: Double,
    val acObcKw: Double,
    val massKg: Double,
    val cdA: Double,
    val batteryHealthPct: Double = 100.0,
    val dcCurve: ChargeCurve,
    val connectors: Set<ConnectorType>,
) {
    /** Energia utilizável hoje: nominal × saúde da bateria. */
    val usableKwh: Double get() = nominalKwh * batteryHealthPct / 100.0

    /** Consumo base do Inmetro (kWh/km), sem a saúde da bateria. */
    val baseKwhPerKm: Double get() = nominalKwh / inmetroKm
}

fun CarProfile.kwhBetween(fromPct: Double, toPct: Double): Double = usableKwh * (toPct - fromPct) / 100.0

/** Minutos para ir de [fromPct] a [toPct]. DC segue a curva; AC é constante. */
fun CarProfile.chargeMinutes(fromPct: Double, toPct: Double, stationKw: Double, dc: Boolean): Double {
    if (toPct <= fromPct || stationKw <= 0.0) return 0.0
    if (!dc) {
        val kw = min(stationKw, acObcKw)
        return kwhBetween(fromPct, toPct) / kw * 60.0
    }
    var minutes = 0.0
    for (band in dcCurve.bands) {
        val a = max(fromPct, band.fromPct)
        val b = min(toPct, band.toPct)
        if (b <= a) continue
        val kw = minOf(band.kw, stationKw, dcPeakKw)
        minutes += kwhBetween(a, b) / kw * 60.0
    }
    return minutes
}
