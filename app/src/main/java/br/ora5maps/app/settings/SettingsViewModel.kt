package br.ora5maps.app.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.ora5maps.app.data.AppSettings
import br.ora5maps.app.data.RefreshResult
import br.ora5maps.app.data.SettingsStore
import br.ora5maps.app.data.StationRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

const val MSG_REFRESHING = "Atualizando postos…"

fun refreshText(r: RefreshResult): String = when (r) {
    is RefreshResult.Ok -> "${r.count} postos atualizados"
    RefreshResult.NoKey -> "Cadastre a chave do Open Charge Map"
    RefreshResult.Unauthorized -> "Confira a chave do Open Charge Map em Ajustes"
    RefreshResult.Offline -> "Sem conexão"
}

class SettingsViewModel(private val store: SettingsStore, private val stations: StationRepository) : ViewModel() {
    val settings: StateFlow<AppSettings> = store.settings.stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun update(f: (AppSettings) -> AppSettings) {
        viewModelScope.launch { store.update(f) }
    }

    fun refreshNow() {
        if (_message.value == MSG_REFRESHING) return
        _message.value = MSG_REFRESHING
        viewModelScope.launch {
            _message.value = refreshText(stations.refresh(store.settings.first().ocmKey))
        }
    }
}
