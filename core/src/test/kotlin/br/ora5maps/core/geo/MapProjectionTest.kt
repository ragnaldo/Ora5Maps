package br.ora5maps.core.geo

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MapProjectionTest {
    @Test fun centerMapsToMiddle() {
        val p = MapProjection(LatLng(-23.0, -46.0), 12.0, 800, 400)
        val (x, y) = p.toPixel(LatLng(-23.0, -46.0))
        assertEquals(400f, x, 0.5f); assertEquals(200f, y, 0.5f)
    }

    @Test fun centerGoesToAnchor() {
        val c = LatLng(-23.0, -46.0)
        val p = MapProjection(c, 12.0, 800, 400, anchorX = 600.0, anchorY = 250.0)
        val (x, y) = p.toPixel(c)
        assertEquals(600f, x, 0.5f); assertEquals(250f, y, 0.5f)
    }

    @Test fun middleIsImageCenter() {
        val p = MapProjection(LatLng(-23.0, -46.0), 12.0, 800, 400, anchorX = 600.0, anchorY = 250.0)
        val (x, y) = p.toPixel(p.middle())
        assertEquals(400f, x, 0.5f); assertEquals(200f, y, 0.5f)
    }

    @Test fun oneDegreeEastAtZoom0() {
        val p = MapProjection(LatLng(0.0, 0.0), 0.0, 512, 512)
        assertEquals(256f + 512f / 360f, p.toPixel(LatLng(0.0, 1.0)).first, 0.01f)
    }

    @Test fun northIsUpAndZoomDoublesScale() {
        val c = LatLng(-23.0, -46.0)
        val z10 = MapProjection(c, 10.0, 800, 400); val z11 = MapProjection(c, 11.0, 800, 400)
        val north = LatLng(-22.99, -46.0)
        assertTrue(z10.toPixel(north).second < 200f)
        assertEquals((200f - z10.toPixel(north).second) * 2, 200f - z11.toPixel(north).second, 0.05f)
    }
}
