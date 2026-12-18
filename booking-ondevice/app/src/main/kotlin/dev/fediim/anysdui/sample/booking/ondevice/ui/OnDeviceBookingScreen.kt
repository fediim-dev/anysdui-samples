package dev.fediim.anysdui.sample.booking.ondevice.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.fediim.anysdui.runtime.SduiSurface
import dev.fediim.anysdui.runtime.SurfaceHost

private val ENGINE_OPTIONS = listOf("gemma-4", "gemini-nano", "local-demo")
private val SAMPLE_QUERIES =
    listOf(
        "Top 3 Chinese restaurants in New York",
        "Italian restaurants in New York",
        "Top 5 Chinese restaurants in New York",
    )

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnDeviceBookingScreen(
    engineName: String,
    query: String,
    status: String,
    busy: Boolean,
    elapsedMs: Long,
    shown: Pair<SurfaceHost, String>?,
    onSelectEngine: (String) -> Unit,
    onQueryChange: (String) -> Unit,
    onSearch: (String) -> Unit,
    onCancel: () -> Unit,
) {
    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize()
                .systemBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                "A2UI Restaurant Booking (On-Device)",
                style = MaterialTheme.typography.titleLarge,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                ENGINE_OPTIONS.forEach { name ->
                    FilterChip(
                        selected = engineName == name,
                        onClick = { onSelectEngine(name) },
                        label = { Text(name) },
                    )
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                SAMPLE_QUERIES.forEach { suggestion ->
                    AssistChip(
                        onClick = {
                            onQueryChange(suggestion)
                            onSearch(suggestion)
                        },
                        label = { Text(suggestion) },
                    )
                }
            }
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                label = { Text("Search restaurants") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    enabled = !busy && query.isNotBlank(),
                    onClick = { onSearch(query.trim()) },
                ) {
                    Text(if (busy) "Generating on-device…" else "Find Restaurants")
                }
                if (busy) {
                    OutlinedButton(onClick = onCancel) { Text("Cancel") }
                }
            }
            if (busy) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    val tenths = (elapsedMs / 100).coerceAtLeast(0)
                    Text(
                        "Loading… ${tenths / 10}.${tenths % 10} s",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            } else if (status.isNotEmpty()) {
                Text(status, style = MaterialTheme.typography.bodySmall)
            }
            shown?.let { (host, id) ->
                Box(Modifier.fillMaxWidth()) {
                    SduiSurface(host = host, surfaceId = id)
                }
            }
        }
    }
}
