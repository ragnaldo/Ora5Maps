package br.ora5maps.core.energy

import br.ora5maps.core.car.Ora5
import br.ora5maps.core.car.Ora5Version
import br.ora5maps.core.car.Ora5Version.BEV58
import br.ora5maps.core.geo.LatLng
import br.ora5maps.core.route.Segment
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ConsumptionModelTest {
    private val m = ConsumptionModel(Ora5.preset(BEV58))

    @Test fun referenceReproducesInmetro() {
        for (v in Ora5Version.entries) {
            val mv = ConsumptionModel(Ora5.preset(v))
            val ref = 0.3 * mv.kwhPerKm(40.0) + 0.7 * mv.kwhPerKm(110.0)
            assertEquals(mv.car.baseKwhPerKm, ref, mv.car.baseKwhPerKm * 0.001)
            assertEquals(mv.car.inmetroKm, mv.car.usableKwh / ref, 0.5)
        }
    }

    @Test fun highway110Plausible() = assertTrue(m.kwhPerKm(110.0) * 100 in 18.0..22.0)
    @Test fun fasterCostsMore() = assertTrue(m.kwhPerKm(110.0) > m.kwhPerKm(80.0))
    @Test fun uphillMoreDownhillLess() = assertTrue(m.kwhPerKm(90.0, 5.0) > m.kwhPerKm(90.0) && m.kwhPerKm(90.0) > m.kwhPerKm(90.0, -5.0))

    @Test fun heatAndColdCostMore() {
        assertTrue(m.kwhPerKm(90.0, cond = Conditions(35.0)) > m.kwhPerKm(90.0, cond = Conditions(25.0)))
        assertTrue(m.kwhPerKm(90.0, cond = Conditions(5.0)) > m.kwhPerKm(90.0, cond = Conditions(15.0)))
    }

    @Test fun rainAndHeadwindCostMore() {
        assertTrue(m.kwhPerKm(90.0, cond = Conditions(raining = true)) > m.kwhPerKm(90.0))
        assertTrue(m.kwhPerKm(90.0, cond = Conditions(headwindKmh = 20.0)) > m.kwhPerKm(90.0))
    }

    @Test fun weightCostsMore() = assertTrue(m.kwhPerKm(90.0, load = TripLoad(extraKg = 375.0)) > m.kwhPerKm(90.0))
    @Test fun personalFactorScales() = assertEquals(m.kwhPerKm(90.0) * 1.1, ConsumptionModel(m.car, 1.1).kwhPerKm(90.0), 1e-9)

    @Test fun paceAndCruiseCap() {
        assertEquals(110.0, m.effectiveSpeedKmh(120.0, TripLoad()), 1e-9)
        assertEquals(99.0, m.effectiveSpeedKmh(90.0, TripLoad(pacePct = 10.0)), 1e-9)
    }

    @Test fun steepDescentRegeneratesBelowZero() = assertTrue(m.kwhPerKm(60.0, -8.0) < 0.0)

    @Test fun segmentMinutesUsesEffectiveSpeed() {
        val seg = Segment(0.0, 2.0, 0.0, 0.0, 120.0, LatLng(0.0, 0.0))
        assertEquals(2.0 / 110.0 * 60.0, m.segmentMinutes(seg, TripLoad()), 1e-9)
    }
}
