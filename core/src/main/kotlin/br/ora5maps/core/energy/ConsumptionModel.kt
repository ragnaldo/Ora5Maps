package br.ora5maps.core.energy

import br.ora5maps.core.car.CarProfile
import br.ora5maps.core.geo.LatLng
import br.ora5maps.core.route.Segment
import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Clima num trecho. [headwindKmh] já é o vento contra no rumo do trecho (negativo = a favor). */
@Serializable
data class Conditions(val tempC: Double = 25.0, val headwindKmh: Double = 0.0, val raining: Boolean = false)

/** Carga e jeito de dirigir. [extraKg] = pessoas × 75 + bagagem. */
@Serializable
data class TripLoad(val extraKg: Double = 75.0, val pacePct: Double = 0.0, val cruiseMaxKmh: Double = 110.0)

/**
 * Modelo físico de consumo (spec, seção 8), calibrado para reproduzir o Inmetro
 * no ciclo de referência: plano, 25 °C, sem vento, seco, só o motorista,
 * 30% da distância a 40 km/h e 70% a 110 km/h.
 */
class ConsumptionModel(val car: CarProfile, val personalFactor: Double = 1.0) {

    companion object {
        const val G = 9.81
        const val RHO = 1.2
        const val CRR = 0.011
        const val RAIN_CRR_FACTOR = 1.15
        const val ETA_DRIVE = 0.90
        const val ETA_REGEN = 0.65
        private const val J_PER_KWH = 3_600_000.0

        /** Potência dos auxiliares (kW): ar-condicionado no calor, aquecimento e bateria fria no frio. */
        fun auxKw(tempC: Double): Double = 0.3 + 0.08 * max(0.0, tempC - 22.0) + 0.15 * max(0.0, 10.0 - tempC)
    }

    val kRef: Double = run {
        val ref = 0.3 * rawKwhPerKm(40.0, TripLoad(), Conditions()) + 0.7 * rawKwhPerKm(110.0, TripLoad(), Conditions())
        car.baseKwhPerKm / ref
    }

    fun effectiveSpeedKmh(roadKmh: Double, load: TripLoad): Double =
        min(roadKmh * (1.0 + load.pacePct / 100.0), load.cruiseMaxKmh)

    fun segmentKwh(seg: Segment, load: TripLoad, cond: Conditions): Double =
        rawSegmentKwh(seg, load, cond) * kRef * personalFactor

    fun segmentMinutes(seg: Segment, load: TripLoad): Double {
        val v = effectiveSpeedKmh(seg.speedKmh, load)
        return if (v > 0) seg.lengthKm / v * 60.0 else 0.0
    }

    fun kwhPerKm(
        speedKmh: Double,
        slopePct: Double = 0.0,
        load: TripLoad = TripLoad(),
        cond: Conditions = Conditions(),
    ): Double = segmentKwh(unitSegment(speedKmh, slopePct), load, cond)

    private fun unitSegment(speedKmh: Double, slopePct: Double) =
        Segment(0.0, 1.0, slopePct * 10.0, 0.0, speedKmh, LatLng(0.0, 0.0))

    private fun rawKwhPerKm(speedKmh: Double, load: TripLoad, cond: Conditions) =
        rawSegmentKwh(unitSegment(speedKmh, 0.0), load, cond)

    private fun rawSegmentKwh(seg: Segment, load: TripLoad, cond: Conditions): Double {
        val massKg = car.massKg + load.extraKg
        val dM = seg.lengthKm * 1000.0
        val vKmh = effectiveSpeedKmh(seg.speedKmh, load)
        val air = (vKmh + cond.headwindKmh) / 3.6
        val crr = if (cond.raining) CRR * RAIN_CRR_FACTOR else CRR
        val wheelsJ = massKg * G * crr * dM +
            0.5 * RHO * car.cdA * air * abs(air) * dM +
            massKg * G * seg.climbM
        val batteryJ = if (wheelsJ >= 0) wheelsJ / ETA_DRIVE else -abs(wheelsJ) * ETA_REGEN
        val hours = if (vKmh > 0) seg.lengthKm / vKmh else 0.0
        val auxJ = auxKw(cond.tempC) * 1000.0 * hours * 3600.0
        return (batteryJ + auxJ) / J_PER_KWH
    }
}
