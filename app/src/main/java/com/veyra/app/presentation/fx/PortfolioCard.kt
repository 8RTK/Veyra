package com.veyra.app.presentation.fx

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.veyra.app.R
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Locale

@Composable
fun PortfolioCard(state: FxState) {
    val values =
        if (
            state.accounts != null &&
                state.rates != null &&
                state.accountError == null &&
                state.ratesError == null
        )
            portfolioValues(state.accounts, state.rates.rates_in_pln)
        else null
    val total = values?.values?.fold(BigDecimal.ZERO, BigDecimal::add)
    val colors = listOf(Color(0xFF8CE6D0), Color(0xFFA5BAFF), Color(0xFFFFCF88))
    val format =
        NumberFormat.getNumberInstance(Locale.forLanguageTag("pl-PL")).apply {
            minimumFractionDigits = 2
            maximumFractionDigits = 2
            roundingMode = RoundingMode.HALF_EVEN
        }
    Column(
        Modifier.fillMaxWidth()
            .background(
                Brush.linearGradient(
                    listOf(
                        MaterialTheme.colorScheme.primaryContainer,
                        MaterialTheme.colorScheme.surface,
                    )
                ),
                RoundedCornerShape(28.dp),
            )
            .animateContentSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            stringResource(R.string.portfolio_title),
            color = colors[0],
            style = MaterialTheme.typography.labelLarge,
        )
        Text(
            total?.let { "${format.format(it)} PLN" } ?: "— PLN",
            color = Color.White,
            style = MaterialTheme.typography.headlineLarge,
        )
        Text(
            stringResource(R.string.portfolio_estimate),
            color = Color(0xFFD0DCE9),
            style = MaterialTheme.typography.bodyMedium,
        )
        if (total != null) {
            if (total.signum() > 0) {
                Canvas(
                    Modifier.fillMaxWidth().height(150.dp).semantics {
                        contentDescription = "Udział walut w portfelu. Wartości podano poniżej."
                    }
                ) {
                    val diameter = size.height - 24.dp.toPx()
                    val origin =
                        androidx.compose.ui.geometry.Offset(
                            (size.width - diameter) / 2,
                            12.dp.toPx(),
                        )
                    var start = -90f
                    values.values.forEachIndexed { i, value ->
                        val sweep = value.divide(total, 12, RoundingMode.HALF_EVEN).toFloat() * 360f
                        if (sweep > 0)
                            drawArc(
                                colors[i],
                                start,
                                sweep,
                                false,
                                origin,
                                androidx.compose.ui.geometry.Size(diameter, diameter),
                                style = Stroke(16.dp.toPx()),
                            )
                        start += sweep
                    }
                }
            } else Text(stringResource(R.string.portfolio_empty), color = Color.White)
            values.entries.forEachIndexed { i, entry ->
                val percent =
                    if (total.signum() == 0) BigDecimal.ZERO
                    else
                        entry.value
                            .multiply(BigDecimal(100))
                            .divide(total, 1, RoundingMode.HALF_EVEN)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "${entry.key} • ${percent.toPlainString().replace('.', ',')}%",
                        color = colors[i],
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text("≈ ${format.format(entry.value)} PLN", color = Color.White)
                }
            }
            val publication = formatFxDate(state.rates?.date.orEmpty())
            Text(
                "Według kursów NBP z $publication. Wartość orientacyjna, nie oferta wymiany.",
                color = Color(0xFFD0DCE9),
                style = MaterialTheme.typography.bodySmall,
            )
        } else
            Text(
                stringResource(R.string.portfolio_missing_data),
                color = Color(0xFFD0DCE9),
                style = MaterialTheme.typography.bodySmall,
            )
    }
}
