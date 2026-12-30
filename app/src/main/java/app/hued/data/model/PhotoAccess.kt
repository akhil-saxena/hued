package app.hued.data.model

/** Which photos hued is allowed to read, as granted in Android's own dialogs and pickers. */
enum class PhotoAccess {
    /** The photos permission, in full. */
    ALL,

    /** Android 14+: the photos permission, limited to photos the user picked. */
    SELECTED,

    /** One or more folders granted through the system folder picker. */
    FOLDERS,

    /** Nothing granted (not asked yet, refused, or taken away in system settings). */
    NONE;

    val canRead: Boolean get() = this != NONE
}
