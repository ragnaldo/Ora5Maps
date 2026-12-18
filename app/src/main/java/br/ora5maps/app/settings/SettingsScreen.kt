package br.ora5maps.app.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import br.ora5maps.app.AppContainer
import br.ora5maps.app.ui.Fmt
import br.ora5maps.app.ui.NumberField
import br.ora5maps.app.ui.SectionCard
import br.ora5maps.app.ui.theme.Ora5Colors
import br.ora5maps.core.station.ConnectorType
import kotlinx.coroutines.flow.first
import kotlin.math.roundToInt

private val FILTER_CONNECTORS = listOf(ConnectorType.CCS2, ConnectorType.TYPE2, ConnectorType.CHADEMO, ConnectorType.GBT)

@Composable
fun SettingsScreen(container: AppContainer) {
    val vm: SettingsViewModel = viewModel(factory = viewModelFactory {
        initializer { SettingsViewModel(container.settings, container.stations) }
    })
    val s by vm.settings.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    // Campos de texto só começam depois de ler o que está salvo.
    var loaded by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { container.settings.settings.first(); loaded = true }
    if (!loaded) return
    val sliderColors = SliderDefaults.colors(thumbColor = Ora5Colors.Red, activeTrackColor = Ora5Colors.Red)

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Ajustes", style = MaterialTheme.typography.titleLarge)

        SectionCard("Chaves de acesso") {
            Text("Ficam só neste celular.", style = MaterialTheme.typography.bodySmall, color = Ora5Colors.Muted)
            KeyField("Chave do Open Charge Map", s.ocmKey) { k -> vm.update { it.copy(ocmKey = k) } }
            KeyField("Chave do OpenRouteService", s.orsKey) { k -> vm.update { it.copy(orsKey = k) } }
        }

        SectionCard("Postos") {
            Button(
                onClick = vm::refreshNow, modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Ora5Colors.Red),
            ) { Text("Atualizar postos agora") }
            message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        }

        SectionCard("Preços") {
            NumberField("DC (R$/kWh)", s.priceDc, loaded) { v -> vm.update { it.copy(priceDc = v) } }
            NumberField("AC (R$/kWh)", s.priceAc, loaded) { v -> vm.update { it.copy(priceAc = v) } }
        }

        SectionCard("Viagem") {
            Text("Reserva mínima: ${Fmt.pct(s.reservePct)}")
            Slider(s.reservePct.toFloat(), { v -> vm.update { it.copy(reservePct = v.roundToInt().toDouble()) } }, valueRange = 5f..30f, colors = sliderColors)
            Text("Carregar até: ${Fmt.pct(s.maxChargePct)}")
            Slider(s.maxChargePct.toFloat(), { v -> vm.update { it.copy(maxChargePct = v.roundToInt().toDouble()) } }, valueRange = 50f..100f, colors = sliderColors)
        }

        SectionCard("Filtro padrão de postos") {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FILTER_CONNECTORS.forEach { t ->
                    val on = t in s.filter.connectors
                    FilterChip(
                        selected = on,
                        onClick = {
                            vm.update {
                                val set = if (on) it.filter.connectors - t else it.filter.connectors + t
                                if (set.isEmpty()) it else it.copy(filter = it.filter.copy(connectors = set))
                            }
                        },
                        label = { Text(Fmt.connector(t)) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Ora5Colors.RedTint, selectedLabelColor = Ora5Colors.RedDark),
                    )
                }
            }
            Text("Potência mínima: ${Fmt.kw(s.filter.minKw)}")
            Slider(
                s.filter.minKw.toFloat(), { v -> vm.update { it.copy(filter = it.filter.copy(minKw = (v / 10).roundToInt() * 10.0)) } },
                valueRange = 0f..150f, colors = sliderColors,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Só recarga rápida (DC)", Modifier.weight(1f))
                Switch(
                    s.filter.dcOnly, { on -> vm.update { it.copy(filter = it.filter.copy(dcOnly = on)) } },
                    colors = SwitchDefaults.colors(checkedTrackColor = Ora5Colors.Red),
                )
            }
        }

        SectionCard("Android Auto") {
            Text("Mapa do carro")
            Choice("Próprio, com o Ora 5", s.carMapOwn) { vm.update { it.copy(carMapOwn = true) } }
            Choice("Padrão do Android Auto", !s.carMapOwn) { vm.update { it.copy(carMapOwn = false) } }
        }

        SectionCard("Sobre") {
            Text(
                "Postos: Open Charge Map (CC BY 4.0). Rotas: OpenRouteService. Clima: Open-Meteo. " +
                    "Mapa: OpenFreeMap, © OpenStreetMap. Fontes Inter e Space Grotesk (SIL OFL).",
                style = MaterialTheme.typography.bodySmall, color = Ora5Colors.Muted,
            )
        }
    }
}

@Composable
private fun KeyField(label: String, initial: String, onChange: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    OutlinedTextField(
        text, { text = it; onChange(it.trim()) },
        label = { Text(label) }, singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun Choice(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected, onClick, colors = RadioButtonDefaults.colors(selectedColor = Ora5Colors.Red))
        Text(label)
    }
}
