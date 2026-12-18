package br.ora5maps.app.trip

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import br.ora5maps.app.testing.TEST_NOW
import br.ora5maps.app.ui.Fmt
import br.ora5maps.app.ui.theme.Ora5Theme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertNull

@RunWith(AndroidJUnit4::class)
class PlanFormTest {
    @get:Rule val compose = createComposeRule()

    private val sp = ZoneId.of("America/Sao_Paulo")
    private val form = PlanForm(null, null, socPct = 80.0, reservePct = 15.0, maxChargePct = 80.0)

    // TEST_NOW = 18/12/2026 07:00 em São Paulo.
    @Test fun laterTodayIsToday() = assertEquals(1_797_615_000_000L, departureFor(14, 30, TEST_NOW, sp))

    @Test fun earlierHourIsTomorrow() = assertEquals(1_797_670_800_000L, departureFor(6, 0, TEST_NOW, sp))

    @Test fun showsNowByDefault() {
        compose.setContent { Ora5Theme { PlanFormScreen(form, emptyList(), false, null, {}, {}, {}) } }
        compose.onNodeWithText("Saída: agora").assertExists()
    }

    @Test fun showsChosenTimeAndBackToNow() {
        var changed: PlanForm? = null
        val at = 1_797_615_000_000L
        compose.setContent { Ora5Theme { PlanFormScreen(form.copy(departureEpochMs = at), emptyList(), false, null, { changed = it }, {}, {}) } }
        compose.onNodeWithText("Saída: ${Fmt.hhmm(at)}").assertExists()
        compose.onNodeWithText("Agora").performClick()
        assertNull(changed!!.departureEpochMs)
    }
}
