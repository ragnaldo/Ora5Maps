package br.ora5maps.app.trip

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import br.ora5maps.app.ui.Fmt
import br.ora5maps.app.ui.theme.Ora5Colors
import br.ora5maps.core.plan.PlannedStop
import kotlin.math.roundToInt

/** Cor da carga: âmbar perto da reserva, vermelho abaixo. */
fun socColor(pct: Double, reservePct: Double): Color = when {
    pct < reservePct - 0.5 -> Ora5Colors.RedDark
    pct < reservePct + 5 -> Ora5Colors.AmberText
    else -> Ora5Colors.GreenText
}

@Composable
fun PlanResultScreen(
    ready: PlanUi.Ready,
    onStartTrip: () -> Unit,
    onOpenMaps: () -> Unit,
    onSwap: (Int) -> Unit,
    onSetTarget: (String, Double) -> Unit,
    modifier: Modifier = Modifier,
    reservePct: Double = 15.0,
    map: @Composable (Modifier) -> Unit = {},
) {
    val r = ready.result
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Total("Tempo", Fmt.duration(r.totalMinutes))
            Total("Energia", "${r.totalKwh.roundToInt()} kWh")
            Total("Custo", Fmt.brlWhole(r.totalCost))
            Total("Paradas", r.stops.size.toString())
        }
        Text(
            "${Fmt.km(r.distanceKm)} · ${Fmt.kwhPer100(r.kwhPer100)} · ${ready.weatherNote}",
            style = MaterialTheme.typography.bodySmall, color = Ora5Colors.Muted,
        )
        Box(Modifier.fillMaxWidth().height(200.dp)) { map(Modifier.fillMaxSize()) }
        SocChart(r.socProfile, r.distanceKm, reservePct)
        r.stops.forEachIndexed { i, s -> StopCard(i, s, reservePct, onSwap, onSetTarget) }
        Card {
            Text(
                "Destino ${Fmt.hhmm(r.arrivalEpochMs)} · chega com ${r.arrivalSocPct.roundToInt()}%",
                fontWeight = FontWeight.SemiBold, color = socColor(r.arrivalSocPct, reservePct),
            )
        }
        Button(
            onClick = onStartTrip, modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Ora5Colors.Red),
        ) { Text("Iniciar viagem") }
        OutlinedButton(onClick = onOpenMaps, modifier = Modifier.fillMaxWidth()) { Text("Abrir no Maps") }
    }
}

@Composable
private fun Total(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleLarge)
        Text(label, style = MaterialTheme.typography.labelSmall, color = Ora5Colors.Muted)
    }
}

@Composable
private fun Card(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().background(Ora5Colors.Surface, RoundedCornerShape(16.dp))
            .border(1.dp, Ora5Colors.Border, RoundedCornerShape(16.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) { content() }
}

@Composable
private fun StopCard(index: Int, s: PlannedStop, reservePct: Double, onSwap: (Int) -> Unit, onSetTarget: (String, Double) -> Unit) {
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${index + 1}", color = Ora5Colors.Red, fontWeight = FontWeight.Bold, modifier = Modifier.padding(end = 8.dp))
            Text(s.station.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = { onSwap(index) }) { Text("Trocar", color = Ora5Colors.Red) }
        }
        Text(
            "${s.routeKm.roundToInt()} km · chegada ${Fmt.hhmm(s.etaEpochMs)} · ${Fmt.connector(s.connector.type)} ${Fmt.kw(s.connector.kw ?: 0.0)}",
            style = MaterialTheme.typography.bodySmall, color = Ora5Colors.Muted,
        )
        Text("Chega com ${s.arrivalSocPct.roundToInt()}%", color = socColor(s.arrivalSocPct, reservePct))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Carregar até ${s.targetSocPct.roundToInt()}% · ${s.chargeMinutes.roundToInt()} min",
                fontWeight = FontWeight.SemiBold, color = Ora5Colors.GreenText, modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { onSetTarget(s.station.id, s.targetSocPct - 5) }) { Icon(Icons.Filled.Remove, "Carregar menos") }
            IconButton(onClick = { onSetTarget(s.station.id, s.targetSocPct + 5) }) { Icon(Icons.Filled.Add, "Carregar mais") }
        }
        Text("${Fmt.kwh(s.kwhAdded)} · ${Fmt.brlWhole(s.cost)}", style = MaterialTheme.typography.bodySmall)
        if (s.above80) Text("Acima de 80%: a recarga fica mais lenta", style = MaterialTheme.typography.bodySmall, color = Ora5Colors.AmberText)
    }
}
