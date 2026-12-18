package br.ora5maps.core.energy

import kotlin.test.Test
import kotlin.test.assertEquals

class CalibrationTest {
    @Test fun noRecordsIsOne() = assertEquals(1.0, Calibration.factor(emptyList()))
    @Test fun singleTripRatio() = assertEquals(1.1, Calibration.factor(listOf(TripRecord(1, 100.0, 17.0, 18.7))), 1e-9)
    @Test fun weightedByDistanceAndRecency() = assertEquals(1.0696, Calibration.factor(listOf(
        TripRecord(2, 300.0, 50.0, 50.0), TripRecord(1, 200.0, 30.0, 36.0))), 1e-4)
    @Test fun recencyComesFromEpochNotListOrder() = assertEquals(1.0696, Calibration.factor(listOf(
        TripRecord(1, 200.0, 30.0, 36.0), TripRecord(2, 300.0, 50.0, 50.0))), 1e-4)
    @Test fun shortTripsIgnored() = assertEquals(1.0, Calibration.factor(listOf(TripRecord(1, 10.0, 2.0, 4.0))))
    @Test fun clamped() = assertEquals(1.5, Calibration.factor(listOf(TripRecord(1, 100.0, 10.0, 30.0))))
    @Test fun clampedLow() = assertEquals(0.8, Calibration.factor(listOf(TripRecord(1, 100.0, 30.0, 10.0))))
    @Test fun fromPanelKmPerKwh() = assertEquals(20.0, TripRecords.fromKmPerKwh(1, 100.0, 5.0, 17.0).actualKwh, 1e-9)
    @Test fun fromPanelKwhPer100() = assertEquals(27.0, TripRecords.fromKwhPer100(1, 150.0, 18.0, 25.0).actualKwh, 1e-9)
    @Test fun fromSoc() = assertEquals(29.15, TripRecords.fromSoc(1, 150.0, 90.0, 40.0, 58.3, 25.0).actualKwh, 1e-6)
}
