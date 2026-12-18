package br.ora5maps.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.lifecycleScope
import br.ora5maps.app.car.CarScreen
import br.ora5maps.app.map.MapScreen
import br.ora5maps.app.settings.SettingsScreen
import br.ora5maps.app.trip.PlanScreen
import br.ora5maps.app.trip.TripTrackingService
import br.ora5maps.app.ui.Ora5NavHost
import br.ora5maps.app.ui.Tab
import br.ora5maps.app.ui.theme.Ora5Theme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = (application as Ora5App).container
        lifecycleScope.launch { TripTrackingService.resume(applicationContext, container.trip) }
        setContent {
            Ora5Theme {
                Ora5NavHost { tab ->
                    when (tab) {
                        Tab.MAPA -> MapScreen(container)
                        Tab.VIAGEM -> PlanScreen(container)
                        Tab.CARRO -> CarScreen(container)
                        Tab.AJUSTES -> SettingsScreen(container)
                    }
                }
            }
        }
    }
}
