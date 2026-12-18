package br.ora5maps.app.trip

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import br.ora5maps.app.ui.Fmt
import br.ora5maps.app.ui.theme.Ora5Colors
import br.ora5maps.core.station.CorridorStation

/** Outros postos do corredor perto da parada, para trocar. */
@Composable
fun SwapStopSheet(alternatives: List<CorridorStation>, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Trocar parada") },
        text = {
            if (alternatives.isEmpty()) {
                Text("Nenhum outro posto compatível perto desta parada.")
            } else {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    alternatives.forEach { c ->
                        Column(Modifier.fillMaxWidth().clickable { onPick(c.station.id) }.padding(vertical = 10.dp)) {
                            Text(c.station.name, style = MaterialTheme.typography.titleSmall)
                            Text(
                                "km ${c.routeKm.toInt()} · ${Fmt.connector(c.connector.type)} ${Fmt.kw(c.connector.kw ?: 0.0)} · " +
                                    "${String.format(Fmt.PT_BR, "%.1f", c.offsetKm)} km da rota",
                                style = MaterialTheme.typography.bodySmall, color = Ora5Colors.Muted,
                            )
                        }
                        HorizontalDivider(color = Ora5Colors.Border)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Fechar") } },
    )
}
