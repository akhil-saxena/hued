package app.hued.ui.theme

import androidx.compose.ui.unit.dp

/** The few distances the layouts are built from. See DESIGN.md. */
object HuedSpacing {
    /** The margin on either side of every screen. */
    val screen = 24.dp

    /** Between one group of content and the next. */
    val section = 28.dp

    /** Between a section label and what it labels. */
    val labelGap = 10.dp

    /** Above and below the content of a row. */
    val rowPadding = 12.dp

    /** A row is never shorter than a comfortable touch target. */
    val rowMinHeight = 48.dp
}

/** Corner radii. Colour is never boxed in tightly; controls are fully rounded. */
object HuedRadius {
    /** History strips, thumbnails. */
    val small = 4.dp

    /** Hero strips, colour blocks, cards. */
    val medium = 6.dp

    /** Sheets and previews of whole images. */
    val large = 16.dp

    /** Buttons and other controls: a full pill. */
    val pill = 20.dp
}
