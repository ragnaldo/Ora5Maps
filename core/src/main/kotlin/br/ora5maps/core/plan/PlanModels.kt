package br.ora5maps.core.plan

import br.ora5maps.core.api.WeatherSample
import br.ora5maps.core.energy.TripLoad
import br.ora5maps.core.route.Route
import br.ora5maps.core.station.Connector
import br.ora5maps.core.station.Station
import kotlinx.serialization.Serializable

@Serializable
data class PlanRequest(
    val route: Route,
    val startSocPct: Double,
    val reservePct: Double = 15.0,
    val maxChargePct: Double = 80.0,
    val load: TripLoad = TripLoad(),
    val departureEpochMs: Long,
    val priceDcPerKwh: Double = 2.0,
    val priceAcPerKwh: Double = 1.0,
    val requiredStopIds: Set<String> = emptySet(),
    val targetOverrides: Map<String, Double> = emptyMap(),
    /** Previsão usada no plano; a viagem ativa estima a carga com ela. */
    val weather: List<WeatherSample> = emptyList(),
)

/** Parada planejada. [chargeMinutes] inclui os 5 min de parada. */
@Serializable
data class PlannedStop(
    val station: Station,
    val connector: Connector,
    val routeKm: Double,
    val etaEpochMs: Long,
    val arrivalSocPct: Double,
    val targetSocPct: Double,
    val chargeMinutes: Double,
    val kwhAdded: Double,
    val cost: Double,
    val above80: Boolean,
)

@Serializable
data class SocPoint(val km: Double, val socPct: Double)

@Serializable
sealed interface PlanResult {
    @Serializable
    data class Ok(
        val stops: List<PlannedStop>,
        val arrivalSocPct: Double,
        val arrivalEpochMs: Long,
        val distanceKm: Double,
        val driveMinutes: Double,
        val chargeMinutes: Double,
        val totalMinutes: Double,
        val totalKwh: Double,
        val totalCost: Double,
        val kwhPer100: Double,
        val socProfile: List<SocPoint>,
        /** Energia prevista sem o fator pessoal (base da calibração). */
        val rawKwhNoFactor: Double,
    ) : PlanResult

    /** Não há como chegar: falta posto entre [gapFromKm] e [gapToKm]. */
    @Serializable
    data class NoPath(val gapFromKm: Double, val gapToKm: Double) : PlanResult
}

const val STOP_OVERHEAD_MIN = 5.0
const val DETOUR_ROAD_FACTOR = 1.3
const val DETOUR_SPEED_KMH = 50.0
