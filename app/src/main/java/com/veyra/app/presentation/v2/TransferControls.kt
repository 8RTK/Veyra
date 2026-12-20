package com.veyra.app.presentation.v2

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.veyra.app.R
import com.veyra.app.data.remote.FxAccount

@Composable
internal fun TransferRow(
    label: String,
    accounts: List<FxAccount>,
    selected: FxAccount?,
    enabled: Boolean,
    choose: (Long) -> Unit,
    amount: @Composable () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceVariant) {
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(Modifier.weight(1f)) {
                Column(
                    Modifier.fillMaxWidth().clickable(enabled && accounts.isNotEmpty()) {
                        expanded = true
                    }
                ) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        selected?.let { CurrencyFlag(it.currency) }
                        Text(
                            selected?.let { (it.name ?: it.currency) + " ▾" } ?: "Wybierz rachunek",
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    selected?.let {
                        Text(
                            "Saldo ${money(it.balance)} ${it.currency}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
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
            amount()
        }
    }
}

@Composable
internal fun MonthlyReminder(enabled: Boolean, eventTitle: String) {
    val context = LocalContext.current
    var unavailable by remember { mutableStateOf(false) }
    TextButton(
        onClick = {
            val intent =
                android.content
                    .Intent(
                        android.content.Intent.ACTION_INSERT,
                        android.provider.CalendarContract.Events.CONTENT_URI,
                    )
                    .putExtra(android.provider.CalendarContract.Events.TITLE, eventTitle)
                    .putExtra(android.provider.CalendarContract.Events.RRULE, "FREQ=MONTHLY")
            try {
                context.startActivity(intent)
            } catch (_: android.content.ActivityNotFoundException) {
                unavailable = true
            }
        },
        enabled = enabled,
    ) {
        Text(stringResource(R.string.add_calendar_reminder))
    }
    if (unavailable)
        Text(
            stringResource(R.string.calendar_unavailable),
            style = MaterialTheme.typography.bodySmall,
        )
}
