package br.ora5maps.core.car

import br.ora5maps.core.station.ConnectorType

/** Dados de fábrica do GWM Ora 5 (todos editáveis pelo dono). */
object Ora5 {
    val DC_CURVE = ChargeCurve(
        listOf(
            ChargeBand(0.0, 20.0, 100.0),
            ChargeBand(20.0, 50.0, 110.0),
            ChargeBand(50.0, 65.0, 90.0),
            ChargeBand(65.0, 80.0, 65.0),
            ChargeBand(80.0, 90.0, 40.0),
            ChargeBand(90.0, 100.0, 20.0),
        )
    )

    private val CONNECTORS = setOf(ConnectorType.CCS2, ConnectorType.TYPE2)

    fun preset(v: Ora5Version): CarProfile = when (v) {
        Ora5Version.BEV58 -> CarProfile(
            version = v, nominalKwh = 58.3, inmetroKm = 349.0, wltpKm = 435.0,
            dcPeakKw = 120.0, acObcKw = 6.6, massKg = 1650.0, cdA = 0.70,
            dcCurve = DC_CURVE, connectors = CONNECTORS,
        )
        Ora5Version.BEV45 -> CarProfile(
            version = v, nominalKwh = 45.3, inmetroKm = 293.0, wltpKm = 345.0,
            dcPeakKw = 120.0, acObcKw = 6.6, massKg = 1550.0, cdA = 0.70,
            dcCurve = DC_CURVE, connectors = CONNECTORS,
        )
    }
}
