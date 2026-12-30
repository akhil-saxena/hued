package app.hued.ui.share

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** The plain-text forms a palette can leave the app in. */
enum class ExportFormat { HEX, CSS, JSON }

/** A palette as text for other tools. Pure, so the exact output can be unit tested. */
object PaletteExport {

    private val pretty = Json { prettyPrint = true }

    fun text(format: ExportFormat, title: String, names: List<String>, hexCodes: List<String>): String =
        when (format) {
            ExportFormat.HEX -> hexCodes.joinToString("\n") { it.uppercase() }
            ExportFormat.CSS -> css(title, names, hexCodes)
            ExportFormat.JSON -> json(title, names, hexCodes)
        }

    /** CSS custom properties, one per colour, named after the colour: `--harbour-blue: #3B6B8A;` */
    private fun css(title: String, names: List<String>, hexCodes: List<String>): String = buildString {
        append(":root {\n")
        // A comment cannot be closed early by the title.
        if (title.isNotBlank()) append("  /* ").append(title.replace("*/", "")).append(" */\n")
        val used = mutableMapOf<String, Int>()
        hexCodes.forEachIndexed { index, hex ->
            val base = slug(names.getOrNull(index).orEmpty()).ifEmpty { "color-${index + 1}" }
            // Two colours can share a name; the second becomes name-2.
            val count = (used[base] ?: 0) + 1
            used[base] = count
            val property = if (count == 1) base else "$base-$count"
            append("  --").append(property).append(": ").append(hex.uppercase()).append(";\n")
        }
        append("}")
    }

    private fun json(title: String, names: List<String>, hexCodes: List<String>): String = pretty.encodeToString(
        kotlinx.serialization.json.JsonObject.serializer(),
        buildJsonObject {
            put("name", title)
            put(
                "colors",
                buildJsonArray {
                    hexCodes.forEachIndexed { index, hex ->
                        add(
                            buildJsonObject {
                                put("name", names.getOrNull(index).orEmpty())
                                put("hex", hex.uppercase())
                            },
                        )
                    }
                },
            )
        },
    )

    /** "Harbour Blue" → "harbour-blue": lowercase letters and digits, joined by single hyphens. */
    fun slug(name: String): String = name.lowercase()
        .map { if (it in 'a'..'z' || it in '0'..'9') it else '-' }
        .joinToString("")
        .split('-').filter { it.isNotEmpty() }.joinToString("-")
        .let { if (it.firstOrNull()?.isDigit() == true) "color-$it" else it }
}
