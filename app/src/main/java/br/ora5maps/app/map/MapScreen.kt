package br.ora5maps.app.map

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import br.ora5maps.app.AppContainer
import br.ora5maps.app.ui.isWide
import br.ora5maps.app.ui.theme.Ora5Colors
import br.ora5maps.core.geo.LatLng
import br.ora5maps.core.maps.MapsLinks
import br.ora5maps.core.station.ConnectorType
import br.ora5maps.core.station.Station

/** Ações da tela Mapa (padrões vazios para testes e prévias). */
data class MapActions(
    val onToggleConnector: (ConnectorType) -> Unit = {},
    val onSetMinKw: (Double) -> Unit = {},
    val onToggleDc: () -> Unit = {},
    val onToggleFavorites: () -> Unit = {},
    val onSetOperator: (String?) -> Unit = {},
    val onSelect: (String?) -> Unit = {},
    val onFavorite: (String) -> Unit = {},
    val onNavigate: (Station) -> Unit = {},
    val onLongPress: (LatLng) -> Unit = {},
    val onRecenter: () -> Unit = {},
    val onUserMovedMap: () -> Unit = {},
)

@Composable
fun MapScreen(container: AppContainer) {
    val vm: MapViewModel = viewModel(factory = viewModelFactory {
        initializer { MapViewModel(container.settings, container.stations, container.calibration, container.location) }
    })
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        container.location.refreshPermission()
    }
    LaunchedEffect(Unit) {
        permission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }
    var manualAt by remember { mutableStateOf<LatLng?>(null) }
    val actions = MapActions(
        onToggleConnector = vm::toggleConnector,
        onSetMinKw = vm::setMinKw,
        onToggleDc = vm::toggleDcOnly,
        onToggleFavorites = vm::toggleFavorites,
        onSetOperator = vm::setOperator,
        onSelect = vm::select,
        onFavorite = vm::favorite,
        onNavigate = { openNavigation(context, it.pos) },
        onLongPress = { manualAt = it },
        onRecenter = vm::recenter,
        onUserMovedMap = vm::onUserMovedMap,
    )
    MapScreenContent(state, isWide(LocalConfiguration.current.screenWidthDp), actions) { m ->
        OraMap(
            stations = state.visible,
            selectedId = state.selected?.id,
            me = state.me,
            camera = state.camera,
            modifier = m,
            follow = state.following,
            onStationClick = actions.onSelect,
            onLongPress = actions.onLongPress,
            onUserMovedMap = actions.onUserMovedMap,
        )
    }
    manualAt?.let { pos ->
        ManualStationDialog(
            onDismiss = { manualAt = null },
            onSave = { name, type, kw, dc -> vm.addManual(pos, name, type, kw, dc); manualAt = null },
        )
    }
}

/** Abre a navegação no Google Maps; sem o Maps, deixa o Android escolher. */
fun openNavigation(context: Context, pos: LatLng) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(MapsLinks.navigationUri(pos))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(Intent(intent).setPackage("com.google.android.apps.maps"))
    } catch (e: ActivityNotFoundException) {
        runCatching { context.startActivity(intent) }
    }
}

@Composable
fun MapScreenContent(
    state: MapUiState,
    wide: Boolean,
    actions: MapActions = MapActions(),
    map: @Composable (Modifier) -> Unit = { Box(it.background(Ora5Colors.Bg)) },
) {
    val sheet: @Composable (Modifier) -> Unit = { m ->
        state.selected?.let { s ->
            StationSheet(
                s, state.arrivalSocPct, state.minutesTo80,
                onNavigate = { actions.onNavigate(s) }, onFavorite = { actions.onFavorite(s.id) }, modifier = m,
            )
        }
    }
    if (wide) {
        Row(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxHeight()) {
                map(Modifier.fillMaxSize())
                Overlays(state, actions)
                RecenterButton(state, actions, Modifier.align(Alignment.CenterEnd))
            }
            Surface(Modifier.width(360.dp).fillMaxHeight().testTag("station-side-panel"), color = Ora5Colors.Surface) {
                if (state.selected != null) {
                    sheet(Modifier.verticalScroll(rememberScrollState()))
                } else {
                    Text(
                        "Toque num posto para ver os detalhes. Toque e segure no mapa para cadastrar um posto.",
                        Modifier.padding(24.dp), color = Ora5Colors.Muted,
                    )
                }
            }
        }
    } else {
        Box(Modifier.fillMaxSize()) {
            map(Modifier.fillMaxSize())
            Overlays(state, actions)
            RecenterButton(state, actions, Modifier.align(Alignment.CenterEnd))
            if (state.selected != null) {
                Surface(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().testTag("station-bottom-sheet"),
                    shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
                    color = Ora5Colors.Surface,
                    shadowElevation = 12.dp,
                ) { sheet(Modifier) }
            }
        }
    }
}

/** Aparece depois que o dono arrasta o mapa: volta a seguir o carro. */
@Composable
private fun RecenterButton(state: MapUiState, actions: MapActions, modifier: Modifier) {
    if (state.following || state.me == null) return
    Surface(modifier.padding(12.dp), shape = RoundedCornerShape(14.dp), color = Ora5Colors.Surface, shadowElevation = 4.dp) {
        TextButton(onClick = actions.onRecenter) { Text("Centralizar", color = Ora5Colors.Red) }
    }
}

@Composable
private fun Overlays(state: MapUiState, actions: MapActions) {
    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        FilterChips(state.filter, state.operators, actions)
        if (state.totalStations == 0) {
            Surface(
                Modifier.padding(12.dp), shape = RoundedCornerShape(14.dp), color = Ora5Colors.Surface, shadowElevation = 4.dp,
            ) {
                Text(
                    "Nenhum posto no celular ainda. Cadastre a chave do Open Charge Map em Ajustes.",
                    Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Composable
private fun ManualStationDialog(onDismiss: () -> Unit, onSave: (String, ConnectorType, Double, Boolean) -> Unit) {
    var name by remember { mutableStateOf("") }
    var kwText by remember { mutableStateOf("60") }
    var ccs by remember { mutableStateOf(true) }
    var dc by remember { mutableStateOf(true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Cadastrar posto aqui") },
        text = {
            Column {
                OutlinedTextField(name, { name = it }, label = { Text("Nome") }, singleLine = true)
                OutlinedTextField(
                    kwText, { kwText = it }, label = { Text("Potência (kW)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(ccs, { ccs = it }); Text(if (ccs) "CCS2" else "Tipo 2")
                    Checkbox(dc, { dc = it }); Text("DC")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val kw = kwText.replace(',', '.').toDoubleOrNull() ?: 0.0
                onSave(name, if (ccs) ConnectorType.CCS2 else ConnectorType.TYPE2, kw, dc)
            }) { Text("Salvar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}
