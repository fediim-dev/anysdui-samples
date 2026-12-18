package dev.fediim.anysdui.sample.booking.server

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import dev.fediim.anysdui.sample.booking.server.ui.BookingServerScreen

class MainActivity : ComponentActivity() {
    private val material3Catalog by lazy { readAsset("catalog-material3.json") }
    private val basicCatalog by lazy { readAsset("compose-basic-catalog.json") }

    private fun readAsset(name: String): String =
        assets.open(name).bufferedReader().use { it.readText() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val lightBar = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = lightBar, navigationBarStyle = lightBar)
        setContent {
            MaterialTheme {
                val scope = rememberCoroutineScope()
                val client = remember { BookingClient(material3Catalog, basicCatalog, scope) }
                val agentUrl = remember {
                    intent.getStringExtra("agent_url")?.takeIf { it.isNotBlank() }
                        ?: DEFAULT_BOOKING_AGENT_URL
                }
                BookingServerScreen(client = client, agentUrl = agentUrl)
            }
        }
    }
}
