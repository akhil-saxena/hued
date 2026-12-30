package app.hued.wallpaper

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class WallpaperLayoutTest {

    private val w = 1080f
    private val h = 2400f
    private val weights = listOf(0.4f, 0.25f, 0.15f, 0.12f, 0.08f)

    private fun area(tiles: List<Tile>) = tiles.sumOf { (it.width * it.height).toDouble() }

    private fun overlaps(a: Tile, b: Tile) =
        a.left < b.right - 0.01f && b.left < a.right - 0.01f && a.top < b.bottom - 0.01f && b.top < a.bottom - 0.01f

    @Test
    fun `stripes, bands, blocks and tiles cover the screen exactly, without overlapping`() {
        for (style in listOf(WallpaperStyle.STRIPES, WallpaperStyle.BANDS, WallpaperStyle.BLOCKS, WallpaperStyle.TILES)) {
            for (count in 1..15) {
                val tiles = WallpaperLayout.tiles(style, count, emptyList(), w, h)
                assertEquals((w * h).toDouble(), area(tiles), 1.0, "$style with $count colours")
                assertTrue(tiles.all { it.left >= 0f && it.top >= 0f && it.right <= w && it.bottom <= h }, "$style in bounds")
                for (i in tiles.indices) for (j in i + 1 until tiles.size) {
                    assertTrue(!overlaps(tiles[i], tiles[j]), "$style: tiles $i and $j overlap")
                }
            }
        }
    }

    @Test
    fun `stripes are as wide as their colour's share, bands as tall`() {
        val stripes = WallpaperLayout.tiles(WallpaperStyle.STRIPES, 5, weights, w, h)
        assertEquals(weights.map { Math.round(it * w) }, stripes.map { Math.round(it.width) })
        assertTrue(stripes.all { it.height == h })

        val bands = WallpaperLayout.tiles(WallpaperStyle.BANDS, 5, weights, w, h)
        assertEquals(Math.round(0.4f * h), Math.round(bands.first().height))
        assertTrue(bands.all { it.width == w })
    }

    @Test
    fun `weights that do not match the colours are ignored`() {
        val stripes = WallpaperLayout.tiles(WallpaperStyle.STRIPES, 4, listOf(0.5f, 0.5f), w, h)
        assertTrue(stripes.all { Math.round(it.width) == 270 })
        val zero = WallpaperLayout.tiles(WallpaperStyle.STRIPES, 2, listOf(1f, 0f), w, h)
        assertTrue(zero.all { it.width == 540f })
    }

    @Test
    fun `blocks give each colour its share of the screen, the heaviest the most`() {
        val blocks = WallpaperLayout.tiles(WallpaperStyle.BLOCKS, 5, weights, w, h)
        blocks.forEachIndexed { index, tile ->
            assertEquals(weights[index].toDouble(), (tile.width * tile.height / (w * h)).toDouble(), 0.001, "block $index")
        }
    }

    @Test
    fun `tiles are square and use every colour`() {
        val tiles = WallpaperLayout.tiles(WallpaperStyle.TILES, 5, emptyList(), w, h)
        assertEquals(270f, tiles.first().width)
        assertEquals(270f, tiles.first().height)
        assertEquals(setOf(0, 1, 2, 3, 4), tiles.map { it.colorIndex }.toSet())
        // Neighbours across and down differ, so no two same-coloured tiles share an edge.
        assertTrue(tiles[0].colorIndex != tiles[1].colorIndex && tiles[0].colorIndex != tiles[4].colorIndex)
    }

    @Test
    fun `frames sit one inside the next, the first filling the screen`() {
        val frames = WallpaperLayout.tiles(WallpaperStyle.FRAMES, 5, weights, w, h)
        assertEquals(Tile(0f, 0f, w, h, 0), frames.first())
        frames.zipWithNext().forEach { (outer, inner) ->
            assertTrue(inner.left > outer.left && inner.top > outer.top && inner.right < outer.right && inner.bottom < outer.bottom)
        }
        assertTrue(frames.last().width > 0f && frames.last().height > 0f)
    }

    @Test
    fun `nothing to draw without colours or without a screen`() {
        assertTrue(WallpaperLayout.tiles(WallpaperStyle.BLOCKS, 0, emptyList(), w, h).isEmpty())
        assertTrue(WallpaperLayout.tiles(WallpaperStyle.TILES, 5, emptyList(), 0f, h).isEmpty())
    }
}
