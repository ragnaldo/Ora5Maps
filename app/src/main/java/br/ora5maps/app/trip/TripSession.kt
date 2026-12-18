package br.ora5maps.app.trip

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import br.ora5maps.app.AppContainer
import br.ora5maps.app.data.appJson
import br.ora5maps.core.api.ApiError
import br.ora5maps.core.energy.ConsumptionModel
import br.ora5maps.core.geo.LatLng
import br.ora5maps.core.plan.ActiveTrip
import br.ora5maps.core.plan.PlanResult
import br.ora5maps.core.plan.PlanRequest
import br.ora5maps.core.plan.TripPlanner
import br.ora5maps.core.plan.TripProgress
import br.ora5maps.core.route.sliceFrom
import br.ora5maps.core.station.corridor
import br.ora5maps.core.weather.Weather
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.roundToInt

private val KEY = stringPreferencesKey("active_trip")
private val LAST_RAW_PER_KM = doublePreferencesKey("last_raw_kwh_per_km")
private val LAST_RAW_AT = longPreferencesKey("last_raw_at")

/** Base da calibração vale por um dia: depois disso a viagem registrada pode ser outra. */
private const val BASELINE_MAX_AGE_MS = 24 * 3_600_000L

/** Clima no replanejamento em viagem: sinal fraco não pode travar o painel. */
private const val WEATHER_TIMEOUT_MS = 8_000L

/** Só grava a posição a cada 1 km (a rota inteira vai junto no JSON). */
private const val SAVE_EVERY_KM = 1.0

/** "Viagem ativa · próxima parada <nome> em <N> km" (ou "destino em <N> km"). */
fun activeTripLine(t: ActiveTrip): String {
    val km = TripProgress.kmToNext(t).roundToInt()
    val stop = TripProgress.nextStop(t)
    return if (stop != null) "Viagem ativa · próxima parada ${stop.station.name} em $km km"
    else "Viagem ativa · destino em $km km"
}

/** Viagem ativa, salva em DataStore para sobreviver ao app ser fechado. */
class TripSession(
    private val store: DataStore<Preferences>,
    private val container: AppContainer,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val _active = MutableStateFlow<ActiveTrip?>(null)
    val active: StateFlow<ActiveTrip?> = _active.asStateFlow()
    private val mutex = Mutex()
    private var savedKm = Double.NaN

    private val loaded = scope.async {
        val json = store.data.first()[KEY]
        val saved = json?.let { runCatching { appJson.decodeFromString(ActiveTrip.serializer(), it) }.getOrNull() }
        _active.compareAndSet(null, saved)
        savedKm = _active.value?.currentKm ?: Double.NaN
    }

    suspend fun awaitLoaded() { loaded.await() }

    private suspend fun model(): ConsumptionModel {
        val s = container.settings.settings.first()
        return ConsumptionModel(container.settings.car(s), container.calibration.factor.first())
    }

    private suspend fun save(t: ActiveTrip?) {
        _active.value = t
        savedKm = t?.currentKm ?: Double.NaN
        store.edit { p -> if (t == null) p.remove(KEY) else p[KEY] = appJson.encodeToString(ActiveTrip.serializer(), t) }
    }

    /** Guarda a previsão sem fator (kWh/km) do plano, para calibrar depois mesmo com a viagem encerrada. */
    private suspend fun rememberPlan(plan: PlanResult.Ok) {
        if (plan.distanceKm > 0) store.edit {
            it[LAST_RAW_PER_KM] = plan.rawKwhNoFactor / plan.distanceKm
            it[LAST_RAW_AT] = now()
        }
    }

    /** kWh/km previstos (sem fator pessoal) da última viagem ativa, se ela foi há menos de um dia de [atMs]. */
    suspend fun lastRawKwhPerKm(atMs: Long): Double? {
        val p = store.data.first()
        val at = p[LAST_RAW_AT] ?: return null
        return p[LAST_RAW_PER_KM]?.takeIf { atMs - at in 0..BASELINE_MAX_AGE_MS }
    }

    private suspend fun update(force: Boolean = true, f: suspend (ActiveTrip) -> ActiveTrip) {
        loaded.await()
        mutex.withLock {
            val t = _active.value ?: return
            val n = f(t)
            if (force || n.offRoute != t.offRoute || savedKm.isNaN() || abs(n.currentKm - savedKm) >= SAVE_EVERY_KM) save(n)
            else _active.value = n
        }
    }

    suspend fun start(req: PlanRequest, plan: PlanResult.Ok) {
        loaded.await()
        mutex.withLock { save(TripProgress.start(req, plan)); rememberPlan(plan) }
    }

    suspend fun onLocation(p: LatLng) {
        val m = model()
        update(force = false) { TripProgress.onPosition(it, p, m) }
    }

    suspend fun updateSoc(pct: Double) {
        val m = model()
        update { TripProgress.onSocUpdate(it, pct, m) }
    }

    /** Para telas que fecham logo após o toque: a gravação não depende da tela. */
    fun updateSocLater(pct: Double) { scope.launch { updateSoc(pct) } }

    suspend fun nextLeg() = update { TripProgress.nextLeg(it) }

    /**
     * Replaneja do km atual até o destino com a rota salva e os postos do cache,
     * sem chamar o OpenRouteService: funciona sem sinal.
     */
    suspend fun replanFromHere(): PlanUi {
        loaded.await()
        val t = _active.value ?: return PlanUi.Error("Nenhuma viagem ativa", null)
        val s = container.settings.settings.first()
        val car = container.settings.car(s)
        val model = model()
        val route = t.request.route.sliceFrom(t.currentKm)
        val all = container.stations.all().first()
        val corridor = withContext(Dispatchers.Default) { corridor(route, all, car, s.filter) }
        val departure = now()
        val samples = withTimeoutOrNull(WEATHER_TIMEOUT_MS) {
            try {
                container.meteo.forecast(Weather.samplePoints(route, departure))
            } catch (e: ApiError) {
                null
            }
        }
        val req = t.request.copy(
            route = route,
            startSocPct = TripProgress.estimatedSocPct(t, model),
            departureEpochMs = departure,
            requiredStopIds = emptySet(),
            priceDcPerKwh = s.priceDc,
            priceAcPerKwh = s.priceAc,
            weather = samples ?: t.request.weather,
        )
        val result = withContext(Dispatchers.Default) {
            TripPlanner(model).plan(req, corridor) { seg -> Weather.conditionsFor(seg, req.weather) }
        }
        return when (result) {
            is PlanResult.Ok -> {
                mutex.withLock { save(TripProgress.start(req, result)); rememberPlan(result) }
                PlanUi.Ready(result, route, corridor, samples?.let(::weatherNote) ?: MSG_NO_WEATHER)
            }
            is PlanResult.NoPath -> PlanUi.NoPath(t.currentKm + result.gapFromKm, t.currentKm + result.gapToKm)
        }
    }

    suspend fun stop() {
        loaded.await()
        mutex.withLock { save(null) }
    }
}
