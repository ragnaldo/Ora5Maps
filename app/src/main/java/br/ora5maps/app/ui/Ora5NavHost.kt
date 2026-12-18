package br.ora5maps.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import br.ora5maps.app.ui.theme.Ora5Colors

/** Celular aberto (Fold): a partir de 600 dp de largura. */
fun isWide(widthDp: Int): Boolean = widthDp >= 600

enum class Tab(val label: String, val title: String, val icon: ImageVector) {
    MAPA("Mapa", "Mapa", Icons.Filled.Map),
    VIAGEM("Viagem", "Planejar viagem", Icons.Filled.Route),
    CARRO("Carro", "Meu carro", Icons.Filled.DirectionsCar),
    AJUSTES("Ajustes", "Ajustes", Icons.Filled.Settings),
}

/** Tela provisória, só com o título. */
@Composable
fun PlaceholderScreen(tab: Tab) {
    Box(Modifier.fillMaxSize().padding(24.dp)) {
        Text(tab.title, style = MaterialTheme.typography.titleLarge)
    }
}

/**
 * Abas Mapa · Viagem · Carro · Ajustes, aba ativa em vermelho.
 * Fechado: barra embaixo. Aberto (Fold): trilho à esquerda.
 */
@Composable
fun Ora5NavHost(screen: @Composable (Tab) -> Unit = { PlaceholderScreen(it) }) {
    var current by rememberSaveable { mutableStateOf(Tab.MAPA) }
    val wide = isWide(LocalConfiguration.current.screenWidthDp)
    if (wide) {
        Row(Modifier.fillMaxSize()) {
            NavigationRail(containerColor = Ora5Colors.Surface) {
                Tab.entries.forEach { t ->
                    NavigationRailItem(
                        selected = t == current,
                        onClick = { current = t },
                        icon = { Icon(t.icon, contentDescription = null) },
                        label = { Text(t.label) },
                        colors = NavigationRailItemDefaults.colors(
                            selectedIconColor = Ora5Colors.Red, selectedTextColor = Ora5Colors.Red,
                            indicatorColor = Ora5Colors.RedTint,
                        ),
                    )
                }
            }
            Box(Modifier.weight(1f)) { screen(current) }
        }
    } else {
        Scaffold(
            containerColor = Ora5Colors.Bg,
            bottomBar = {
                NavigationBar(containerColor = Ora5Colors.Surface) {
                    Tab.entries.forEach { t ->
                        NavigationBarItem(
                            selected = t == current,
                            onClick = { current = t },
                            icon = { Icon(t.icon, contentDescription = null) },
                            label = { Text(t.label) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Ora5Colors.Red, selectedTextColor = Ora5Colors.Red,
                                indicatorColor = Ora5Colors.RedTint,
                            ),
                        )
                    }
                }
            },
        ) { inner -> Box(Modifier.padding(inner).fillMaxSize()) { screen(current) } }
    }
}
