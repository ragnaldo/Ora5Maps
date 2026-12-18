package br.ora5maps.app.data

import br.ora5maps.core.car.CarOverrides
import br.ora5maps.core.car.Ora5Version.BEV45
import br.ora5maps.core.car.Ora5Version.BEV58
import br.ora5maps.core.station.ConnectorType.CCS2
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class SettingsStoreTest {
    private val store = SettingsStore(tempPrefs())

    @Test fun defaultsMatchSpec() = runTest {
        val s = store.settings.first()
        assertEquals(15.0, s.reservePct); assertEquals(80.0, s.maxChargePct); assertEquals(setOf(CCS2), s.filter.connectors); assertEquals(50.0, s.filter.minKw)
        assertEquals(2.0, s.priceDc); assertEquals(1.0, s.priceAc); assertEquals(BEV58, s.version)
    }

    @Test fun updatePersistsAndCarUsesOverrides() = runTest {
        store.update { it.copy(version = BEV45, overrides = mapOf(BEV45 to CarOverrides(batteryHealthPct = 90.0)), orsKey = "k") }
        val s = store.settings.first()
        assertEquals("k", s.orsKey); assertEquals(45.3 * 0.9, store.car(s).usableKwh, 1e-9)
    }

    private val embedded = SettingsStore(tempPrefs("emb"), defaultOcmKey = "ocm-embutida", defaultOrsKey = "ors-embutida")

    @Test fun embeddedKeysWhenNothingSaved() = runTest {
        val s = embedded.settings.first()
        assertEquals("ocm-embutida", s.ocmKey); assertEquals("ors-embutida", s.orsKey)
    }

    @Test fun embeddedKeysFillBlankSavedKeys() = runTest {
        embedded.update { it.copy(lastSocPct = 50.0, ocmKey = "", orsKey = "") }
        val s = embedded.settings.first()
        assertEquals("ocm-embutida", s.ocmKey); assertEquals("ors-embutida", s.orsKey); assertEquals(50.0, s.lastSocPct)
    }

    @Test fun typedKeyWinsOverEmbedded() = runTest {
        embedded.update { it.copy(orsKey = "digitada") }
        assertEquals("digitada", embedded.settings.first().orsKey)
    }
}
