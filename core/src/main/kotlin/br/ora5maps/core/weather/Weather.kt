package br.ora5maps.core.weather

import br.ora5maps.core.api.WeatherSample
import br.ora5maps.core.energy.Conditions
import br.ora5maps.core.geo.Geo
import br.ora5maps.core.geo.LatLng
import br.ora5maps.core.route.Route
import br.ora5maps.core.route.Segment
import br.ora5maps.core.route.positionAt
import kotlin.math.cos

object Weather {
    const val RAIN_MM = 0.5

    /** Vento contra no rumo [headingDeg]; negativo = vento a favor. [windFromDeg] é de onde o vento vem. */
    fun headwindKmh(headingDeg: Double, windKmh: Double, windFromDeg: Double): Double =
        windKmh * cos(Math.toRadians(windFromDeg - headingDeg))

    /** Pontos a cada [everyKm] (mais o destino) com o horário estimado de passagem, sem paradas. */
    fun samplePoints(route: Route, departureEpochMs: Long, everyKm: Double = 50.0): List<Pair<LatLng, Long>> {
        if (route.points.isEmpty()) return emptyList()
        val cum = route.cumulativeKm
        val minutes = DoubleArray(route.points.size)
        for (i in 1 until route.points.size) {
            val v = route.points[i - 1].speedKmh.takeIf { it > 0 } ?: 50.0
            minutes[i] = minutes[i - 1] + (cum[i] - cum[i - 1]) / v * 60.0
        }
        fun minutesAt(km: Double): Double {
            val i = cum.indexOfFirst { it >= km }.let { if (it <= 0) return minutes[maxOf(it, 0)] else it }
            val t = (km - cum[i - 1]) / (cum[i] - cum[i - 1]).coerceAtLeast(1e-9)
            return minutes[i - 1] + (minutes[i] - minutes[i - 1]) * t
        }
        val kms = generateSequence(0.0) { it + everyKm }.takeWhile { it < route.distanceKm }.toList() + route.distanceKm
        return kms.map { km -> route.positionAt(km) to departureEpochMs + (minutesAt(km) * 60_000).toLong() }
    }

    /** Clima do trecho pela amostra mais próxima; sem amostras, condições de referência. */
    fun conditionsFor(seg: Segment, samples: List<WeatherSample>): Conditions {
        val s = samples.minByOrNull { Geo.distanceKm(it.pos, seg.mid) } ?: return Conditions()
        return Conditions(
            tempC = s.tempC,
            headwindKmh = headwindKmh(seg.headingDeg, s.windKmh, s.windFromDeg),
            raining = s.precipMm >= RAIN_MM,
        )
    }
}
