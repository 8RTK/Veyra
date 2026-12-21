package com.veyra.app.presentation.bank

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.veyra.app.R

private enum class Finish(val ink: Color, val glow: Color) {
    Tide(Color(0xFF103A43), Color(0xFF86F2CE)),
    Orbit(Color(0xFF202C59), Color(0xFFB4C7FF)),
    Prism(Color(0xFF44304D), Color(0xFFF9B29E)),
}

@Composable
private fun Cover(finish: Finish, caption: String, balance: String, footer: String) {
    Box(
        Modifier.fillMaxWidth()
            .heightIn(min = 192.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(listOf(finish.ink, Color(0xFF0C1828))))
    ) {
        Canvas(Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            when (finish) {
                Finish.Tide ->
                    repeat(25) { i ->
                        val x = w * (.46f + i * .023f)
                        val wave =
                            Path().apply {
                                moveTo(x, -h * .15f)
                                cubicTo(
                                    x + w * .62f,
                                    h * .32f,
                                    x - w * .38f,
                                    h * .64f,
                                    x + w * .10f,
                                    h * 1.17f,
                                )
                            }
                        drawPath(
                            wave,
                            finish.glow.copy(alpha = .14f + i * .012f),
                            style = Stroke(w * .009f),
                        )
                    }
                Finish.Orbit ->
                    repeat(18) { i ->
                        drawCircle(
                            finish.glow.copy(alpha = .15f + i * .018f),
                            h * (.19f + i * .06f),
                            Offset(w * 1.09f, h * .09f),
                            style = Stroke(h * .023f),
                        )
                    }
                Finish.Prism ->
                    repeat(8) { i ->
                        val x = w * (.57f + i * .075f)
                        val facet =
                            Path().apply {
                                moveTo(x, 0f)
                                lineTo(x + w * .17f, 0f)
                                lineTo(x - w * .12f, h)
                                close()
                            }
                        drawPath(
                            facet,
                            Brush.verticalGradient(
                                listOf(finish.glow.copy(alpha = .56f), Color.Transparent)
                            ),
                        )
                    }
            }
        }
        Column(
            Modifier.fillMaxWidth()
                .background(Brush.horizontalGradient(listOf(finish.ink, Color.Transparent)))
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                stringResource(R.string.brand_name),
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 21.sp,
            )
            Spacer(Modifier.height(5.dp))
            Text(
                caption,
                color = Color.White.copy(alpha = .82f),
                style = MaterialTheme.typography.labelLarge,
            )
            Text(
                balance,
                color = Color.White,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(footer, color = finish.glow, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
internal fun AccountCarousel(
    accounts: List<com.veyra.app.domain.repository.BankAccount>,
    index: Int,
    select: (Int) -> Unit,
    hideBalance: Boolean,
    add: () -> Unit,
) {
    val pager =
        rememberPagerState(initialPage = index.coerceIn(0, accounts.size)) { accounts.size + 1 }
    LaunchedEffect(pager.settledPage, accounts) { select(pager.settledPage) }
    HorizontalPager(
        pager,
        pageSpacing = 10.dp,
        contentPadding = PaddingValues(end = 22.dp),
        key = { accounts.getOrNull(it)?.id ?: "add" },
    ) { page ->
        val account = accounts.getOrNull(page)
        if (account == null) {
            Surface(
                onClick = add,
                modifier = Modifier.fillMaxWidth().height(192.dp),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
            ) {
                Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.Center) {
                    Text("+", style = MaterialTheme.typography.displaySmall)
                    Text(
                        stringResource(R.string.add_currency_account),
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        stringResource(R.string.wallet_currencies),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        } else {
            val finish =
                when (account.currency) {
                    "EUR" -> Finish.Orbit
                    "USD" -> Finish.Prism
                    else -> Finish.Tide
                }
            val balance =
                if (hideBalance) "••••••"
                else com.veyra.app.presentation.v2.money(account.balance.toPlainString())
            Cover(
                finish,
                account.name ?: "Rachunek walutowy",
                "$balance ${account.currency}",
                "Rachunek #${account.id}   ·   ${page + 1} z ${accounts.size}",
            )
        }
    }
}
