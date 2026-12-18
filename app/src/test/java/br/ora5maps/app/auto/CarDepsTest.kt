package br.ora5maps.app.auto

import androidx.test.ext.junit.runners.AndroidJUnit4
import br.ora5maps.app.testing.MainDispatcherRule
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertNotSame
import kotlin.test.assertSame

@RunWith(AndroidJUnit4::class)
class CarDepsTest {
    @get:Rule val main = MainDispatcherRule()
    private val fx = AutoFixture()

    @Test fun corridorIsComputedOncePerTripAndStations() {
        val deps = fx.deps()
        val t = deps.session.active.value!!
        val first = deps.corridorFor(t)
        assertSame(first, deps.corridorFor(t.copy(currentKm = t.currentKm + 1.0)))
        (deps.stations as MutableStateFlow).value = fx.stations.drop(1)
        assertNotSame(first, deps.corridorFor(t))
    }
}
