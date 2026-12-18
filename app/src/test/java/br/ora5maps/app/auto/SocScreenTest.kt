package br.ora5maps.app.auto

import androidx.test.ext.junit.runners.AndroidJUnit4
import br.ora5maps.app.testing.MainDispatcherRule
import br.ora5maps.app.testing.await
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(AndroidJUnit4::class)
class SocScreenTest {
    @get:Rule val main = MainDispatcherRule()
    private val f = AutoFixture()

    @Test fun gridHasTenSteps() =
        assertEquals((1..10).map { "${it * 10}%" }, gridItems(SocScreen(f.carContext, f.deps()).onGetTemplate()).map { it.title.toString() })

    @Test fun smallHostGridUsesBiggerSteps() =
        assertEquals(listOf("20%", "40%", "60%", "80%", "100%"), gridItems(SocScreen(f.carContext, f.deps(), gridLimit = { 6 }).onGetTemplate()).map { it.title.toString() })

    @Test fun stepsFitLimit() {
        for (limit in 1..12) assertTrue(socSteps(limit).size <= limit && socSteps(limit).last() == 100, "limite $limit: ${socSteps(limit)}")
    }

    @Test fun socGridUpdatesSession() = runTest {
        val deps = f.deps()
        val screens = f.carContext.getCarService(androidx.car.app.testing.TestScreenManager::class.java)
        androidx.car.app.testing.ScreenController(TripScreen(f.carContext, deps)).moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        val soc = SocScreen(f.carContext, deps)
        androidx.car.app.testing.ScreenController(soc).moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        val item = gridItems(soc.onGetTemplate()).first { it.title.toString() == "40%" }
        click(item.onClickDelegate!!)
        assertTrue(soc in screens.screensRemoved, "a grade fecha depois do toque")
        assertEquals(40.0, deps.session.active.await { it?.socAnchorPct == 40.0 }!!.socAnchorPct)
    }
}
