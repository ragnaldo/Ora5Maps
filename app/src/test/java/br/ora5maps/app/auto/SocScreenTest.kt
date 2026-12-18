package br.ora5maps.app.auto

import androidx.test.ext.junit.runners.AndroidJUnit4
import br.ora5maps.app.testing.MainDispatcherRule
import br.ora5maps.app.testing.await
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertEquals

@RunWith(AndroidJUnit4::class)
class SocScreenTest {
    @get:Rule val main = MainDispatcherRule()
    private val f = AutoFixture()

    @Test fun gridHasTenSteps() =
        assertEquals((1..10).map { "${it * 10}%" }, gridItems(SocScreen(f.carContext, f.deps()).onGetTemplate()).map { it.title.toString() })

    @Test fun socGridUpdatesSession() = runTest {
        val deps = f.deps()
        val item = gridItems(SocScreen(f.carContext, deps).onGetTemplate()).first { it.title.toString() == "40%" }
        click(item.onClickDelegate!!)
        assertEquals(40.0, deps.session.active.await { it?.socAnchorPct == 40.0 }!!.socAnchorPct)
    }
}
