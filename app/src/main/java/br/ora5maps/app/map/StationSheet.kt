package br.ora5maps.app.map

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import br.ora5maps.app.ui.Fmt
import br.ora5maps.app.ui.theme.Ora5Colors
import br.ora5maps.core.station.Connector
import br.ora5maps.core.station.Station
import kotlin.math.roundToInt

/** Detalhes do posto, igual à maquete. */
@Composable
fun StationSheet(
    station: Station,
    arrivalSocPct: Double?,
    minutesTo80: Double?,
    onNavigate: () -> Unit,
    onFavorite: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(station.name, style = MaterialTheme.typography.titleLarge)
                Text(
                    listOfNotNull(station.operator, station.address.ifBlank { null }).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium, color = Ora5Colors.Muted,
                )
            }
            IconButton(onClick = onFavorite) {
                Icon(
                    if (station.isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                    contentDescription = if (station.isFavorite) "Tirar dos favoritos" else "Favoritar",
                    tint = if (station.isFavorite) Ora5Colors.Red else Ora5Colors.Muted,
                )
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            station.connectors.forEach { ConnectorCard(it) }
        }
        if (station.operational == false) {
            Text("Fora de operação: não entra no planejamento", color = Ora5Colors.RedDark, style = MaterialTheme.typography.bodyMedium)
        }
        if (arrivalSocPct != null) {
            Row(
                Modifier.fillMaxWidth().background(Ora5Colors.Green.copy(alpha = 0.12f), RoundedCornerShape(12.dp)).padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Você chega com ${arrivalSocPct.roundToInt()}%", color = Ora5Colors.GreenText, fontWeight = FontWeight.SemiBold)
                if (minutesTo80 != null) Text("até 80% em ${minutesTo80.roundToInt()} min", color = Ora5Colors.GreenText)
            }
        }
        Text(
            station.pricePerKwh?.let { Fmt.pricePerKwh(it) } ?: station.priceText?.ifBlank { null } ?: "Preço não informado",
            style = MaterialTheme.typography.bodyMedium,
        )
        station.lastVerifiedEpochMs?.let {
            Text("Verificado em ${Fmt.date(it)}", style = MaterialTheme.typography.bodySmall, color = Ora5Colors.Muted)
        }
        Spacer(Modifier.height(2.dp))
        Button(
            onClick = onNavigate,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Ora5Colors.Red),
        ) { Text("Navegar no Maps") }
    }
}

@Composable
private fun ConnectorCard(c: Connector) {
    val color = if (c.dc) Ora5Colors.Green else Ora5Colors.Blue
    Column(
        Modifier.border(1.dp, Ora5Colors.Border, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Text(Fmt.connector(c.type), fontWeight = FontWeight.SemiBold, color = color)
        Text(
            (c.kw?.let { Fmt.kw(it) } ?: "potência desconhecida") + " · ${if (c.dc) "DC" else "AC"} · ${c.count}x",
            style = MaterialTheme.typography.bodySmall,
        )
    }
}
