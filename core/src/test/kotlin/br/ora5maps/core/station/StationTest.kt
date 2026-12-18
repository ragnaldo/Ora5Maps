package br.ora5maps.core.station

import br.ora5maps.core.station.ConnectorType.CCS2
import br.ora5maps.core.station.ConnectorType.OTHER
import br.ora5maps.core.station.ConnectorType.TYPE2
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StationTest {
    private val original = Locale.getDefault()
    @AfterTest fun restoreLocale() = Locale.setDefault(original)

    @Test fun priceFormats() {
        assertEquals(2.10, PriceParser.perKwh("R$ 2,10/kWh")!!, 1e-9); assertEquals(2.10, PriceParser.perKwh("2.10 por kWh")!!, 1e-9)
        assertEquals(2.1, PriceParser.perKwh("R$2,1 kWh")!!, 1e-9); assertEquals(1.99, PriceParser.perKwh("1.99 BRL/kWh")!!, 1e-9)
        assertNull(PriceParser.perKwh("R$ 10 por hora")); assertNull(PriceParser.perKwh("Grátis")); assertNull(PriceParser.perKwh(null))
    }

    @Test fun priceParsingIgnoresDefaultLocale() {
        Locale.setDefault(Locale("pt", "BR")); assertEquals(2.10, PriceParser.perKwh("R$ 2,10/kWh")!!, 1e-9)
    }

    @Test fun unknownPowerShownOnMapNotPlanned() {
        val s = station(Connector(CCS2, null, 2, true))
        assertTrue(s.matches(StationFilter())); assertNull(s.bestConnectorFor(bev58, StationFilter()))
    }

    @Test fun outOfOrderNotPlanned() =
        assertNull(station(Connector(CCS2, 120.0, 2, true), operational = false).bestConnectorFor(bev58, StationFilter()))

    @Test fun outOfOrderStillOnMap() = assertTrue(station(Connector(CCS2, 120.0, 2, true), operational = false).matches(StationFilter()))

    @Test fun unknownConnectorNotPlanned() =
        assertNull(station(Connector(OTHER, 150.0, 1, true)).bestConnectorFor(bev58, StationFilter()))

    @Test fun unknownConnectorShownOnMap() = assertTrue(station(Connector(OTHER, 150.0, 1, true)).matches(StationFilter()))

    @Test fun picksFastestCompatible() = assertEquals(120.0, station(
        Connector(CCS2, 60.0, 1, true), Connector(CCS2, 120.0, 1, true), Connector(TYPE2, 22.0, 2, false),
    ).bestConnectorFor(bev58, StationFilter())!!.kw)

    @Test fun mapFilterRespectsMinKwAndType() {
        val slow = station(Connector(CCS2, 40.0, 1, true))
        val ac = station(Connector(TYPE2, 22.0, 2, false))
        assertFalse(slow.matches(StationFilter())); assertFalse(ac.matches(StationFilter()))
        assertTrue(ac.matches(StationFilter(connectors = setOf(TYPE2), minKw = 7.0)))
        assertFalse(ac.matches(StationFilter(connectors = setOf(TYPE2), minKw = 7.0, dcOnly = true)))
    }

    @Test fun operatorAndFavoritesFilters() {
        val s = station(Connector(CCS2, 120.0, 1, true), operator = "Rede A")
        assertTrue(s.matches(StationFilter(operator = "Rede A"))); assertFalse(s.matches(StationFilter(operator = "Rede B")))
        assertFalse(s.matches(StationFilter(favoritesOnly = true))); assertTrue(s.copy(isFavorite = true).matches(StationFilter(favoritesOnly = true)))
    }
}
