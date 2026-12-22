package com.veyra.app.presentation.v2

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

@Composable
internal fun AmountKeypad(value: String, enabled: Boolean, change: (String) -> Unit) {
    val normalized = value.replace('.', ',')
    for (row in listOf("123", "456", "789", ",0⌫")) {
        Row(Modifier.fillMaxWidth()) {
            for (key in row) {
                TextButton(
                    onClick = {
                        val next =
                            when (key) {
                                '⌫' -> normalized.dropLast(1)
                                ',' -> if (normalized.isEmpty()) "0," else "$normalized,"
                                else -> if (normalized == "0") key.toString() else normalized + key
                            }
                        if (key == '⌫' || next.matches(Regex("[0-9]{1,7}(,[0-9]{0,2})?")))
                            change(next)
                    },
                    enabled = enabled,
                    modifier =
                        Modifier.weight(1f).heightIn(min = 68.dp).semantics {
                            if (key == '⌫') contentDescription = "Usuń ostatnią cyfrę"
                        },
                ) {
                    Text(
                        key.toString(),
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}
