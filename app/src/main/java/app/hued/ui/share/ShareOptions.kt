package app.hued.ui.share

/**
 * What a share card carries besides the palette itself. The defaults are the card as it has
 * always been; each part can be taken off, and one line of the user's own can be put on.
 */
data class ShareOptions(
    val showDate: Boolean = true,
    val showLine: Boolean = true,
    val showNames: Boolean = true,
    val showWordmark: Boolean = true,
    /** The user's own line. When set, it takes the place of the poetic line. */
    val note: String = "",
) {
    /**
     * The one line of text under the strip, or null for none: the user's own words if there are
     * any, otherwise the palette's poetic line in quotation marks when that is switched on.
     */
    fun lineFor(poeticDescription: String): String? {
        val own = note.trim()
        return when {
            own.isNotEmpty() -> own
            showLine && poeticDescription.isNotBlank() -> "\u201c${poeticDescription.trim()}\u201d"
            else -> null
        }
    }

    companion object {
        const val MAX_NOTE_LENGTH = 60

        /** Keeps a typed line to one line of a sensible length. */
        fun cleanNote(text: String): String =
            text.replace('\n', ' ').take(MAX_NOTE_LENGTH)
    }
}
