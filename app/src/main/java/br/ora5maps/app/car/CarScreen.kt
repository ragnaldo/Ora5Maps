package br.ora5maps.app.car

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import br.ora5maps.app.AppContainer
import br.ora5maps.app.R
import br.ora5maps.app.ui.Fmt
import br.ora5maps.app.ui.NumberField
import br.ora5maps.app.ui.SectionCard
import br.ora5maps.app.ui.theme.Ora5Colors
import br.ora5maps.core.car.CarOverrides
import br.ora5maps.core.car.CarProfile
import br.ora5maps.core.car.Ora5Version
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

/** Ficha atual como edição completa, com um campo trocado. */
private fun CarProfile.overrides() = CarOverrides(nominalKwh, batteryHealthPct, inmetroKm, dcPeakKw, acObcKw, massKg, cdA, dcCurve)

@Composable
fun CarScreen(container: AppContainer) {
    val context = LocalContext.current
    val vm: CarViewModel = viewModel(factory = viewModelFactory {
        initializer { CarViewModel(container.settings, container.calibration, container.trip, context.applicationContext) }
    })
    val ui by vm.ui.collectAsStateWithLifecycle()
    var registering by remember { mutableStateOf(false) }
    var resetCount by remember { mutableIntStateOf(0) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let(vm::setPhoto) }
    val fieldsKey = ui.version to resetCount

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Meu carro", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            SingleChoiceSegmentedButtonRow {
                Ora5Version.entries.forEachIndexed { i, v ->
                    SegmentedButton(
                        selected = ui.version == v, onClick = { vm.setVersion(v) },
                        shape = SegmentedButtonDefaults.itemShape(i, Ora5Version.entries.size),
                        colors = SegmentedButtonDefaults.colors(activeContainerColor = Ora5Colors.Red, activeContentColor = Ora5Colors.Surface),
                    ) { Text(v.name) }
                }
            }
        }

        CarPhoto(ui.photo) { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }

        SectionCard("Autonomia") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Inmetro", color = Ora5Colors.Muted, style = MaterialTheme.typography.labelMedium)
                    Text(Fmt.km(ui.inmetroKm), style = MaterialTheme.typography.headlineSmall)
                }
                Text("→", style = MaterialTheme.typography.headlineSmall, color = Ora5Colors.Red, modifier = Modifier.padding(horizontal = 12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Seu carro, hoje", color = Ora5Colors.Muted, style = MaterialTheme.typography.labelMedium)
                    Text("${ui.todayKm} km", style = MaterialTheme.typography.headlineSmall, color = Ora5Colors.GreenText)
                }
            }
            Text(
                "Fator pessoal ${String.format(Fmt.PT_BR, "%.2f", ui.factor)} · ${ui.trips} viagens registradas",
                style = MaterialTheme.typography.bodySmall, color = Ora5Colors.Muted,
            )
        }

        SectionCard("Ficha") {
            val c = ui.car
            NumberField("Bateria (kWh)", c.nominalKwh, fieldsKey) { vm.edit(c.overrides().copy(nominalKwh = it)) }
            NumberField("Saúde da bateria (%)", c.batteryHealthPct, fieldsKey) { v -> if (v <= 100) vm.edit(c.overrides().copy(batteryHealthPct = v)) }
            NumberField("Autonomia Inmetro (km)", c.inmetroKm, fieldsKey) { vm.edit(c.overrides().copy(inmetroKm = it)) }
            NumberField("Recarga DC máxima (kW)", c.dcPeakKw, fieldsKey) { vm.edit(c.overrides().copy(dcPeakKw = it)) }
            NumberField("Recarga AC (kW)", c.acObcKw, fieldsKey) { vm.edit(c.overrides().copy(acObcKw = it)) }
            NumberField("Massa (kg)", c.massKg, fieldsKey) { vm.edit(c.overrides().copy(massKg = it)) }
            NumberField("CdA (m²)", c.cdA, fieldsKey) { vm.edit(c.overrides().copy(cdA = it)) }
            TextButton(onClick = { vm.edit(CarOverrides()); resetCount++ }) { Text("Voltar à ficha de fábrica", color = Ora5Colors.Red) }
        }

        SectionCard("Curva de recarga DC") {
            val max = ui.car.dcCurve.bands.maxOf { it.kw }
            ui.car.dcCurve.bands.forEach { b ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${b.fromPct.roundToInt()}–${b.toPct.roundToInt()}%", Modifier.width(72.dp), style = MaterialTheme.typography.bodySmall)
                    Box(Modifier.weight(1f).height(14.dp)) {
                        Box(
                            Modifier.fillMaxWidth((b.kw / max).toFloat()).fillMaxHeight()
                                .background(Ora5Colors.Green, RoundedCornerShape(7.dp)),
                        )
                    }
                    Text(Fmt.kw(b.kw), Modifier.width(64.dp).padding(start = 8.dp), style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        SectionCard("Calibração") {
            Text(
                "Registre viagens reais para o app aprender o seu consumo. Ele compara com o que tinha previsto.",
                style = MaterialTheme.typography.bodySmall, color = Ora5Colors.Muted,
            )
            Button(
                onClick = { registering = true }, modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Ora5Colors.Red),
            ) { Text("Registrar viagem real") }
            ui.history.take(10).forEach { r ->
                Text(
                    "${Fmt.date(r.epochMs)} · ${Fmt.km(r.distanceKm)} · real ${Fmt.kwh(r.actualKwh)} × previsto ${Fmt.kwh(r.predictedKwh)}",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
    if (registering) RegisterTripDialog(onDismiss = { registering = false }, onRegister = { vm.registerTrip(it); registering = false })
}

/** Foto escolhida pelo dono ou a ilustração do Ora 5; toque troca. */
@Composable
private fun CarPhoto(path: String?, onPick: () -> Unit) {
    val stamp = path?.let { File(it).lastModified() }
    val bitmap by produceState<ImageBitmap?>(null, path, stamp) {
        value = path?.let {
            withContext(Dispatchers.IO) {
                val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
                BitmapFactory.decodeFile(it, opts)?.asImageBitmap()
            }
        }
    }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Ora5Colors.Surface).clickable(onClick = onPick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val b = bitmap
        if (b != null) {
            Image(b, "Foto do seu Ora 5", Modifier.fillMaxWidth().height(190.dp), contentScale = ContentScale.Crop)
        } else {
            Image(painterResource(R.drawable.ora_car), "Ilustração do Ora 5", Modifier.height(150.dp).padding(16.dp))
        }
        Text("Toque para escolher uma foto", Modifier.padding(8.dp), style = MaterialTheme.typography.labelSmall, color = Ora5Colors.Muted)
    }
}
