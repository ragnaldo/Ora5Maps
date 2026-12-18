package br.ora5maps.app.trip

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import br.ora5maps.app.testing.stationAt
import br.ora5maps.app.testing.straightRoute
import br.ora5maps.app.ui.theme.Ora5Theme
import br.ora5maps.core.plan.PlanResult
import br.ora5maps.core.plan.PlannedStop
import br.ora5maps.core.plan.SocPoint
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertTrue

@RunWith(AndroidJUnit4::class)
class PlanResultScreenTest {
    @get:Rule val compose = createComposeRule()

    private val route = straightRoute(432.0)
    private val station = stationAt(route, 245.0, "Eletroposto Queluz/SP")
    private val stop = PlannedStop(
        station, station.connectors[0], 245.0, 1_797_600_000_000L, 18.0, 74.0, 21.0, 32.6, 68.0, false,
    )
    private val readyFixture = PlanUi.Ready(
        PlanResult.Ok(
            stops = listOf(stop), arrivalSocPct = 17.0, arrivalEpochMs = 1_797_610_000_000L, distanceKm = 432.0,
            driveMinutes = 305.0, chargeMinutes = 21.0, totalMinutes = 326.0, totalKwh = 76.0, totalCost = 68.0,
            kwhPer100 = 17.6, socProfile = listOf(SocPoint(0.0, 92.0), SocPoint(245.0, 18.0), SocPoint(245.0, 74.0), SocPoint(432.0, 17.0)),
            rawKwhNoFactor = 76.0,
        ),
        route, emptyList(), "28 °C, sem chuva",
    )

    @Test fun resultScreenShowsStopLine() {
        compose.setContent { Ora5Theme { PlanResultScreen(readyFixture, {}, {}, {}, { _, _ -> }) } }
        compose.onNodeWithText("Carregar até 74% · 21 min", substring = true).assertExists()
        compose.onNodeWithText("Iniciar viagem").assertExists()
        compose.onNodeWithText("Eletroposto Queluz/SP").assertExists()
        compose.onNodeWithText("5h26", substring = true).assertExists()
    }

    @Test fun swapButtonCallsBack() {
        var swapped = -1
        compose.setContent { Ora5Theme { PlanResultScreen(readyFixture, {}, {}, { swapped = it }, { _, _ -> }) } }
        compose.onNodeWithText("Trocar").performScrollTo().performClick()
        assertTrue(swapped == 0)
    }
}
