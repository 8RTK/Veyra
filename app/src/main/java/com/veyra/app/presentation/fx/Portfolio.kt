package com.veyra.app.presentation.fx

import com.veyra.app.data.remote.FxAccount
import java.math.BigDecimal

internal val supportedCurrencies = listOf("PLN", "EUR", "USD")

/** Indicative valuation only; never used to quote or execute an exchange. */
fun portfolioValues(
    accounts: List<FxAccount>,
    rates: Map<String, String>,
): Map<String, BigDecimal>? {
    val result = linkedMapOf<String, BigDecimal>()
    for (currency in supportedCurrencies) {
        var balance = BigDecimal.ZERO
        for (account in accounts) {
            if (account.currency != currency) continue
            val amount = account.balance.toBigDecimalOrNull() ?: return null
            if (amount.signum() < 0) return null
            balance += amount
        }
        val rate = if (currency == "PLN") BigDecimal.ONE else rates[currency]?.toBigDecimalOrNull()
        if (balance.signum() != 0 && (rate == null || rate.signum() <= 0)) return null
        result[currency] = balance.multiply(rate ?: BigDecimal.ZERO)
    }
    return result
}
