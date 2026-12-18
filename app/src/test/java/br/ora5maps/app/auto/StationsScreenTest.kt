package br.ora5maps.app.auto

import androidx.car.app.model.CarColor
import androidx.car.app.model.ForegroundCarColorSpan
import androidx.test.ext.junit.runners.AndroidJUnit4
import br.ora5maps.app.testing.MainDispatcherRule
import br.ora5maps.app.testing.START
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(AndroidJUnit4::class)
class StationsScreenTest {
    @get:Rule val main = MainDispatcherRule()
    private val f = AutoFixture()

    @Test fun homeHidesRouteStationsWithoutTrip() =
        assertEquals(listOf("Viagem ativa", "Postos perto"), listRows(HomeScreen(f.carContext, f.deps(null)).onGetTemplate()).map { it.title.toString() })

    @Test fun homeShowsRouteStationsWithTrip() =
        assertEquals(
            listOf("Viagem ativa", "Postos perto", "Postos na rota"),
            listRows(HomeScreen(f.carContext, f.deps()).onGetTemplate()).map { it.title.toString() },
        )

    @Test fun routeModeListsStationsAhead() {
        val rows = listRows(StationsScreen(f.carContext, f.deps(), StationsScreen.Mode.ROUTE).onGetTemplate())
        assertEquals(listOf("Posto 180", "Posto 220", "Eletroposto Queluz/SP", "Posto 300"), rows.map { it.title.toString() })
        assertTrue(rows[0].texts[0].toString().endsWith("· 30 km"), rows[0].texts[0].toString())
        assertTrue(rows[0].texts[1].toString().startsWith("CCS2 120 kW · chega com "))
    }

    @Test fun belowReserveRowIsRed() {
        val row = listRows(StationsScreen(f.carContext, f.deps(), StationsScreen.Mode.ROUTE).onGetTemplate()).last()
        val line = row.texts[1]
        assertTrue(line.toString().contains("abaixo da reserva"))
        assertTrue(line.spans.any { (it.carSpan as? ForegroundCarColorSpan)?.color == CarColor.RED })
    }

    @Test fun nearModeSortsByDistance() {
        val rows = listRows(StationsScreen(f.carContext, f.deps(null, me = START), StationsScreen.Mode.NEAR).onGetTemplate())
        assertEquals("Posto 120", rows.first().title.toString())
        assertEquals(5, rows.size)
    }

    @Test fun tapOpensStationPanelWithNavigate() {
        val row = listRows(StationsScreen(f.carContext, f.deps(), StationsScreen.Mode.ROUTE).onGetTemplate()).first()
        click(row.onClickDelegate!!)
        val pushed = f.carContext.getCarService(androidx.car.app.testing.TestScreenManager::class.java).screensPushed.last()
        clickAction(pushed.onGetTemplate(), "Navegar")
        assertTrue(f.carContext.startCarAppIntents.single().data.toString().contains("Posto 180"))
    }
}
