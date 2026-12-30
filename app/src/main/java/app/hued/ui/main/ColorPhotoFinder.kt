package app.hued.ui.main

import androidx.compose.ui.graphics.Color
import app.hued.data.repository.LibraryRepository
import app.hued.util.toComposeColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import javax.inject.Inject

/** Finds the photos behind one colour of a palette, for the colour sheet. */
class ColorPhotoFinder @Inject constructor(
    private val library: LibraryRepository,
) {
    private val json = Json { ignoreUnknownKeys = true }

    /**
     * The addresses of photos taken in [startMillis, endMillis) — and in [folderPath], when given —
     * that hold a colour close to [color]. At most [limit], newest first.
     */
    suspend fun photosWith(
        color: Color,
        startMillis: Long,
        endMillis: Long,
        folderPath: String? = null,
        limit: Int = COLOR_SHEET_LIMIT,
    ): List<String> = withContext(Dispatchers.Default) {
        library.results(startMillis, endMillis, folderPath)
            .asSequence()
            .filter { result ->
                val photoColors = try {
                    json.decodeFromString<List<String>>(result.colors).map { it.toComposeColor() }
                } catch (e: Exception) {
                    emptyList()
                }
                PaletteMath.containsColor(photoColors, color)
            }
            .take(limit)
            .map { it.imageUri }
            .toList()
    }

    private companion object {
        // How many matching photos the colour sheet shows at most.
        const val COLOR_SHEET_LIMIT = 60
    }
}
