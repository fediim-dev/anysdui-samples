package spike

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

class PanelSpecTest {
    private fun ext(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject

    private fun panel(body: String) = ext("""{"anysdui_xr_panel": $body}""")

    @Test
    fun nullMissingAndNonObjectGiveNull() {
        assertNull(panelSpecOf(null))
        assertNull(panelSpecOf(ext("{}")))
        assertNull(panelSpecOf(panel("5")))
    }

    @Test
    fun fullAssetValue() {
        val asset = java.io.File("src/main/assets/xr-extensions.json").readText()
        assertEquals(PanelSpec(1024f, 720f, 0f, 0f, 0f), panelSpecOf(ext(asset)))
    }

    @Test
    fun widthOnly() {
        assertEquals(PanelSpec(300f, null), panelSpecOf(panel("""{"widthDp": 300}""")))
    }

    @Test
    fun nonPositiveOrStringWidthIsIgnored() {
        assertNull(panelSpecOf(panel("""{"widthDp": 0}"""))!!.widthDp)
        assertNull(panelSpecOf(panel("""{"widthDp": -5}"""))!!.widthDp)
        assertNull(panelSpecOf(panel("""{"widthDp": "300"}"""))!!.widthDp)
    }

    @Test
    fun partialOffsetFillsZeros() {
        val spec = panelSpecOf(panel("""{"offsetDp": {"x": 30, "z": -200}}"""))!!
        assertEquals(PanelSpec(null, null, 30f, 0f, -200f), spec)
    }

    @Test
    fun nonObjectOffsetGivesZeros() {
        assertEquals(PanelSpec(null, null), panelSpecOf(panel("""{"offsetDp": 7}""")))
    }

    @Test
    fun keyIsReadBesideTheTheme() {
        val both =
            ext("""{"anysdui_theme": {"mode": "dark"}, "anysdui_xr_panel": {"widthDp": 10}}""")
        assertEquals(PanelSpec(10f, null), panelSpecOf(both))
    }
}
