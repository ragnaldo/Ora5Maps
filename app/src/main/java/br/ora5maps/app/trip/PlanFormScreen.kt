package br.ora5maps.app.trip

import android.app.TimePickerDialog
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import br.ora5maps.app.ui.Fmt
import br.ora5maps.app.ui.theme.Ora5Colors
import br.ora5maps.core.api.Place
import java.time.Instant
import java.time.ZoneId
import java.util.Calendar
import kotlin.math.roundToInt

/** Próxima ocorrência de [hour]:[minute] a partir de [nowMs] (hoje, ou amanhã se já passou). */
fun departureFor(hour: Int, minute: Int, nowMs: Long, zone: ZoneId = ZoneId.systemDefault()): Long {
    val now = Instant.ofEpochMilli(nowMs).atZone(zone)
    var at = now.withHour(hour).withMinute(minute).withSecond(0).withNano(0)
    if (at.isBefore(now)) at = at.plusDays(1)
    return at.toInstant().toEpochMilli()
}

private enum class Field { ORIGIN, DEST }

/** "Saída: agora" ou o horário escolhido; o clima e as chegadas usam esse horário. */
@Composable
private fun DepartureRow(form: PlanForm, onFormChange: (PlanForm) -> Unit) {
    val context = LocalContext.current
    val dep = form.departureEpochMs
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(if (dep == null) "Saída: agora" else "Saída: ${Fmt.hhmm(dep)}", Modifier.weight(1f))
        TextButton(onClick = {
            val cal = Calendar.getInstance().apply { dep?.let { timeInMillis = it } }
            TimePickerDialog(context, { _, h, m ->
                onFormChange(form.copy(departureEpochMs = departureFor(h, m, System.currentTimeMillis())))
            }, cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), true).show()
        }) { Text("Mudar", color = Ora5Colors.Red) }
        if (dep != null) TextButton(onClick = { onFormChange(form.copy(departureEpochMs = null)) }) { Text("Agora", color = Ora5Colors.Red) }
    }
}

@Composable
fun PlanFormScreen(
    form: PlanForm,
    suggestions: List<Place>,
    loading: Boolean,
    message: String?,
    onFormChange: (PlanForm) -> Unit,
    onSearch: (String) -> Unit,
    onPlan: () -> Unit,
) {
    var originText by remember { mutableStateOf(form.origin?.label ?: "") }
    var destText by remember { mutableStateOf(form.destination?.label ?: "") }
    var active by remember { mutableStateOf<Field?>(null) }
    val sliderColors = SliderDefaults.colors(thumbColor = Ora5Colors.Red, activeTrackColor = Ora5Colors.Red)

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("Planejar viagem", style = MaterialTheme.typography.titleLarge)
        OutlinedTextField(
            originText, { originText = it; active = Field.ORIGIN; onFormChange(form.copy(origin = null)); onSearch(it) },
            label = { Text("Origem") }, placeholder = { Text("Minha localização") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
        )
        if (active == Field.ORIGIN) Suggestions(suggestions) { p -> originText = p.label; active = null; onFormChange(form.copy(origin = p)) }
        OutlinedTextField(
            destText, { destText = it; active = Field.DEST; onFormChange(form.copy(destination = null)); onSearch(it) },
            label = { Text("Destino") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
        )
        if (active == Field.DEST) Suggestions(suggestions) { p -> destText = p.label; active = null; onFormChange(form.copy(destination = p)) }

        DepartureRow(form, onFormChange)

        Text("Carga atual: ${form.socPct.roundToInt()}%")
        Slider(form.socPct.toFloat(), { onFormChange(form.copy(socPct = it.roundToInt().toDouble())) }, valueRange = 5f..100f, colors = sliderColors)

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Pessoas: ${form.people}", Modifier.weight(1f))
            IconButton(onClick = { onFormChange(form.copy(people = (form.people - 1).coerceAtLeast(1))) }) { Icon(Icons.Filled.Remove, "Menos") }
            IconButton(onClick = { onFormChange(form.copy(people = (form.people + 1).coerceAtMost(5))) }) { Icon(Icons.Filled.Add, "Mais") }
        }
        Text("Bagagem: ${form.luggageKg.roundToInt()} kg")
        Slider(form.luggageKg.toFloat(), { onFormChange(form.copy(luggageKg = (it / 5).roundToInt() * 5.0)) }, valueRange = 0f..200f, colors = sliderColors)

        Text("Ritmo")
        val paces = listOf("Calmo" to -10.0, "Normal" to 0.0, "Rápido" to 10.0)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            paces.forEachIndexed { i, (label, pct) ->
                SegmentedButton(
                    selected = form.pacePct == pct,
                    onClick = { onFormChange(form.copy(pacePct = pct)) },
                    shape = SegmentedButtonDefaults.itemShape(i, paces.size),
                    colors = SegmentedButtonDefaults.colors(activeContainerColor = Ora5Colors.RedTint, activeContentColor = Ora5Colors.RedDark),
                ) { Text(label) }
            }
        }

        Text("Reserva mínima: ${form.reservePct.roundToInt()}%")
        Slider(form.reservePct.toFloat(), { onFormChange(form.copy(reservePct = it.roundToInt().toDouble())) }, valueRange = 5f..30f, colors = sliderColors)
        Text("Carregar até: ${form.maxChargePct.roundToInt()}%")
        Slider(form.maxChargePct.toFloat(), { onFormChange(form.copy(maxChargePct = it.roundToInt().toDouble())) }, valueRange = 50f..100f, colors = sliderColors)

        Text(
            "Condições previstas: temperatura, vento e chuva na rota são buscados ao planejar.",
            style = MaterialTheme.typography.bodySmall, color = Ora5Colors.Muted,
        )
        message?.let { Text(it, color = Ora5Colors.RedDark) }
        Button(
            onClick = onPlan, enabled = !loading, modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Ora5Colors.Red),
        ) {
            if (loading) CircularProgressIndicator(Modifier.padding(end = 8.dp), color = Ora5Colors.Surface, strokeWidth = 2.dp)
            Text("Planejar")
        }
    }
}

@Composable
private fun Suggestions(list: List<Place>, onPick: (Place) -> Unit) {
    Column {
        list.forEach { p ->
            Text(p.label, Modifier.fillMaxWidth().clickable { onPick(p) }.padding(vertical = 8.dp, horizontal = 4.dp))
        }
    }
}
