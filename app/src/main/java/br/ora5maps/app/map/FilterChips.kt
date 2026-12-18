package br.ora5maps.app.map

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import br.ora5maps.app.ui.theme.Ora5Colors
import br.ora5maps.core.station.ConnectorType
import br.ora5maps.core.station.StationFilter
import kotlin.math.roundToInt

private val POWER_STEPS = listOf(0.0, 22.0, 50.0, 100.0, 150.0)

@Composable
private fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        colors = FilterChipDefaults.filterChipColors(
            containerColor = Ora5Colors.Surface,
            selectedContainerColor = Ora5Colors.RedTint,
            selectedLabelColor = Ora5Colors.RedDark,
        ),
    )
}

/** Filtros do mapa: conector, potência mínima, só DC, operador e favoritos. */
@Composable
fun FilterChips(filter: StationFilter, operators: List<String>, actions: MapActions, modifier: Modifier = Modifier) {
    var operatorMenu by remember { mutableStateOf(false) }
    Row(
        modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Chip("CCS2", ConnectorType.CCS2 in filter.connectors) { actions.onToggleConnector(ConnectorType.CCS2) }
        Chip("Tipo 2", ConnectorType.TYPE2 in filter.connectors) { actions.onToggleConnector(ConnectorType.TYPE2) }
        val next = POWER_STEPS.firstOrNull { it > filter.minKw } ?: POWER_STEPS.first()
        Chip(if (filter.minKw > 0) "≥ ${filter.minKw.roundToInt()} kW" else "Qualquer potência", filter.minKw > 0) { actions.onSetMinKw(next) }
        Chip("Só DC", filter.dcOnly) { actions.onToggleDc() }
        Box {
            Chip(filter.operator ?: "Operador", filter.operator != null) { operatorMenu = true }
            DropdownMenu(expanded = operatorMenu, onDismissRequest = { operatorMenu = false }) {
                DropdownMenuItem(text = { Text("Todos") }, onClick = { actions.onSetOperator(null); operatorMenu = false })
                operators.forEach { op ->
                    DropdownMenuItem(text = { Text(op) }, onClick = { actions.onSetOperator(op); operatorMenu = false })
                }
            }
        }
        Chip("Favoritos", filter.favoritesOnly) { actions.onToggleFavorites() }
    }
}
