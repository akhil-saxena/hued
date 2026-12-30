package app.hued.ui.components

/**
 * Decides whether a strip's colour names can be written on their bands, or need a legend
 * underneath instead. Pure arithmetic in dp, so it can be unit tested.
 *
 * A name is written up its band, so the band's width has to hold one line of text and the
 * strip's height has to hold the name's length. If any band cannot, none of them carry a name:
 * a strip with some bands named and some not reads as a mistake.
 */
object BandLabels {

    // labelSmall is 13sp with an 18sp line; a band needs that plus a little air either side.
    private const val LINE_DP = 18f
    private const val SIDE_AIR_DP = 10f

    // Roughly how wide one character of Outfit Regular is at 13sp, and the space kept clear at
    // the top and bottom of a band.
    private const val CHAR_DP = 6.8f
    private const val END_AIR_DP = 24f

    /** The narrowest band that can carry a name, at this font scale. */
    fun minBandWidth(fontScale: Float): Float = LINE_DP * fontScale + SIDE_AIR_DP

    /** How tall a strip has to be to carry [name] up a band, at this font scale. */
    fun heightFor(name: String, fontScale: Float): Float = name.length * CHAR_DP * fontScale + END_AIR_DP

    /**
     * @param bandWidths the width of each band in dp, in order.
     * @param stripHeight the strip's height in dp.
     * @return true when every name fits on its own band.
     */
    fun fitOnBands(names: List<String>, bandWidths: List<Float>, stripHeight: Float, fontScale: Float): Boolean {
        if (names.isEmpty() || names.size != bandWidths.size) return false
        val widthNeeded = minBandWidth(fontScale)
        return bandWidths.all { it >= widthNeeded } && names.all { heightFor(it, fontScale) <= stripHeight }
    }

    /** Each band's width in dp: by weight when there is one positive weight per band, else equal. */
    fun bandWidths(count: Int, weights: List<Float>, stripWidth: Float): List<Float> {
        if (count <= 0) return emptyList()
        val valid = weights.size == count && weights.all { it > 0f }
        val total = if (valid) weights.sum() else count.toFloat()
        return List(count) { index -> stripWidth * (if (valid) weights[index] else 1f) / total }
    }
}
