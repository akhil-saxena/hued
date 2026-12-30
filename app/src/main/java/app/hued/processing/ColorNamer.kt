package app.hued.processing

import android.content.Context
import android.graphics.Color
import app.hued.R
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import javax.inject.Inject
import androidx.core.graphics.toColorInt

@Serializable
data class ColorNameEntry(
    val name: String,
    val hex: String,
)

class ColorNamer @Inject constructor(
    private val context: Context,
) {

    private val json = Json { ignoreUnknownKeys = true }

    /**
     * The name database flattened into parallel primitive arrays. The previous representation kept
     * the raw hex strings and re-ran [Color.parseColor] on all ~18,000 of them for every single
     * lookup — roughly 18k string parses + 18k [Triple] allocations per uncached color, on the
     * palette-rendering path. Parsing once at load turns each lookup into a flat int scan.
     */
    private class NameIndex(val names: Array<String>, val r: IntArray, val g: IntArray, val b: IntArray)

    private val index: NameIndex by lazy { loadColorNames() }

    // Access-ordered LRU, bounded so a long browse/search session can't grow it without limit.
    // Wrapped in a synchronized map because getName() is called concurrently from the ViewModel's
    // flow (Dispatchers.Default) and the insights/browse screens.
    private val cache = java.util.Collections.synchronizedMap(
        object : LinkedHashMap<String, String>(128, 0.75f, true) {
            override fun removeEldestEntry(eldest: Map.Entry<String, String>?): Boolean =
                size > MAX_CACHE_ENTRIES
        },
    )

    fun getName(hexColor: String): String {
        cache[hexColor]?.let { return it }
        val target = try {
            hexColor.toColorInt()
        } catch (e: Exception) {
            return hexColor
        }
        val tr = Color.red(target)
        val tg = Color.green(target)
        val tb = Color.blue(target)

        val idx = index
        if (idx.names.isEmpty()) return hexColor

        // Squared distance — monotonic in the real distance, so the nearest entry is the same and
        // we skip ~18,000 sqrt calls per lookup.
        var bestIdx = 0
        var bestDistance = Int.MAX_VALUE
        for (i in idx.names.indices) {
            val dr = tr - idx.r[i]
            val dg = tg - idx.g[i]
            val db = tb - idx.b[i]
            val d = dr * dr + dg * dg + db * db
            if (d < bestDistance) {
                bestDistance = d
                bestIdx = i
                if (d == 0) break // exact match, nothing can beat it
            }
        }

        val name = idx.names[bestIdx]
        cache[hexColor] = name
        return name
    }

    private fun loadColorNames(): NameIndex {
        val entries = try {
            // Referenced as R.raw.color_names rather than via Resources.getIdentifier: reflection
            // hides the reference from the resource shrinker (release builds set
            // isShrinkResources = true), so the 18k-entry database was only surviving on the
            // shrinker's conservative getIdentifier fallback. A direct reference is verified at
            // compile time and cannot be stripped.
            val jsonString = context.resources.openRawResource(R.raw.color_names)
                .bufferedReader().use { it.readText() }
            json.decodeFromString<List<ColorNameEntry>>(jsonString)
        } catch (e: Exception) {
            android.util.Log.e("ColorNamer", "Failed to load color names database", e)
            emptyList()
        }

        // Drop unparseable rows up front rather than skipping them on every lookup.
        val parsed = entries.mapNotNull { entry ->
            val rgb = try {
                entry.hex.toColorInt()
            } catch (e: Exception) {
                return@mapNotNull null
            }
            entry.name to rgb
        }

        return NameIndex(
            names = Array(parsed.size) { parsed[it].first },
            r = IntArray(parsed.size) { Color.red(parsed[it].second) },
            g = IntArray(parsed.size) { Color.green(parsed[it].second) },
            b = IntArray(parsed.size) { Color.blue(parsed[it].second) },
        )
    }

    private companion object {
        // Browse and a year of weeks name well over a thousand colours between them; a miss costs
        // a scan of the whole name list, so the cache is sized to hold a session's worth.
        const val MAX_CACHE_ENTRIES = 4096
    }
}
