package br.ora5maps.app.auto

import android.content.Intent
import androidx.car.app.CarAppService
import androidx.car.app.Screen
import androidx.car.app.ScreenManager
import androidx.car.app.Session
import androidx.car.app.validation.HostValidator
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import br.ora5maps.app.Ora5App
import br.ora5maps.app.trip.TripTrackingService
import kotlinx.coroutines.launch

class Ora5CarAppService : CarAppService() {
    // App pessoal, instalado fora da Play Store: o Android Auto só aceita apps de fora da loja
    // com "Fontes desconhecidas" ligado, e não há lista de hosts confiáveis a conferir.
    // Por isso aceita qualquer host. Não publicar na loja assim.
    override fun createHostValidator(): HostValidator = HostValidator.ALLOW_ALL_HOSTS_VALIDATOR

    override fun onCreateSession(): Session = Ora5Session()
}

class Ora5Session : Session() {
    override fun onCreateScreen(intent: Intent): Screen {
        val container = (carContext.applicationContext as Ora5App).container
        val renderer = CarMapRenderer(carContext, MapLibreSnapshot(carContext))
        // Três falhas seguidas do mapa próprio: a tela atual passa para os pinos do Android Auto.
        renderer.onFallback = { carContext.getCarService(ScreenManager::class.java).top.invalidate() }
        renderer.start(lifecycleScope)
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onDestroy(owner: LifecycleOwner) = renderer.stop()
        })
        lifecycleScope.launch { TripTrackingService.resume(carContext.applicationContext, container.trip) }
        return HomeScreen(carContext, CarDeps.from(container, lifecycleScope, renderer))
    }
}
