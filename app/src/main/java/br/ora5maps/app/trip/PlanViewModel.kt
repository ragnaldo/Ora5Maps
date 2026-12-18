package br.ora5maps.app.trip

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.ora5maps.app.data.AppSettings
import br.ora5maps.app.data.CalibrationStore
import br.ora5maps.app.data.SettingsStore
import br.ora5maps.app.data.StationRepository
import br.ora5maps.app.map.LocationSource
import br.ora5maps.core.api.ApiError
import br.ora5maps.core.api.Place
import br.ora5maps.core.api.RouteService
import br.ora5maps.core.api.WeatherSample
import br.ora5maps.core.api.WeatherService
import br.ora5maps.core.energy.ConsumptionModel
import br.ora5maps.core.energy.TripLoad
import br.ora5maps.core.maps.MapsLinks
import br.ora5maps.core.plan.PlanRequest
import br.ora5maps.core.plan.PlanResult
import br.ora5maps.core.plan.TripPlanner
import br.ora5maps.core.route.Route
import br.ora5maps.core.station.CorridorStation
import br.ora5maps.core.station.corridor
import br.ora5maps.core.weather.Weather
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** Dados do formulário. Origem `null` = minha localização; partida `null` = agora. */
data class PlanForm(
    val origin: Place?,
    val destination: Place?,
    val socPct: Double,
    val people: Int = 1,
    val luggageKg: Double = 0.0,
    val pacePct: Double = 0.0,
    val reservePct: Double,
    val maxChargePct: Double,
    val departureEpochMs: Long? = null,
)

sealed interface PlanUi {
    data object Idle : PlanUi
    data object Loading : PlanUi
    data class Ready(
        val result: PlanResult.Ok,
        val route: Route,
        val corridor: List<CorridorStation>,
        val weatherNote: String,
    ) : PlanUi
    data class NoPath(val fromKm: Double, val toKm: Double) : PlanUi
    data class Error(val message: String, val last: Ready?) : PlanUi
}

fun noPathText(n: PlanUi.NoPath) = "Falta posto entre o km ${n.fromKm.roundToInt()} e o km ${n.toKm.roundToInt()}"

const val MSG_NO_ORS_KEY = "Cadastre a chave do OpenRouteService em Ajustes"
const val MSG_BAD_ORS_KEY = "Confira a chave do OpenRouteService em Ajustes"
const val MSG_OFFLINE_ROUTE = "Sem conexão: não deu para calcular a rota"
const val MSG_NO_WEATHER = "sem previsão do tempo"
const val MSG_OFFLINE_SEARCH = "Sem conexão: não deu para buscar o endereço"

class PlanViewModel(
    private val settings: SettingsStore,
    private val calibration: CalibrationStore,
    private val stations: StationRepository,
    private val orsFor: (String) -> RouteService,
    private val meteo: WeatherService,
    location: LocationSource,
    private val onStartTrip: suspend (PlanRequest, PlanResult.Ok) -> Unit = { _, _ -> },
    private val now: () -> Long = System::currentTimeMillis,
) : ViewModel() {

    private val _ui = MutableStateFlow<PlanUi>(PlanUi.Idle)
    val ui: StateFlow<PlanUi> = _ui.asStateFlow()

    private val _suggestions = MutableStateFlow<List<Place>>(emptyList())
    val suggestions: StateFlow<List<Place>> = _suggestions.asStateFlow()

    private val _searchMessage = MutableStateFlow<String?>(null)
    val searchMessage: StateFlow<String?> = _searchMessage.asStateFlow()

    private val lastFix = location.fixes.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** O que foi usado no último plano, para replanejar sem chamar a rota de novo. */
    private class Inputs(
        val form: PlanForm,
        val settings: AppSettings,
        val model: ConsumptionModel,
        val route: Route,
        val corridor: List<CorridorStation>,
        val samples: List<WeatherSample>?,
        val departure: Long,
        val weatherNote: String,
    )

    /** Entradas do último plano pronto (andam junto com [lastReady]). */
    private var inputs: Inputs? = null
    private var lastRequest: PlanRequest? = null
    /** Último plano pronto; sobrevive a "Editar viagem" para não sumir se faltar sinal. */
    private var lastReady: PlanUi.Ready? = null

    fun search(text: String) {
        if (text.isBlank()) { _suggestions.value = emptyList(); return }
        viewModelScope.launch {
            val key = settings.settings.first().orsKey.trim()
            if (key.isBlank()) { _suggestions.value = emptyList(); _searchMessage.value = MSG_NO_ORS_KEY; return@launch }
            try {
                _suggestions.value = orsFor(key).geocode(text)
                _searchMessage.value = null
            } catch (e: ApiError) {
                _suggestions.value = emptyList()
                _searchMessage.value = when (e) {
                    is ApiError.Unauthorized -> MSG_BAD_ORS_KEY
                    is ApiError.Network -> MSG_OFFLINE_SEARCH
                    else -> "Não deu para buscar o endereço (${e.message})"
                }
            }
        }
    }

    fun plan(form: PlanForm) {
        val last = lastReady
        _ui.value = PlanUi.Loading
        viewModelScope.launch {
            val s = settings.settings.first()
            if (s.orsKey.isBlank()) { _ui.value = PlanUi.Error(MSG_NO_ORS_KEY, last); return@launch }
            val origin = form.origin?.pos ?: lastFix.value?.pos
            if (origin == null) { _ui.value = PlanUi.Error("Sem localização: digite a origem", last); return@launch }
            val dest = form.destination?.pos
            if (dest == null) { _ui.value = PlanUi.Error("Escolha o destino", last); return@launch }
            val route = try {
                orsFor(s.orsKey.trim()).route(origin, dest)
            } catch (e: ApiError.Unauthorized) {
                _ui.value = PlanUi.Error(MSG_BAD_ORS_KEY, last); return@launch
            } catch (e: ApiError.Network) {
                _ui.value = PlanUi.Error(MSG_OFFLINE_ROUTE, last); return@launch
            } catch (e: ApiError) {
                _ui.value = PlanUi.Error("Não deu para calcular a rota (${e.message})", last); return@launch
            }
            settings.update { it.copy(lastSocPct = form.socPct) }
            val car = settings.car(s)
            val model = ConsumptionModel(car, calibration.factor.first())
            val departure = form.departureEpochMs ?: now()
            val samples = try {
                meteo.forecast(Weather.samplePoints(route, departure))
            } catch (e: ApiError) {
                null
            }
            val all = stations.all().first()
            val corridor = withContext(Dispatchers.Default) { corridor(route, all, car, s.filter) }
            val note = samples?.let(::weatherNote) ?: MSG_NO_WEATHER
            val inp = Inputs(form, s, model, route, corridor, samples, departure, note)
            replan(inp, required = emptySet(), overrides = emptyMap())
        }
    }

    private suspend fun replan(inp: Inputs, required: Set<String>, overrides: Map<String, Double>) {
        val f = inp.form
        val req = PlanRequest(
            route = inp.route,
            startSocPct = f.socPct,
            reservePct = f.reservePct,
            maxChargePct = f.maxChargePct,
            load = TripLoad(extraKg = f.people * 75.0 + f.luggageKg, pacePct = f.pacePct),
            departureEpochMs = inp.departure,
            priceDcPerKwh = inp.settings.priceDc,
            priceAcPerKwh = inp.settings.priceAc,
            requiredStopIds = required,
            targetOverrides = overrides,
            weather = inp.samples.orEmpty(),
        )
        // Busca do planejador fora da thread da tela.
        val result = withContext(Dispatchers.Default) {
            TripPlanner(inp.model).plan(req, inp.corridor) { seg -> Weather.conditionsFor(seg, req.weather) }
        }
        _ui.value = when (result) {
            is PlanResult.Ok -> {
                lastRequest = req
                inputs = inp
                PlanUi.Ready(result, inp.route, inp.corridor, inp.weatherNote).also { lastReady = it }
            }
            is PlanResult.NoPath -> PlanUi.NoPath(result.gapFromKm, result.gapToKm)
        }
    }

    /** Troca a parada [stopIndex] pelo posto [stationId], mantendo as outras. */
    fun swapStop(stopIndex: Int, stationId: String) {
        val inp = inputs ?: return
        val ready = lastReady ?: return
        val ids = ready.result.stops.map { it.station.id }.toMutableList()
        if (stopIndex !in ids.indices) return
        ids[stopIndex] = stationId
        viewModelScope.launch { replan(inp, ids.toSet(), lastRequest?.targetOverrides.orEmpty()) }
    }

    /** Carga alvo escolhida pelo dono num posto; as paradas atuais (inclusive trocadas) ficam. */
    fun setTarget(stationId: String, pct: Double) {
        val inp = inputs ?: return
        val current = lastReady?.result?.stops?.map { it.station.id }.orEmpty().toSet()
        val overrides = lastRequest?.targetOverrides.orEmpty() + (stationId to pct.coerceIn(0.0, 100.0))
        viewModelScope.launch { replan(inp, current + stationId, overrides) }
    }

    fun startTrip() {
        val ready = lastReady ?: return
        val req = lastRequest ?: return
        viewModelScope.launch { onStartTrip(req, ready.result) }
    }

    fun mapsLink(): String? {
        val ready = lastReady ?: return null
        val pts = ready.route.points
        if (pts.isEmpty()) return null
        return MapsLinks.fullRoute(pts.first().pos, pts.last().pos, ready.result.stops.map { it.station.pos })
    }

    fun reset() { _ui.value = PlanUi.Idle }
}

/** Resumo do clima previsto na rota, para o cabeçalho do plano. */
fun weatherNote(samples: List<WeatherSample>): String {
    if (samples.isEmpty()) return MSG_NO_WEATHER
    val t = samples.map { it.tempC }
    val rain = samples.any { it.precipMm >= Weather.RAIN_MM }
    val temp = if (t.max() - t.min() < 2) "${t.average().roundToInt()} °C" else "${t.min().roundToInt()} a ${t.max().roundToInt()} °C"
    return "$temp, ${if (rain) "chuva no caminho" else "sem chuva"}"
}
