package br.ora5maps.app

import android.app.Application
import br.ora5maps.app.data.StationSyncWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class Ora5App : Application() {
    lateinit var container: AppContainer
        private set

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    override fun onCreate() {
        super.onCreate()
        container = DefaultAppContainer(this)
        StationSyncWorker.scheduleWeekly(this)
        scope.launch {
            // Primeira abertura: baixa os postos se o cache estiver vazio e já houver chave.
            if (container.stations.count() == 0 && container.settings.settings.first().ocmKey.isNotBlank()) {
                StationSyncWorker.runOnce(this@Ora5App)
            }
        }
    }
}
