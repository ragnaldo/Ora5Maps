package br.ora5maps.app.trip

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.rememberCoroutineScope
import androidx.core.content.ContextCompat
import br.ora5maps.core.plan.ActiveTrip
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import br.ora5maps.app.AppContainer
import br.ora5maps.app.map.CameraTarget
import br.ora5maps.app.map.OraMap
import br.ora5maps.app.ui.theme.Ora5Colors
import br.ora5maps.core.geo.LatLng
import br.ora5maps.core.plan.PlanRequest
import br.ora5maps.core.plan.PlanResult
import kotlinx.coroutines.flow.first
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max

@Composable
fun PlanScreen(container: AppContainer) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val onStartTrip: suspend (PlanRequest, PlanResult.Ok) -> Unit = { req, plan ->
        container.trip.start(req, plan)
        TripTrackingService.start(appContext)
    }
    val vm: PlanViewModel = viewModel(factory = viewModelFactory {
        initializer {
            PlanViewModel(
                container.settings, container.calibration, container.stations, container::ors, container.meteo,
                container.location, onStartTrip,
            )
        }
    })
    val ui by vm.ui.collectAsStateWithLifecycle()
    val suggestions by vm.suggestions.collectAsStateWithLifecycle()
    val searchMessage by vm.searchMessage.collectAsStateWithLifecycle()
    val active by container.trip.active.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    // Pede a notificação (Android 13+) e inicia a viagem com ou sem ela.
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { vm.startTrip() }
    val startTrip = {
        val needsAsk = Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        if (needsAsk) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) else vm.startTrip()
    }
    var form by remember { mutableStateOf(PlanForm(null, null, socPct = 80.0, reservePct = 15.0, maxChargePct = 80.0)) }
    LaunchedEffect(Unit) {
        val s = container.settings.settings.first()
        form = form.copy(socPct = s.lastSocPct, reservePct = s.reservePct, maxChargePct = s.maxChargePct)
    }
    var swapIndex by remember { mutableStateOf<Int?>(null) }

    val ready = when (val u = ui) { is PlanUi.Ready -> u; is PlanUi.Error -> u.last; else -> null }
    Column(Modifier.fillMaxSize()) {
        active?.let { t ->
            ActiveTripBanner(t, onNextLeg = { scope.launch { container.trip.nextLeg() } }, onStop = { scope.launch { container.trip.stop() } })
        }
        if (ready != null) {
            Column(Modifier.fillMaxSize()) {
                TextButton(onClick = { vm.reset() }, modifier = Modifier.padding(start = 8.dp)) { Text("‹ Editar viagem", color = Ora5Colors.Red) }
                (ui as? PlanUi.Error)?.let { Text(it.message, Modifier.padding(horizontal = 16.dp), color = Ora5Colors.RedDark) }
                PlanResultScreen(
                    ready,
                    onStartTrip = startTrip,
                    onOpenMaps = {
                        vm.mapsLink()?.let { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(it))) } }
                    },
                    onSwap = { swapIndex = it },
                    onSetTarget = vm::setTarget,
                    reservePct = form.reservePct,
                    map = { m -> RouteMap(ready, m) },
                )
            }
            swapIndex?.let { i ->
                val stop = ready.result.stops.getOrNull(i)
                val current = ready.result.stops.map { it.station.id }.toSet()
                val alternatives = ready.corridor.filter {
                    stop != null && it.station.id !in current && abs(it.routeKm - stop.routeKm) <= 80.0
                }
                SwapStopSheet(alternatives, onPick = { id -> vm.swapStop(i, id); swapIndex = null }, onDismiss = { swapIndex = null })
            }
        } else {
            val message = when (val u = ui) {
                is PlanUi.Error -> u.message
                is PlanUi.NoPath -> noPathText(u)
                else -> searchMessage
            }
            PlanFormScreen(
                form, suggestions, loading = ui is PlanUi.Loading, message = message,
                onFormChange = { form = it }, onSearch = vm::search, onPlan = { vm.plan(form) },
            )
        }
    }
}

/** Faixa da viagem em andamento: próxima parada e os dois comandos do celular. */
@Composable
private fun ActiveTripBanner(t: ActiveTrip, onNextLeg: () -> Unit, onStop: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(12.dp).background(Ora5Colors.RedTint, RoundedCornerShape(14.dp)).padding(12.dp),
    ) {
        Text(activeTripLine(t), style = MaterialTheme.typography.titleSmall, color = Ora5Colors.RedDark)
        if (t.offRoute) Text("Fora da rota planejada", style = MaterialTheme.typography.bodySmall, color = Ora5Colors.AmberText)
        val context = LocalContext.current
        trackingWarning(TripTrackingService.hasLocation(context))?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = Ora5Colors.AmberText)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (t.legIndex < t.plan.stops.size) TextButton(onClick = onNextLeg) { Text("Próxima etapa", color = Ora5Colors.Red) }
            TextButton(onClick = onStop) { Text("Encerrar viagem", color = Ora5Colors.Red) }
        }
    }
}

@Composable
private fun RouteMap(ready: PlanUi.Ready, modifier: Modifier) {
    val pts = ready.route.points
    if (pts.isEmpty()) return
    val step = max(1, pts.size / 800)
    val line = pts.filterIndexed { i, _ -> i % step == 0 || i == pts.size - 1 }.map { it.pos }
    val minLat = line.minOf { it.lat }; val maxLat = line.maxOf { it.lat }
    val minLon = line.minOf { it.lon }; val maxLon = line.maxOf { it.lon }
    val span = max(maxLat - minLat, maxLon - minLon).coerceAtLeast(0.01)
    val zoom = (ln(360.0 / span) / ln(2.0) - 1.2).coerceIn(3.0, 14.0)
    OraMap(
        stations = ready.result.stops.map { it.station },
        selectedId = null,
        me = null,
        camera = CameraTarget(LatLng((minLat + maxLat) / 2, (minLon + maxLon) / 2), zoom),
        modifier = modifier,
        route = line,
    )
}
