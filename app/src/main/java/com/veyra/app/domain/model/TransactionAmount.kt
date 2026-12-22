package com.veyra.app.domain.model

import java.math.BigDecimal

private val amountPattern = Regex("[0-9]+(\\.[0-9]{1,2})?")
private val maxAmount = BigDecimal("1000000")

fun parseTransactionAmount(text: String): BigDecimal? =
    text
        .trim()
        .replace(',', '.')
        .takeIf { it.matches(amountPattern) }
        ?.toBigDecimalOrNull()
        ?.takeIf { it > BigDecimal.ZERO && it <= maxAmount }
