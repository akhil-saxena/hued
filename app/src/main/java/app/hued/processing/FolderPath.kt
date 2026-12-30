package app.hued.processing

/**
 * The same folder is spelled two ways: "/storage/emulated/0/Pictures/Trips" when all photos are
 * allowed, and "Pictures/Trips" when it was picked in the folder picker. Anything remembered by
 * folder — a collection, a folder left out — has to go on meaning it when access changes.
 */
object FolderPath {
    private val volume = Regex("^/storage/(?:emulated/\\d+|[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4})/(?=.)")

    /** Where share cards are saved to. */
    const val OWN_CARDS = "Pictures/hued"

    /** Whether [path] is the folder share cards are saved to, rather than one of the user's. */
    fun isOwnCards(path: String): Boolean = relative(path).equals(OWN_CARDS, ignoreCase = true)

    /** The path within its storage, the way the folder picker spells it. */
    fun relative(path: String): String = path.replace(volume, "")

    /** Whether [excluded], a folder or a part of a folder's path, covers [path]. */
    fun covers(excluded: String, path: String): Boolean = path.contains(relative(excluded), ignoreCase = true)
}
