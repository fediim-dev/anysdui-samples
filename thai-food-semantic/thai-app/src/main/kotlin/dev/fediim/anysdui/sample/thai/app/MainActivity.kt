package dev.fediim.anysdui.sample.thai.app

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import dev.fediim.anysdui.sample.thai.app.theme.BotanicalTheme
import dev.fediim.anysdui.sample.thai.app.ui.ThaiKitchenScreen

class MainActivity : ComponentActivity() {
    private val material3Catalog by lazy { readAsset("catalog-material3.json") }
    private val basicCatalog by lazy { readAsset("compose-basic-catalog.json") }
    private val customCatalog by lazy { readAsset("thai-custom-catalog.json") }

    private fun readAsset(name: String): String =
        assets.open(name).bufferedReader().use { it.readText() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val darkBar = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = darkBar, navigationBarStyle = darkBar)

        setContent {
            BotanicalTheme {
                val scope = rememberCoroutineScope()
                val client = remember {
                    ThaiClient(
                        material3CatalogJson = material3Catalog,
                        basicCatalogJson = basicCatalog,
                        customCatalogJson = customCatalog,
                        scope = scope,
                        onOpenUrl = { url ->
                            runCatching {
                                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                            }
                        },
                    )
                }
                val agentUrl = remember {
                    intent.getStringExtra("agent_url")?.takeIf { it.isNotBlank() }
                        ?: DEFAULT_THAI_AGENT_URL
                }
                ThaiKitchenScreen(client = client, agentUrl = agentUrl)
            }
        }
    }
}
