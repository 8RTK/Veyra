package com.veyra.app

import com.veyra.app.presentation.fx.formatFxDate
import com.veyra.app.presentation.fx.formatFxNumber
import com.veyra.app.presentation.fx.formatFxTime
import org.junit.Assert.assertEquals
import org.junit.Test

class FxFormattingTest {
    @Test
    fun keepsExtraPrecisionAndPadsShortRates() {
        assertEquals("4,12345", formatFxNumber("4.12345", 4))
        assertEquals("4,1000", formatFxNumber("4.1", 4))
        assertEquals("4,00", formatFxNumber("4"))
    }

    @Test
    fun formatsIsoDatesAndPreservesInvalidInputs() {
        assertEquals("29.02.2024", formatFxDate("2024-02-29"))
        assertEquals("unknown", formatFxDate("unknown"))
        assertEquals("unknown", formatFxTime("unknown"))
        assertEquals("unknown", formatFxNumber("unknown"))
    }
}
