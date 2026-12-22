package com.veyra.app

import com.veyra.app.data.remote.FxAccount
import com.veyra.app.presentation.fx.portfolioValues
import java.math.BigDecimal
import org.junit.Assert.*
import org.junit.Test

class PortfolioTest {
    @Test
    fun aggregatesMultipleAccountsPerCurrency() {
        val result =
            portfolioValues(
                listOf(
                    FxAccount(1, "PLN", "100.00"),
                    FxAccount(2, "PLN", "200.00"),
                    FxAccount(3, "EUR", "2.00"),
                    FxAccount(4, "EUR", "3.00"),
                ),
                mapOf("EUR" to "4.10"),
            )!!
        assertEquals(0, result.getValue("PLN").compareTo(BigDecimal("300.00")))
        assertEquals(0, result.getValue("EUR").compareTo(BigDecimal("20.50")))
    }

    @Test
    fun valuesEachCurrencyWithoutRoundingBeforeSum() {
        val values =
            portfolioValues(
                listOf(FxAccount(1, "PLN", "10.00"), FxAccount(2, "EUR", "2.50")),
                mapOf("EUR" to "4.1234"),
            )!!
        assertEquals(0, BigDecimal("20.308500").compareTo(values.values.reduce(BigDecimal::add)))
        assertEquals(0, values.getValue("USD").signum())
    }

    @Test
    fun missingRateForHeldCurrencyDoesNotUnderstateTotal() {
        assertNull(portfolioValues(listOf(FxAccount(1, "USD", "10.00")), emptyMap()))
        assertNull(portfolioValues(listOf(FxAccount(1, "USD", "10.00")), mapOf("USD" to "0")))
    }

    @Test
    fun emptyPortfolioHasZeroValue() {
        assertTrue(portfolioValues(emptyList(), emptyMap())!!.values.all { it.signum() == 0 })
    }
}
