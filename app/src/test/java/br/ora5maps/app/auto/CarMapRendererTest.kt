package br.ora5maps.app.auto

import android.graphics.Bitmap
import androidx.car.app.model.PlaceListMapTemplate
import androidx.car.app.model.PaneTemplate
import androidx.car.app.navigation.model.MapWithContentTemplate
import androidx.test.ext.junit.runners.AndroidJUnit4
import br.ora5maps.app.data.AppSettings
import br.ora5maps.app.testing.MainDispatcherRule
import br.ora5maps.core.geo.MapProjection
import br.ora5maps.core.route.positionAt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import android.graphics.Rect
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(AndroidJUnit4::class)
class CarMapRendererTest {
    @get:Rule val main = MainDispatcherRule()
    private val f = AutoFixture()

    private fun testFrame() = MapFrame(trip = null, me = f.route.positionAt(10.0), headingDeg = 0f, pins = emptyList(), zoom = 12.0)

    @Test fun carAtCenterAndPinsAhead() {
        val deps = f.deps()
        val me = f.route.positionAt(150.0)
        val proj = MapProjection(me, 12.0, 800, 480)
        val o = overlayPositions(proj, deps.session.active.value!!, me, listOf(f.route.positionAt(160.0)))
        assertEquals(proj.widthPx / 2f, o.carPx.first, 1f)
        assertTrue(o.pinsPx.single().second < o.carPx.second)
        assertTrue(o.routePx.isNotEmpty()); assertTrue(o.routePx.first().second >= o.routePx.last().second)
    }

    @Test fun fallbackAfterThreeFailures() = runTest {
        var fell = false
        val r = CarMapRenderer(f.carContext, snapshot = { null }).apply { onFallback = { fell = true }; frame = { testFrame() } }
        repeat(2) { r.renderOnce() }
        assertFalse(fell)
        r.renderOnce()
        assertTrue(fell); assertTrue(r.fellBack)
    }

    @Test fun carCenteredInVisibleArea() = runTest {
        var seen: MapProjection? = null
        val r = CarMapRenderer(f.carContext, snapshot = { p -> seen = p; null }).apply { frame = { testFrame() } }
        r.onVisibleAreaChanged(Rect(400, 0, 800, 480))
        r.renderOnce()
        val (x, _) = seen!!.toPixel(testFrame().me)
        assertEquals(600f, x, 1f)
    }

    @Test fun successResetsFailures() = runTest {
        var ok = false
        val r = CarMapRenderer(f.carContext, snapshot = { if (ok) Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888) else null })
            .apply { frame = { testFrame() } }
        repeat(2) { r.renderOnce() }
        ok = true; r.renderOnce()
        assertEquals(0, r.failures)
    }

    @Test fun ownMapOffSkipsSnapshots() = runTest {
        var calls = 0
        val r = CarMapRenderer(f.carContext, snapshot = { calls++; null }).apply { frame = { testFrame() } }
        val base = f.deps()
        CarDeps(base.session, MutableStateFlow(AppSettings(carMapOwn = false)), base.model, base.stations, base.me, now = base.now, map = r)
        repeat(3) { r.renderOnce() }
        assertEquals(0, calls); assertEquals(0, r.failures)
    }

    @Test fun ownMapOffUsesAutoPins() {
        val deps = f.deps().let { CarDeps(it.session, MutableStateFlow(AppSettings(carMapOwn = false)), it.model, it.stations, it.me, now = it.now) }
        assertTrue(StationsScreen(f.carContext, deps, StationsScreen.Mode.ROUTE).onGetTemplate() is PlaceListMapTemplate)
        val trip = TripScreen(f.carContext, deps).onGetTemplate()
        assertTrue(trip is PaneTemplate, "$trip")
    }

    @Test fun fallbackSwitchesStationsToAutoPins() = runTest {
        val r = CarMapRenderer(f.carContext, snapshot = { null }).apply { frame = { testFrame() } }
        val base = f.deps()
        val deps = CarDeps(base.session, base.settings, base.model, base.stations, base.me, now = base.now, map = r)
        assertTrue(StationsScreen(f.carContext, deps, StationsScreen.Mode.ROUTE).onGetTemplate() is MapWithContentTemplate)
        repeat(3) { r.renderOnce() }
        val t = StationsScreen(f.carContext, deps, StationsScreen.Mode.ROUTE).onGetTemplate() as PlaceListMapTemplate
        assertEquals(4, t.itemList!!.items.size)
    }
}
