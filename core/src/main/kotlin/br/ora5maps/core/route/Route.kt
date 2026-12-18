package br.ora5maps.core.route

import br.ora5maps.core.geo.Geo
import br.ora5maps.core.geo.LatLng
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot

/** Ponto da rota; [speedKmh] vale deste ponto até o próximo. */
@Serializable
data class RoutePoint(val pos: LatLng, val eleM: Double, val speedKmh: Double)

@Serializable
data class Route(val points: List<RoutePoint>) {
    @Transient
    val cumulativeKm: List<Double> = buildList {
        var acc = 0.0
        points.forEachIndexed { i, p ->
            if (i > 0) acc += Geo.distanceKm(points[i - 1].pos, p.pos)
            add(acc)
        }
    }

    val distanceKm: Double get() = cumulativeKm.lastOrNull() ?: 0.0
}

/** Pedaço da rota com subida (com sinal), rumo e velocidade média. */
@Serializable
data class Segment(
    val startKm: Double,
    val lengthKm: Double,
    val climbM: Double,
    val headingDeg: Double,
    val speedKmh: Double,
    val mid: LatLng,
)

@Serializable
data class Projection(val routeKm: Double, val offsetKm: Double)

/** Junta pontos consecutivos em trechos de ~[targetKm]. */
fun Route.segments(targetKm: Double = 1.0): List<Segment> {
    if (points.size < 2) return emptyList()
    val out = mutableListOf<Segment>()
    var startIdx = 0
    var len = 0.0
    var speedKm = 0.0
    fun emit(endIdx: Int) {
        val a = points[startIdx]
        val b = points[endIdx]
        val startKm = cumulativeKm[startIdx]
        out += Segment(
            startKm = startKm,
            lengthKm = len,
            climbM = b.eleM - a.eleM,
            headingDeg = Geo.bearingDeg(a.pos, b.pos),
            speedKmh = if (len > 0) speedKm / len else a.speedKmh,
            mid = positionAt(startKm + len / 2),
        )
    }
    for (i in 0 until points.size - 1) {
        val d = cumulativeKm[i + 1] - cumulativeKm[i]
        len += d
        speedKm += d * points[i].speedKmh
        if (len >= targetKm) {
            emit(i + 1)
            startIdx = i + 1; len = 0.0; speedKm = 0.0
        }
    }
    if (len > 0) {
        val last = points.size - 1
        if (len < targetKm / 2 && out.isNotEmpty()) {
            // Sobra curta: junta ao trecho anterior.
            val prev = out.removeAt(out.size - 1)
            startIdx = points.indices.first { cumulativeKm[it] >= prev.startKm - 1e-9 }
            speedKm += prev.speedKmh * prev.lengthKm
            len += prev.lengthKm
        }
        emit(last)
    }
    return out
}

private fun Route.edgeAt(km: Double): Int {
    if (points.size < 2) return 0
    val k = km.coerceIn(0.0, distanceKm)
    var lo = 0
    var hi = points.size - 2
    while (lo < hi) {
        val mid = (lo + hi + 1) / 2
        if (cumulativeKm[mid] <= k) lo = mid else hi = mid - 1
    }
    return lo
}

private fun lerp(a: Double, b: Double, t: Double) = a + (b - a) * t

fun Route.positionAt(km: Double): LatLng {
    if (points.size < 2) return points.first().pos
    val i = edgeAt(km)
    val len = cumulativeKm[i + 1] - cumulativeKm[i]
    val t = if (len > 0) ((km - cumulativeKm[i]) / len).coerceIn(0.0, 1.0) else 0.0
    val a = points[i].pos
    val b = points[i + 1].pos
    return LatLng(lerp(a.lat, b.lat, t), lerp(a.lon, b.lon, t))
}

/** Rota a partir do km [km] até o fim. */
fun Route.sliceFrom(km: Double): Route {
    if (points.size < 2 || km <= 0.0) return this
    val i = edgeAt(km)
    val len = cumulativeKm[i + 1] - cumulativeKm[i]
    val t = if (len > 0) ((km - cumulativeKm[i]) / len).coerceIn(0.0, 1.0) else 0.0
    val a = points[i]
    val b = points[i + 1]
    val head = RoutePoint(positionAt(km), lerp(a.eleM, b.eleM, t), a.speedKmh)
    val tail = points.subList(i + 1, points.size)
    return Route(if (t >= 1.0) tail else listOf(head) + tail)
}

/** Projeta [p] no trecho mais próximo da rota (aproximação plana local). */
fun Route.project(p: LatLng): Projection {
    if (points.size < 2) return Projection(0.0, Geo.distanceKm(p, points.first().pos))
    val kmPerDegLat = Geo.EARTH_RADIUS_KM * PI / 180.0
    val kmPerDegLon = kmPerDegLat * cos(p.lat * PI / 180.0)
    fun x(q: LatLng) = (q.lon - p.lon) * kmPerDegLon
    fun y(q: LatLng) = (q.lat - p.lat) * kmPerDegLat
    var best = Projection(0.0, Double.MAX_VALUE)
    for (i in 0 until points.size - 1) {
        val ax = x(points[i].pos); val ay = y(points[i].pos)
        val bx = x(points[i + 1].pos); val by = y(points[i + 1].pos)
        val dx = bx - ax; val dy = by - ay
        val l2 = dx * dx + dy * dy
        val t = if (l2 > 0) (-(ax * dx + ay * dy) / l2).coerceIn(0.0, 1.0) else 0.0
        val d = hypot(ax + t * dx, ay + t * dy)
        if (d < best.offsetKm) {
            val edgeKm = cumulativeKm[i + 1] - cumulativeKm[i]
            best = Projection(cumulativeKm[i] + t * edgeKm, d)
        }
    }
    return best
}
