package br.ora5maps.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import br.ora5maps.app.ui.theme.Ora5Colors

/** Lê "2,10" ou "2.10". */
fun parseDecimal(text: String): Double? = text.trim().replace(',', '.').toDoubleOrNull()

/** Número com vírgula, sem zeros sobrando: 58,3 · 120 · 0,7. */
fun decimalText(v: Double): String =
    if (v == Math.rint(v)) v.toLong().toString() else String.format(Fmt.PT_BR, "%.2f", v).trimEnd('0').trimEnd(',')

/** Campo numérico: aceita vírgula; só avisa valores válidos e maiores que zero. */
@Composable
fun NumberField(label: String, value: Double, resetKey: Any?, modifier: Modifier = Modifier, onValue: (Double) -> Unit) {
    var text by remember(resetKey) { mutableStateOf(decimalText(value)) }
    val ok = parseDecimal(text)?.let { it > 0 } == true
    OutlinedTextField(
        value = text,
        onValueChange = { t -> text = t; parseDecimal(t)?.takeIf { it > 0 }?.let(onValue) },
        label = { Text(label) },
        isError = !ok,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
fun SectionCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().background(Ora5Colors.Surface, RoundedCornerShape(16.dp))
            .border(1.dp, Ora5Colors.Border, RoundedCornerShape(16.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        content()
    }
}
