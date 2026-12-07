package com.veyra.app.presentation.fx

import com.veyra.app.data.remote.FxAccount
import java.math.BigDecimal

/** Indicative valuation only; never used to quote or execute an exchange. */
fun portfolioValues(accounts: List<FxAccount>, rates: Map<String, String>): Map<String, BigDecimal>? {
    val result = linkedMapOf<String, BigDecimal>()
    for (currency in listOf("PLN", "EUR", "USD")) {
        val balances = accounts.filter { it.currency == currency }.map { it.balance.toBigDecimalOrNull() ?: return null }
        if (balances.any { it.signum() < 0 }) return null
        val balance = balances.fold(BigDecimal.ZERO, BigDecimal::add)
        if (balance.signum() < 0) return null
        val rate = if (currency == "PLN") BigDecimal.ONE else rates[currency]?.toBigDecimalOrNull()
        if (balance.signum() != 0 && (rate == null || rate.signum() <= 0)) return null
        result[currency] = balance.multiply(rate ?: BigDecimal.ZERO)
    }
    return result
}
