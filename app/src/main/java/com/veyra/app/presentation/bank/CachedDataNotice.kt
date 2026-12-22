package com.veyra.app.presentation.bank

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.veyra.app.R
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val snapshotTime = DateTimeFormatter.ofPattern("dd.MM.yyyy, HH:mm")

@Composable
internal fun CachedDataNotice(savedAt: Long) {
    val timestamp =
        Instant.ofEpochMilli(savedAt).atZone(ZoneId.systemDefault()).format(snapshotTime)
    Text(
        stringResource(R.string.cached_data_notice, timestamp),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
