package app.hued.wallpaper

/** How a palette is laid out as a wallpaper. Every style is flat colour with hard edges. */
enum class WallpaperStyle {
    /** Upright bands, side by side — the palette strip, full screen. */
    STRIPES,

    /** Level bands, stacked from top to bottom. */
    BANDS,

    /** Rectangles cut from the screen in turn, each sized by how much of the week its colour took. */
    BLOCKS,

    /** A grid of square tiles, the colours running diagonally across it. */
    TILES,

    /** Each colour framed inside the one before it, down to the last in the middle. */
    FRAMES,
}

/** One flat rectangle of a wallpaper, in pixels, filled with the palette colour at [colorIndex]. */
data class Tile(val left: Float, val top: Float, val right: Float, val bottom: Float, val colorIndex: Int) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
}

/**
 * Where the rectangles of a wallpaper go. Pure arithmetic, shared by the full-size renderer and the
 * small preview in settings, so the preview is the wallpaper. Tiles are listed in drawing order.
 */
object WallpaperLayout {

    private const val TILE_COLUMNS = 4

    /**
     * @param count how many colours the palette has.
     * @param weights each colour's share, in the same order; ignored unless there is one positive
     * weight per colour, in which case every colour gets an equal share.
     */
    fun tiles(style: WallpaperStyle, count: Int, weights: List<Float>, width: Float, height: Float): List<Tile> {
        if (count <= 0 || width <= 0f || height <= 0f) return emptyList()
        val shares = shares(count, weights)
        return when (style) {
            WallpaperStyle.STRIPES -> slices(shares, width).map { (from, to, index) -> Tile(from, 0f, to, height, index) }
            WallpaperStyle.BANDS -> slices(shares, height).map { (from, to, index) -> Tile(0f, from, width, to, index) }
            WallpaperStyle.BLOCKS -> blocks(shares, width, height)
            WallpaperStyle.TILES -> grid(count, width, height)
            WallpaperStyle.FRAMES -> frames(count, width, height)
        }
    }

    private fun shares(count: Int, weights: List<Float>): List<Float> =
        if (weights.size == count && weights.all { it > 0f }) {
            weights.map { it / weights.sum() }
        } else {
            List(count) { 1f / count }
        }

    /** Cuts a length into consecutive pieces by share. The last piece runs exactly to the end. */
    private fun slices(shares: List<Float>, length: Float): List<Triple<Float, Float, Int>> {
        var from = 0f
        return shares.mapIndexed { index, share ->
            val to = if (index == shares.lastIndex) length else from + length * share
            Triple(from, to, index).also { from = to }
        }
    }

    /**
     * Takes each colour's share off what is left of the screen, cutting across the longer side
     * each time, so the heaviest colour is the biggest block and the last fills the remainder.
     */
    private fun blocks(shares: List<Float>, width: Float, height: Float): List<Tile> {
        val tiles = mutableListOf<Tile>()
        var left = 0f
        var top = 0f
        var remaining = 1f
        shares.forEachIndexed { index, share ->
            val restWidth = width - left
            val restHeight = height - top
            if (index == shares.lastIndex) {
                tiles += Tile(left, top, width, height, index)
                return@forEachIndexed
            }
            val fraction = share / remaining
            if (restHeight >= restWidth) {
                val cut = top + restHeight * fraction
                tiles += Tile(left, top, width, cut, index)
                top = cut
            } else {
                val cut = left + restWidth * fraction
                tiles += Tile(left, top, cut, height, index)
                left = cut
            }
            remaining -= share
        }
        return tiles
    }

    /** Four columns of square tiles; the bottom row runs to the edge to absorb the remainder. */
    private fun grid(count: Int, width: Float, height: Float): List<Tile> {
        val size = width / TILE_COLUMNS
        val rows = (height / size).toInt().coerceAtLeast(1)
        return (0 until rows).flatMap { row ->
            (0 until TILE_COLUMNS).map { column ->
                Tile(
                    left = column * size,
                    top = row * size,
                    right = if (column == TILE_COLUMNS - 1) width else (column + 1) * size,
                    bottom = if (row == rows - 1) height else (row + 1) * size,
                    colorIndex = (row + column) % count,
                )
            }
        }
    }

    /** The first colour fills the screen; each one after sits inside it, inset by an equal step. */
    private fun frames(count: Int, width: Float, height: Float): List<Tile> {
        val step = minOf(width, height) / 2f / count
        return List(count) { index ->
            val inset = step * index
            Tile(inset, inset, width - inset, height - inset, index)
        }
    }
}
