package br.ora5maps.core.plan

import br.ora5maps.core.car.CHARGING_LOSS
import br.ora5maps.core.car.chargeMinutes
import br.ora5maps.core.energy.Conditions
import br.ora5maps.core.energy.ConsumptionModel
import br.ora5maps.core.route.Segment
import br.ora5maps.core.route.segments
import br.ora5maps.core.station.CorridorStation
import kotlin.math.max

/**
 * Planejador por rótulos: percorre origem → postos (em ordem de km) → destino,
 * guardando em cada nó só os rótulos não dominados (menos tempo ou mais carga).
 * Carrega só o que o próximo trecho precisa + reserva, até o teto (80%; 100% na
 * segunda passada, com `above80`).
 */
class TripPlanner(val model: ConsumptionModel) {

    private companion object {
        const val MAX_LABELS = 12
        const val EPS = 1e-9
    }

    fun plan(
        req: PlanRequest,
        corridor: List<CorridorStation>,
        conditionsAt: (Segment) -> Conditions = { Conditions() },
    ): PlanResult {
        val ctx = Context(req, corridor.sortedBy { it.routeKm }, conditionsAt)
        ctx.search(req.maxChargePct)?.let { return ctx.result(it) }
        if (req.maxChargePct < 100.0) ctx.search(100.0)?.let { return ctx.result(it) }
        return ctx.noPath()
    }

    private class Label(
        val node: Int,
        val minutes: Double,
        val arrivalSoc: Double,
        val parent: Label?,
        // Sobre a saída do nó anterior (parent.node) para este:
        val prevDepSoc: Double,
        val prevChargeMin: Double,
        val legKwh: Double,
        val legDriveMin: Double,
    )

    private inner class Context(
        val req: PlanRequest,
        val stations: List<CorridorStation>,
        conditionsAt: (Segment) -> Conditions,
    ) {
        val car = model.car
        val usable = car.usableKwh
        val segs = req.route.segments()
        val distanceKm = req.route.distanceKm

        // Energia (kWh) e tempo (min) acumulados nas divisas dos trechos.
        val kmB = DoubleArray(segs.size + 1)
        val eB = DoubleArray(segs.size + 1)
        val tB = DoubleArray(segs.size + 1)

        init {
            segs.forEachIndexed { i, s ->
                kmB[i + 1] = s.startKm + s.lengthKm
                eB[i + 1] = eB[i] + model.segmentKwh(s, req.load, conditionsAt(s))
                tB[i + 1] = tB[i] + model.segmentMinutes(s, req.load)
            }
        }

        val nodeCount = stations.size + 2
        val dest = nodeCount - 1
        fun km(n: Int) = when (n) { 0 -> 0.0; dest -> distanceKm; else -> stations[n - 1].routeKm }
        fun station(n: Int) = stations[n - 1]
        fun isRequired(n: Int) = n in 1 until dest && station(n).station.id in req.requiredStopIds
        fun override(n: Int): Double? = if (n in 1 until dest) req.targetOverrides[station(n).station.id] else null

        /** Ida ou volta do desvio até o posto (km de estrada). */
        fun detourSideKm(n: Int) = if (n in 1 until dest) station(n).offsetKm * DETOUR_ROAD_FACTOR else 0.0
        val detourKwhPerKm = model.kwhPerKm(DETOUR_SPEED_KMH, load = req.load)

        fun pct(kwh: Double) = kwh / usable * 100.0

        private fun boundaryIndex(k: Double): Int {
            var lo = 0
            var hi = segs.size
            while (lo < hi) {
                val mid = (lo + hi + 1) / 2
                if (kmB[mid] <= k) lo = mid else hi = mid - 1
            }
            return lo
        }

        private fun interp(arr: DoubleArray, k: Double): Double {
            if (segs.isEmpty()) return 0.0
            val i = boundaryIndex(k.coerceIn(0.0, kmB[segs.size]))
            if (i >= segs.size) return arr[segs.size]
            val span = kmB[i + 1] - kmB[i]
            val t = if (span > 0) (k - kmB[i]) / span else 0.0
            return arr[i] + (arr[i + 1] - arr[i]) * t
        }

        fun energyAt(k: Double) = interp(eB, k)
        fun minutesAt(k: Double) = interp(tB, k)

        /** Maior energia acumulada entre os km [a] e [b] (inclusive as pontas). */
        fun maxEnergyBetween(a: Double, b: Double): Double {
            var m = max(energyAt(a), energyAt(b))
            var i = boundaryIndex(a) + 1
            while (i <= segs.size && kmB[i] < b) { m = max(m, eB[i]); i++ }
            return m
        }

        var labels: Array<MutableList<Label>> = emptyArray()

        fun search(cap: Double): Label? {
            labels = Array(nodeCount) { mutableListOf() }
            labels[0] += Label(0, 0.0, req.startSocPct, null, 0.0, 0.0, 0.0, 0.0)
            for (i in 0 until dest) {
                val here = labels[i].toList()
                if (here.isEmpty()) continue
                val maxDep = when (i) { 0 -> req.startSocPct; else -> minOf(100.0, max(cap, override(i) ?: 0.0)) }
                val exitKwh = detourSideKm(i) * detourKwhPerKm
                val kmI = km(i)
                val eI = energyAt(kmI)
                var j = i + 1
                while (j <= dest) {
                    val kmJ = km(j)
                    val routeKwh = energyAt(kmJ) - eI
                    val peakRouteKwh = maxEnergyBetween(kmI, kmJ) - eI
                    val entryKwh = detourSideKm(j) * detourKwhPerKm
                    val legKwh = exitKwh + routeKwh + entryKwh
                    val peakPct = pct(exitKwh + max(peakRouteKwh, routeKwh + entryKwh))
                    val needDep = peakPct + req.reservePct
                    if (pct(exitKwh + peakRouteKwh) + req.reservePct > maxDep + EPS) break // daqui em diante só piora
                    if (needDep <= maxDep + EPS) {
                        val driveMin = minutesAt(kmJ) - minutesAt(kmI) +
                            (detourSideKm(i) + detourSideKm(j)) / DETOUR_SPEED_KMH * 60.0
                        for (l in here) expand(l, j, needDep, legKwh, driveMin)
                    }
                    if (isRequired(j)) break // não pode pular posto obrigatório
                    j++
                }
            }
            return labels[dest].minWithOrNull(compareBy<Label> { it.minutes }.thenByDescending { it.arrivalSoc })
        }

        private fun expand(l: Label, j: Int, needDep: Double, legKwh: Double, driveMin: Double) {
            val i = l.node
            val dep: Double
            val chargeMin: Double
            if (i == 0) {
                dep = l.arrivalSoc
                if (dep + EPS < needDep) return
                chargeMin = 0.0
            } else {
                val ov = override(i)
                dep = maxOf(l.arrivalSoc, needDep, ov ?: 0.0)
                val charges = dep > l.arrivalSoc + EPS
                if (!charges && !isRequired(i)) return // parar sem carregar não vale a pena
                val c = station(i).connector
                chargeMin = car.chargeMinutes(l.arrivalSoc, dep, c.kw ?: 0.0, c.dc) + STOP_OVERHEAD_MIN
            }
            val arrival = dep - pct(legKwh)
            if (arrival + EPS < req.reservePct) return
            add(Label(j, l.minutes + chargeMin + driveMin, arrival, l, dep, chargeMin, legKwh, driveMin))
        }

        private fun add(n: Label) {
            val list = labels[n.node]
            if (list.any { it.minutes <= n.minutes + EPS && it.arrivalSoc + EPS >= n.arrivalSoc }) return
            list.removeAll { n.minutes <= it.minutes + EPS && n.arrivalSoc + EPS >= it.arrivalSoc }
            list += n
            if (list.size > MAX_LABELS) {
                list.sortBy { it.minutes }
                val keep = (0 until MAX_LABELS).map { k -> list[k * (list.size - 1) / (MAX_LABELS - 1)] }.distinct()
                list.clear(); list += keep
            }
        }

        fun result(end: Label): PlanResult.Ok {
            val path = generateSequence(end) { it.parent }.toList().reversed()
            val stops = mutableListOf<PlannedStop>()
            val profile = mutableListOf<SocPoint>()
            var drive = 0.0
            var charge = 0.0
            var kwh = 0.0
            for (k in 1 until path.size) {
                val prev = path[k - 1]
                val cur = path[k]
                val i = prev.node
                if (i != 0) {
                    val cs = station(i)
                    val added = car.usableKwh * (cur.prevDepSoc - prev.arrivalSoc) / 100.0
                    val price = cs.station.pricePerKwh ?: if (cs.connector.dc) req.priceDcPerKwh else req.priceAcPerKwh
                    stops += PlannedStop(
                        station = cs.station,
                        connector = cs.connector,
                        routeKm = cs.routeKm,
                        etaEpochMs = req.departureEpochMs + (prev.minutes * 60_000).toLong(),
                        arrivalSocPct = prev.arrivalSoc,
                        targetSocPct = cur.prevDepSoc,
                        chargeMinutes = cur.prevChargeMin,
                        kwhAdded = added,
                        cost = added * CHARGING_LOSS * price,
                        above80 = cur.prevDepSoc > req.maxChargePct + 1e-6,
                    )
                }
                charge += cur.prevChargeMin
                drive += cur.legDriveMin
                kwh += cur.legKwh
                legProfile(i, cur.node, cur.prevDepSoc, profile)
                profile += SocPoint(km(cur.node), cur.arrivalSoc)
            }
            val total = drive + charge
            return PlanResult.Ok(
                stops = stops,
                arrivalSocPct = end.arrivalSoc,
                arrivalEpochMs = req.departureEpochMs + (total * 60_000).toLong(),
                distanceKm = distanceKm,
                driveMinutes = drive,
                chargeMinutes = charge,
                totalMinutes = total,
                totalKwh = kwh,
                totalCost = stops.sumOf { it.cost },
                kwhPer100 = if (distanceKm > 0) kwh / distanceKm * 100.0 else 0.0,
                socProfile = profile,
                rawKwhNoFactor = kwh / model.personalFactor,
            )
        }

        /** Ponto de saída e um ponto por divisa de trecho entre os nós [i] e [j]. */
        private fun legProfile(i: Int, j: Int, dep: Double, out: MutableList<SocPoint>) {
            val kmI = km(i)
            val kmJ = km(j)
            val base = energyAt(kmI) - detourSideKm(i) * detourKwhPerKm
            out += SocPoint(kmI, dep)
            for (b in 1 until kmB.size) {
                if (kmB[b] <= kmI + EPS || kmB[b] >= kmJ - EPS) continue
                out += SocPoint(kmB[b], dep - pct(eB[b] - base))
            }
        }

        fun noPath(): PlanResult.NoPath {
            val reached = (0..dest).filter { labels.getOrNull(it)?.isNotEmpty() == true }
            val from = reached.maxOrNull() ?: 0
            return PlanResult.NoPath(gapFromKm = km(from), gapToKm = km(minOf(from + 1, dest)))
        }
    }
}
