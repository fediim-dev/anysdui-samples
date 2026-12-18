package dev.fediim.anysdui.sample.thai.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.fediim.anysdui.compose.foundation.ImageSourcePolicy
import dev.fediim.anysdui.compose.foundation.LocalAudioPlayerRenderer
import dev.fediim.anysdui.compose.foundation.LocalImageSourcePolicy
import dev.fediim.anysdui.compose.foundation.LocalMediaSourcePolicy
import dev.fediim.anysdui.compose.foundation.LocalVideoRenderer
import dev.fediim.anysdui.compose.media.PlatformAudioPlayerRenderer
import dev.fediim.anysdui.compose.media.PlatformVideoRenderer
import dev.fediim.anysdui.runtime.SduiSurface
import dev.fediim.anysdui.sample.thai.app.ThaiClient
import dev.fediim.anysdui.sample.thai.app.ThaiFeedItem
import kotlin.time.TimeSource
import kotlinx.coroutines.delay

private val ALLOWED_IMAGE_POLICY =
    ImageSourcePolicy(
        allowedOrigins = setOf("https://www.themealdb.com", "https://upload.wikimedia.org")
    )

private val ALLOWED_MEDIA_POLICY =
    ImageSourcePolicy(
        allowedOrigins =
            setOf("https://media.w3.org", "https://interactive-examples.mdn.mozilla.net")
    )

@Composable
fun ThaiKitchenScreen(
    client: ThaiClient,
    agentUrl: String,
) {
    val listState = rememberLazyListState()
    var input by remember { mutableStateOf("") }
    var menuExpanded by remember { mutableStateOf(false) }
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
            Modifier.fillMaxSize()
                .systemBarsPadding()
                .imePadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ThaiKitchenHeader(
                client = client,
                menuExpanded = menuExpanded,
                onReconnect = { client.connect(agentUrl) },
                onToggleMenu = { menuExpanded = !menuExpanded },
            )

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(client.items) { item ->
                        FeedItemCard(item = item, client = client)
                    }
                    if (client.waitingForReply) {
                        item("loading") {
                            LoadingIndicatorRow(
                                isStreaming = client.isStreamingActive,
                                elapsedMs = elapsedMs,
                            )
                        }
                    }
                }

                PromptOverlay(
                    visible = menuExpanded,
                    enabled = !client.waitingForReply,
                    onDismiss = { menuExpanded = false },
                    onSelectPrompt = { prompt ->
                        menuExpanded = false
                        client.sendText(prompt)
                    },
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("Ask for Thai recipes or London spots…") },
                    singleLine = true,
                )
                Button(
                    onClick = {
                        client.sendText(input)
                        input = ""
                    },
                    enabled = !client.waitingForReply && input.isNotBlank(),
                ) {
                    Text("Send")
                }
            }
        }
    }
}

@Composable
private fun ThaiKitchenHeader(
    client: ThaiClient,
    menuExpanded: Boolean,
    onReconnect: () -> Unit,
    onToggleMenu: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("AnySDUI Thai Kitchen", style = MaterialTheme.typography.titleMedium)
            val subtitle =
                buildString {
                    append(client.connectionStatus)
                    if (client.serverModel.isNotBlank()) append(" · ${client.serverModel}")
                    val m = client.lastMetrics
                    val rtt = client.lastRoundTripMs
                    val ttft = client.lastFirstFrameMs ?: m?.firstFrameMs
                    if (!client.waitingForReply && m != null && rtt != null) {
                        if (ttft != null && m.format.contains("Stream")) {
                            append(" · ${formatSeconds(ttft)} TTFT / ${formatSeconds(rtt)} (${m.outputTokensApprox} tok)")
                        } else {
                            append(" · ${formatSeconds(rtt)} (${m.outputTokensApprox} tok)")
                        }
                    }
                }
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (client.connectionStatus != "Connected") {
                OutlinedButton(onClick = onReconnect) { Text("Reconnect") }
            }
            FilterChip(
                selected = client.streamingEnabled,
                onClick = { client.toggleStreaming() },
                enabled = !client.waitingForReply,
                label = { Text(if (client.streamingEnabled) "Stream ON" else "Stream") },
            )
            OutlinedButton(onClick = onToggleMenu) {
                Text(if (menuExpanded) "Close ✕" else "Prompts ▾")
            }
        }
    }
}

@Composable
private fun FeedItemCard(item: ThaiFeedItem, client: ThaiClient) {
    when (item) {
        is ThaiFeedItem.FromUser ->
            Card(
                colors =
                    CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = item.text,
                    modifier = Modifier.padding(12.dp),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        is ThaiFeedItem.FromBot ->
            Card(
                colors =
                    CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = item.text,
                    modifier = Modifier.padding(12.dp),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        is ThaiFeedItem.BotSurface ->
            OutlinedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                colors =
                    CardDefaults.outlinedCardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ),
            ) {
                Box(Modifier.fillMaxWidth().padding(14.dp)) {
                    CompositionLocalProvider(
                        LocalImageSourcePolicy provides ALLOWED_IMAGE_POLICY,
                        LocalMediaSourcePolicy provides ALLOWED_MEDIA_POLICY,
                        LocalVideoRenderer provides PlatformVideoRenderer,
                        LocalAudioPlayerRenderer provides PlatformAudioPlayerRenderer,
                    ) {
                        SduiSurface(host = client.host, surfaceId = item.surfaceId)
                    }
                }
            }
    }
}

@Composable
private fun LoadingIndicatorRow(isStreaming: Boolean, elapsedMs: Long) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
        val label = if (isStreaming) "Streaming STRICT UI" else "Synthesizing STRICT UI"
        Text(
            text = "$label (${formatTenths(elapsedMs)})…",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun formatSeconds(ms: Long): String {
    val hundredths = (ms / 10).coerceAtLeast(0)
    val whole = hundredths / 100
    val frac = (hundredths % 100).toString().padStart(2, '0')
    return "$whole.${frac}s"
}

private fun formatTenths(ms: Long): String {
    val tenths = (ms / 100).coerceAtLeast(0)
    return "${tenths / 10}.${tenths % 10} s"
}
