package app.hued.ui

import app.hued.ui.share.ExportFormat
import app.hued.ui.share.PaletteExport
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class PaletteExportTest {

    private val names = listOf("Terracotta", "Harbour Blue", "Fern")
    private val hexes = listOf("#cb6d51", "#3B6B8A", "#4A7C59")

    @Test
    fun `a hex list is one upper-case code per line`() {
        assertEquals("#CB6D51\n#3B6B8A\n#4A7C59", PaletteExport.text(ExportFormat.HEX, "10–16 August 2026", names, hexes))
    }

    @Test
    fun `css is custom properties named after the colours`() {
        assertEquals(
            """
            :root {
              /* 10–16 August 2026 */
              --terracotta: #CB6D51;
              --harbour-blue: #3B6B8A;
              --fern: #4A7C59;
            }
            """.trimIndent(),
            PaletteExport.text(ExportFormat.CSS, "10–16 August 2026", names, hexes),
        )
    }

    @Test
    fun `css names stay valid and unique`() {
        val css = PaletteExport.text(
            ExportFormat.CSS,
            "",
            listOf("Fern", "Fern", "100 Mph", "", "Déjà Vu!"),
            listOf("#111111", "#222222", "#333333", "#444444", "#555555"),
        )
        assertEquals(
            ":root {\n  --fern: #111111;\n  --fern-2: #222222;\n  --color-100-mph: #333333;\n  --color-4: #444444;\n  --d-j-vu: #555555;\n}",
            css,
        )
    }

    @Test
    fun `a title cannot close the css comment early`() {
        val css = PaletteExport.text(ExportFormat.CSS, "a */ b", listOf("Fern"), listOf("#111111"))
        assertEquals(":root {\n  /* a  b */\n  --fern: #111111;\n}", css)
    }

    @Test
    fun `json parses back to the same names and codes, whatever the name holds`() {
        val text = PaletteExport.text(ExportFormat.JSON, "the \"big\" trip", listOf("Fern", "Quote \" Slash \\"), listOf("#4a7c59", "#000000"))
        val parsed = Json.parseToJsonElement(text).jsonObject
        assertEquals("the \"big\" trip", parsed.getValue("name").jsonPrimitive.content)
        val colors = parsed.getValue("colors").jsonArray.map { it.jsonObject }
        assertEquals(listOf("Fern", "Quote \" Slash \\"), colors.map { it.getValue("name").jsonPrimitive.content })
        assertEquals(listOf("#4A7C59", "#000000"), colors.map { it.getValue("hex").jsonPrimitive.content })
    }
}
