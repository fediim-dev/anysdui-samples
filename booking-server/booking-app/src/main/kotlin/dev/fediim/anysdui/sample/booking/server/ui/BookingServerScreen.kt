package dev.fediim.anysdui.sample.booking.server.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.fediim.anysdui.runtime.SduiSurface
import dev.fediim.anysdui.sample.booking.server.BookingClient
import dev.fediim.anysdui.sample.booking.server.BookingFeedItem
import kotlin.time.TimeSource
import kotlinx.coroutines.delay

private val BOOKING_SUGGESTIONS =
    listOf(
        "Top 3 Chinese restaurants in New York",
        "Italian restaurants in New York",
        "Show 6 restaurants in New York",
    )

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BookingServerScreen(
    client: BookingClient,
    agentUrl: String,
) {
    val listState = rememberLazyListState()
    var input by remember { mutableStateOf("") }
    var promptsExpanded by remember { mutableStateOf(false) }
    var elapsedMs by remember { mutableLongStateOf(0L) }

    LaunchedEffect(agentUrl) { client.connect(agentUrl) }
    LaunchedEffect(client.waitingForReply) {
        if (client.waitingForReply) {
            val started = TimeSource.Monotonic.markNow()
            elapsedMs = 0L
            while (client.waitingForReply) {
                elapsedMs = started.elapsedNow().inWholeMilliseconds
                delay(100)
            }
        }
    }
    LaunchedEffect(client.items.size, client.waitingForReply) {
        if (client.items.isNotEmpty()) {
            listState.animateScrollToItem(client.items.lastIndex)
        }
    }

    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("A2UI Booking (Server)", style = MaterialTheme.typography.titleLarge)
                    val subtitle =
                        buildString {
                            append(client.connectionStatus)
                            if (client.serverModel.isNotBlank()) append(" · ${client.serverModel}")
                            val lastMs = client.lastDurationMs
                            if (!client.waitingForReply && lastMs != null) {
                                append(" · ${formatTenths(lastMs)}")
                            }
                        }
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (client.connectionStatus != "Connected") {
                        OutlinedButton(onClick = { client.connect(agentUrl) }) { Text("Reconnect") }
                    }
                    OutlinedButton(onClick = { promptsExpanded = !promptsExpanded }) {
                        Text(if (promptsExpanded) "Close ✕" else "Prompts ▾")
                    }
                }
            }

            AnimatedVisibility(visible = promptsExpanded) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    BOOKING_SUGGESTIONS.forEach { suggestion ->
                        AssistChip(
                            enabled = !client.waitingForReply,
                            onClick = {
                                promptsExpanded = false
                                client.sendQuery(suggestion)
                            },
                            label = { Text(suggestion) },
                        )
                    }
                }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(client.items) { item ->
                    when (item) {
                        is BookingFeedItem.FromUser ->
                            Card(
                                colors =
                                    CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.primaryContainer
                                    ),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    item.text,
                                    modifier = Modifier.padding(12.dp),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                        is BookingFeedItem.FromBot ->
                            Text(item.text, style = MaterialTheme.typography.bodyMedium)
                        is BookingFeedItem.BotSurface ->
                            SduiSurface(host = client.host, surfaceId = item.surfaceId)
                    }
                }
                if (client.waitingForReply) {
                    item {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(vertical = 8.dp),
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                            )
                            Text(
                                "Loading (${client.serverModel.ifBlank { "server" }})… ${formatTenths(elapsedMs)}",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    label = { Text("Ask for restaurants or a booking") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                Button(
                    enabled = input.isNotBlank() && !client.waitingForReply,
                    onClick = {
                        val query = input.trim()
                        input = ""
                        client.sendQuery(query)
                    },
                ) {
                    Text("Send")
                }
            }
        }
    }
}

private fun formatTenths(ms: Long): String {
    val tenths = (ms / 100).coerceAtLeast(0)
    return "${tenths / 10}.${tenths % 10} s"
}
