package br.ora5maps.core.car

import kotlinx.serialization.Serializable

/** O que o dono mudou na ficha do carro; `null` mantém o valor de fábrica. */
@Serializable
data class CarOverrides(
    val nominalKwh: Double? = null,
    val batteryHealthPct: Double? = null,
    val inmetroKm: Double? = null,
    val dcPeakKw: Double? = null,
    val acObcKw: Double? = null,
    val massKg: Double? = null,
    val cdA: Double? = null,
    val dcCurve: ChargeCurve? = null,
)

fun CarProfile.with(o: CarOverrides): CarProfile = copy(
    nominalKwh = o.nominalKwh ?: nominalKwh,
    batteryHealthPct = o.batteryHealthPct ?: batteryHealthPct,
    inmetroKm = o.inmetroKm ?: inmetroKm,
    dcPeakKw = o.dcPeakKw ?: dcPeakKw,
    acObcKw = o.acObcKw ?: acObcKw,
    massKg = o.massKg ?: massKg,
    cdA = o.cdA ?: cdA,
    dcCurve = o.dcCurve ?: dcCurve,
)
