package dev.fediim.anysdui.sample.thai.app

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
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
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.fediim.anysdui.compose.foundation.ImageSourcePolicy
import dev.fediim.anysdui.compose.foundation.LocalAudioPlayerRenderer
import dev.fediim.anysdui.compose.foundation.LocalImageSourcePolicy
import dev.fediim.anysdui.compose.foundation.LocalMediaSourcePolicy
import dev.fediim.anysdui.compose.foundation.LocalVideoRenderer
import dev.fediim.anysdui.compose.media.PlatformAudioPlayerRenderer
import dev.fediim.anysdui.compose.media.PlatformVideoRenderer
import dev.fediim.anysdui.runtime.SduiSurface
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    private val material3Catalog by lazy {
        assets.open("catalog-material3.json").bufferedReader().use { it.readText() }
    }
    private val basicCatalog by lazy {
        assets.open("compose-basic-catalog.json").bufferedReader().use { it.readText() }
    }
    private val customCatalog by lazy {
        assets.open("thai-custom-catalog.json").bufferedReader().use { it.readText() }
    }

    /** Dark olive/sage Material 3 palette matching the Firebase After Hours #28 demo aesthetic. */
    private val botanicalDarkColors =
        darkColorScheme(
            primary = Color(0xFFB8D0A1),
            onPrimary = Color(0xFF1A2611),
            primaryContainer = Color(0xFF334424),
            onPrimaryContainer = Color(0xFFD4ECBC),
            secondary = Color(0xFFC2CEB5),
            onSecondary = Color(0xFF2B3424),
            secondaryContainer = Color(0xFF3C4733),
            onSecondaryContainer = Color(0xFFDEEAC8),
            background = Color(0xFF0F120C),
            onBackground = Color(0xFFE4E6DF),
            surface = Color(0xFF0F120C),
            onSurface = Color(0xFFE4E6DF),
            surfaceVariant = Color(0xFF1C2118),
            onSurfaceVariant = Color(0xFFC2C9B9),
            surfaceContainerLowest = Color(0xFF0B0D09),
            surfaceContainerLow = Color(0xFF151911),
            surfaceContainer = Color(0xFF191D15),
            surfaceContainerHigh = Color(0xFF23281E),
            outline = Color(0xFF434A3C),
            outlineVariant = Color(0xFF2C3226),
        )

    @OptIn(ExperimentalLayoutApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val darkBar = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = darkBar, navigationBarStyle = darkBar)
        setContent {
            MaterialTheme(colorScheme = botanicalDarkColors) {
                Surface(Modifier.fillMaxSize()) {
                    val scope = rememberCoroutineScope()
                    val client = remember {
                        ThaiClient(
                            material3Catalog,
                            basicCatalog,
                            customCatalog,
                            scope,
                            onOpenUrl = { url ->
                                runCatching {
                                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                }
                            },
                        )
                    }
                    val listState = rememberLazyListState()
                    var input by remember { mutableStateOf("") }
                    var menuExpanded by remember { mutableStateOf(false) }
                    var elapsedMs by remember { mutableLongStateOf(0L) }
                    val agentUrl =
                        remember {
                            intent.getStringExtra("agent_url")?.takeIf { it.isNotBlank() }
                                ?: DEFAULT_THAI_AGENT_URL
                        }

                    LaunchedEffect(agentUrl) { client.connect(agentUrl) }
                    LaunchedEffect(client.waitingForReply) {
                        if (client.waitingForReply) {
                            val startNs = System.nanoTime()
                            elapsedMs = 0L
                            while (client.waitingForReply) {
                                elapsedMs = (System.nanoTime() - startNs) / 1_000_000
                                delay(100)
                            }
                        }
                    }
                    LaunchedEffect(client.items.size, client.waitingForReply) {
                        if (client.items.isNotEmpty()) {
                            listState.animateScrollToItem(client.items.lastIndex)
                        }
                    }

                    Column(
                        Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "AnySDUI Thai Kitchen",
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                val subtitle =
                                    buildString {
                                        append(client.connectionStatus)
                                        if (client.serverModel.isNotBlank()) {
                                            append(" · ${client.serverModel}")
                                        }
                                        val m = client.lastMetrics
                                        val rtt = client.lastRoundTripMs
                                        val ttft = client.lastFirstFrameMs ?: m?.firstFrameMs
                                        if (!client.waitingForReply && m != null && rtt != null) {
                                            if (ttft != null && m.format.contains("Stream")) {
                                                append(
                                                    String.format(
                                                        " · %.2fs TTFT / %.2fs (%d tok)",
                                                        ttft / 1000.0,
                                                        rtt / 1000.0,
                                                        m.outputTokensApprox,
                                                    )
                                                )
                                            } else {
                                                append(
                                                    String.format(
                                                        " · %.2fs (%d tok)",
                                                        rtt / 1000.0,
                                                        m.outputTokensApprox,
                                                    )
                                                )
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
                                    OutlinedButton(onClick = { client.connect(agentUrl) }) {
                                        Text("Reconnect")
                                    }
                                }
                                FilterChip(
                                    selected = client.streamingEnabled,
                                    onClick = { client.toggleStreaming() },
                                    enabled = !client.waitingForReply,
                                    label = { Text(if (client.streamingEnabled) "Stream ON" else "Stream") },
                                )
                                OutlinedButton(onClick = { menuExpanded = !menuExpanded }) {
                                    Text(if (menuExpanded) "Close ✕" else "Prompts ▾")
                                }
                            }
                        }

                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            LazyColumn(
                                state = listState,
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                            items(client.items) { item ->
                                when (item) {
                                    is ThaiFeedItem.FromUser ->
                                        Card(
                                            colors =
                                                CardDefaults.cardColors(
                                                    containerColor =
                                                        MaterialTheme.colorScheme.primaryContainer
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
                                                    containerColor =
                                                        MaterialTheme.colorScheme.surfaceVariant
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
                                            border =
                                                BorderStroke(
                                                    1.dp,
                                                    MaterialTheme.colorScheme.outlineVariant,
                                                ),
                                            colors =
                                                CardDefaults.outlinedCardColors(
                                                    containerColor =
                                                        MaterialTheme.colorScheme.surfaceContainerLow
                                                ),
                                        ) {
                                            Box(Modifier.fillMaxWidth().padding(14.dp)) {
                                                CompositionLocalProvider(
                                                    LocalImageSourcePolicy provides
                                                        ImageSourcePolicy(
                                                            allowedOrigins =
                                                                setOf(
                                                                    "https://www.themealdb.com",
                                                                    "https://upload.wikimedia.org",
                                                                )
                                                        ),
                                                    LocalMediaSourcePolicy provides
                                                        ImageSourcePolicy(
                                                            allowedOrigins =
                                                                setOf(
                                                                    "https://media.w3.org",
                                                                    "https://interactive-examples.mdn.mozilla.net",
                                                                )
                                                        ),
                                                    LocalVideoRenderer provides PlatformVideoRenderer,
                                                    LocalAudioPlayerRenderer provides
                                                        PlatformAudioPlayerRenderer,
                                                ) {
                                                    SduiSurface(
                                                        host = client.host,
                                                        surfaceId = item.surfaceId,
                                                    )
                                                }
                                            }
                                        }
                                }
                            }
                            if (client.waitingForReply) {
                                item("loading") {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            strokeWidth = 2.dp,
                                        )
                                        Text(
                                            text =
                                                if (client.isStreamingActive) {
                                                    String.format(
                                                        "Streaming STRICT UI (%.1f s)…",
                                                        elapsedMs / 1000.0,
                                                    )
                                                } else {
                                                    String.format(
                                                        "Synthesizing STRICT UI (%.1f s)…",
                                                        elapsedMs / 1000.0,
                                                    )
                                                },
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }

                            // Dimmed tap-outside scrim while overlay menu is open
                            androidx.compose.animation.AnimatedVisibility(
                                visible = menuExpanded,
                                enter = fadeIn(),
                                exit = fadeOut(),
                                modifier = Modifier.matchParentSize(),
                            ) {
                                Box(
                                    modifier =
                                        Modifier.fillMaxSize()
                                            .background(Color.Black.copy(alpha = 0.55f))
                                            .clickable(
                                                interactionSource =
                                                    remember { MutableInteractionSource() },
                                                indication = null,
                                                onClick = { menuExpanded = false },
                                            )
                                )
                            }

                            // Floating collapsible prompt menu overlay
                            androidx.compose.animation.AnimatedVisibility(
                                visible = menuExpanded,
                                enter = expandVertically() + fadeIn(),
                                exit = shrinkVertically() + fadeOut(),
                                modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth(),
                            ) {
                                OutlinedCard(
                                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                    shape = RoundedCornerShape(16.dp),
                                    border =
                                        BorderStroke(
                                            1.dp,
                                            MaterialTheme.colorScheme.outline,
                                        ),
                                    colors =
                                        CardDefaults.outlinedCardColors(
                                            containerColor =
                                                MaterialTheme.colorScheme.surfaceContainerHigh
                                        ),
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(
                                            text = "Quick Demo Prompts",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            listOf(
                                                "London restaurants" to
                                                    "Show me restaurants in London where I can eat pad Thai",
                                                "Thai recipes" to
                                                    "Show me some recipes for Thai food",
                                                "Step-by-step Pad Thai" to
                                                    "Show me a step-by-step recipe for pad Thai",
                                                "Pad Thai video" to
                                                    "Show me a video of how to cook pad Thai",
                                                "Max 4 servings" to
                                                    "Make a maximum of four servings",
                                                "Scale ingredients (4p)" to
                                                    "Change ingredients for 4 portions",
                                                "Rateable Pad Thai" to
                                                    "Show me a rateable recipe of pad Thai",
                                                "Benchmark" to
                                                    "Benchmark CallSyntax vs Raw A2UI",
                                            ).forEach { (chipLabel, prompt) ->
                                                AssistChip(
                                                    onClick = {
                                                        menuExpanded = false
                                                        client.sendText(prompt)
                                                    },
                                                    enabled = !client.waitingForReply,
                                                    label = { Text(chipLabel) },
                                                )
                                            }
                                        }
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
        }
    }
}
