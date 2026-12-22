package com.veyra.app.presentation.fx

import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

internal fun formatFxNumber(value: String, digits: Int = 2): String =
    runCatching {
            NumberFormat.getNumberInstance(Locale.forLanguageTag("pl-PL"))
                .apply {
                    minimumFractionDigits = digits
                    maximumFractionDigits = maxOf(digits, value.substringAfter('.', "").length)
                }
                .format(value.toBigDecimal())
        }
        .getOrDefault(value)

internal fun formatFxDate(value: String): String =
    runCatching { LocalDate.parse(value).format(DateTimeFormatter.ofPattern("dd.MM.yyyy")) }
        .getOrDefault(value)

internal fun formatFxTime(value: String): String =
    runCatching {
            Instant.parse(value)
                .atZone(ZoneId.systemDefault())
                .format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm"))
        }
        .getOrDefault(value)
