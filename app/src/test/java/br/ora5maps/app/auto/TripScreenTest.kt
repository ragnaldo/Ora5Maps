package br.ora5maps.app.auto

import androidx.car.app.model.CarColor
import androidx.car.app.navigation.model.MapWithContentTemplate
import androidx.test.ext.junit.runners.AndroidJUnit4
import br.ora5maps.app.testing.MainDispatcherRule
import br.ora5maps.app.testing.await
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(AndroidJUnit4::class)
class TripScreenTest {
    @get:Rule val main = MainDispatcherRule()
    private val f = AutoFixture()

    @Test fun tripPaneRows() {
        val texts = paneTexts(TripScreen(f.carContext, f.deps()).onGetTemplate())
        assertTrue(texts.contains("Próxima parada: Eletroposto Queluz/SP"), "$texts")
        assertTrue(texts.any { it.startsWith("Chega com ") })
        assertTrue(texts.any { it.startsWith("Carregar até ") && it.endsWith(" min") })
        assertTrue(texts.any { it.startsWith("Destino ") })
        assertTrue(texts.any { it.matches(Regex("95 km · chegada \\d\\d:\\d\\d · CCS2 120 kW")) }, "$texts")
    }

    @Test fun noActiveTripMessage() =
        assertEquals("Nenhuma viagem ativa. Planeje no celular.", messageText(TripScreen(f.carContext, f.deps(null)).onGetTemplate()))

    @Test fun navigateStartsMapsWithGeoUri() {
        clickAction(TripScreen(f.carContext, f.deps()).onGetTemplate(), "Navegar até a parada")
        val uri = f.carContext.startCarAppIntents.single().data.toString()
        assertTrue(uri.startsWith("geo:0,0?q=")); assertTrue(uri.contains("Eletroposto Queluz/SP"))
    }

    @Test fun primaryActionIsRed() {
        val nav = allActions(TripScreen(f.carContext, f.deps()).onGetTemplate()).first { it.title.toString() == "Navegar até a parada" }
        assertEquals(CarColor.RED, nav.backgroundColor)
    }

    @Test fun actionStripHasRouteStationsAndNextLeg() {
        val t = TripScreen(f.carContext, f.deps()).onGetTemplate() as MapWithContentTemplate
        assertEquals(listOf("Postos na rota", "Próxima etapa"), t.actionStrip!!.actions.map { it.title.toString() })
    }

    @Test fun lowSocAsksToReplan() {
        val deps = f.deps()
        runBlocking { deps.session.updateSoc(20.0) }
        deps.session.active.let { runBlocking { it.await { t -> t?.needsReplan == true } } }
        val t = TripScreen(f.carContext, deps).onGetTemplate()
        assertTrue(paneTexts(t).contains("Carga abaixo do previsto: replanejar?"))
        assertTrue(allActions(t).any { it.title.toString() == "Replanejar" })
    }

    @Test fun updateSocOpensGrid() {
        clickAction(TripScreen(f.carContext, f.deps()).onGetTemplate(), "Atualizar %")
        assertTrue(f.carContext.getCarService(androidx.car.app.testing.TestScreenManager::class.java).screensPushed.last() is SocScreen)
    }
}
