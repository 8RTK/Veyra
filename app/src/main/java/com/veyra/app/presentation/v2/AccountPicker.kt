package com.veyra.app.presentation.v2

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
