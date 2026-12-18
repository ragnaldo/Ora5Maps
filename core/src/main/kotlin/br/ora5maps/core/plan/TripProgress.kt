package br.ora5maps.core.plan

import br.ora5maps.core.energy.ConsumptionModel
import br.ora5maps.core.geo.LatLng
import br.ora5maps.core.route.project
import br.ora5maps.core.route.segments
import br.ora5maps.core.weather.Weather
import kotlinx.serialization.Serializable
import kotlin.math.max
import kotlin.math.min

/**
 * Viagem em andamento. A carga é estimada a partir de uma âncora
 * (última carga conhecida, no km [socAnchorKm]) menos a energia da rota até [currentKm].
 */
@Serializable
data class ActiveTrip(
    val request: PlanRequest,
    val plan: PlanResult.Ok,
    val legIndex: Int = 0,
    val socAnchorPct: Double,
    val socAnchorKm: Double = 0.0,
    val currentKm: Double = 0.0,
    val offRoute: Boolean = false,
    val needsReplan: Boolean = false,
)

object TripProgress {
    const val OFF_ROUTE_KM = 2.0

    /** Folga antes de pedir replanejamento, para não avisar por décimos. */
    const val REPLAN_SLACK_PCT = 1.0

    fun start(req: PlanRequest, plan: PlanResult.Ok) = ActiveTrip(req, plan, socAnchorPct = req.startSocPct)

    /** Fora da rota (mais de [OFF_ROUTE_KM]) só marca a flag e mantém o km. */
    fun onPosition(t: ActiveTrip, p: LatLng, model: ConsumptionModel): ActiveTrip {
        val proj = t.request.route.project(p)
        if (proj.offsetKm > OFF_ROUTE_KM) return t.copy(offRoute = true)
        return t.copy(currentKm = proj.routeKm, offRoute = false)
    }

    /** Energia da rota entre dois km, com a previsão guardada no plano (neutra se não houver). */
    fun energyKwh(t: ActiveTrip, fromKm: Double, toKm: Double, model: ConsumptionModel): Double {
        if (toKm <= fromKm) return 0.0
        var sum = 0.0
        for (s in t.request.route.segments()) {
            val a = max(fromKm, s.startKm)
            val b = min(toKm, s.startKm + s.lengthKm)
            if (b > a && s.lengthKm > 0) sum += model.segmentKwh(s, t.request.load, Weather.conditionsFor(s, t.request.weather)) * (b - a) / s.lengthKm
        }
        return sum
    }

    private fun pct(kwh: Double, model: ConsumptionModel) = kwh / model.car.usableKwh * 100.0

    fun estimatedSocPct(t: ActiveTrip, model: ConsumptionModel): Double =
        (t.socAnchorPct - pct(energyKwh(t, t.socAnchorKm, t.currentKm, model), model)).coerceIn(0.0, 100.0)

    /** Minutos dirigindo entre dois km da rota (sem paradas). */
    fun minutesBetween(t: ActiveTrip, fromKm: Double, toKm: Double, model: ConsumptionModel): Double {
        if (toKm <= fromKm) return 0.0
        var sum = 0.0
        for (s in t.request.route.segments()) {
            val a = max(fromKm, s.startKm)
            val b = min(toKm, s.startKm + s.lengthKm)
            if (b > a && s.lengthKm > 0) sum += model.segmentMinutes(s, t.request.load) * (b - a) / s.lengthKm
        }
        return sum
    }

    /** Carga prevista ao chegar na próxima parada (ou no destino, no último trecho). */
    fun arrivalAtNextPct(t: ActiveTrip, model: ConsumptionModel): Double =
        estimatedSocPct(t, model) - pct(energyKwh(t, t.currentKm, nextKm(t), model), model)

    fun nextStop(t: ActiveTrip): PlannedStop? = t.plan.stops.getOrNull(t.legIndex)

    private fun nextKm(t: ActiveTrip) = nextStop(t)?.routeKm ?: t.request.route.distanceKm

    fun kmToNext(t: ActiveTrip): Double = (nextKm(t) - t.currentKm).coerceAtLeast(0.0)

    /** Carga real informada: vira a nova âncora; pede replanejamento se a chegada cair abaixo da reserva. */
    fun onSocUpdate(t: ActiveTrip, pct: Double, model: ConsumptionModel): ActiveTrip {
        val anchored = t.copy(socAnchorPct = pct.coerceIn(0.0, 100.0), socAnchorKm = t.currentKm)
        val arrival = anchored.socAnchorPct - pct(energyKwh(anchored, t.currentKm, nextKm(t), model), model)
        return anchored.copy(needsReplan = arrival < t.request.reservePct - REPLAN_SLACK_PCT)
    }

    /** Depois de recarregar: próximo trecho, com a carga alvo da parada como âncora. */
    fun nextLeg(t: ActiveTrip): ActiveTrip {
        val stop = nextStop(t) ?: return t
        return t.copy(
            legIndex = t.legIndex + 1,
            socAnchorPct = stop.targetSocPct,
            socAnchorKm = stop.routeKm,
            currentKm = max(t.currentKm, stop.routeKm),
            needsReplan = false,
        )
    }
}
