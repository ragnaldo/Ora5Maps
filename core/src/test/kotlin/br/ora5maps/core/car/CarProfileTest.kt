package br.ora5maps.core.car

import br.ora5maps.core.car.Ora5Version.BEV45
import br.ora5maps.core.car.Ora5Version.BEV58
import br.ora5maps.core.station.ConnectorType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CarProfileTest {
    @Test fun bev58Preset() {
        val c = Ora5.preset(BEV58)
        assertEquals(58.3, c.nominalKwh); assertEquals(349.0, c.inmetroKm); assertEquals(120.0, c.dcPeakKw); assertEquals(6.6, c.acObcKw)
        assertEquals(16.7, c.baseKwhPerKm * 100, 0.05)
        assertEquals(setOf(ConnectorType.CCS2, ConnectorType.TYPE2), c.connectors)
    }

    @Test fun bev45Preset() {
        val c = Ora5.preset(BEV45)
        assertEquals(45.3, c.nominalKwh); assertEquals(293.0, c.inmetroKm); assertEquals(120.0, c.dcPeakKw)
        assertEquals(15.5, c.baseKwhPerKm * 100, 0.05)
    }

    @Test fun healthReducesUsable() =
        assertEquals(52.47, Ora5.preset(BEV58).with(CarOverrides(batteryHealthPct = 90.0)).usableKwh, 0.01)

    @Test fun healthDoesNotChangeBaseConsumption() =
        assertEquals(Ora5.preset(BEV58).baseKwhPerKm, Ora5.preset(BEV58).with(CarOverrides(batteryHealthPct = 90.0)).baseKwhPerKm, 1e-12)

    @Test fun kwhBetweenUsesUsable() = assertEquals(29.15, Ora5.preset(BEV58).kwhBetween(30.0, 80.0), 1e-9)

    @Test fun overridesApply() {
        val c = Ora5.preset(BEV58).with(CarOverrides(acObcKw = 11.0, massKg = 1700.0))
        assertEquals(11.0, c.acObcKw); assertEquals(1700.0, c.massKg); assertTrue(c.dcCurve.bands.isNotEmpty())
    }
}
