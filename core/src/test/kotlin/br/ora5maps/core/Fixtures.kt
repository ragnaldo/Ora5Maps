package br.ora5maps.core

import br.ora5maps.core.geo.Geo
import br.ora5maps.core.geo.LatLng
import br.ora5maps.core.route.Route
import br.ora5maps.core.route.RoutePoint
import kotlin.math.PI
import kotlin.math.cos

private const val KM_PER_DEG = 6371.0088 * PI / 180.0

object Fixtures {
    val START = LatLng(-23.55, -46.63)

    /** Linha reta para o norte a partir de [START]. */
    fun straightRoute(
        km: Double,
        speedKmh: Double = 100.0,
        stepKm: Double = 0.5,
        eleAtKm: (Double) -> Double = { 0.0 },
    ): Route {
        val n = Math.round(km / stepKm).toInt()
        return Route((0..n).map { i ->
            val d = i * stepKm
            RoutePoint(LatLng(START.lat + d / KM_PER_DEG, START.lon), eleAtKm(d), speedKmh)
        })
    }
}

/** Só para testes: desloca um ponto alguns km para leste/norte. */
fun Geo.offset(p: LatLng, eastKm: Double = 0.0, northKm: Double = 0.0): LatLng =
    LatLng(p.lat + northKm / KM_PER_DEG, p.lon + eastKm / (KM_PER_DEG * cos(p.lat * PI / 180.0)))
