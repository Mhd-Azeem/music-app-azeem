package com.wavelength.music.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.wavelength.music.data.model.DownloadTransfer

@Composable
internal fun DownloadTransferRow(
    transfer: DownloadTransfer,
    onRetry: () -> Unit,
    showTrackName: Boolean = false,
    onDismissFailure: (() -> Unit)? = null
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (showTrackName) {
            Text(transfer.track.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        val percent = transfer.percent
        if (transfer.failed) {
            Text("Download failed", color = MaterialTheme.colorScheme.error)
            Row {
                TextButton(onClick = onRetry) { Text("Retry") }
                onDismissFailure?.let { dismiss ->
                    TextButton(onClick = dismiss) { Text("Dismiss") }
                }
            }
        } else if (percent == null) {
            Text("Downloading…")
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        } else {
            Text("Downloading… $percent%")
            LinearProgressIndicator(
                progress = { percent / 100f },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
