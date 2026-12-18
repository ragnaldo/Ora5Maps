package br.ora5maps.app.data

import br.ora5maps.core.energy.TripRecord
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class CalibrationStoreTest {
    private val cal = CalibrationStore(tempPrefs("cal"))

    @Test fun calibrationFactorFlows() = runTest {
        assertEquals(1.0, cal.factor.first())
        cal.add(TripRecord(1, 100.0, 17.0, 18.7)); assertEquals(1.1, cal.factor.first(), 1e-9)
        assertEquals(1, cal.records.first().size)
    }
}
