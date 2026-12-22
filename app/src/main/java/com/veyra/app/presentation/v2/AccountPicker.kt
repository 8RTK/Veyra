package com.veyra.app.presentation.v2

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.veyra.app.data.remote.FxAccount
import java.text.NumberFormat
import java.util.Locale

fun accountLabel(account: FxAccount) =
    "${account.name ?: account.currency} · #${account.account_id} · ${account.currency}"

fun money(value: String): String =
    runCatching {
            NumberFormat.getNumberInstance(Locale.forLanguageTag("pl-PL"))
                .apply {
                    minimumFractionDigits = 2
                    maximumFractionDigits = 2
                }
                .format(value.toBigDecimal())
        }
        .getOrDefault(value)

@Composable
fun AccountPicker(
    title: String,
    accounts: List<FxAccount>,
    selected: Long?,
    enabled: Boolean = true,
    choose: (Long) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Column {
        Text(title, style = MaterialTheme.typography.labelLarge)
        Box {
            OutlinedButton(
                { expanded = true },
                enabled = enabled && accounts.isNotEmpty(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                val account = accounts.find { it.account_id == selected }
                account?.let {
                    CurrencyFlag(it.currency)
                    Spacer(Modifier.width(8.dp))
                }
                Text(account?.let(::accountLabel) ?: "Wybierz rachunek")
            }
            DropdownMenu(expanded, { expanded = false }) {
                accounts.forEach { account ->
                    DropdownMenuItem(
                        leadingIcon = { CurrencyFlag(account.currency) },
                        text = {
                            Text(
                                "${accountLabel(account)}\n${money(account.balance)} ${account.currency}"
                            )
                        },
                        onClick = {
                            expanded = false
                            choose(account.account_id)
                        },
                    )
                }
            }
        }
    }
}
