package br.ora5maps.app.settings

import androidx.test.ext.junit.runners.AndroidJUnit4
import br.ora5maps.app.testing.MainDispatcherRule
import br.ora5maps.app.testing.TestContainer
import br.ora5maps.app.testing.await
import br.ora5maps.app.testing.stationAt
import br.ora5maps.app.testing.straightRoute
import br.ora5maps.core.api.ApiError
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException
import kotlin.test.assertEquals

@RunWith(AndroidJUnit4::class)
class SettingsViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val container = TestContainer()
    private val svm by lazy { SettingsViewModel(container.settings, container.stations) }

    private suspend fun withKey() = container.settings.update { it.copy(ocmKey = "chave") }

    @Test fun refreshMessages() = runTest {
        withKey(); container.ocmFake.error = ApiError.Unauthorized("Open Charge Map")
        svm.refreshNow()
        assertEquals("Confira a chave do Open Charge Map em Ajustes", svm.message.await { it != null && it != MSG_REFRESHING })
    }

    @Test fun noKeyMessage() = runTest {
        svm.refreshNow()
        assertEquals("Cadastre a chave do Open Charge Map", svm.message.await { it != null && it != MSG_REFRESHING })
    }

    @Test fun offlineMessage() = runTest {
        withKey(); container.ocmFake.error = ApiError.Network(IOException())
        svm.refreshNow()
        assertEquals("Sem conexão", svm.message.await { it != null && it != MSG_REFRESHING })
    }

    @Test fun okMessageCounts() = runTest {
        withKey(); val r = straightRoute(10.0)
        container.ocmFake.result = listOf(stationAt(r, 1.0), stationAt(r, 2.0), stationAt(r, 3.0))
        svm.refreshNow()
        assertEquals("3 postos atualizados", svm.message.await { it != null && it != MSG_REFRESHING })
    }

    @Test fun updatePersists() = runTest {
        svm.update { it.copy(priceDc = 2.5, carMapOwn = false) }
        val s = svm.settings.await { it.priceDc == 2.5 }
        assertEquals(false, s.carMapOwn)
        assertEquals(2.5, container.settings.settings.first().priceDc)
    }
}
