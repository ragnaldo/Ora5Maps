package br.ora5maps.app.car

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import br.ora5maps.app.ui.parseDecimal
import br.ora5maps.app.ui.theme.Ora5Colors

private val MODES = listOf("km/kWh", "kWh/100 km", "% bateria")

/** Monta a entrada a partir do que foi digitado; `null` se faltar algo. */
fun registerInputOf(mode: Int, km: String, a: String, b: String): RegisterInput? {
    val k = parseDecimal(km)?.takeIf { it > 0 } ?: return null
    val x = parseDecimal(a) ?: return null
    return when (mode) {
        0 -> x.takeIf { it > 0 }?.let { RegisterInput.KmPerKwh(k, it) }
        1 -> x.takeIf { it > 0 }?.let { RegisterInput.KwhPer100(k, it) }
        else -> parseDecimal(b)?.takeIf { x in 0.0..100.0 && it in 0.0..100.0 && x > it }?.let { RegisterInput.Soc(k, x, it) }
    }
}

@Composable
fun RegisterTripDialog(onDismiss: () -> Unit, onRegister: (RegisterInput) -> Unit) {
    var mode by remember { mutableIntStateOf(0) }
    var km by remember { mutableStateOf("") }
    var a by remember { mutableStateOf("") }
    var b by remember { mutableStateOf("") }
    val input = registerInputOf(mode, km, a, b)
    val decimal = KeyboardOptions(keyboardType = KeyboardType.Decimal)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Registrar viagem real") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Use o que o painel do carro mostrou no fim da viagem.")
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    MODES.forEachIndexed { i, label ->
                        SegmentedButton(
                            selected = mode == i, onClick = { mode = i },
                            shape = SegmentedButtonDefaults.itemShape(i, MODES.size),
                            colors = SegmentedButtonDefaults.colors(activeContainerColor = Ora5Colors.RedTint, activeContentColor = Ora5Colors.RedDark),
                        ) { Text(label) }
                    }
                }
                OutlinedTextField(km, { km = it }, label = { Text("Distância (km)") }, singleLine = true, keyboardOptions = decimal)
                when (mode) {
                    0 -> OutlinedTextField(a, { a = it }, label = { Text("Média (km/kWh)") }, singleLine = true, keyboardOptions = decimal)
                    1 -> OutlinedTextField(a, { a = it }, label = { Text("Consumo (kWh/100 km)") }, singleLine = true, keyboardOptions = decimal)
                    else -> {
                        OutlinedTextField(a, { a = it }, label = { Text("Bateria no início (%)") }, singleLine = true, keyboardOptions = decimal)
                        OutlinedTextField(b, { b = it }, label = { Text("Bateria no fim (%)") }, singleLine = true, keyboardOptions = decimal)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { input?.let(onRegister) }, enabled = input != null) { Text("Registrar", color = Ora5Colors.Red) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}
