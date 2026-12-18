package br.ora5maps.core.car

import br.ora5maps.core.car.Ora5Version.BEV45
import br.ora5maps.core.car.Ora5Version.BEV58
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ChargeCurveTest {
    @Test fun dc30to80Bev58About20Min() = assertTrue(Ora5.preset(BEV58).chargeMinutes(30.0, 80.0, 120.0, dc = true) in 19.5..21.0)
    @Test fun dc30to80Bev45() = assertEquals(15.7, Ora5.preset(BEV45).chargeMinutes(30.0, 80.0, 120.0, true), 0.2)
    @Test fun dc18to74Bev58Matches21Min() = assertEquals(20.9, Ora5.preset(BEV58).chargeMinutes(18.0, 74.0, 120.0, true), 0.3)
    @Test fun stationCap50kw() = assertEquals(35.0, Ora5.preset(BEV58).chargeMinutes(30.0, 80.0, 50.0, true), 0.2)
    @Test fun acCappedByObc() = assertEquals(265.0, Ora5.preset(BEV58).chargeMinutes(30.0, 80.0, 22.0, dc = false), 1.0)
    @Test fun noChargeWhenTargetBelow() = assertEquals(0.0, Ora5.preset(BEV58).chargeMinutes(60.0, 50.0, 120.0, true))
    @Test fun curveBandsMatchSpec() = assertEquals(
        listOf(100.0, 110.0, 90.0, 65.0, 40.0, 20.0), Ora5.DC_CURVE.bands.map { it.kw })
}
