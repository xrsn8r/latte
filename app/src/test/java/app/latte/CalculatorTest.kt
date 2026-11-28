package app.latte

import app.latte.ui.search.Calculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CalculatorTest {
    @Test fun basics() {
        assertEquals("7", Calculator.evaluate("1+2*3"))
        assertEquals("9", Calculator.evaluate("(1+2)*3"))
        assertEquals("2.5", Calculator.evaluate("5/2"))
        assertEquals("1,024", Calculator.evaluate("2^10"))
        assertEquals("12", Calculator.evaluate("3 × 4"))
        assertEquals("-4", Calculator.evaluate("-2*2"))
        assertEquals("0.5", Calculator.evaluate("50%"))
    }

    @Test fun rejectsNonMath() {
        assertNull(Calculator.evaluate("spotify"))
        assertNull(Calculator.evaluate("42"))
        assertNull(Calculator.evaluate("1/0"))
        assertNull(Calculator.evaluate("(1+2"))
    }
}
