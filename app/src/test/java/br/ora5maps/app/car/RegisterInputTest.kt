package br.ora5maps.app.car

import br.ora5maps.app.ui.decimalText
import br.ora5maps.app.ui.parseDecimal
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RegisterInputTest {
    @Test fun commaAndDotParse() {
        assertEquals(2.1, parseDecimal("2,10")); assertEquals(2.1, parseDecimal(" 2.10 ")); assertNull(parseDecimal("abc"))
    }

    @Test fun decimalsShowComma() {
        assertEquals("58,3", decimalText(58.3)); assertEquals("120", decimalText(120.0)); assertEquals("0,7", decimalText(0.7))
    }

    @Test fun inputsByMode() {
        assertEquals(RegisterInput.KmPerKwh(150.0, 5.2), registerInputOf(0, "150", "5,2", ""))
        assertEquals(RegisterInput.KwhPer100(150.0, 18.0), registerInputOf(1, "150", "18", ""))
        assertEquals(RegisterInput.Soc(100.0, 80.0, 50.0), registerInputOf(2, "100", "80", "50"))
    }

    @Test fun invalidInputsRejected() {
        assertNull(registerInputOf(0, "", "5", "")); assertNull(registerInputOf(0, "150", "0", ""))
        assertNull(registerInputOf(2, "100", "50", "80")); assertNull(registerInputOf(2, "100", "120", "50"))
    }
}
