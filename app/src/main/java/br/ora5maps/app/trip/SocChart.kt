package br.ora5maps.app.trip

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import br.ora5maps.app.ui.theme.Ora5Colors
import br.ora5maps.core.plan.SocPoint

/** Gráfico da carga ao longo da viagem, com a reserva tracejada em âmbar. */
@Composable
fun SocChart(profile: List<SocPoint>, distanceKm: Double, reservePct: Double, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text("Carga (%)", style = MaterialTheme.typography.labelMedium, color = Ora5Colors.Muted)
        Canvas(Modifier.fillMaxWidth().height(140.dp)) {
            if (profile.isEmpty() || distanceKm <= 0) return@Canvas
            fun x(km: Double) = (km / distanceKm).toFloat() * size.width
            fun y(pct: Double) = (1f - (pct / 100.0).toFloat()) * size.height
            listOf(0.0, 50.0, 100.0).forEach {
                drawLine(Ora5Colors.Border, Offset(0f, y(it)), Offset(size.width, y(it)), strokeWidth = 1f)
            }
            drawLine(
                Ora5Colors.Amber, Offset(0f, y(reservePct)), Offset(size.width, y(reservePct)), strokeWidth = 3f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f)),
            )
            val path = Path()
            profile.forEachIndexed { i, p ->
                if (i == 0) path.moveTo(x(p.km), y(p.socPct)) else path.lineTo(x(p.km), y(p.socPct))
            }
            drawPath(path, Ora5Colors.Green, style = Stroke(width = 5f, cap = StrokeCap.Round))
        }
    }
}
