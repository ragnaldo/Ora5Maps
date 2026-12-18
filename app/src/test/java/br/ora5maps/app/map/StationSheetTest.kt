package br.ora5maps.app.map

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import br.ora5maps.app.data.testStation
import br.ora5maps.app.ui.theme.Ora5Theme
import br.ora5maps.core.station.StationFilter
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.test.assertTrue

@RunWith(AndroidJUnit4::class)
class StationSheetTest {
    @get:Rule val compose = createComposeRule()

    private val station = testStation("ocm-1", 120.0, name = "Eletroposto Queluz")
    private val stationUnknownKw = testStation("ocm-2", null)
    private val stateWithSelection = MapUiState(
        filter = StationFilter(), visible = listOf(station), selected = station, me = null,
        arrivalSocPct = 64.0, minutesTo80 = 9.0, camera = DEFAULT_CAMERA,
    )

    @Test fun sheetShowsArrivalAndNavigates() {
        var nav = false
        compose.setContent { Ora5Theme { StationSheet(station, arrivalSocPct = 64.0, minutesTo80 = 9.0, onNavigate = { nav = true }, onFavorite = {}) } }
        compose.onNodeWithText("Você chega com 64%").assertExists(); compose.onNodeWithText("até 80% em 9 min").assertExists()
        compose.onNodeWithText("Navegar no Maps").performClick(); assertTrue(nav)
    }

    @Test fun unknownPowerLabel() {
        compose.setContent { Ora5Theme { StationSheet(stationUnknownKw, null, null, {}, {}) } }
        compose.onNodeWithText("potência desconhecida", substring = true).assertExists()
    }

    @Test @Config(qualifiers = "w900dp-h700dp") fun wideShowsSidePanel() {
        compose.setContent { Ora5Theme { MapScreenContent(stateWithSelection, wide = true) } }
        compose.onNodeWithTag("station-side-panel").assertExists()
    }

    @Test fun recenterButtonWhenNotFollowing() {
        var recentered = false
        val here = Fix(station.pos, 10f)
        val state = stateWithSelection.copy(selected = null, me = here, following = false)
        compose.setContent { Ora5Theme { MapScreenContent(state, wide = false, MapActions(onRecenter = { recentered = true })) } }
        compose.onNodeWithText("Centralizar").performClick(); assertTrue(recentered)
    }

    @Test fun noRecenterButtonWhileFollowing() {
        val state = stateWithSelection.copy(selected = null, me = Fix(station.pos, 10f), following = true)
        compose.setContent { Ora5Theme { MapScreenContent(state, wide = false) } }
        compose.onNodeWithText("Centralizar").assertDoesNotExist()
    }

    @Test fun narrowShowsBottomSheet() {
        compose.setContent { Ora5Theme { MapScreenContent(stateWithSelection, wide = false) } }
        compose.onNodeWithTag("station-bottom-sheet").assertExists()
        compose.onNodeWithText("Eletroposto Queluz").assertExists()
    }
}
